package com.rpduel.client;

import com.rpduel.ClientConfig;
import com.rpduel.RpDuel;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Qalaa Craft identity: window title and a one-click "join the server" button on the main menu. */
@Mod.EventBusSubscriber(modid = RpDuel.MODID, value = Dist.CLIENT)
public final class Branding {
    private Branding() {}

    public static final String TITLE = "Qalaa Craft | قلعة كرافت";
    private static int clock;

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (++clock % 20 == 0) Minecraft.getInstance().getWindow().setTitle(TITLE);
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post e) {
        if (!(e.getScreen() instanceof TitleScreen screen)) return;
        Minecraft.getInstance().getWindow().setTitle(TITLE);
        int w = 200;
        int x = screen.width / 2 - w / 2;
        int y = screen.height / 4 + 48 - 26;
        e.addListener(new ColoredButton(x, y, w, 20,
                Component.translatable("menu.rpduel.join").withStyle(ChatFormatting.BOLD),
                0xFF8A6A1E, 0xFFC9A227, b -> join(screen)));
    }

    private static void join(TitleScreen parent) {
        Minecraft mc = Minecraft.getInstance();
        String addr = ClientConfig.SERVER_ADDRESS.get();
        ServerData data = new ServerData(ClientConfig.SERVER_NAME.get(), addr, false);
        ConnectScreen.startConnecting(parent, mc, ServerAddress.parseString(addr), data, false);
    }
}
