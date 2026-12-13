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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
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

import static com.rpduel.entity.DuelFighter.*;

/**
 * Server-side choreographer. The fighters have no AI: every tick this class places them on a
 * scripted path (in "arena" coordinates along the line between them) and triggers keyframe
 * animations, particles and sounds on exact frames.
 */
public final class DuelManager {
    private DuelManager() {}

    public static final int CHOICE_BLUE = 0;
    public static final int CHOICE_GRAY = 1;
    public static final int CHOICE_ESCAPE = 2;

    public static final int INTRO_TICKS = 120;
    private static final int CHOICE_DELAY = 45;
    private static final int APPROACH_TICK = 76;

    private static final int M_CIRCLE = 0, M_CLASH = 1, M_COMBO = 2, M_JUMP = 3, M_SPIN = 4, M_EXCHANGE = 5, M_KNOCKDOWN = 6;
    private static final int[] ATTACKS = {M_CLASH, M_COMBO, M_JUMP, M_SPIN, M_EXCHANGE, M_KNOCKDOWN};
    private static final int[] DURATION = {36, 40, 44, 40, 36, 48, 44};

    private static final RandomSource RNG = RandomSource.create();

    private enum State { INTRO, FIGHTING, STANDOFF, FINISHED, HUNT }

    private static final class Duel {
        final UUID viewer;
        final ResourceKey<Level> dimension;
        final UUID[] ids = new UUID[2];
        final int blueNet, grayNet;
        final int durationTicks;
        int ticks;
        State state = State.INTRO;

        // arena frame
        Vec3 center;
        double angle, angle0;
        final double[] s = new double[2], l = new double[2], h = new double[2];
        final double[] s0 = new double[2], l0 = new double[2];

        // current move
        int move = -1, moveT, lastAttack = -1, movesDone;
        int a = 0;          // attacker index (0 blue, 1 gray)
        int circleDir = 1;
        int dodgeSign = 1;

        // who watches / decides
        MinecraftServer server;
        final java.util.List<UUID> viewers = new java.util.ArrayList<>();
        UUID chooser;            // null = story mode (winner decided by the story)
        UUID target;             // the player the winner walks to at the end
        int autoWinner = 0;
        java.util.function.IntConsumer onEnd = w -> {};

        // finale
        int winner = -1;
        int arrived = -1;
        boolean leaving;
        Vec3 leaveDir;

        Duel(UUID key, ResourceKey<Level> dimension, DuelFighter blue, DuelFighter gray, int durationTicks) {
            this.viewer = key;
            this.dimension = dimension;
            this.ids[0] = blue.getUUID();
            this.ids[1] = gray.getUUID();
            this.blueNet = blue.getId();
            this.grayNet = gray.getId();
            this.durationTicks = durationTicks;
        }

        Vec3 axis() { return new Vec3(Math.cos(angle), 0, Math.sin(angle)); }
        Vec3 perp() { return new Vec3(-Math.sin(angle), 0, Math.cos(angle)); }
        Vec3 world(int i) { return center.add(axis().scale(s[i])).add(perp().scale(l[i])).add(0, h[i], 0); }
        void snap() { System.arraycopy(s, 0, s0, 0, 2); System.arraycopy(l, 0, l0, 0, 2); angle0 = angle; }
    }

    private static final Map<UUID, Duel> DUELS = new HashMap<>();

    public static boolean hasDuel(ServerPlayer viewer) {
        return DUELS.containsKey(viewer.getUUID());
    }

    // ================================================================== start / stop

    public static void start(ServerPlayer viewer, int seconds) {
        ServerLevel level = viewer.serverLevel();
        Vec3 look = viewer.getLookAngle().multiply(1, 0, 1);
        if (look.lengthSqr() < 1.0E-4) look = new Vec3(0, 0, 1);
        look = look.normalize();

        DuelFighter blue = ModEntities.BLUE_FIGHTER.get().create(level);
        DuelFighter gray = ModEntities.GRAY_FIGHTER.get().create(level);
        if (blue == null || gray == null) return;

        Duel duel = new Duel(viewer.getUUID(), level.dimension(), blue, gray, seconds * 20);
        duel.center = viewer.position().add(look.scale(6.0));
        Vec3 side = new Vec3(-look.z, 0, look.x);
        duel.angle = Math.atan2(-side.z, -side.x); // axis points from Blue to Gray
        duel.s[0] = -3.0;
        duel.s[1] = 3.0;

        for (DuelFighter f : new DuelFighter[]{blue, gray}) {
            f.equipForDuel();
            f.moveTo(duel.center.x, duel.center.y, duel.center.z, 0, 0);
        }
        level.addFreshEntity(blue);
        level.addFreshEntity(gray);
        placeBoth(duel, blue, gray);

        duel.server = viewer.getServer();
        duel.viewers.add(viewer.getUUID());
        duel.chooser = viewer.getUUID();
        duel.target = viewer.getUUID();
        DUELS.put(viewer.getUUID(), duel);
        sendCutscene(duel, CutscenePacket.START, duel.durationTicks);
    }

    public static final UUID STORY_KEY = UUID.fromString("00000000-0000-0000-0000-0000000a11a0");

    public static boolean storyDuelRunning() {
        return DUELS.containsKey(STORY_KEY);
    }

