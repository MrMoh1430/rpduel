package com.rpduel.network;

import com.rpduel.RpDuel;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class ModNetwork {
    private ModNetwork() {}

    private static final String VERSION = "2";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RpDuel.MODID, "main"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(OpenChoicePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(OpenChoicePacket::encode)
                .decoder(OpenChoicePacket::new)
                .consumerMainThread(OpenChoicePacket::handle)
                .add();
        CHANNEL.messageBuilder(ChoicePacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ChoicePacket::encode)
                .decoder(ChoicePacket::new)
                .consumerMainThread(ChoicePacket::handle)
                .add();
        CHANNEL.messageBuilder(CutscenePacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CutscenePacket::encode)
                .decoder(CutscenePacket::new)
                .consumerMainThread(CutscenePacket::handle)
                .add();
        CHANNEL.messageBuilder(StoryPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(StoryPacket::encode)
                .decoder(StoryPacket::new)
                .consumerMainThread(StoryPacket::handle)
                .add();
        CHANNEL.messageBuilder(StoryActionPacket.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(StoryActionPacket::encode)
                .decoder(StoryActionPacket::new)
                .consumerMainThread(StoryActionPacket::handle)
                .add();
    }
}
