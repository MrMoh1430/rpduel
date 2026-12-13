package com.rpduel.network;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client story messages (team screen, HUD state, narration, admin panel data). */
public class StoryPacket {
    public static final int OPEN_TEAM = 0, STATE = 1, NARRATE = 2, ADMIN_OPEN = 3, MUSIC = 4;

    public final int type;
    public final CompoundTag data;

    public StoryPacket(int type, CompoundTag data) {
        this.type = type;
        this.data = data;
    }

    public StoryPacket(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readNbt());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(type);
        buf.writeNbt(data);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        int t = type;
        CompoundTag d = data == null ? new CompoundTag() : data;
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.rpduel.client.ClientStory.handle(t, d));
    }
}
