package com.rpduel.duel;

import com.rpduel.ModEntities;
import com.rpduel.entity.DuelFighter;
import com.rpduel.network.CutscenePacket;
import com.rpduel.network.ModNetwork;
import com.rpduel.network.OpenChoicePacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side director of the duel. Timeline:
 * INTRO (4s, posing + lightning) -> FIGHTING (choreographed moves) -> STANDOFF (frozen, viewer chooses)
 * -> FINISHED (final blow, celebration, fireworks) -> removed.
 */
public final class DuelManager {
    private DuelManager() {}

    public static final int CHOICE_BLUE = 0;
    public static final int CHOICE_GRAY = 1;

    public static final int INTRO_TICKS = 120;
    public static final int FINALE_TICKS = 170;
    private static final int STRIKE_TICK = 30;
    private static final int HIT_STOP = 10;
    private static final int APPROACH_TICK = 76;
    private static final int CHOICE_DELAY = 45;

    private static final RandomSource RNG = RandomSource.create();

    private enum State { INTRO, FIGHTING, STANDOFF, FINISHED }

    private static final class Duel {
        final UUID viewer;
        final ResourceKey<Level> dimension;
        final UUID blue;
        final UUID gray;
        final int blueNet;
        final int grayNet;
        final int durationTicks;
        int ticks;
        int moveCooldown = 10;
        int hitStop;
        int arrived = -1;
        boolean leaving;
        Vec3 hitPushBlue = Vec3.ZERO;
        Vec3 hitPushGray = Vec3.ZERO;
        boolean choiceSent;
        State state = State.INTRO;
        UUID winner;
        UUID loser;

        Duel(UUID viewer, ResourceKey<Level> dimension, DuelFighter blue, DuelFighter gray, int durationTicks) {
            this.viewer = viewer;
            this.dimension = dimension;
            this.blue = blue.getUUID();
            this.gray = gray.getUUID();
            this.blueNet = blue.getId();
            this.grayNet = gray.getId();
            this.durationTicks = durationTicks;
        }
    }

    /** Active duels, keyed by the viewer who will choose the winner. */
    private static final Map<UUID, Duel> DUELS = new HashMap<>();

    public static boolean hasDuel(ServerPlayer viewer) {
        return DUELS.containsKey(viewer.getUUID());
    }

    // ------------------------------------------------------------------ start / stop

    public static void start(ServerPlayer viewer, int seconds) {
        ServerLevel level = viewer.serverLevel();
        Vec3 look = viewer.getLookAngle().multiply(1, 0, 1);
        if (look.lengthSqr() < 1.0E-4) look = new Vec3(0, 0, 1);
        look = look.normalize();
        Vec3 side = new Vec3(-look.z, 0, look.x);
        Vec3 center = viewer.position().add(look.scale(6.0));
        Vec3 bluePos = center.add(side.scale(3.0));
        Vec3 grayPos = center.subtract(side.scale(3.0));

        DuelFighter blue = ModEntities.BLUE_FIGHTER.get().create(level);
        DuelFighter gray = ModEntities.GRAY_FIGHTER.get().create(level);
        if (blue == null || gray == null) return;
        blue.moveTo(bluePos.x, viewer.getY(), bluePos.z, 0, 0);
        gray.moveTo(grayPos.x, viewer.getY(), grayPos.z, 0, 0);
        for (DuelFighter f : new DuelFighter[]{blue, gray}) {
            f.equipForDuel();
            f.setNoAi(true);
        }
        face(blue, gray);
        face(gray, blue);
        level.addFreshEntity(blue);
        level.addFreshEntity(gray);

        Duel duel = new Duel(viewer.getUUID(), level.dimension(), blue, gray, seconds * 20);
        DUELS.put(viewer.getUUID(), duel);
        sendCutscene(viewer, duel, CutscenePacket.START, duel.durationTicks);
    }

    public static void stop(ServerPlayer viewer) {
        Duel duel = DUELS.remove(viewer.getUUID());
        if (duel != null) {
            sendCutscene(viewer, duel, CutscenePacket.END, 0);
            removeFighters(viewer.getServer(), duel);
        }
    }

    public static void clearAll(MinecraftServer server) {
        for (Duel duel : DUELS.values()) removeFighters(server, duel);
        DUELS.clear();
    }

    // ------------------------------------------------------------------ main loop

