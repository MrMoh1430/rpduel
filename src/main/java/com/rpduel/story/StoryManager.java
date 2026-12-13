package com.rpduel.story;

import com.mojang.brigadier.CommandDispatcher;
import com.rpduel.ModEntities;
import com.rpduel.ModItems;
import com.rpduel.RpDuel;
import com.rpduel.duel.DuelManager;
import com.rpduel.entity.DuelFighter;
import com.rpduel.item.ShardItem;
import com.rpduel.network.ModNetwork;
import com.rpduel.network.StoryPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * "War of the Shards": teams, shard drops, the Summoning Altar, champions, chapters,
 * the final battle and the two endings.
 */
@Mod.EventBusSubscriber(modid = RpDuel.MODID)
public final class StoryManager {
    private StoryManager() {}

    public static final int BLUE = 0, GRAY = 1;
    private static final UUID[] CHAMPION = new UUID[2];
    public static final Map<UUID, Vec3> FROZEN = new HashMap<>();
    /** Admin toggle: players may pick their own team on join. */
    public static boolean playersChoose = true;
    private static int clock;

    // ================================================================== helpers

    public static MutableComponent teamName(int t) {
        return Component.translatable(t == BLUE ? "team.rpduel.blue" : "team.rpduel.gray")
                .withStyle(t == BLUE ? ChatFormatting.BLUE : ChatFormatting.GRAY, ChatFormatting.BOLD);
    }

