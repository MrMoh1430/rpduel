package com.rpduel.story;

import com.rpduel.RpDuel;
import com.rpduel.network.CutscenePacket;
import com.rpduel.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * "The future is destruction": a temporary ruined city with zombies, built high in the sky above the
 * players, filmed by the cinematic camera, then removed block by block as if it never existed.
 */
@Mod.EventBusSubscriber(modid = RpDuel.MODID)
public final class VisionScene {
    private VisionScene() {}

    public static final int DURATION = 240;
    private static final int HALF = 22;

    private static ServerLevel level;
    private static final List<BlockPos> placed = new ArrayList<>();
    private static final List<Mob> zombies = new ArrayList<>();
    private static final List<UUID> viewers = new ArrayList<>();
    private static BlockPos origin;
    private static int ticks = -1;

    public static boolean running() {
        return ticks >= 0;
    }

    /** Does this chat line call the vision? (Arabic or English) */
    public static boolean isTrigger(String msg) {
        String m = msg.toLowerCase();
        boolean future = m.contains("المستقبل") || m.contains("future");
        boolean ruin = m.contains("دمار") || m.contains("خراب") || m.contains("destruction") || m.contains("ruin");
        return future && ruin;
    }

    public static void start(ServerLevel lv, Vec3 around, List<ServerPlayer> watchers) {
        if (running()) return;
        level = lv;
        int maxY = (int) around.y;
        for (ServerPlayer p : watchers) maxY = Math.max(maxY, (int) p.getY());
        int y0 = Mth.clamp(maxY + 70, lv.getMinBuildHeight() + 10, lv.getMaxBuildHeight() - 40);
        origin = new BlockPos(Mth.floor(around.x), y0, Mth.floor(around.z));
        build(lv.random);
        viewers.clear();
        for (ServerPlayer p : watchers) {
            viewers.add(p.getUUID());
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                    new CutscenePacket(CutscenePacket.VISION, origin.getX(), origin.getY(), origin.getZ()));
        }
        ticks = 0;
    }

    // ------------------------------------------------------------------ building the ruins

    private static void put(int dx, int dy, int dz, BlockState state) {
        BlockPos p = origin.offset(dx, dy, dz);
        if (!level.isLoaded(p) || !level.getBlockState(p).isAir()) return;
        level.setBlock(p, state, 2 | 16);
        placed.add(p);
    }

    private static void build(RandomSource r) {
        placed.clear();
        BlockState[] ground = {Blocks.CRACKED_STONE_BRICKS.defaultBlockState(), Blocks.GRAVEL.defaultBlockState(),
                Blocks.COARSE_DIRT.defaultBlockState(), Blocks.ANDESITE.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState()};
        BlockState[] walls = {Blocks.GRAY_CONCRETE.defaultBlockState(), Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(),
                Blocks.CRACKED_STONE_BRICKS.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState(), Blocks.CYAN_TERRACOTTA.defaultBlockState()};

        // floor: a cracked road along X with sidewalks and rubble on both sides
        for (int x = -HALF; x <= HALF; x++) {
            for (int z = -HALF; z <= HALF; z++) {
                BlockState s;
                int az = Math.abs(z);
                if (az <= 3) s = r.nextFloat() < 0.12F ? Blocks.GRAVEL.defaultBlockState()
                        : (az == 0 && (x & 3) < 2 && r.nextFloat() < 0.7F ? Blocks.YELLOW_CONCRETE.defaultBlockState() : Blocks.BLACK_CONCRETE.defaultBlockState());
                else if (az <= 5) s = r.nextFloat() < 0.2F ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState() : Blocks.SMOOTH_STONE.defaultBlockState();
                else s = ground[r.nextInt(ground.length)];
                if (r.nextFloat() < 0.03F && az > 3) continue; // holes
                put(x, 0, z, s);
            }
        }
        // ruined buildings on both sides of the road
        for (int side = -1; side <= 1; side += 2) {
            for (int bx = -HALF + 1; bx <= HALF - 8; bx += 9) {
                int w = 6 + r.nextInt(2), d = 6 + r.nextInt(3);
                int z0 = side > 0 ? 7 : -7 - d;
                int h = 8 + r.nextInt(14);
                BlockState wall = walls[r.nextInt(walls.length)];
                for (int x = 0; x <= w; x++) {
                    for (int z = 0; z <= d; z++) {
                        boolean edge = x == 0 || x == w || z == 0 || z == d;
                        if (!edge) continue;
                        int top = h - r.nextInt(6) - (x * 7 % 5); // jagged, broken skyline
                        for (int y = 1; y <= top; y++) {
                            if (r.nextFloat() < 0.10F) continue; // blast holes
                            boolean window = (y % 3 == 2) && (x % 2 == 1 || z % 2 == 1) && !(x == 0 && z == 0);
                            if (window) {
                                if (r.nextFloat() < 0.45F) put(bx + x, y, z0 + z, Blocks.BLACK_STAINED_GLASS.defaultBlockState());
                                continue;
                            }
                            put(bx + x, y, z0 + z, wall);
                        }
                    }
                }
                // collapsed floors and cobwebs inside
                for (int i = 0; i < 6; i++) put(bx + 1 + r.nextInt(w - 1), 1 + r.nextInt(3), z0 + 1 + r.nextInt(d - 1), Blocks.COBWEB.defaultBlockState());
                for (int i = 0; i < 8; i++) put(bx + 1 + r.nextInt(w - 1), 1, z0 + 1 + r.nextInt(d - 1), Blocks.COBBLESTONE.defaultBlockState());
            }
        }
        // wrecked, burning cars and debris on the road
        for (int i = 0; i < 5; i++) {
            int cx = -HALF + 3 + r.nextInt(HALF * 2 - 6), cz = -2 + r.nextInt(4);
            BlockState body = r.nextBoolean() ? Blocks.BLACK_CONCRETE.defaultBlockState() : Blocks.RED_TERRACOTTA.defaultBlockState();
            for (int x = 0; x < 3; x++) for (int z = 0; z < 2; z++) put(cx + x, 1, cz + z, body);
            put(cx + 1, 2, cz, Blocks.TINTED_GLASS.defaultBlockState());
            put(cx + 1, 2, cz + 1, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        }
        for (int i = 0; i < 40; i++) {
            BlockState deb = r.nextBoolean() ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.ANDESITE_SLAB.defaultBlockState();
            put(-HALF + r.nextInt(HALF * 2), 1, -HALF + r.nextInt(HALF * 2), deb);
        }
        for (int i = 0; i < 6; i++) put(-HALF + r.nextInt(HALF * 2), 1, -HALF + r.nextInt(HALF * 2),
                Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        // invisible fence so the dead stay in the scene
        for (int x = -HALF; x <= HALF; x++) for (int y = 1; y <= 3; y++) {
            put(x, y, -HALF, Blocks.BARRIER.defaultBlockState());
            put(x, y, HALF, Blocks.BARRIER.defaultBlockState());
        }
        for (int z = -HALF; z <= HALF; z++) for (int y = 1; y <= 3; y++) {
            put(-HALF, y, z, Blocks.BARRIER.defaultBlockState());
            put(HALF, y, z, Blocks.BARRIER.defaultBlockState());
        }
        // the dead walk the street
        zombies.clear();
        EntityType<?>[] kinds = {EntityType.ZOMBIE, EntityType.ZOMBIE, EntityType.HUSK, EntityType.ZOMBIE_VILLAGER};
        for (int i = 0; i < 16; i++) {
            var type = kinds[r.nextInt(kinds.length)];
            if (!(type.create(level) instanceof Mob z)) continue;
            double x = origin.getX() + 0.5 - HALF + 4 + r.nextInt(HALF * 2 - 8);
            double zz = origin.getZ() + 0.5 + (r.nextInt(7) - 3);
            z.moveTo(x, origin.getY() + 1, zz, r.nextFloat() * 360F, 0);
            z.setPersistenceRequired();
            z.setSilent(false);
            if (z instanceof Zombie zom) zom.setBaby(r.nextInt(8) == 0);
            z.setInvulnerable(true);
            level.addFreshEntity(z);
            zombies.add(z);
        }
    }

    // ------------------------------------------------------------------ playing it

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || ticks < 0 || level == null) return;
        ticks++;
        Vec3 c = Vec3.atCenterOf(origin).add(0, 4, 0);
        if (ticks % 4 == 0) {
            level.sendParticles(ParticleTypes.ASH, c.x, c.y + 6, c.z, 120, HALF, 8, HALF, 0.01);
            level.sendParticles(ParticleTypes.WHITE_ASH, c.x, c.y + 6, c.z, 60, HALF, 8, HALF, 0.01);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 10, HALF * 0.7, 3, HALF * 0.7, 0.01);
        }
        if (ticks == 2 || ticks == 120) {
            level.playSound(null, c.x, c.y, c.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 6F, 0.6F);
        }
        if (ticks % 30 == 5) {
            level.playSound(null, c.x, c.y, c.z, SoundEvents.ZOMBIE_AMBIENT, SoundSource.HOSTILE, 3F, 0.6F);
        }
        if (ticks >= DURATION + 8) cleanup();
    }

    private static void cleanup() {
        for (Mob z : zombies) z.discard();
        zombies.clear();
        for (int i = placed.size() - 1; i >= 0; i--) level.setBlock(placed.get(i), Blocks.AIR.defaultBlockState(), 2 | 16);
        placed.clear();
        for (UUID id : viewers) {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
            if (p != null) ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new CutscenePacket(CutscenePacket.END, 0, 0, 0));
        }
        viewers.clear();
        ticks = -1;
        level = null;
    }
}