    public static void tick(MinecraftServer server) {
        Iterator<Duel> it = DUELS.values().iterator();
        while (it.hasNext()) {
            Duel duel = it.next();
            ServerLevel level = server.getLevel(duel.dimension);
            if (level == null) { it.remove(); continue; }
            DuelFighter blue = fighter(level, duel.blue);
            DuelFighter gray = fighter(level, duel.gray);
            ServerPlayer viewer = server.getPlayerList().getPlayer(duel.viewer);
            duel.ticks++;

            if (duel.state != State.FINISHED && (blue == null || gray == null || viewer == null)) {
                if (viewer != null) sendCutscene(viewer, duel, CutscenePacket.END, 0);
                removeFighters(server, duel);
                it.remove();
                continue;
            }

            switch (duel.state) {
                case INTRO -> tickIntro(duel, level, blue, gray);
                case FIGHTING -> tickFight(duel, level, blue, gray, viewer);
                case STANDOFF -> {
                    if (!duel.choiceSent && duel.ticks >= CHOICE_DELAY) {
                        duel.choiceSent = true;
                        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), new OpenChoicePacket());
                    }
                }
                case FINISHED -> {
                    if (tickFinale(duel, level, viewer)) {
                        removeFighters(server, duel);
                        it.remove();
                    }
                }
            }
        }
    }

    private static void tickIntro(Duel duel, ServerLevel level, DuelFighter blue, DuelFighter gray) {
        int t = duel.ticks;
        if (t == 42) entrance(level, blue);
        if (t == 82) entrance(level, gray);
        if (t == 62) blue.swing(InteractionHand.MAIN_HAND, true);
        if (t == 102) gray.swing(InteractionHand.MAIN_HAND, true);
        if (t >= INTRO_TICKS) {
            for (DuelFighter f : new DuelFighter[]{blue, gray}) f.setNoAi(false);
            blue.setTarget(gray);
            gray.setTarget(blue);
            Vec3 mid = blue.position().add(gray.position()).scale(0.5);
            level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 3.0F, 1.0F);
            duel.state = State.FIGHTING;
            duel.ticks = 0;
        }
    }

    private static void entrance(ServerLevel level, DuelFighter f) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(f.getX(), f.getY(), f.getZ());
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        particles(level, ParticleTypes.SOUL_FIRE_FLAME, f.position().add(0, 0.2, 0), 40, 0.6, 0.1, 0.6, 0.08);
        particles(level, ParticleTypes.LARGE_SMOKE, f.position().add(0, 0.5, 0), 20, 0.5, 0.4, 0.5, 0.02);
    }

    private static void tickFight(Duel duel, ServerLevel level, DuelFighter blue, DuelFighter gray, ServerPlayer viewer) {
        if (duel.hitStop > 0) {
            if (--duel.hitStop == 0) releaseClash(duel, level, blue, gray);
            return;
        }
        if (duel.ticks < duel.durationTicks) {
            if (blue.getTarget() != gray) blue.setTarget(gray);
            if (gray.getTarget() != blue) gray.setTarget(blue);
            choreograph(duel, level, blue, gray);
            return;
        }
        // Time's up: wait until both land (max 1s), then freeze for the standoff.
        boolean landed = blue.onGround() && gray.onGround();
        if (!landed && duel.ticks < duel.durationTicks + 20) {
            blue.setTarget(null);
            gray.setTarget(null);
            return;
        }
        freeze(blue, gray);
        Vec3 mid = blue.position().add(gray.position()).scale(0.5);
        level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 3.0F, 0.6F);
        level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.0F, 0.8F);
        duel.state = State.STANDOFF;
        duel.ticks = 0;
        sendCutscene(viewer, duel, CutscenePacket.STANDOFF, 0);
    }

    /** Random cinematic moves: leaps, sword clashes, dodges and combos. */
    private static void choreograph(Duel duel, ServerLevel level, DuelFighter blue, DuelFighter gray) {
        if (--duel.moveCooldown > 0) return;
        duel.moveCooldown = 20 + RNG.nextInt(22);

        DuelFighter atk = RNG.nextBoolean() ? blue : gray;
        DuelFighter def = atk == blue ? gray : blue;
        Vec3 d = def.position().subtract(atk.position());
        Vec3 flat = new Vec3(d.x, 0, d.z);
        double dist = flat.length();
        Vec3 dir = dist < 1.0E-3 ? new Vec3(1, 0, 0) : flat.scale(1.0 / dist);
        Vec3 perp = new Vec3(-dir.z, 0, dir.x);
        Vec3 mid = atk.position().add(def.position()).scale(0.5).add(0, 1.2, 0);

        int move = RNG.nextInt(4);
        if (dist > 4.5) move = 1;

        switch (move) {
            case 0 -> { // CLASH: swords meet, sparks fly, both are thrown back
                if (dist > 3.2) { leap(level, atk, dir, dist); break; }
                // Swords lock: freeze frame (hit-stop), then both explode apart.
                atk.swing(InteractionHand.MAIN_HAND, true);
                def.swing(InteractionHand.MAIN_HAND, true);
                particles(level, ParticleTypes.FLASH, mid, 1, 0, 0, 0, 0);
                particles(level, ParticleTypes.CRIT, mid, 20, 0.1, 0.1, 0.1, 0.2);
                sound(level, mid, SoundEvents.ANVIL_LAND, 0.6F, 1.8F);
                sound(level, mid, SoundEvents.WARDEN_SONIC_CHARGE, 0.8F, 1.6F);
                Vec3 atkPush = dir.scale(-0.8).add(0, 0.32, 0);
                Vec3 defPush = dir.scale(0.8).add(0, 0.32, 0);
                duel.hitPushBlue = atk == blue ? atkPush : defPush;
                duel.hitPushGray = atk == blue ? defPush : atkPush;
                for (DuelFighter f : new DuelFighter[]{blue, gray}) {
                    f.setTarget(null);
                    f.getNavigation().stop();
                    push(f, Vec3.ZERO);
                    f.setNoAi(true);
                }
                duel.hitStop = HIT_STOP;
            }
            case 1 -> leap(level, atk, dir, dist);
            case 2 -> { // DODGE: defender dashes sideways, attacker swings at air
                atk.swing(InteractionHand.MAIN_HAND, true);
                push(def, perp.scale(RNG.nextBoolean() ? 0.85 : -0.85).add(0, 0.25, 0));
                particles(level, ParticleTypes.CLOUD, def.position().add(0, 0.2, 0), 12, 0.3, 0.1, 0.3, 0.05);
                particles(level, ParticleTypes.SWEEP_ATTACK, atk.position().add(dir.scale(1.2)).add(0, 1.1, 0), 1, 0, 0, 0, 0);
                sound(level, mid, SoundEvents.PLAYER_ATTACK_NODAMAGE, 1.0F, 1.2F);
            }
            default -> { // COMBO: a clean critical hit
                if (dist > 3.5) { leap(level, atk, dir, dist); break; }
                atk.swing(InteractionHand.MAIN_HAND, true);
                def.hurt(level.damageSources().mobAttack(atk), 1.5F);
                Vec3 hit = def.position().add(0, 1.1, 0);
                particles(level, ParticleTypes.SWEEP_ATTACK, hit, 2, 0.2, 0.2, 0.2, 0);
                particles(level, ParticleTypes.CRIT, hit, 30, 0.3, 0.4, 0.3, 0.5);
                particles(level, ParticleTypes.DAMAGE_INDICATOR, hit, 6, 0.2, 0.3, 0.2, 0.1);
                sound(level, hit, SoundEvents.PLAYER_ATTACK_CRIT, 1.0F, 1.0F);
                sound(level, hit, SoundEvents.PLAYER_ATTACK_STRONG, 1.0F, 0.9F);
                push(def, dir.scale(0.6).add(0, 0.25, 0));
            }
        }
    }

    private static void releaseClash(Duel duel, ServerLevel level, DuelFighter blue, DuelFighter gray) {
        Vec3 mid = blue.position().add(gray.position()).scale(0.5).add(0, 1.2, 0);
        for (DuelFighter f : new DuelFighter[]{blue, gray}) f.setNoAi(false);
        push(blue, duel.hitPushBlue);
        push(gray, duel.hitPushGray);
        blue.setTarget(gray);
        gray.setTarget(blue);
        particles(level, ParticleTypes.FLASH, mid, 1, 0, 0, 0, 0);
        particles(level, ParticleTypes.EXPLOSION, mid, 1, 0, 0, 0, 0);
        particles(level, ParticleTypes.CRIT, mid, 50, 0.2, 0.2, 0.2, 0.9);
        particles(level, ParticleTypes.ENCHANTED_HIT, mid, 30, 0.3, 0.3, 0.3, 0.6);
        particles(level, ParticleTypes.LAVA, mid, 8, 0.1, 0.1, 0.1, 0.0);
        sound(level, mid, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2F, 0.7F);
        sound(level, mid, SoundEvents.GENERIC_EXPLODE, 0.4F, 1.6F);
        duel.moveCooldown = 25;
    }

    private static void leap(ServerLevel level, DuelFighter atk, Vec3 dir, double dist) {
        double power = Math.min(1.15, dist * 0.22 + 0.35);
        push(atk, dir.scale(power).add(0, 0.45, 0));
        atk.swing(InteractionHand.MAIN_HAND, true);
        particles(level, ParticleTypes.CLOUD, atk.position().add(0, 0.1, 0), 15, 0.3, 0.05, 0.3, 0.06);
        sound(level, atk.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.8F);
    }

    // ------------------------------------------------------------------ choice + finale

    /** Called when the viewer presses Blue or Gray. */
    public static void choose(ServerPlayer viewer, int choice) {
        Duel duel = DUELS.get(viewer.getUUID());
        if (duel == null || duel.state != State.STANDOFF || !duel.choiceSent) return;
        ServerLevel level = viewer.getServer().getLevel(duel.dimension);
        if (level == null) return;
        DuelFighter blue = fighter(level, duel.blue);
        DuelFighter gray = fighter(level, duel.gray);
        if (blue == null || gray == null) return;

        boolean blueWins = choice == CHOICE_BLUE;
        DuelFighter winner = blueWins ? blue : gray;
        DuelFighter loser = blueWins ? gray : blue;
        duel.winner = winner.getUUID();
        duel.loser = loser.getUUID();
        duel.state = State.FINISHED;
        duel.ticks = 0;
        winner.setNoAi(false);
        winner.setTarget(null);
        sendCutscene(viewer, duel, CutscenePacket.FINALE, winner.getId());
    }

    /** @return true when the finale is over. */
    private static boolean tickFinale(Duel duel, ServerLevel level, ServerPlayer viewer) {
        int t = duel.ticks;
        DuelFighter winner = fighter(level, duel.winner);
        Entity loserEntity = level.getEntity(duel.loser);
        DuelFighter loser = loserEntity instanceof DuelFighter f ? f : null;
        boolean blueWins = winner != null && winner.isBlue();

        if (t == 1 && winner != null && loser != null) {
            Vec3 d = loser.position().subtract(winner.position());
            Vec3 flat = new Vec3(d.x, 0, d.z);
            double dist = flat.length();
            Vec3 dir = dist < 1.0E-3 ? new Vec3(1, 0, 0) : flat.scale(1.0 / dist);
            push(winner, dir.scale(Math.min(1.3, dist * 0.25 + 0.2)).add(0, 0.42, 0));
            particles(level, ParticleTypes.CLOUD, winner.position(), 20, 0.3, 0.05, 0.3, 0.08);
            sound(level, winner.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.6F);
        }

        if (t == 7 && winner != null && loser != null) {
            // Bullet time: freeze both mid-motion while the camera circles the moment.
            for (DuelFighter f : new DuelFighter[]{winner, loser}) {
                push(f, Vec3.ZERO);
                f.setNoAi(true);
            }
            winner.swing(InteractionHand.MAIN_HAND, true);
            sound(level, winner.position(), SoundEvents.WARDEN_SONIC_CHARGE, 1.5F, 0.6F);
            sound(level, winner.position(), SoundEvents.WARDEN_HEARTBEAT, 2.0F, 0.6F);
        }
        if (t == 18 && winner != null) {
            sound(level, winner.position(), SoundEvents.WARDEN_HEARTBEAT, 2.0F, 0.6F);
        }

        if (t == STRIKE_TICK && winner != null && loser != null) {
            winner.setNoAi(false);
            Vec3 d = loser.position().subtract(winner.position());
            Vec3 flat = new Vec3(d.x, 0, d.z);
            Vec3 dir = flat.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : flat.normalize();
            winner.swing(InteractionHand.MAIN_HAND, true);
            loser.setStaged(false);
            loser.setNoAi(false);
            loser.hurt(level.damageSources().mobAttack(winner), 1000.0F);
            push(loser, dir.scale(1.3).add(0, 0.6, 0));
            Vec3 hit = loser.position().add(0, 1.1, 0);
            particles(level, ParticleTypes.FLASH, hit, 1, 0, 0, 0, 0);
            particles(level, ParticleTypes.EXPLOSION, hit, 1, 0, 0, 0, 0);
            particles(level, ParticleTypes.SWEEP_ATTACK, hit, 3, 0.3, 0.3, 0.3, 0);
            particles(level, ParticleTypes.CRIT, hit, 60, 0.4, 0.5, 0.4, 0.9);
            particles(level, ParticleTypes.SOUL, hit, 15, 0.3, 0.5, 0.3, 0.05);
            sound(level, hit, SoundEvents.PLAYER_ATTACK_CRIT, 1.5F, 0.7F);
            sound(level, hit, SoundEvents.GENERIC_EXPLODE, 0.6F, 1.4F);
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt != null) {
                bolt.moveTo(loser.getX(), loser.getY(), loser.getZ());
                bolt.setVisualOnly(true);
                level.addFreshEntity(bolt);
            }
        }

        if (winner == null) {
            if (t >= STRIKE_TICK + 40) {
                if (viewer != null) sendCutscene(viewer, duel, CutscenePacket.END, 0);
                return true;
            }
            return false;
        }

        // Short celebration after the kill.
        if (t == 52) announce(level, winner, viewer, blueWins);
        if (t >= 52 && t < APPROACH_TICK && t % 10 == 0) {
            particles(level, ParticleTypes.TOTEM_OF_UNDYING, winner.position().add(0, 1.0, 0), 20, 0.4, 0.6, 0.4, 0.35);
        }
        if (t == 52 || t == 64) firework(level, winner, blueWins);
        if (t == 60) {
            push(winner, new Vec3(0, 0.5, 0));
            winner.swing(InteractionHand.MAIN_HAND, true);
        }

        // Then the winner turns and walks toward the viewer...
        if (t >= APPROACH_TICK && duel.arrived < 0) {
            if (viewer == null || viewer.level() != level || !viewer.isAlive()) {
                return vanish(duel, level, winner, viewer);
            }
            if (t == APPROACH_TICK && !blueWins) {
                sound(level, winner.position(), SoundEvents.WARDEN_HEARTBEAT, 2.0F, 0.5F);
            }
            if ((t - APPROACH_TICK) % 10 == 0) winner.getNavigation().moveTo(viewer, blueWins ? 0.8 : 0.65);
            winner.getLookControl().setLookAt(viewer, 30F, 30F);
            if (!blueWins && t % 20 == 0) sound(level, winner.position(), SoundEvents.WARDEN_HEARTBEAT, 2.0F, 0.5F);
            if (winner.distanceTo(viewer) < 2.4F || t > APPROACH_TICK + 240) {
                winner.getNavigation().stop();
                duel.arrived = t;
            }
            return false;
        }

        if (duel.arrived >= 0) {
            int a = t - duel.arrived;
            if (viewer == null || !viewer.isAlive()) return vanish(duel, level, winner, viewer);
            if (!duel.leaving) {
                winner.getLookControl().setLookAt(viewer, 30F, 30F);
                face(winner, viewer);
            }
            if (blueWins) {
                // TWIST (good): he hands you his sword and leaves.
                if (a == 12) {
                    winner.swing(InteractionHand.MAIN_HAND, true);
                    ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
                    sword.enchant(Enchantments.SHARPNESS, 5);
                    sword.enchant(Enchantments.UNBREAKING, 3);
                    sword.setHoverName(Component.translatable("item.rpduel.blue_sword")
                            .withStyle(ChatFormatting.BLUE, ChatFormatting.BOLD));
                    winner.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                    if (!viewer.getInventory().add(sword)) viewer.drop(sword, false);
                    sound(level, viewer.position(), SoundEvents.ITEM_PICKUP, 1.0F, 0.8F);
                    sound(level, viewer.position(), SoundEvents.PLAYER_LEVELUP, 1.0F, 1.2F);
                    particles(level, ParticleTypes.HAPPY_VILLAGER, viewer.position().add(0, 1.0, 0), 20, 0.4, 0.5, 0.4, 0.1);
                    sendCutscene(viewer, duel, CutscenePacket.GIFT, 0);
                    viewer.sendSystemMessage(Component.translatable("msg.rpduel.gift").withStyle(ChatFormatting.AQUA));
                }
                if (a == 45) {
                    duel.leaving = true;
                    Vec3 away = winner.position().subtract(viewer.position()).multiply(1, 0, 1);
                    away = away.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : away.normalize();
                    Vec3 target = winner.position().add(away.scale(14));
                    winner.getNavigation().moveTo(target.x, target.y, target.z, 0.8);
                }
                if (a >= 130) return vanish(duel, level, winner, viewer);
            } else {
                // TWIST (bad): the gray fighter came for you.
                if (a == 1) sound(level, winner.position(), SoundEvents.WARDEN_HEARTBEAT, 2.5F, 0.5F);
                if (a == 16) {
                    sound(level, winner.position(), SoundEvents.WARDEN_SONIC_CHARGE, 1.5F, 0.7F);
                    winner.swing(InteractionHand.MAIN_HAND, true);
                }
                if (a == 34) {
                    winner.swing(InteractionHand.MAIN_HAND, true);
                    sendCutscene(viewer, duel, CutscenePacket.KILL, 0);
                    sound(level, viewer.position(), SoundEvents.PLAYER_ATTACK_CRIT, 1.5F, 0.6F);
                    particles(level, ParticleTypes.CRIT, viewer.position().add(0, 1.2, 0), 40, 0.3, 0.4, 0.3, 0.6);
                    if (viewer.isCreative() || viewer.isSpectator()) {
                        viewer.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
                    } else {
                        viewer.hurt(level.damageSources().mobAttack(winner), 1000.0F);
                    }
                }
                if (a >= 60) return vanish(duel, level, winner, viewer);
            }
        }
        return t > 900 && vanish(duel, level, winner, viewer);
    }

    private static boolean vanish(Duel duel, ServerLevel level, DuelFighter winner, ServerPlayer viewer) {
        particles(level, ParticleTypes.POOF, winner.position().add(0, 1.0, 0), 40, 0.4, 0.8, 0.4, 0.05);
        particles(level, ParticleTypes.LARGE_SMOKE, winner.position().add(0, 1.0, 0), 20, 0.3, 0.8, 0.3, 0.05);
        winner.discard();
        if (viewer != null) sendCutscene(viewer, duel, CutscenePacket.END, 0);
        return true;
    }

    private static void announce(ServerLevel level, DuelFighter winner, ServerPlayer viewer, boolean blueWins) {
        Component title = Component.translatable(blueWins ? "msg.rpduel.blue_wins" : "msg.rpduel.gray_wins")
                .withStyle(blueWins ? ChatFormatting.BLUE : ChatFormatting.GRAY, ChatFormatting.BOLD);
        Component subtitle = viewer == null ? Component.empty()
                : Component.translatable("msg.rpduel.chosen_by", viewer.getDisplayName()).withStyle(ChatFormatting.YELLOW);
        sound(level, winner.position(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.5F, 1.0F);
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(winner) <= 64 * 64) {
                p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 20));
                p.connection.send(new ClientboundSetTitleTextPacket(title));
                p.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
                p.sendSystemMessage(title);
            }
        }
    }

    private static void firework(ServerLevel level, DuelFighter winner, boolean blue) {
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
        CompoundTag fw = rocket.getOrCreateTagElement("Fireworks");
        fw.putByte("Flight", (byte) 1);
        ListTag explosions = new ListTag();
        CompoundTag ex = new CompoundTag();
        ex.putByte("Type", (byte) (RNG.nextBoolean() ? 1 : 4));
        ex.putIntArray("Colors", new int[]{blue ? DuelFighter.BLUE_COLOR : 0xD0D0D0, 0xFFD700});
        ex.putIntArray("FadeColors", new int[]{0xFFFFFF});
        ex.putBoolean("Trail", true);
        ex.putBoolean("Flicker", true);
        explosions.add(ex);
        fw.put("Explosions", explosions);
        double ox = (RNG.nextDouble() - 0.5) * 4.0;
        double oz = (RNG.nextDouble() - 0.5) * 4.0;
        level.addFreshEntity(new FireworkRocketEntity(level, winner.getX() + ox, winner.getY() + 0.5, winner.getZ() + oz, rocket));
    }

    // ------------------------------------------------------------------ helpers

    private static void sendCutscene(ServerPlayer viewer, Duel duel, int phase, int extra) {
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                new CutscenePacket(phase, duel.blueNet, duel.grayNet, extra));
    }

    private static void push(Entity e, Vec3 velocity) {
        e.setDeltaMovement(velocity);
        e.hurtMarked = true;
    }

    private static void particles(ServerLevel level, ParticleOptions type, Vec3 pos, int count,
                                  double dx, double dy, double dz, double speed) {
        level.sendParticles(type, pos.x, pos.y, pos.z, count, dx, dy, dz, speed);
    }

    private static void sound(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.HOSTILE, volume, pitch);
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
        if (id == null) return null;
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
