package com.rpduel.duel;

import com.rpduel.ModEntities;
import com.rpduel.entity.DuelFighter;
import com.rpduel.network.ModNetwork;
import com.rpduel.network.OpenChoicePacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public final class DuelManager {
    private DuelManager() {}

    public static final int CHOICE_BLUE = 0;
    public static final int CHOICE_GRAY = 1;

    private enum State { FIGHTING, WAITING_CHOICE, FINISHED }

    private static final class Duel {
        final UUID viewer;
        final ResourceKey<Level> dimension;
        final UUID blue;
        final UUID gray;
        final int durationTicks;
        int ticks;
        State state = State.FIGHTING;
        UUID winner;

        Duel(UUID viewer, ResourceKey<Level> dimension, UUID blue, UUID gray, int durationTicks) {
            this.viewer = viewer;
            this.dimension = dimension;
            this.blue = blue;
            this.gray = gray;
            this.durationTicks = durationTicks;
        }
    }

    /** Active duels, keyed by the viewer who will choose the winner. */
    private static final Map<UUID, Duel> DUELS = new HashMap<>();

    public static boolean hasDuel(ServerPlayer viewer) {
        return DUELS.containsKey(viewer.getUUID());
    }

    public static void start(ServerPlayer viewer, int seconds) {
        ServerLevel level = viewer.serverLevel();
        Vec3 look = viewer.getLookAngle().multiply(1, 0, 1);
        if (look.lengthSqr() < 1.0E-4) {
            look = new Vec3(0, 0, 1);
        }
        look = look.normalize();
        Vec3 side = new Vec3(-look.z, 0, look.x);
        Vec3 center = viewer.position().add(look.scale(5.0));
        Vec3 bluePos = center.add(side.scale(2.5));
        Vec3 grayPos = center.subtract(side.scale(2.5));

        DuelFighter blue = ModEntities.BLUE_FIGHTER.get().create(level);
        DuelFighter gray = ModEntities.GRAY_FIGHTER.get().create(level);
        if (blue == null || gray == null) {
            return;
        }
        blue.moveTo(bluePos.x, viewer.getY(), bluePos.z, 0, 0);
        gray.moveTo(grayPos.x, viewer.getY(), grayPos.z, 0, 0);
        blue.equipForDuel();
        gray.equipForDuel();
        face(blue, gray);
        face(gray, blue);
        level.addFreshEntity(blue);
        level.addFreshEntity(gray);
        blue.setTarget(gray);
        gray.setTarget(blue);

        level.playSound(null, center.x, viewer.getY(), center.z, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 2.0F, 1.0F);
        DUELS.put(viewer.getUUID(), new Duel(viewer.getUUID(), level.dimension(), blue.getUUID(), gray.getUUID(), seconds * 20));
    }

    public static void stop(ServerPlayer viewer) {
        Duel duel = DUELS.remove(viewer.getUUID());
        if (duel != null) {
            removeFighters(viewer.getServer(), duel);
        }
    }

    public static void clearAll(MinecraftServer server) {
        for (Duel duel : DUELS.values()) {
            removeFighters(server, duel);
        }
        DUELS.clear();
    }

    public static void tick(MinecraftServer server) {
        Iterator<Duel> it = DUELS.values().iterator();
        while (it.hasNext()) {
            Duel duel = it.next();
            ServerLevel level = server.getLevel(duel.dimension);
            if (level == null) {
                it.remove();
                continue;
            }
            DuelFighter blue = fighter(level, duel.blue);
            DuelFighter gray = fighter(level, duel.gray);
            ServerPlayer viewer = server.getPlayerList().getPlayer(duel.viewer);
            duel.ticks++;

            switch (duel.state) {
                case FIGHTING -> {
                    if (blue == null || gray == null || viewer == null) {
                        removeFighters(server, duel);
                        it.remove();
                        continue;
                    }
                    if (blue.getTarget() != gray) blue.setTarget(gray);
                    if (gray.getTarget() != blue) gray.setTarget(blue);

                    if (duel.ticks >= duel.durationTicks) {
                        freeze(blue, gray);
                        duel.state = State.WAITING_CHOICE;
                        level.playSound(null, blue.getX(), blue.getY(), blue.getZ(), SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, 0.8F);
                        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), new OpenChoicePacket());
                    }
                }
                case WAITING_CHOICE -> {
                    if (blue == null || gray == null || viewer == null) {
                        removeFighters(server, duel);
                        it.remove();
                    }
                }
                case FINISHED -> {
                    // Winner celebrates for 5 seconds, then vanishes.
                    DuelFighter winner = duel.winner == null ? null : fighter(level, duel.winner);
                    if (winner != null && duel.ticks % 10 == 0) {
                        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, winner.getX(), winner.getY() + 1.0, winner.getZ(), 15, 0.4, 0.6, 0.4, 0.3);
                    }
                    if (duel.ticks >= 100) {
                        if (winner != null) {
                            level.sendParticles(ParticleTypes.POOF, winner.getX(), winner.getY() + 1.0, winner.getZ(), 30, 0.4, 0.8, 0.4, 0.05);
                            winner.discard();
                        }
                        removeFighters(server, duel);
                        it.remove();
                    }
                }
            }
        }
    }

    /** Called when the viewer presses Blue or Gray. */
    public static void choose(ServerPlayer viewer, int choice) {
        Duel duel = DUELS.get(viewer.getUUID());
        if (duel == null || duel.state != State.WAITING_CHOICE) {
            return;
        }
        ServerLevel level = viewer.getServer().getLevel(duel.dimension);
        if (level == null) {
            return;
        }
        DuelFighter blue = fighter(level, duel.blue);
        DuelFighter gray = fighter(level, duel.gray);
        if (blue == null || gray == null) {
            return;
        }
        boolean blueWins = choice == CHOICE_BLUE;
        DuelFighter winner = blueWins ? blue : gray;
        DuelFighter loser = blueWins ? gray : blue;

        // Final blow.
        winner.swing(InteractionHand.MAIN_HAND, true);
        loser.setStaged(false);
        loser.hurt(level.damageSources().mobAttack(winner), 1000.0F);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, loser.getX(), loser.getY() + 1.0, loser.getZ(), 3, 0.3, 0.3, 0.3, 0.0);
        level.playSound(null, winner.getX(), winner.getY(), winner.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0F, 1.0F);

        Component title = Component.translatable(blueWins ? "msg.rpduel.blue_wins" : "msg.rpduel.gray_wins")
                .withStyle(blueWins ? ChatFormatting.BLUE : ChatFormatting.GRAY, ChatFormatting.BOLD);
        Component subtitle = Component.translatable("msg.rpduel.chosen_by", viewer.getDisplayName())
                .withStyle(ChatFormatting.YELLOW);

        // Show the result to everyone nearby.
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(winner) <= 64 * 64) {
                p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 20));
                p.connection.send(new ClientboundSetTitleTextPacket(title));
                p.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
                p.sendSystemMessage(title);
            }
        }

        duel.winner = winner.getUUID();
        duel.state = State.FINISHED;
        duel.ticks = 0;
    }

    private static void freeze(DuelFighter blue, DuelFighter gray) {
        for (DuelFighter f : new DuelFighter[]{blue, gray}) {
            f.setTarget(null);
            f.getNavigation().stop();
            f.setDeltaMovement(Vec3.ZERO);
            f.setNoAi(true);
        }
        face(blue, gray);
        face(gray, blue);
    }

    private static void face(Entity self, Entity other) {
        double dx = other.getX() - self.getX();
        double dz = other.getZ() - self.getZ();
        float yaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
        self.setYRot(yaw);
        self.setYHeadRot(yaw);
        self.setYBodyRot(yaw);
        self.yRotO = yaw;
    }

    private static DuelFighter fighter(ServerLevel level, UUID id) {
        Entity e = level.getEntity(id);
        return (e instanceof DuelFighter f && f.isAlive()) ? f : null;
    }

    private static void removeFighters(MinecraftServer server, Duel duel) {
        if (server == null) return;
        ServerLevel level = server.getLevel(duel.dimension);
        if (level == null) return;
        for (UUID id : new UUID[]{duel.blue, duel.gray}) {
            Entity e = level.getEntity(id);
            if (e != null) e.discard();
        }
    }
}
