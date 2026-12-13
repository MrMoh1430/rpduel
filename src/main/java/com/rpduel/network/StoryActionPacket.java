package com.rpduel.network;

import com.rpduel.story.AdminActions;
import com.rpduel.story.StoryManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: team choice and admin panel actions. */
public class StoryActionPacket {
    public static final int TEAM_CHOICE = 0, ADMIN_REQUEST = 1, ADMIN_ACTION = 2, POSSESS_ACTION = 3;

    public final int type;
    public final CompoundTag data;

    public StoryActionPacket(int type, CompoundTag data) {
        this.type = type;
        this.data = data;
    }

    public StoryActionPacket(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readNbt());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(type);
        buf.writeNbt(data);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer p = ctx.get().getSender();
        if (p == null) return;
        CompoundTag d = data == null ? new CompoundTag() : data;
        switch (type) {
            case TEAM_CHOICE -> StoryManager.chooseTeam(p, d.getInt("team"), false);
            case ADMIN_REQUEST -> AdminActions.openPanel(p);
            case ADMIN_ACTION -> AdminActions.perform(p, d);
            case POSSESS_ACTION -> com.rpduel.story.Possession.action(p, d.getInt("act"));
            default -> {
            }
        }
    }
}
