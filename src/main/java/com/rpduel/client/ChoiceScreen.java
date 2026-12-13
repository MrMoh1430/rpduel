package com.rpduel.client;

import com.rpduel.duel.DuelManager;
import com.rpduel.network.ChoicePacket;
import com.rpduel.network.ModNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** "Who wins?" — Blue, Gray, or Escape (which never works). */
public class ChoiceScreen extends Screen {
    private static final int BTN_W = 110;
    private static final int BTN_H = 40;
    private static final int GAP = 12;

    public ChoiceScreen() {
        super(Component.translatable("screen.rpduel.choose"));
    }

    @Override
    protected void init() {
        int total = BTN_W * 3 + GAP * 2;
        int x = (this.width - total) / 2;
        int y = this.height / 2 - BTN_H / 2 + 10;

        addRenderableWidget(new ColoredButton(x, y, BTN_W, BTN_H,
                Component.translatable("button.rpduel.blue").withStyle(ChatFormatting.BOLD),
                0xFF1E4FD8, 0xFF3D6DFF, b -> choose(DuelManager.CHOICE_BLUE)));

        addRenderableWidget(new ColoredButton(x + BTN_W + GAP, y, BTN_W, BTN_H,
                Component.translatable("button.rpduel.gray").withStyle(ChatFormatting.BOLD),
                0xFF6E6E6E, 0xFF8F8F8F, b -> choose(DuelManager.CHOICE_GRAY)));

        addRenderableWidget(new ColoredButton(x + (BTN_W + GAP) * 2, y, BTN_W, BTN_H,
                Component.translatable("button.rpduel.escape").withStyle(ChatFormatting.BOLD),
                0xFF5A0E0E, 0xFF8B1A1A, b -> escape()));
    }

    private void choose(int choice) {
        ModNetwork.CHANNEL.sendToServer(new ChoicePacket(choice));
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_ATTACK_STRONG, 1.0F));
            this.minecraft.setScreen(null);
        }
    }

    private void escape() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(new SkullScreen(this));
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g);
        g.fill(0, this.height / 2 - 60, this.width, this.height / 2 + 50, 0x88000000);
        g.pose().pushPose();
        g.pose().translate(this.width / 2.0F, this.height / 2.0F - 40, 0);
        g.pose().scale(2.0F, 2.0F, 1.0F);
        g.drawCenteredString(this.font, this.title.copy().withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), 0, 0, 0xFFFFFF);
        g.pose().popPose();
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false; // You must decide.
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
