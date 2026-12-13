package com.rpduel.client;

import net.minecraft.client.Minecraft;

public final class ClientHooks {
    private ClientHooks() {}

    public static void openChoiceScreen() {
        Minecraft.getInstance().setScreen(new ChoiceScreen());
    }
}
