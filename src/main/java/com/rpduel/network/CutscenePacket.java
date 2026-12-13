package com.rpduel.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: drive the cinematic camera. */
public class CutscenePacket {
    public static final int START = 0;    // extra = fight duration in ticks
    public static final int STANDOFF = 1;
    public static final int FINALE = 2;  // extra = winner entity id
    public static final int END = 3;
    public static final int KILL = 4;
    public static final int GIFT = 5;
    public static final int HUNT = 6;
    public static final int VISION = 8; // blue/gray/extra = x/y/z of the vision scene
    public static final int TARGET = 7; // extra = entity id of the player the winner walks to

    private final int phase;
    private final int blueId;
    private final int grayId;
    private final int extra;

    public CutscenePacket(int phase, int blueId, int grayId, int extra) {
        this.phase = phase;
        this.blueId = blueId;
        this.grayId = grayId;
        this.extra = extra;
    }

    public CutscenePacket(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(phase);
        buf.writeVarInt(blueId);
        buf.writeVarInt(grayId);
        buf.writeVarInt(extra);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        int p = phase, a = blueId, b = grayId, e = extra;
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.rpduel.client.Cutscene.handle(p, a, b, e));
    }
}
