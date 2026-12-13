package com.rpduel.story;

import com.rpduel.ModEntities;
import com.rpduel.RpDuel;
import com.rpduel.entity.DuelFighter;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The narrator "possesses" a character: an actor NPC (the Unknown / the Fortified) or a real player.
 * The admin turns into an invisible spectator; the possessed body follows the admin's every move,
 * and whatever the admin types is spoken by that character.
 */
@Mod.EventBusSubscriber(modid = RpDuel.MODID)
public final class Possession {
    private Possession() {}

    private static final class Session {
        final UUID admin;
        final UUID target;
        final boolean npc;
        final GameType prevMode;
        Vec3 last = Vec3.ZERO;
        int actionTicks;

        Session(UUID admin, UUID target, boolean npc, GameType prevMode) {
            this.admin = admin;
            this.target = target;
            this.npc = npc;
            this.prevMode = prevMode;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    public static boolean isPossessing(ServerPlayer admin) {
        return SESSIONS.containsKey(admin.getUUID());
    }

    public static boolean isPuppet(UUID player) {
        for (Session s : SESSIONS.values()) if (!s.npc && s.target.equals(player)) return true;
        return false;
    }

    public static boolean isPossessedEntity(UUID entity) {
        for (Session s : SESSIONS.values()) if (s.target.equals(entity)) return true;
        return false;
    }

    /** Possess an actor NPC. team: 0 = the Unknown, 1 = the Fortified. Reuses a nearby one or spawns it. */
    public static void possessCharacter(ServerPlayer admin, int team) {
        stop(admin);
        ServerLevel level = admin.serverLevel();
        DuelFighter actor = null;
        for (DuelFighter f : level.getEntitiesOfClass(DuelFighter.class, admin.getBoundingBox().inflate(32))) {
            if (f.isBlue() == (team == 0) && !isPossessedEntity(f.getUUID())) { actor = f; break; }
        }
        if (actor == null) {
            actor = (team == 0 ? ModEntities.BLUE_FIGHTER : ModEntities.GRAY_FIGHTER).get().create(level);
            if (actor == null) return;
            actor.equipForDuel();
            actor.moveTo(admin.getX(), admin.getY(), admin.getZ(), admin.getYRot(), 0);
            level.addFreshEntity(actor);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, admin.getX(), admin.getY() + 1, admin.getZ(), 30, 0.4, 0.8, 0.4, 0.02);
        }
        begin(admin, actor, true);
    }

