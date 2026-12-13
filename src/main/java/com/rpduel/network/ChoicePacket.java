package com.rpduel.network;

import com.rpduel.duel.DuelManager;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: the viewer picked Blue (0) or Gray (1). */
public class ChoicePacket {
    private final int choice;

    public ChoicePacket(int choice) {
        this.choice = choice;
    }

    public ChoicePacket(FriendlyByteBuf buf) {
        this.choice = buf.readVarInt();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(choice);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null && (choice == DuelManager.CHOICE_BLUE || choice == DuelManager.CHOICE_GRAY)) {
            DuelManager.choose(player, choice);
        }
    }
}
