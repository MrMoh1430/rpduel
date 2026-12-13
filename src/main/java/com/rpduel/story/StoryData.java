package com.rpduel.story;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everything the story remembers, saved with the world. Team index: 0 = Blue, 1 = Gray. */
public class StoryData extends SavedData {
    public static final int GATHERING = 0, COUNTDOWN = 1, BATTLE = 2, ENDED = 3;

    public final int[] mask = new int[2];
    public final int[] score = new int[2];
    public final boolean[] awake = new boolean[2];
    public final BlockPos[] altar = new BlockPos[2];
    public final String[] altarDim = new String[2];
    public final BlockPos[] base = new BlockPos[2];
    public final String[] baseDim = new String[2];
    public int firstAwake = -1;
    public int phase = GATHERING;
    public int ending = -1;
    public int countdown;
    public boolean firstShardTold;
    public final boolean[] halfwayTold = new boolean[2];
    public final Map<UUID, Integer> teams = new HashMap<>();
    public final Map<UUID, Integer> personal = new HashMap<>();
    public final Set<UUID> greeted = new HashSet<>();

    public static StoryData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(StoryData::load, StoryData::new, "rpduel_story");
    }

    public int team(UUID id) {
        return teams.getOrDefault(id, -1);
    }

    public int shardCount(int team) {
        return Integer.bitCount(mask[team]);
    }

    public void reset() {
        for (int i = 0; i < 2; i++) {
            mask[i] = 0; score[i] = 0; awake[i] = false; altar[i] = null; altarDim[i] = null; halfwayTold[i] = false;
        }
        firstAwake = -1; phase = GATHERING; ending = -1; countdown = 0; firstShardTold = false;
        personal.clear();
        setDirty();
    }

    public static StoryData load(CompoundTag tag) {
        StoryData d = new StoryData();
        for (int i = 0; i < 2; i++) {
            d.mask[i] = tag.getInt("mask" + i);
            d.score[i] = tag.getInt("score" + i);
            d.awake[i] = tag.getBoolean("awake" + i);
            d.halfwayTold[i] = tag.getBoolean("half" + i);
            if (tag.contains("altar" + i)) {
                d.altar[i] = NbtUtils.readBlockPos(tag.getCompound("altar" + i));
                d.altarDim[i] = tag.getString("altarDim" + i);
            }
            if (tag.contains("base" + i)) {
                d.base[i] = NbtUtils.readBlockPos(tag.getCompound("base" + i));
                d.baseDim[i] = tag.getString("baseDim" + i);
            }
        }
        d.firstAwake = tag.getInt("firstAwake");
        d.phase = tag.getInt("phase");
        d.ending = tag.getInt("ending");
        d.countdown = tag.getInt("countdown");
        d.firstShardTold = tag.getBoolean("firstShardTold");
        for (Tag t : tag.getList("teams", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            d.teams.put(c.getUUID("id"), c.getInt("team"));
        }
        for (Tag t : tag.getList("personal", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            d.personal.put(c.getUUID("id"), c.getInt("score"));
        }
        for (Tag t : tag.getList("greeted", Tag.TAG_COMPOUND)) {
            d.greeted.add(((CompoundTag) t).getUUID("id"));
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        for (int i = 0; i < 2; i++) {
            tag.putInt("mask" + i, mask[i]);
            tag.putInt("score" + i, score[i]);
            tag.putBoolean("awake" + i, awake[i]);
            tag.putBoolean("half" + i, halfwayTold[i]);
            if (altar[i] != null) {
                tag.put("altar" + i, NbtUtils.writeBlockPos(altar[i]));
                tag.putString("altarDim" + i, altarDim[i]);
            }
            if (base[i] != null) {
                tag.put("base" + i, NbtUtils.writeBlockPos(base[i]));
                tag.putString("baseDim" + i, baseDim[i]);
            }
        }
        tag.putInt("firstAwake", firstAwake);
        tag.putInt("phase", phase);
        tag.putInt("ending", ending);
        tag.putInt("countdown", countdown);
        tag.putBoolean("firstShardTold", firstShardTold);
        ListTag teamList = new ListTag();
        teams.forEach((id, t) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", id);
            c.putInt("team", t);
            teamList.add(c);
        });
        tag.put("teams", teamList);
        ListTag pers = new ListTag();
        personal.forEach((id, s) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", id);
            c.putInt("score", s);
            pers.add(c);
        });
        tag.put("personal", pers);
        ListTag gr = new ListTag();
        for (UUID id : greeted) {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", id);
            gr.add(c);
        }
        tag.put("greeted", gr);
        return tag;
    }
}