    public static ServerLevel levelOf(MinecraftServer server, String dim) {
        if (dim == null) return null;
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(dim)));
    }

    public static List<ServerPlayer> teamPlayers(MinecraftServer server, int team) {
        StoryData d = StoryData.get(server);
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (d.team(p.getUUID()) == team) out.add(p);
        return out;
    }

    public static void send(ServerPlayer p, int type, CompoundTag tag) {
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new StoryPacket(type, tag));
    }

    /** Cinematic subtitles from the lang file: prefix.1 .. prefix.count */
    public static void narrate(Collection<ServerPlayer> to, String prefix, int count) {
        CompoundTag t = new CompoundTag();
        t.putString("prefix", prefix);
        t.putInt("count", count);
        for (ServerPlayer p : to) send(p, StoryPacket.NARRATE, t);
    }

    public static void narrateAll(MinecraftServer server, String prefix, int count) {
        narrate(server.getPlayerList().getPlayers(), prefix, count);
    }

    /** Free text typed by the admin (the narrator). */
    public static void narrateText(Collection<ServerPlayer> to, String text) {
        CompoundTag t = new CompoundTag();
        t.putString("text", text);
        for (ServerPlayer p : to) send(p, StoryPacket.NARRATE, t);
    }

    /** Play the ending song (rpduel:ending_music, replaceable with a resource pack) for these players. */
    public static void playEndingMusic(Collection<ServerPlayer> to) {
        CompoundTag t = new CompoundTag();
        t.putString("sound", "rpduel:ending_music");
        for (ServerPlayer p : to) send(p, StoryPacket.MUSIC, t);
    }

    public static void broadcast(MinecraftServer server, Component msg) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) p.sendSystemMessage(msg);
    }

    public static void titleAll(MinecraftServer server, Component title, Component subtitle) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(title));
            p.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        }
    }

    public static void sync(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sendState(p);
    }

    public static void sendState(ServerPlayer p) {
        StoryData d = StoryData.get(p.server);
        CompoundTag t = new CompoundTag();
        t.putIntArray("mask", d.mask);
        t.putIntArray("score", d.score);
        t.putBoolean("awake0", d.awake[0]);
        t.putBoolean("awake1", d.awake[1]);
        t.putInt("phase", d.phase);
        t.putInt("ending", d.ending);
        t.putInt("countdown", Math.max(0, d.countdown / 20));
        t.putInt("team", d.team(p.getUUID()));
        t.putBoolean("admin", p.hasPermissions(2));
        t.putBoolean("possessing", Possession.isPossessing(p));
        t.putBoolean("puppet", Possession.isPuppet(p.getUUID()));
        send(p, StoryPacket.STATE, t);
    }

    public static void teleport(ServerPlayer p, String dim, BlockPos pos) {
        ServerLevel lv = levelOf(p.server, dim);
        if (lv == null || pos == null) return;
        p.teleportTo(lv, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, p.getYRot(), p.getXRot());
        FROZEN.computeIfPresent(p.getUUID(), (k, v) -> p.position());
    }

    // ================================================================== teams

    private static PlayerTeam ensureTeam(Scoreboard sb, int t) {
        String name = t == BLUE ? "rp_blue" : "rp_gray";
        PlayerTeam pt = sb.getPlayerTeam(name);
        if (pt == null) {
            pt = sb.addPlayerTeam(name);
            pt.setColor(t == BLUE ? ChatFormatting.BLUE : ChatFormatting.GRAY);
            pt.setDisplayName(teamName(t));
            pt.setPlayerPrefix(Component.literal("[").append(teamName(t)).append("] "));
            pt.setAllowFriendlyFire(false);
        }
        return pt;
    }

    public static void applyScoreboard(ServerPlayer p, int t) {
        Scoreboard sb = p.server.getScoreboard();
        if (t < 0) {
            if (sb.getPlayersTeam(p.getScoreboardName()) != null) sb.removePlayerFromTeam(p.getScoreboardName());
            return;
        }
        sb.addPlayerToTeam(p.getScoreboardName(), ensureTeam(sb, t));
    }

    /** Player picked a side (or the admin forced one). */
    public static void chooseTeam(ServerPlayer p, int team, boolean forcedByAdmin) {
        StoryData d = StoryData.get(p.server);
        if (team != BLUE && team != GRAY && !(forcedByAdmin && team == -1)) return;
        if (!forcedByAdmin && (d.team(p.getUUID()) >= 0 || !playersChoose)) return;
        boolean firstTime = d.team(p.getUUID()) < 0;
        if (team < 0) d.teams.remove(p.getUUID());
        else d.teams.put(p.getUUID(), team);
        d.setDirty();
        applyScoreboard(p, team);
        if (team >= 0) {
            if (firstTime) {
                ItemStack book = book(team);
                if (!p.getInventory().add(book)) p.drop(book, false);
            }
            broadcast(p.server, Component.translatable("msg.rpduel.joined", p.getDisplayName(), teamName(team)));
            narrate(List.of(p), team == BLUE ? "story.rpduel.welcome_blue" : "story.rpduel.welcome_gray", 3);
            p.playNotifySound(team == BLUE ? SoundEvents.BEACON_ACTIVATE : SoundEvents.WITHER_AMBIENT, SoundSource.MASTER, 0.8F, 1.0F);
            if (d.base[team] != null) teleport(p, d.baseDim[team], d.base[team]);
        }
        sync(p.server);
    }

    public static ItemStack book(int team) {
        ItemStack b = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = b.getOrCreateTag();
        tag.putString("title", "Blackout");
        tag.putString("author", "Qalaa");
        ListTag pages = new ListTag();
        String[] keys = {"p1", "p2", "p3", "p4", "p5", "p6", team == BLUE ? "p7_blue" : "p7_gray", "p8"};
        for (String k : keys) {
            pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.translatable("book.rpduel." + k))));
        }
        tag.put("pages", pages);
        tag.putBoolean("resolved", true);
        b.setHoverName(Component.translatable("book.rpduel.title").withStyle(ChatFormatting.GOLD));
        return b;
    }

    // ================================================================== events

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        StoryData d = StoryData.get(p.server);
        int t = d.team(p.getUUID());
        if (t < 0) {
            CompoundTag tag = new CompoundTag();
            tag.putBoolean("prologue", !d.greeted.contains(p.getUUID()));
            tag.putBoolean("choose", playersChoose);
            d.greeted.add(p.getUUID());
            d.setDirty();
            send(p, StoryPacket.OPEN_TEAM, tag);
        } else {
            applyScoreboard(p, t);
        }
        sendState(p);
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent e) {
        if (!(e.getSource().getEntity() instanceof ServerPlayer)) return;
        LivingEntity v = e.getEntity();
        Shard s = null;
        float chance = 0;
        if (v instanceof Blaze) { s = Shard.FLAME; chance = 0.08F; }
        else if (v instanceof WitherSkeleton) { s = Shard.SOULS; chance = 0.08F; }
        else if (v instanceof ElderGuardian) { s = Shard.TIDE; chance = 1.0F; }
        else if (v instanceof Guardian) { s = Shard.TIDE; chance = 0.10F; }
        else if (v instanceof Drowned) { s = Shard.TIDE; chance = 0.05F; }
        else if (v instanceof EnderMan) { s = Shard.VOID; chance = 0.06F; }
        if (s != null && v.getRandom().nextFloat() < chance + e.getLootingLevel() * 0.02F) {
            e.getDrops().add(new ItemEntity(v.level(), v.getX(), v.getY() + 0.5, v.getZ(), new ItemStack(ModItems.shard(s))));
        }
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (e.getPlayer().isCreative()) return;
        if (e.getState().is(Blocks.DEEPSLATE_DIAMOND_ORE) && e.getLevel() instanceof ServerLevel sl
                && sl.random.nextFloat() < 0.20F) {
            Block.popResource(sl, e.getPos(), new ItemStack(ModItems.shard(Shard.DEPTHS)));
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer victim)) return;
        if (!(e.getSource().getEntity() instanceof ServerPlayer killer)) return;
        StoryData d = StoryData.get(victim.server);
        int tv = d.team(victim.getUUID()), tk = d.team(killer.getUUID());
        if (tv >= 0 && tk >= 0 && tv != tk && d.phase <= StoryData.COUNTDOWN) {
            d.score[tk] += 3;
            d.personal.merge(killer.getUUID(), 3, Integer::sum);
            d.setDirty();
            killer.sendSystemMessage(Component.translatable("msg.rpduel.kill_points").withStyle(ChatFormatting.GOLD));
            sync(victim.server);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.isEndConquered() || !(e.getEntity() instanceof ServerPlayer p)) return;
        StoryData d = StoryData.get(p.server);
        int t = d.team(p.getUUID());
        if (t >= 0 && d.base[t] != null && p.getRespawnPosition() == null) teleport(p, d.baseDim[t], d.base[t]);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent e) {
        if (e.side != LogicalSide.SERVER || e.phase != TickEvent.Phase.END) return;
        if (!(e.player instanceof ServerPlayer p)) return;
        Vec3 hold = FROZEN.get(p.getUUID());
        if (hold == null) return;
        if (p.position().distanceToSqr(hold) > 0.01) p.teleportTo(hold.x, hold.y, hold.z);
        p.setDeltaMovement(Vec3.ZERO);
        if (p.tickCount % 40 == 0) {
            p.displayClientMessage(Component.translatable("msg.rpduel.frozen").withStyle(ChatFormatting.AQUA), true);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MinecraftServer server = e.getServer();
        StoryData d = StoryData.get(server);
        clock++;
        if (clock % 20 == 0) tickChampions(server, d);
        if (d.phase == StoryData.COUNTDOWN) {
            d.countdown--;
            int sec = d.countdown / 20;
            if (d.countdown % 20 == 0) {
                sync(server);
                if (sec == 60 || sec == 30 || sec == 10 || (sec <= 5 && sec >= 1)) {
                    for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                        p.displayClientMessage(Component.translatable("msg.rpduel.countdown", sec).withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
                        p.playNotifySound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.MASTER, 1F, 0.6F);
                    }
                }
            }
            if (d.countdown <= 0) startFinal(server, null);
        }
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        CommandDispatcher<CommandSourceStack> disp = e.getDispatcher();
        disp.register(Commands.literal("story")
                .then(Commands.literal("status").executes(c -> {
                    StoryData d = StoryData.get(c.getSource().getServer());
                    for (int t = 0; t < 2; t++) {
                        int team = t;
                        c.getSource().sendSuccess(() -> Component.translatable("msg.rpduel.status_line", teamName(team),
                                d.shardCount(team), d.score[team]), false);
                    }
                    return 1;
                }))
                .then(Commands.literal("book").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    int t = StoryData.get(p.server).team(p.getUUID());
                    p.getInventory().add(book(Math.max(0, t)));
                    return 1;
                }))
                .then(Commands.literal("admin").requires(s -> s.hasPermission(2)).executes(c -> {
                    AdminActions.openPanel(c.getSource().getPlayerOrException());
                    return 1;
                })));
    }

    // ================================================================== the altar

    public static void onAltarUse(ServerPlayer p, ServerLevel level, BlockPos pos, ItemStack held) {
        MinecraftServer server = p.server;
        StoryData d = StoryData.get(server);
        int t = d.team(p.getUUID());
        if (t < 0) {
            p.sendSystemMessage(Component.translatable("msg.rpduel.no_team").withStyle(ChatFormatting.RED));
            return;
        }
        if (!(held.getItem() instanceof ShardItem si)) {
            p.sendSystemMessage(Component.translatable("msg.rpduel.altar_status", teamName(t), d.shardCount(t)).withStyle(ChatFormatting.LIGHT_PURPLE));
            return;
        }
        if (d.phase != StoryData.GATHERING || d.awake[t]) {
            p.sendSystemMessage(Component.translatable("msg.rpduel.altar_sealed").withStyle(ChatFormatting.RED));
            return;
        }
        Shard s = si.shard;
        if ((d.mask[t] & s.bit()) != 0) {
            p.sendSystemMessage(Component.translatable("msg.rpduel.shard_already").withStyle(ChatFormatting.RED));
            return;
        }
        Component shardName = held.getHoverName().copy();
        if (!p.isCreative()) held.shrink(1);
        d.mask[t] |= s.bit();
        d.score[t] += 10;
        d.personal.merge(p.getUUID(), 10, Integer::sum);
        d.setDirty();

        Vec3 c = Vec3.atCenterOf(pos).add(0, 0.8, 0);
        Vector3f col = new Vector3f(((s.color >> 16) & 255) / 255F, ((s.color >> 8) & 255) / 255F, (s.color & 255) / 255F);
        level.sendParticles(new DustParticleOptions(col, 2.0F), c.x, c.y, c.z, 60, 0.6, 0.8, 0.6, 0.02);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 30, 0.2, 1.2, 0.2, 0.08);
        level.playSound(null, pos, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1.5F, 0.8F);
        level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.5F, 1.0F);
        broadcast(server, Component.translatable("msg.rpduel.shard_placed", p.getDisplayName(), shardName, teamName(t), d.shardCount(t)));

        if (!d.firstShardTold) {
            d.firstShardTold = true;
            narrateAll(server, "story.rpduel.ch1", 4);
        }
        if (d.shardCount(t) == 3 && !d.halfwayTold[t]) {
            d.halfwayTold[t] = true;
            narrate(teamPlayers(server, t), t == BLUE ? "story.rpduel.whisper_blue" : "story.rpduel.whisper_gray", 3);
            narrate(teamPlayers(server, 1 - t), "story.rpduel.warn", 2);
        }
        if (d.mask[t] == Shard.ALL) awaken(server, level, pos, t);
        sync(server);
    }

    // ================================================================== champions

    public static void awaken(MinecraftServer server, ServerLevel level, BlockPos altarPos, int t) {
        StoryData d = StoryData.get(server);
        d.mask[t] = Shard.ALL;
        d.awake[t] = true;
        d.altar[t] = altarPos.immutable();
        d.altarDim[t] = level.dimension().location().toString();
        if (d.firstAwake < 0) d.firstAwake = t;
        d.setDirty();
        discardChampion(server, t);
        spawnChampion(level, altarPos, t);

        Vec3 top = Vec3.atBottomCenterOf(altarPos.above());
        level.sendParticles(ParticleTypes.FLASH, top.x, top.y + 1, top.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, top.x, top.y + 0.5, top.z, 60, 1.2, 0.6, 1.2, 0.04);
        level.sendParticles(t == BLUE ? ParticleTypes.GLOW : ParticleTypes.ASH, top.x, top.y + 1, top.z, 80, 1.0, 1.2, 1.0, 0.05);
        level.playSound(null, altarPos, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.HOSTILE, 2.0F, 0.5F);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.playNotifySound(t == BLUE ? SoundEvents.BEACON_ACTIVATE : SoundEvents.WITHER_SPAWN, SoundSource.MASTER, 1.0F, t == BLUE ? 0.8F : 1.0F);
        }
        titleAll(server,
                Component.translatable(t == BLUE ? "title.rpduel.awake_blue" : "title.rpduel.awake_gray")
                        .withStyle(t == BLUE ? ChatFormatting.BLUE : ChatFormatting.DARK_GRAY, ChatFormatting.BOLD),
                Component.translatable("title.rpduel.at", altarPos.getX(), altarPos.getY(), altarPos.getZ()).withStyle(ChatFormatting.YELLOW));
        narrateAll(server, t == BLUE ? "story.rpduel.awake_blue" : "story.rpduel.awake_gray", 4);

        if (d.awake[0] && d.awake[1] && d.phase == StoryData.GATHERING) {
            d.phase = StoryData.COUNTDOWN;
            d.countdown = 20 * 90;
            d.setDirty();
            narrateAll(server, "story.rpduel.ch4", 5);
            BlockPos a = d.altar[d.firstAwake];
            broadcast(server, Component.translatable("msg.rpduel.final_location", a.getX(), a.getY(), a.getZ())
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }
        sync(server);
    }

    private static void spawnChampion(ServerLevel level, BlockPos altarPos, int t) {
        DuelFighter f = (t == BLUE ? ModEntities.BLUE_FIGHTER : ModEntities.GRAY_FIGHTER).get().create(level);
        if (f == null) return;
        f.equipForDuel();
        Vec3 p = Vec3.atBottomCenterOf(altarPos.above());
        f.moveTo(p.x, p.y, p.z, 0, 0);
        level.addFreshEntity(f);
        f.playAnim(DuelFighter.A_VICTORY);
        CHAMPION[t] = f.getUUID();
    }

    public static void discardChampion(MinecraftServer server, int t) {
        if (CHAMPION[t] == null) return;
        for (ServerLevel lv : server.getAllLevels()) {
            Entity e = lv.getEntity(CHAMPION[t]);
            if (e != null) e.discard();
        }
        CHAMPION[t] = null;
    }

    private static void tickChampions(MinecraftServer server, StoryData d) {
        if (d.phase > StoryData.COUNTDOWN) return;
        for (int t = 0; t < 2; t++) {
            if (!d.awake[t] || d.altar[t] == null) continue;
            ServerLevel lv = levelOf(server, d.altarDim[t]);
            if (lv == null || !lv.isLoaded(d.altar[t])) continue;
            Entity e = CHAMPION[t] == null ? null : lv.getEntity(CHAMPION[t]);
            if (e != null && Possession.isPossessedEntity(e.getUUID())) continue;
            if (!(e instanceof DuelFighter champ) || !champ.isAlive()) {
                spawnChampion(lv, d.altar[t], t);
                continue;
            }
            // Guard the altar: watch the nearest player, strike a pose now and then.
            ServerPlayer near = null;
            double best = 24 * 24;
            for (ServerPlayer p : lv.players()) {
                double ds = p.distanceToSqr(champ);
                if (ds < best) { best = ds; near = p; }
            }
            Vec3 home = Vec3.atBottomCenterOf(d.altar[t].above());
            float yaw = champ.getYRot();
            if (near != null) {
                yaw = (float) (Mth.atan2(near.getZ() - home.z, near.getX() - home.x) * (180.0 / Math.PI)) - 90.0F;
            }
            champ.moveTo(home.x, home.y, home.z, yaw, 0);
            champ.setYHeadRot(yaw);
            if (clock % 200 == 0) champ.playAnim(DuelFighter.A_VICTORY);
            else if (clock % 200 == 120) champ.playAnim(DuelFighter.A_STANCE);
            // Blessing for the champion's team.
            if (clock % 40 == 0) {
                for (ServerPlayer p : lv.players()) {
                    if (d.team(p.getUUID()) != t || p.distanceToSqr(champ) > 24 * 24) continue;
                    if (t == BLUE) {
                        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, true, true));
                        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 0, true, true));
                    } else {
                        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 100, 0, true, true));
                        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 0, true, true));
                    }
                }
                lv.sendParticles(t == BLUE ? ParticleTypes.GLOW : ParticleTypes.ASH, home.x, home.y + 1, home.z, 20, 1.5, 1.0, 1.5, 0.01);
            }
        }
    }

    // ================================================================== the final battle

    /** @param at if non-null, the battle happens in front of this player instead of at the altar. */
    public static void startFinal(MinecraftServer server, ServerPlayer at) {
        StoryData d = StoryData.get(server);
        if (DuelManager.storyDuelRunning()) return;
        ServerLevel lv;
        Vec3 center;
        if (at != null || d.firstAwake < 0 || d.altar[d.firstAwake] == null) {
            ServerPlayer anchor = at != null ? at : server.getPlayerList().getPlayers().stream().findFirst().orElse(null);
            if (anchor == null) return;
            lv = anchor.serverLevel();
            Vec3 look = anchor.getLookAngle().multiply(1, 0, 1);
            if (look.lengthSqr() < 1.0E-4) look = new Vec3(0, 0, 1);
            center = anchor.position().add(look.normalize().scale(6));
        } else {
            lv = levelOf(server, d.altarDim[d.firstAwake]);
            if (lv == null) lv = server.overworld();
            BlockPos a = d.altar[d.firstAwake];
            int y = lv.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, a.getX(), a.getZ() + 6);
            center = new Vec3(a.getX() + 0.5, y, a.getZ() + 6.5);
        }
        discardChampion(server, 0);
        discardChampion(server, 1);

        int winner = d.score[0] > d.score[1] ? BLUE : d.score[1] > d.score[0] ? GRAY : lv.random.nextInt(2);
        ServerPlayer target = mvp(server, winner, lv);
        List<ServerPlayer> viewers = new ArrayList<>();
        for (ServerPlayer p : lv.players()) if (p.position().distanceTo(center) < 160) viewers.add(p);

        d.phase = StoryData.BATTLE;
        d.setDirty();
        sync(server);
        broadcast(server, Component.translatable("msg.rpduel.final_begins").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        DuelManager.startStory(lv, center, 0.0, viewers, 30, winner,
                target == null ? null : target.getUUID(), w -> onFinalEnd(server, w));
    }

    /** Best player of a team (by personal points) near the battle. */
    private static ServerPlayer mvp(MinecraftServer server, int team, ServerLevel lv) {
        StoryData d = StoryData.get(server);
        ServerPlayer best = null;
        int bestScore = -1;
        for (ServerPlayer p : lv.players()) {
            if (d.team(p.getUUID()) != team) continue;
            int s = d.personal.getOrDefault(p.getUUID(), 0);
            if (s > bestScore) { bestScore = s; best = p; }
        }
        return best;
    }

    private static void onFinalEnd(MinecraftServer server, int winner) {
        StoryData d = StoryData.get(server);
        if (d.phase != StoryData.BATTLE) return;
        if (winner < 0) {
            d.phase = StoryData.COUNTDOWN;
            d.countdown = 20 * 30;
            d.setDirty();
            broadcast(server, Component.translatable("msg.rpduel.final_retry").withStyle(ChatFormatting.YELLOW));
            sync(server);
            return;
        }
        d.phase = StoryData.ENDED;
        d.ending = winner;
        d.setDirty();
        playEndingMusic(server.getPlayerList().getPlayers());
        if (winner == BLUE) {
            server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(true, server);
            for (ServerLevel lv : server.getAllLevels()) lv.setDayTime(1000);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 600, 1));
                p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1F, 1F);
            }
            titleAll(server, Component.translatable("title.rpduel.end_blue").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                    Component.translatable("title.rpduel.end_blue_sub").withStyle(ChatFormatting.YELLOW));
            narrateAll(server, "story.rpduel.end_blue", 6);
        } else {
            server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            for (ServerLevel lv : server.getAllLevels()) lv.setDayTime(18000);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200, 0));
                if (d.team(p.getUUID()) == GRAY) p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 1200, 0));
                p.playNotifySound(SoundEvents.WITHER_DEATH, SoundSource.MASTER, 0.7F, 0.6F);
            }
            titleAll(server, Component.translatable("title.rpduel.end_gray").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.BOLD),
                    Component.translatable("title.rpduel.end_gray_sub").withStyle(ChatFormatting.RED));
            narrateAll(server, "story.rpduel.end_gray", 6);
        }
        sync(server);
    }

    public static void resetStory(MinecraftServer server) {
        StoryData d = StoryData.get(server);
        discardChampion(server, 0);
        discardChampion(server, 1);
        d.reset();
        FROZEN.clear();
        server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(true, server);
        sync(server);
    }
}
