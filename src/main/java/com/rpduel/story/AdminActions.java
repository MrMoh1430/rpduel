package com.rpduel.story;

import com.rpduel.duel.DuelManager;
import com.rpduel.network.StoryPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The narrator's control panel: everything the admin can do from the panel screen. */
public final class AdminActions {
    private AdminActions() {}

    public static void openPanel(ServerPlayer admin) {
        if (!admin.hasPermissions(2)) {
            admin.sendSystemMessage(Component.translatable("msg.rpduel.not_admin").withStyle(ChatFormatting.RED));
            return;
        }
        MinecraftServer server = admin.server;
        StoryData d = StoryData.get(server);
        CompoundTag t = new CompoundTag();
        ListTag players = new ListTag();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            CompoundTag c = new CompoundTag();
            c.putString("name", p.getGameProfile().getName());
            c.putUUID("id", p.getUUID());
            c.putInt("team", d.team(p.getUUID()));
            c.putBoolean("frozen", StoryManager.FROZEN.containsKey(p.getUUID()));
            c.putBoolean("op", p.hasPermissions(2));
            c.putInt("points", d.personal.getOrDefault(p.getUUID(), 0));
            players.add(c);
        }
        t.put("players", players);
        t.putIntArray("score", d.score);
        t.putIntArray("mask", d.mask);
        t.putBoolean("awake0", d.awake[0]);
        t.putBoolean("awake1", d.awake[1]);
        t.putBoolean("base0", d.base[0] != null);
        t.putBoolean("base1", d.base[1] != null);
        t.putBoolean("choose", StoryManager.playersChoose);
        t.putInt("phase", d.phase);
        StoryManager.send(admin, StoryPacket.ADMIN_OPEN, t);
    }

    public static void perform(ServerPlayer admin, CompoundTag tag) {
        if (!admin.hasPermissions(2)) return;
        MinecraftServer server = admin.server;
        StoryData d = StoryData.get(server);
        String a = tag.getString("a");
        ServerPlayer target = tag.hasUUID("u") ? server.getPlayerList().getPlayer(tag.getUUID("u")) : null;
        int team = tag.getInt("t");

        switch (a) {
            // ---------------- per player
            case "team" -> { if (target != null) StoryManager.chooseTeam(target, team, true); }
            case "tp_base" -> {
                if (target != null) {
                    int t = d.team(target.getUUID());
                    if (t >= 0 && d.base[t] != null) StoryManager.teleport(target, d.baseDim[t], d.base[t]);
                    else admin.sendSystemMessage(Component.translatable("msg.rpduel.no_base").withStyle(ChatFormatting.RED));
                }
            }
            case "tp_here" -> { if (target != null) StoryManager.teleport(target, dim(admin), admin.blockPosition()); }
            case "tp_to" -> { if (target != null) StoryManager.teleport(admin, dim(target), target.blockPosition()); }
            case "freeze" -> { if (target != null) toggleFreeze(target); }
            case "possess_player" -> { if (target != null) Possession.possessPlayer(admin, target); }
            case "possess_char" -> Possession.possessCharacter(admin, team);
            case "possess_stop" -> Possession.stop(admin);
            case "vision" -> {
                List<ServerPlayer> near = new ArrayList<>();
                for (ServerPlayer p : admin.serverLevel().players()) if (p.distanceToSqr(admin) <= 96 * 96) near.add(p);
                VisionScene.start(admin.serverLevel(), admin.position(), near);
            }
            case "ending_music" -> StoryManager.playEndingMusic(server.getPlayerList().getPlayers());

            // ---------------- separation
            case "set_base" -> {
                d.base[team] = admin.blockPosition();
                d.baseDim[team] = dim(admin);
                d.setDirty();
                admin.sendSystemMessage(Component.translatable("msg.rpduel.base_set", StoryManager.teamName(team)).withStyle(ChatFormatting.GREEN));
            }
            case "send_bases" -> {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    int t = d.team(p.getUUID());
                    if (t >= 0 && d.base[t] != null) StoryManager.teleport(p, d.baseDim[t], d.base[t]);
                }
            }
            case "split" -> { // spread every non-admin player evenly across both teams, then send them home
                List<ServerPlayer> ps = new ArrayList<>();
                for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!p.hasPermissions(2)) ps.add(p);
                java.util.Collections.shuffle(ps);
                for (int i = 0; i < ps.size(); i++) StoryManager.chooseTeam(ps.get(i), i % 2, true);
            }
            case "choose_toggle" -> StoryManager.playersChoose = !StoryManager.playersChoose;
            case "freeze_all" -> {
                boolean anyFree = false;
                for (ServerPlayer p : server.getPlayerList().getPlayers())
                    if (!p.hasPermissions(2) && !StoryManager.FROZEN.containsKey(p.getUUID())) anyFree = true;
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    if (p.hasPermissions(2)) continue;
                    if (anyFree) StoryManager.FROZEN.put(p.getUUID(), p.position());
                    else StoryManager.FROZEN.remove(p.getUUID());
                }
            }

            // ---------------- narrator
            case "narrate" -> {
                String text = tag.getString("s").trim();
                if (text.isEmpty() || text.length() > 256) break;
                StoryManager.narrateText(scope(server, tag.getString("scope")), text);
            }
            case "chapter" -> StoryManager.narrate(scope(server, tag.getString("scope")), tag.getString("key"), tag.getInt("n"));
            case "prologue" -> {
                CompoundTag t = new CompoundTag();
                t.putBoolean("prologue", true);
                t.putBoolean("choose", false);
                for (ServerPlayer p : scope(server, tag.getString("scope"))) StoryManager.send(p, StoryPacket.OPEN_TEAM, t);
            }
            case "team_screen" -> {
                CompoundTag t = new CompoundTag();
                t.putBoolean("prologue", false);
                t.putBoolean("choose", true);
                for (ServerPlayer p : server.getPlayerList().getPlayers())
                    if (d.team(p.getUUID()) < 0) StoryManager.send(p, StoryPacket.OPEN_TEAM, t);
            }

            // ---------------- story control
            case "shard" -> {
                int bit = 1 << Math.max(0, Math.min(4, tag.getInt("i")));
                if (d.phase == StoryData.GATHERING && !d.awake[team]) {
                    d.mask[team] |= bit;
                    d.score[team] += 10;
                    d.setDirty();
                    if (d.mask[team] == Shard.ALL) StoryManager.awaken(server, admin.serverLevel(), admin.blockPosition().below(), team);
                }
            }
            case "awaken" -> StoryManager.awaken(server, admin.serverLevel(), admin.blockPosition().below(), team);
            case "points" -> { d.score[team] = Math.max(0, d.score[team] + tag.getInt("n")); d.setDirty(); }
            case "final_altar" -> StoryManager.startFinal(server, null);
            case "final_here" -> StoryManager.startFinal(server, admin);
            case "demo_duel" -> { if (!DuelManager.hasDuel(admin)) DuelManager.start(admin, 20); }
            case "reset" -> StoryManager.resetStory(server);
            default -> {
            }
        }
        StoryManager.sync(server);
        openPanel(admin); // refresh the panel
    }

    private static void toggleFreeze(ServerPlayer p) {
        if (StoryManager.FROZEN.remove(p.getUUID()) == null) StoryManager.FROZEN.put(p.getUUID(), p.position());
    }

    private static String dim(ServerPlayer p) {
        return p.level().dimension().location().toString();
    }

    private static List<ServerPlayer> scope(MinecraftServer server, String scope) {
        StoryData d = StoryData.get(server);
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            int t = d.team(p.getUUID());
            boolean ok = switch (scope) {
                case "blue" -> t == 0;
                case "gray" -> t == 1;
                default -> {
                    if (scope.startsWith("player:")) {
                        try { yield p.getUUID().equals(UUID.fromString(scope.substring(7))); }
                        catch (IllegalArgumentException e) { yield false; }
                    }
                    yield true;
                }
            };
            if (ok) out.add(p);
        }
        return out;
    }
}