    /**
     * Story mode: the final battle, watched by many players. The winner is decided by the story;
     * afterwards the winner walks to {@code target} (may be null) and {@code onEnd} is called.
     */
    public static void startStory(ServerLevel level, Vec3 center, double angle, java.util.List<ServerPlayer> viewers,
                                  int seconds, int winner, UUID target, java.util.function.IntConsumer onEnd) {
        DuelFighter blue = ModEntities.BLUE_FIGHTER.get().create(level);
        DuelFighter gray = ModEntities.GRAY_FIGHTER.get().create(level);
        if (blue == null || gray == null) return;
        Duel duel = new Duel(STORY_KEY, level.dimension(), blue, gray, seconds * 20);
        duel.center = center;
        duel.angle = angle;
        duel.s[0] = -3.0;
        duel.s[1] = 3.0;
        for (DuelFighter f : new DuelFighter[]{blue, gray}) {
            f.equipForDuel();
            f.moveTo(center.x, center.y, center.z, 0, 0);
        }
        level.addFreshEntity(blue);
        level.addFreshEntity(gray);
        placeBoth(duel, blue, gray);
        duel.server = level.getServer();
        for (ServerPlayer p : viewers) duel.viewers.add(p.getUUID());
        duel.chooser = null;
        duel.target = target;
        duel.autoWinner = winner;
        duel.onEnd = onEnd;
        DUELS.put(STORY_KEY, duel);
        sendCutscene(duel, CutscenePacket.START, duel.durationTicks);
    }

    public static void stop(ServerPlayer viewer) {
        Duel duel = DUELS.remove(viewer.getUUID());
        if (duel != null) {
            sendCutscene(duel, CutscenePacket.END, 0);
            removeFighters(viewer.getServer(), duel);
        }
    }

    public static void clearAll(MinecraftServer server) {
        for (Duel duel : DUELS.values()) removeFighters(server, duel);
        DUELS.clear();
    }

    // ================================================================== main loop

    public static void tick(MinecraftServer server) {
        Iterator<Duel> it = DUELS.values().iterator();
        while (it.hasNext()) {
            Duel duel = it.next();
            ServerLevel level = server.getLevel(duel.dimension);
            if (level == null) { it.remove(); continue; }
            DuelFighter[] f = {fighter(level, duel.ids[0]), fighter(level, duel.ids[1])};
            ServerPlayer viewer = duel.target == null ? null : server.getPlayerList().getPlayer(duel.target);
            ServerPlayer chooserP = duel.chooser == null ? null : server.getPlayerList().getPlayer(duel.chooser);
            duel.ticks++;

            boolean scripted = duel.state == State.FINISHED || duel.state == State.HUNT;
            boolean lostChooser = duel.chooser != null && chooserP == null;
            if (!scripted && (f[0] == null || f[1] == null || lostChooser)) {
                sendCutscene(duel, CutscenePacket.END, 0);
                duel.onEnd.accept(-1);
                removeFighters(server, duel);
                it.remove();
                continue;
            }

            boolean done = switch (duel.state) {
                case INTRO -> { tickIntro(duel, level, f[0], f[1]); yield false; }
                case FIGHTING -> { tickFight(duel, level, f[0], f[1]); yield false; }
                case STANDOFF -> { tickStandoff(duel, level, f[0], f[1], chooserP); yield false; }
                case FINISHED -> tickFinale(duel, level, f, viewer);
                case HUNT -> tickHunt(duel, level, f, viewer);
            };
            if (done) {
                removeFighters(server, duel);
                it.remove();
            }
        }
    }

    // ================================================================== intro