    public static void possessPlayer(ServerPlayer admin, ServerPlayer target) {
        if (target == admin) return;
        stop(admin);
        begin(admin, target, false);
        target.displayClientMessage(Component.translatable("msg.rpduel.puppet_start").withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    private static void begin(ServerPlayer admin, Entity target, boolean npc) {
        Session s = new Session(admin.getUUID(), target.getUUID(), npc, admin.gameMode.getGameModeForPlayer());
        SESSIONS.put(admin.getUUID(), s);
        admin.setGameMode(GameType.SPECTATOR);
        admin.teleportTo(admin.serverLevel(), target.getX(), target.getY(), target.getZ(), target.getYRot(), target.getXRot());
        s.last = admin.position();
        admin.sendSystemMessage(Component.translatable("msg.rpduel.possess_start", target.getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE));
        StoryManager.sync(admin.server);
    }

    public static void stop(ServerPlayer admin) {
        Session s = SESSIONS.remove(admin.getUUID());
        if (s == null) return;
        admin.setGameMode(s.prevMode == GameType.SPECTATOR ? GameType.CREATIVE : s.prevMode);
        if (!s.npc) {
            ServerPlayer p = admin.server.getPlayerList().getPlayer(s.target);
            if (p != null) p.displayClientMessage(Component.translatable("msg.rpduel.puppet_end").withStyle(ChatFormatting.GREEN), true);
        } else {
            Entity e = admin.serverLevel().getEntity(s.target);
            if (e instanceof DuelFighter f) f.playAnim(DuelFighter.A_STANCE);
        }
        admin.sendSystemMessage(Component.translatable("msg.rpduel.possess_end").withStyle(ChatFormatting.GREEN));
        StoryManager.sync(admin.server);
    }

    /** Z/X/C/V from the admin while possessing. */
    public static void action(ServerPlayer admin, int act) {
        Session s = SESSIONS.get(admin.getUUID());
        if (s == null) return;
        ServerLevel level = admin.serverLevel();
        Entity e = s.npc ? level.getEntity(s.target) : admin.server.getPlayerList().getPlayer(s.target);
        if (e == null) return;
        if (e instanceof DuelFighter f) {
            int anim = switch (act) {
                case 0 -> DuelFighter.A_THRUST;
                case 1 -> DuelFighter.A_OVERHEAD;
                case 2 -> DuelFighter.A_SPIN;
                default -> DuelFighter.A_VICTORY;
            };
            f.playAnim(anim);
            s.actionTicks = act == 3 ? 60 : 16;
            if (act <= 2) {
                Vec3 front = f.position().add(Vec3.directionFromRotation(0, f.getYRot()).scale(1.2)).add(0, 1.2, 0);
                level.sendParticles(ParticleTypes.CRIT, front.x, front.y, front.z, 8, 0.2, 0.2, 0.2, 0.3);
                level.playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8F, 1.3F);
            }
        } else if (e instanceof ServerPlayer p) {
            p.swing(InteractionHand.MAIN_HAND, true);
        }
    }

    // ------------------------------------------------------------------ ticking

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || SESSIONS.isEmpty()) return;
        MinecraftServer server = event.getServer();
        List<ServerPlayer> ended = new ArrayList<>();
        for (Session s : SESSIONS.values()) {
            ServerPlayer admin = server.getPlayerList().getPlayer(s.admin);
            if (admin == null) continue;
            Vec3 p = admin.position();
            float yaw = admin.getYRot(), pitch = admin.getXRot();
            if (s.npc) {
                Entity e = admin.serverLevel().getEntity(s.target);
                if (!(e instanceof DuelFighter f) || !f.isAlive()) { ended.add(admin); continue; }
                f.moveTo(p.x, p.y, p.z, yaw, 0);
                f.setYHeadRot(yaw);
                f.setYBodyRot(yaw);
                boolean moving = p.distanceToSqr(s.last) > 0.0004;
                if (s.actionTicks > 0) s.actionTicks--;
                else if (moving && f.getAnim() != DuelFighter.A_WALK) f.playAnim(DuelFighter.A_WALK);
                else if (!moving && f.getAnim() == DuelFighter.A_WALK) f.playAnim(DuelFighter.A_STANCE);
            } else {
                ServerPlayer puppet = server.getPlayerList().getPlayer(s.target);
                if (puppet == null || puppet.level() != admin.level()) { ended.add(admin); continue; }
                puppet.connection.teleport(p.x, p.y, p.z, yaw, pitch);
                puppet.setDeltaMovement(Vec3.ZERO);
            }
            s.last = p;
        }
        for (ServerPlayer a : ended) stop(a);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) stop(p);
    }

    // ------------------------------------------------------------------ speaking as the character

    @SubscribeEvent
    public static void onChat(ServerChatEvent event) {
        ServerPlayer sender = event.getPlayer();
        if (isPuppet(sender.getUUID())) { // the puppet can only watch and listen
            event.setCanceled(true);
            return;
        }
        Session s = SESSIONS.get(sender.getUUID());
        if (s == null) return;
        event.setCanceled(true);
        Entity e = s.npc ? sender.serverLevel().getEntity(s.target) : sender.server.getPlayerList().getPlayer(s.target);
        if (e == null) return;
        Component name = e.getDisplayName();
        String msg = event.getRawText();
        Component line = Component.empty().append(name).append(Component.literal(": " + msg).withStyle(ChatFormatting.WHITE));
        List<ServerPlayer> near = new ArrayList<>();
        for (ServerPlayer p : sender.serverLevel().players()) {
            if (p.distanceToSqr(e) <= 48 * 48) near.add(p);
            p.sendSystemMessage(line);
        }
        StoryManager.narrateText(near, name.getString() + ": " + msg);
        if (VisionScene.isTrigger(msg)) VisionScene.start(sender.serverLevel(), e.position(), near);
    }

    // ------------------------------------------------------------------ the puppet can't act

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent e) {
        if (isPuppet(e.getEntity().getUUID())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRightBlock(PlayerInteractEvent.RightClickBlock e) {
        if (isPuppet(e.getEntity().getUUID())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRightItem(PlayerInteractEvent.RightClickItem e) {
        if (isPuppet(e.getEntity().getUUID())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLeftBlock(PlayerInteractEvent.LeftClickBlock e) {
        if (isPuppet(e.getEntity().getUUID())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract e) {
        if (isPuppet(e.getEntity().getUUID())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onToss(ItemTossEvent e) {
        if (isPuppet(e.getPlayer().getUUID())) {
            e.setCanceled(true);
            e.getPlayer().getInventory().add(e.getEntity().getItem());
        }
    }
}