    private static void tickIntro(Duel duel, ServerLevel level, DuelFighter blue, DuelFighter gray) {
        int t = duel.ticks;
        if (t == 1) { blue.playAnim(A_STANCE); gray.playAnim(A_STANCE); }
        if (t == 42) entrance(level, blue);
        if (t == 82) entrance(level, gray);
        if (t == 60) { blue.playAnim(A_SPIN); sound(level, blue.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 1.2F); }
        if (t == 78) blue.playAnim(A_STANCE);
        if (t == 100) { gray.playAnim(A_OVERHEAD); }
        if (t == 105) {
            sound(level, gray.position(), SoundEvents.PLAYER_ATTACK_STRONG, 1.0F, 0.6F);
            particles(level, ParticleTypes.CRIT, gray.position().add(duel.axis().scale(-1.2)), 15, 0.2, 0.1, 0.2, 0.3);
        }
        placeBoth(duel, blue, gray);
        if (t >= INTRO_TICKS) {
            Vec3 mid = duel.center;
            level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 3.0F, 1.0F);
            duel.state = State.FIGHTING;
            duel.ticks = 0;
            beginMove(duel, M_CIRCLE, blue, gray);
        }
    }

    private static void entrance(ServerLevel level, DuelFighter f) {
        // Modern entrance: a camera-flash pop and a wall of smoke.
        particles(level, ParticleTypes.FLASH, f.position().add(0, 1.2, 0), 1, 0, 0, 0, 0);
        particles(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, f.position().add(0, 0.2, 0), 25, 0.8, 0.1, 0.8, 0.01);
        particles(level, ParticleTypes.LARGE_SMOKE, f.position().add(0, 0.5, 0), 30, 0.6, 0.4, 0.6, 0.03);
        particles(level, f.isBlue() ? ParticleTypes.GLOW : ParticleTypes.ASH, f.position().add(0, 1, 0), 40, 0.5, 0.8, 0.5, 0.05);
        sound(level, f.position(), SoundEvents.FIREWORK_ROCKET_BLAST, 1.5F, 0.6F);
        sound(level, f.position(), SoundEvents.FIRE_EXTINGUISH, 0.8F, 0.6F);
    }

    // ================================================================== fight choreography

    private static void beginMove(Duel duel, int move, DuelFighter blue, DuelFighter gray) {
        duel.move = move;
        duel.moveT = 0;
        duel.a = RNG.nextInt(2);
        duel.circleDir = RNG.nextBoolean() ? 1 : -1;
        duel.dodgeSign = RNG.nextBoolean() ? 1 : -1;
        duel.snap();
        if (move != M_CIRCLE) duel.lastAttack = move;
    }

    private static int nextMove(Duel duel) {
        duel.movesDone++;
        if (duel.movesDone % 3 == 0) return M_CIRCLE;
        int m;
        do { m = ATTACKS[RNG.nextInt(ATTACKS.length)]; } while (m == duel.lastAttack);
        return m;
    }

    private static void tickFight(Duel duel, ServerLevel level, DuelFighter blue, DuelFighter gray) {
        DuelFighter[] f = {blue, gray};
        runMove(duel, level, f);
        duel.moveT++;
        if (duel.moveT >= DURATION[duel.move]) {
            for (int i = 0; i < 2; i++) duel.h[i] = 0;
            if (duel.ticks >= duel.durationTicks) {
                // Time's up: both stagger back, exhausted. The standoff begins.
                duel.state = State.STANDOFF;
                duel.ticks = 0;
                duel.snap();
                blue.playAnim(A_EXHAUSTED);
                gray.playAnim(A_EXHAUSTED);
                Vec3 mid = duel.center;
                level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 3.0F, 0.6F);
                level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.0F, 0.8F);
                sendCutscene(duel, CutscenePacket.STANDOFF, 0);
            } else {
                beginMove(duel, nextMove(duel), blue, gray);
            }
        }
        placeBoth(duel, blue, gray);
    }

    /** One choreographed exchange. a = attacker, d = defender, sg = direction from a toward d. */
    private static void runMove(Duel duel, ServerLevel level, DuelFighter[] f) {
        int t = duel.moveT;
        int a = duel.a, d = 1 - a;
        double sg = a == 0 ? 1 : -1;
        double[] s = duel.s, l = duel.l, h = duel.h, s0 = duel.s0, l0 = duel.l0;
        DuelFighter A = f[a], D = f[d];

        switch (duel.move) {
            case M_CIRCLE -> {
                if (t == 0) { f[0].playAnim(A_STEP); f[1].playAnim(A_STEP); }
                float k = ease(t / 36F);
                duel.angle = duel.angle0 + Math.toRadians(80) * k * duel.circleDir;
                s[0] = Mth.lerp(k, s0[0], -2.3); s[1] = Mth.lerp(k, s0[1], 2.3);
                l[0] = Mth.lerp(k, l0[0], 0); l[1] = Mth.lerp(k, l0[1], 0);
                if (t == 35) { f[0].playAnim(A_STANCE); f[1].playAnim(A_STANCE); }
            }
            case M_CLASH -> {
                if (t == 0) { f[0].playAnim(A_DASH); f[1].playAnim(A_DASH); sound(level, duel.center, SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.7F); }
                if (t <= 8) {
                    float k = ease(t / 8F);
                    s[0] = Mth.lerp(k, s0[0], -1.05); s[1] = Mth.lerp(k, s0[1], 1.05);
                    l[0] = Mth.lerp(k, l0[0], 0); l[1] = Mth.lerp(k, l0[1], 0);
                }
                if (t == 8) {
                    f[0].playAnim(A_LOCK); f[1].playAnim(A_LOCK);
                    Vec3 mid = midpoint(duel);
                    particles(level, ParticleTypes.FLASH, mid, 1, 0, 0, 0, 0);
                    particles(level, ParticleTypes.CRIT, mid, 25, 0.1, 0.1, 0.1, 0.3);
                    sound(level, mid, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0F, 0.6F);
                    sound(level, mid, SoundEvents.WARDEN_SONIC_CHARGE, 0.8F, 1.6F);
                }
                if (t > 8 && t < 26) {
                    double push = Math.sin(t * 0.9) * 0.08;
                    s[0] = -1.05 + push; s[1] = 1.05 + push;
                    if (t % 4 == 0) particles(level, ParticleTypes.CLOUD, duel.world(0).add(duel.world(1)).scale(0.5).add(0, 0.05, 0), 4, 0.4, 0.02, 0.4, 0.02);
                }
                if (t == 26) {
                    f[0].playAnim(A_HIT); f[1].playAnim(A_HIT);
                    Vec3 mid = midpoint(duel);
                    particles(level, ParticleTypes.FLASH, mid, 1, 0, 0, 0, 0);
                    particles(level, ParticleTypes.EXPLOSION, mid, 1, 0, 0, 0, 0);
                    particles(level, ParticleTypes.CRIT, mid, 50, 0.2, 0.2, 0.2, 0.9);
                    sound(level, mid, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2F, 0.7F);
                    sound(level, mid, SoundEvents.GENERIC_EXPLODE, 0.4F, 1.6F);
                    duel.snap();
                }
                if (t > 26 && t <= 34) {
                    float k = ease((t - 26) / 8F);
                    s[0] = Mth.lerp(k, s0[0], -2.8); s[1] = Mth.lerp(k, s0[1], 2.8);
                    h[0] = h[1] = Math.sin(Math.PI * k) * 0.6;
                }
                if (t == 34) { f[0].playAnim(A_STANCE); f[1].playAnim(A_STANCE); h[0] = h[1] = 0; }
            }
            case M_COMBO -> {
                if (t == 0) A.playAnim(A_DASH);
                if (t <= 4) {
                    s[a] = Mth.lerp(ease(t / 4F), s0[a], s[d] - sg * 2.2);
                    l[a] = Mth.lerp(ease(t / 4F), l0[a], l[d]);
                }
                int[] strikes = {4, 16, 28};
                int[] anims = {A_SLASH, A_OVERHEAD, A_THRUST};
                for (int i = 0; i < 3; i++) {
                    if (t == strikes[i]) {
                        A.playAnim(anims[i]);
                        D.playAnim(A_BLOCK);
                        sound(level, A.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.9F, 0.9F + i * 0.15F);
                    }
                    if (t == strikes[i] + 5) spark(level, midpoint(duel), 0.9F + i * 0.2F);
                }
                if (t > 4 && t < 28) { // pressing forward, defender giving ground
                    s[a] += sg * 0.05;
                    s[d] += sg * 0.05;
                }
                if (t == 33) {
                    D.playAnim(A_HIT);
                    damage(level, D, A, 3F);
                    Vec3 hit = D.position().add(0, 1.1, 0);
                    particles(level, ParticleTypes.SWEEP_ATTACK, hit, 1, 0, 0, 0, 0);
                    particles(level, ParticleTypes.CRIT, hit, 30, 0.3, 0.4, 0.3, 0.6);
                    sound(level, hit, SoundEvents.PLAYER_ATTACK_CRIT, 1.2F, 0.9F);
                }
                if (t > 33 && t <= 40) {
                    s[d] += sg * 0.23;
                    h[d] = Math.sin(Math.PI * (t - 33) / 7.0) * 0.4;
                }
                if (t == 41) { A.playAnim(A_STANCE); D.playAnim(A_STANCE); h[d] = 0; }
            }
            case M_JUMP -> {
                if (t == 0) A.playAnim(A_JUMP);
                if (t == 4) {
                    duel.snap();
                    particles(level, ParticleTypes.CLOUD, A.position(), 15, 0.3, 0.05, 0.3, 0.08);
                    sound(level, A.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.6F);
                }
                if (t > 4 && t <= 18) {
                    float k = (t - 4) / 14F;
                    s[a] = Mth.lerp(ease(k), s0[a], s0[d] - sg * 0.9);
                    h[a] = Math.sin(Math.PI * k) * 2.8;
                }
                if (t == 12) D.playAnim(duel.dodgeSign > 0 ? A_DODGE_L : A_DODGE_R);
                if (t > 12 && t <= 18) l[d] = Mth.lerp(ease((t - 12) / 6F), l0[d], duel.dodgeSign * 2.0);
                if (t == 18) {
                    h[a] = 0;
                    A.playAnim(A_SLAM);
                    Vec3 p = duel.world(a);
                    particles(level, ParticleTypes.EXPLOSION, p, 1, 0, 0, 0, 0);
                    particles(level, ParticleTypes.CLOUD, p, 40, 1.0, 0.05, 1.0, 0.12);
                    particles(level, ParticleTypes.CRIT, p.add(0, 0.3, 0), 30, 0.8, 0.1, 0.8, 0.5);
                    sound(level, p, SoundEvents.GENERIC_EXPLODE, 0.6F, 0.8F);
                    sound(level, p, SoundEvents.ANVIL_LAND, 0.5F, 0.5F);
                }
                if (t == 24) { D.playAnim(A_STEP); A.playAnim(A_STEP); duel.snap(); }
                if (t > 24 && t <= 36) {
                    float k = ease((t - 24) / 12F);
                    l[d] = Mth.lerp(k, l0[d], 0);
                    s[a] = Mth.lerp(k, s0[a], s0[d] - sg * 2.3);
                }
                if (t == 37) { A.playAnim(A_STANCE); D.playAnim(A_STANCE); }
            }
            case M_SPIN -> {
                if (t == 0) A.playAnim(A_DASH);
                if (t <= 6) s[a] = Mth.lerp(ease(t / 6F), s0[a], s0[d] - sg * 2.1);
                if (t == 6) { A.playAnim(A_SPIN); D.playAnim(A_BLOCK); sound(level, A.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.8F); }
                if (t == 14) {
                    D.playAnim(A_HIT);
                    damage(level, D, A, 3F);
                    spark(level, midpoint(duel), 0.8F);
                    particles(level, ParticleTypes.SWEEP_ATTACK, midpoint(duel), 2, 0.2, 0.1, 0.2, 0);
                    sound(level, midpoint(duel), SoundEvents.PLAYER_ATTACK_CRIT, 1F, 1F);
                    duel.snap();
                }
                if (t > 14 && t <= 22) {
                    float k = ease((t - 14) / 8F);
                    s[d] = Mth.lerp(k, s0[d], s0[d] + sg * 2.0);
                    h[d] = Math.sin(Math.PI * k) * 0.5;
                }
                if (t == 22) { A.playAnim(A_STANCE); h[d] = 0; }
                if (t == 24) { D.playAnim(A_STANCE); A.playAnim(A_STEP); duel.snap(); }
                if (t > 24 && t <= 36) s[a] = Mth.lerp(ease((t - 24) / 12F), s0[a], s0[d] - sg * 2.3);
                if (t == 37) A.playAnim(A_STANCE);
            }
            case M_EXCHANGE -> {
                if (t == 0) { f[0].playAnim(A_STEP); f[1].playAnim(A_STEP); }
                if (t <= 6) {
                    float k = ease(t / 6F);
                    double mid = (s0[0] + s0[1]) / 2;
                    s[0] = Mth.lerp(k, s0[0], mid - 1.1); s[1] = Mth.lerp(k, s0[1], mid + 1.1);
                }
                for (int i = 0; i < 6; i++) {
                    int T = 6 + i * 6;
                    int striker = (i % 2 == 0) ? a : d;
                    double dirS = striker == 0 ? 1 : -1;
                    if (t == T) {
                        f[striker].playAnim(i / 2 % 2 == 0 ? A_SLASH : A_OVERHEAD);
                        f[1 - striker].playAnim(A_BLOCK);
                    }
                    if (t > T && t <= T + 6) { s[0] += dirS * 0.02; s[1] += dirS * 0.02; }
                    if (t == T + 4) spark(level, midpoint(duel), 0.9F + RNG.nextFloat() * 0.6F);
                }
                if (t == 42) { f[0].playAnim(A_STEP); f[1].playAnim(A_STEP); duel.snap(); }
                if (t > 42) {
                    float k = ease((t - 42) / 6F);
                    double mid = (s0[0] + s0[1]) / 2;
                    s[0] = Mth.lerp(k, s0[0], mid - 2.3); s[1] = Mth.lerp(k, s0[1], mid + 2.3);
                }
                if (t == 47) { f[0].playAnim(A_STANCE); f[1].playAnim(A_STANCE); }
            }
            case M_KNOCKDOWN -> {
                if (t == 0) A.playAnim(A_DASH);
                if (t <= 5) s[a] = Mth.lerp(ease(t / 5F), s0[a], s0[d] - sg * 2.0);
                if (t == 5) A.playAnim(A_THRUST);
                if (t == 10) {
                    D.playAnim(A_FLY_BACK);
                    damage(level, D, A, 4F);
                    Vec3 hit = D.position().add(0, 1.1, 0);
                    particles(level, ParticleTypes.FLASH, hit, 1, 0, 0, 0, 0);
                    particles(level, ParticleTypes.CRIT, hit, 40, 0.3, 0.4, 0.3, 0.8);
                    sound(level, hit, SoundEvents.PLAYER_ATTACK_STRONG, 1.2F, 0.8F);
                    sound(level, hit, SoundEvents.PLAYER_ATTACK_CRIT, 1.2F, 0.7F);
                    duel.snap();
                }
                if (t > 10 && t <= 20) {
                    float k = (t - 10) / 10F;
                    s[d] = Mth.lerp(out(k), s0[d], s0[d] + sg * 3.5);
                    h[d] = Math.sin(Math.PI * k) * 1.0;
                }
                if (t == 16) A.playAnim(A_STANCE);
                if (t == 20) {
                    h[d] = 0;
                    D.playAnim(A_GETUP);
                    particles(level, ParticleTypes.CLOUD, D.position(), 20, 0.5, 0.05, 0.5, 0.06);
                    sound(level, D.position(), SoundEvents.PLAYER_BIG_FALL, 1F, 0.8F);
                }
                if (t == 30) { A.playAnim(A_STEP); duel.snap(); }
                if (t > 30) s[a] = Mth.lerp(ease((t - 30) / 13F), s0[a], s0[d] - sg * 2.3);
                if (t == 38) D.playAnim(A_STANCE);
                if (t == 43) A.playAnim(A_STANCE);
            }
            default -> {
            }
        }
    }

    // ================================================================== standoff + choice

    private static void tickStandoff(Duel duel, ServerLevel level, DuelFighter blue, DuelFighter gray, ServerPlayer chooser) {
        float k = ease(Math.min(1F, duel.ticks / 20F));
        double mid = (duel.s0[0] + duel.s0[1]) / 2;
        duel.s[0] = Mth.lerp(k, duel.s0[0], mid - 2.2);
        duel.s[1] = Mth.lerp(k, duel.s0[1], mid + 2.2);
        duel.l[0] = Mth.lerp(k, duel.l0[0], 0);
        duel.l[1] = Mth.lerp(k, duel.l0[1], 0);
        placeBoth(duel, blue, gray);
        if (duel.ticks == CHOICE_DELAY) {
            if (chooser != null) {
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> chooser), new OpenChoicePacket());
            } else {
                applyChoice(duel, level, duel.autoWinner);
            }
        }
    }

    /** Called when the viewer presses Blue, Gray or the red Walk Away button. */
    public static void choose(ServerPlayer viewer, int choice) {
        Duel duel = DUELS.get(viewer.getUUID());
        if (duel == null || !viewer.getUUID().equals(duel.chooser)) return;
        if (duel.state != State.STANDOFF || duel.ticks < CHOICE_DELAY) return;
        ServerLevel level = viewer.getServer().getLevel(duel.dimension);
        if (level == null) return;
        applyChoice(duel, level, choice);
    }

    private static void applyChoice(Duel duel, ServerLevel level, int choice) {
        DuelFighter blue = fighter(level, duel.ids[0]);
        DuelFighter gray = fighter(level, duel.ids[1]);
        if (blue == null || gray == null) return;

        duel.ticks = 0;
        duel.snap();
        if (choice == CHOICE_ESCAPE) {
            duel.state = State.HUNT;
            blue.playAnim(A_STARE);
            gray.playAnim(A_STARE);
            sendCutscene(duel, CutscenePacket.HUNT, 0);
            return;
        }
        duel.winner = choice == CHOICE_BLUE ? 0 : 1;
        duel.state = State.FINISHED;
        sendCutscene(duel, CutscenePacket.FINALE, duel.winner == 0 ? duel.blueNet : duel.grayNet);
    }

    // ================================================================== finale

    private static boolean tickFinale(Duel duel, ServerLevel level, DuelFighter[] f, ServerPlayer viewer) {
        int t = duel.ticks;
        int w = duel.winner, lo = 1 - w;
        double sg = w == 0 ? 1 : -1;
        DuelFighter W = f[w], L = f[lo];
        double[] s = duel.s, h = duel.h, s0 = duel.s0;

        if (W == null) {
            sendCutscene(duel, CutscenePacket.END, 0);
            duel.onEnd.accept(w);
            return true;
        }
        boolean blueWins = W.isBlue();

        // --- the final strike (arena coordinates) ---
        if (t < APPROACH_TICK) {
            if (t == 1) {
                W.playAnim(A_DASH);
                sound(level, W.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1F, 0.6F);
                particles(level, ParticleTypes.CLOUD, W.position(), 20, 0.3, 0.05, 0.3, 0.08);
            }
            if (t >= 1 && t <= 9) {
                float k = (t - 1) / 8F;
                s[w] = Mth.lerp(ease(k), s0[w], s0[lo] - sg * 2.0);
                h[w] = Math.sin(Math.PI / 2 * k) * 1.7;
            }
            if (t == 5 && L != null) L.playAnim(A_BLOCK);
            if (t == 6) W.playAnim(A_OVERHEAD);
            if (t == 9) {
                // Bullet time.
                W.freezeAnim(4);
                if (L != null) L.freezeAnim(3);
                sound(level, W.position(), SoundEvents.WARDEN_SONIC_CHARGE, 1.5F, 0.6F);
                sound(level, W.position(), SoundEvents.WARDEN_HEARTBEAT, 2.0F, 0.6F);
            }
            if (t == 19) sound(level, W.position(), SoundEvents.WARDEN_HEARTBEAT, 2.0F, 0.6F);
            if (t == 30) W.playAnim(A_SLAM);
            if (t > 30 && t <= 33) h[w] = Mth.lerp((t - 30) / 3F, 1.7, 0);
            if (t == 32 && L != null) {
                L.playAnim(A_FLY_BACK);
                Vec3 hit = L.position().add(0, 1.1, 0);
                particles(level, ParticleTypes.FLASH, hit, 1, 0, 0, 0, 0);
                particles(level, ParticleTypes.EXPLOSION, hit, 1, 0, 0, 0, 0);
                particles(level, ParticleTypes.SWEEP_ATTACK, hit, 3, 0.3, 0.3, 0.3, 0);
                particles(level, ParticleTypes.CRIT, hit, 60, 0.4, 0.5, 0.4, 0.9);
                particles(level, ParticleTypes.SOUL, hit, 15, 0.3, 0.5, 0.3, 0.05);
                sound(level, hit, SoundEvents.PLAYER_ATTACK_CRIT, 1.5F, 0.7F);
                sound(level, hit, SoundEvents.GENERIC_EXPLODE, 0.6F, 1.4F);
                lightning(level, L.position());
                duel.snap();
            }
            if (t > 32 && t <= 42) {
                float k = (t - 32) / 10F;
                s[lo] = Mth.lerp(out(k), s0[lo], s0[lo] + sg * 4.0);
                h[lo] = Math.sin(Math.PI * k) * 1.2;
            }
            if (t == 42 && L != null) {
                h[lo] = 0;
                place(L, duel.world(lo), duel.world(w));
                L.setStaged(false);
                L.hurt(level.damageSources().mobAttack(W), 1000.0F);
                particles(level, ParticleTypes.CLOUD, L.position(), 25, 0.5, 0.05, 0.5, 0.06);
                sound(level, L.position(), SoundEvents.PLAYER_BIG_FALL, 1F, 0.7F);
            }
            if (t == 44) W.playAnim(A_STANCE);
            if (t == 52) {
                W.playAnim(A_VICTORY);
                announce(level, W, duel.chooser == null ? null : viewer, blueWins);
                if (duel.chooser != null && viewer != null) com.rpduel.story.StoryManager.playEndingMusic(java.util.List.of(viewer));
                firework(level, W, blueWins);
            }
            if (t == 64) firework(level, W, blueWins);
            if (t >= 52 && t % 10 == 0) {
                particles(level, ParticleTypes.TOTEM_OF_UNDYING, W.position().add(0, 1.0, 0), 20, 0.4, 0.6, 0.4, 0.35);
            }
            if (t <= 42 && L != null) place(L, duel.world(lo), duel.world(w));
            place(W, duel.world(w), L != null && t <= 42 ? duel.world(lo) : (viewer != null ? viewer.position() : duel.world(lo)));
            return false;
        }

        // --- the twist: he comes for the target player ---
        boolean reachable = viewer != null && viewer.level() == level && viewer.isAlive()
                && viewer.distanceToSqr(W) < 80 * 80;
        if (!reachable) return t >= APPROACH_TICK + 30 && vanish(duel, level, W, viewer);

        if (duel.arrived < 0) {
            if (t == APPROACH_TICK) {
                sendCutscene(duel, CutscenePacket.TARGET, viewer.getId());
                W.playAnim(A_WALK);
                if (!blueWins) sound(level, W.position(), SoundEvents.WARDEN_HEARTBEAT, 2.0F, 0.5F);
            }
            if (!blueWins && t % 20 == 0) sound(level, W.position(), SoundEvents.WARDEN_HEARTBEAT, 2.0F, 0.5F);
            if (walkToward(W, viewer, blueWins ? 0.13 : 0.11, 2.2) || t > APPROACH_TICK + 300) {
                duel.arrived = t;
                W.playAnim(blueWins ? A_GIVE : A_STARE);
            }
            return false;
        }

        int a = t - duel.arrived;
        if (!duel.leaving) place(W, W.position(), viewer.getEyePosition());
        if (blueWins) {
            if (a == 12) {
                ItemStack sword = new ItemStack(Items.LEATHER_HELMET); // the Unknown's mask
                if (sword.getItem() instanceof net.minecraft.world.item.DyeableLeatherItem dye) dye.setColor(sword, 0x1A2A4A);
                sword.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 4);
                sword.enchant(Enchantments.UNBREAKING, 3);
                sword.setHoverName(Component.translatable("item.rpduel.blue_sword").withStyle(ChatFormatting.BLUE, ChatFormatting.BOLD));
                if (!viewer.getInventory().add(sword)) viewer.drop(sword, false);
                sound(level, viewer.position(), SoundEvents.ITEM_PICKUP, 1.0F, 0.8F);
                sound(level, viewer.position(), SoundEvents.PLAYER_LEVELUP, 1.0F, 1.2F);
                particles(level, ParticleTypes.HAPPY_VILLAGER, viewer.position().add(0, 1.0, 0), 20, 0.4, 0.5, 0.4, 0.1);
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                        new CutscenePacket(CutscenePacket.GIFT, duel.blueNet, duel.grayNet, 0));
                viewer.sendSystemMessage(Component.translatable("msg.rpduel.gift").withStyle(ChatFormatting.AQUA));
            }
            if (a == 22) W.playAnim(A_BOW);
            if (a == 45) {
                duel.leaving = true;
                W.playAnim(A_WALK);
                Vec3 away = W.position().subtract(viewer.position()).multiply(1, 0, 1);
                duel.leaveDir = away.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : away.normalize();
            }
            if (duel.leaving) {
                Vec3 next = W.position().add(duel.leaveDir.scale(0.12));
                place(W, next, next.add(duel.leaveDir));
            }
            return a >= 130 && vanish(duel, level, W, viewer);
        }
        // Gray: stares... then strikes.
        if (a == 2) sound(level, W.position(), SoundEvents.WARDEN_HEARTBEAT, 2.5F, 0.5F);
        if (a == 26) { W.playAnim(A_OVERHEAD); sound(level, W.position(), SoundEvents.WARDEN_SONIC_CHARGE, 1.5F, 0.7F); }
        if (a == 32) killViewer(duel, level, W, viewer);
        return a >= 58 && vanish(duel, level, W, viewer);
    }

    // ================================================================== the red button: they hunt you

    private static boolean tickHunt(Duel duel, ServerLevel level, DuelFighter[] f, ServerPlayer viewer) {
        int t = duel.ticks;
        if (viewer == null || viewer.level() != level || !viewer.isAlive()) {
            for (DuelFighter x : f) if (x != null) vanish(duel, level, x, null);
            sendCutscene(duel, CutscenePacket.END, 0);
            duel.onEnd.accept(-1);
            return true;
        }
        if (t == 1) {
            sound(level, viewer.position(), SoundEvents.WARDEN_HEARTBEAT, 2.5F, 0.5F);
            Vec3 mid = duel.center;
            level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 1.5F, 0.5F);
        }
        if (t % 18 == 0) sound(level, viewer.position(), SoundEvents.WARDEN_HEARTBEAT, 2.5F, 0.5F);

        // 0-30: both slowly turn their heads toward you.
        if (t <= 30) {
            for (int i = 0; i < 2; i++) {
                if (f[i] == null) continue;
                Vec3 other = duel.world(1 - i);
                Vec3 toOther = other.subtract(f[i].position());
                Vec3 toYou = viewer.position().subtract(f[i].position());
                float k = ease(t / 30F);
                Vec3 look = toOther.normalize().scale(1 - k).add(toYou.normalize().scale(k));
                place(f[i], f[i].position(), f[i].position().add(look));
            }
            return false;
        }
        if (t == 31) {
            for (DuelFighter x : f) if (x != null) x.playAnim(A_RUN);
            sound(level, duel.center, SoundEvents.RAVAGER_ROAR, 1.5F, 0.8F);
        }
        boolean allClose = true;
        for (DuelFighter x : f) {
            if (x == null) continue;
            if (duel.arrived < 0) allClose &= walkToward(x, viewer, 0.24, 1.8);
        }
        if (duel.arrived < 0 && (allClose || t > 300)) {
            duel.arrived = t;
            for (DuelFighter x : f) if (x != null) x.playAnim(A_OVERHEAD);
        }
        if (duel.arrived >= 0) {
            int a = t - duel.arrived;
            for (DuelFighter x : f) if (x != null) place(x, x.position(), viewer.getEyePosition());
            if (a == 6) killViewer(duel, level, f[0] != null ? f[0] : f[1], viewer);
            if (a >= 30) {
                for (DuelFighter x : f) if (x != null) vanish(duel, level, x, null);
                sendCutscene(duel, CutscenePacket.END, 0);
                duel.onEnd.accept(-1);
                return true;
            }
        }
        return false;
    }

    // ================================================================== helpers

    private static void killViewer(Duel duel, ServerLevel level, DuelFighter killer, ServerPlayer viewer) {
        if (killer != null) killer.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                new CutscenePacket(CutscenePacket.KILL, duel.blueNet, duel.grayNet, 0));
        sound(level, viewer.position(), SoundEvents.PLAYER_ATTACK_CRIT, 1.5F, 0.6F);
        particles(level, ParticleTypes.CRIT, viewer.position().add(0, 1.2, 0), 40, 0.3, 0.4, 0.3, 0.6);
        if (viewer.isCreative() || viewer.isSpectator() || killer == null) {
            viewer.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
        } else {
            viewer.hurt(level.damageSources().mobAttack(killer), 1000.0F);
        }
    }

    /** Moves one step toward the target. @return true when within {@code stopAt} blocks. */
    private static boolean walkToward(DuelFighter f, ServerPlayer target, double speed, double stopAt) {
        Vec3 cur = f.position();
        Vec3 diff = target.position().subtract(cur);
        Vec3 flat = new Vec3(diff.x, 0, diff.z);
        double dist = flat.length();
        if (dist <= stopAt) {
            place(f, cur, target.getEyePosition());
            return true;
        }
        Vec3 step = flat.scale(Math.min(speed, dist - stopAt) / dist);
        double y = cur.y + Mth.clamp(diff.y, -0.25, 0.25) * 0.5;
        Vec3 next = new Vec3(cur.x + step.x, y, cur.z + step.z);
        place(f, next, target.getEyePosition());
        return false;
    }

    private static boolean vanish(Duel duel, ServerLevel level, DuelFighter f, ServerPlayer viewer) {
        particles(level, ParticleTypes.POOF, f.position().add(0, 1.0, 0), 40, 0.4, 0.8, 0.4, 0.05);
        particles(level, ParticleTypes.LARGE_SMOKE, f.position().add(0, 1.0, 0), 20, 0.3, 0.8, 0.3, 0.05);
        f.discard();
        if (viewer != null || duel.winner >= 0) {
            sendCutscene(duel, CutscenePacket.END, 0);
            duel.onEnd.accept(duel.winner);
        }
        return true;
    }

    private static void placeBoth(Duel duel, DuelFighter blue, DuelFighter gray) {
        Vec3 b = duel.world(0), g = duel.world(1);
        place(blue, b, g);
        place(gray, g, b);
    }

    private static void place(DuelFighter f, Vec3 pos, Vec3 lookAt) {
        double dx = lookAt.x - pos.x, dz = lookAt.z - pos.z;
        float yaw = (dx * dx + dz * dz) < 1.0E-6 ? f.getYRot() : (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
        f.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        f.setYHeadRot(yaw);
        f.setYBodyRot(yaw);
        f.setDeltaMovement(Vec3.ZERO);
    }

    private static Vec3 midpoint(Duel duel) {
        return duel.world(0).add(duel.world(1)).scale(0.5).add(0, 1.3, 0);
    }

    /** A blocked punch/kick: impact burst + thud. */
    private static void spark(ServerLevel level, Vec3 p, float pitch) {
        particles(level, ParticleTypes.CRIT, p, 18, 0.15, 0.15, 0.15, 0.5);
        particles(level, ParticleTypes.POOF, p, 4, 0.1, 0.1, 0.1, 0.02);
        sound(level, p, SoundEvents.PLAYER_ATTACK_STRONG, 0.9F, 0.8F * pitch);
        sound(level, p, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.7F, 1.1F * pitch);
    }

    private static void damage(ServerLevel level, DuelFighter victim, DuelFighter attacker, float amount) {
        victim.hurt(level.damageSources().mobAttack(attacker), amount);
    }

    private static void lightning(ServerLevel level, Vec3 pos) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(pos.x, pos.y, pos.z);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
    }

    private static void announce(ServerLevel level, DuelFighter winner, ServerPlayer viewer, boolean blueWins) {
        Component title = Component.translatable(blueWins ? "msg.rpduel.blue_wins" : "msg.rpduel.gray_wins")
                .withStyle(blueWins ? ChatFormatting.BLUE : ChatFormatting.GRAY, ChatFormatting.BOLD);
        Component subtitle = viewer == null ? Component.translatable("msg.rpduel.fate_decided").withStyle(ChatFormatting.YELLOW)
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
        ex.putIntArray("Colors", new int[]{blue ? BLUE_COLOR : 0xD0D0D0, 0xFFD700});
        ex.putIntArray("FadeColors", new int[]{0xFFFFFF});
        ex.putBoolean("Trail", true);
        ex.putBoolean("Flicker", true);
        explosions.add(ex);
        fw.put("Explosions", explosions);
        double ox = (RNG.nextDouble() - 0.5) * 4.0;
        double oz = (RNG.nextDouble() - 0.5) * 4.0;
        level.addFreshEntity(new FireworkRocketEntity(level, winner.getX() + ox, winner.getY() + 0.5, winner.getZ() + oz, rocket));
    }

    private static void sendCutscene(Duel duel, int phase, int extra) {
        if (duel.server == null) return;
        for (UUID id : duel.viewers) {
            ServerPlayer p = duel.server.getPlayerList().getPlayer(id);
            if (p != null) {
                ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                        new CutscenePacket(phase, duel.blueNet, duel.grayNet, extra));
            }
        }
    }

    private static void particles(ServerLevel level, ParticleOptions type, Vec3 pos, int count,
                                  double dx, double dy, double dz, double speed) {
        level.sendParticles(type, pos.x, pos.y, pos.z, count, dx, dy, dz, speed);
    }

    private static void sound(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.HOSTILE, volume, pitch);
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0F, 1F);
        return x < 0.5F ? 4 * x * x * x : 1 - (float) Math.pow(-2 * x + 2, 3) / 2;
    }

    private static float out(float x) {
        x = Mth.clamp(x, 0F, 1F);
        return 1 - (1 - x) * (1 - x) * (1 - x);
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
        for (UUID id : duel.ids) {
            Entity e = level.getEntity(id);
            if (e != null) e.discard();
        }
    }
}
