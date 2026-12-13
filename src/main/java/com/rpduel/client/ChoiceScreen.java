package com.rpduel.client;

import com.rpduel.duel.DuelManager;
import com.rpduel.network.ChoicePacket;
import com.rpduel.network.ModNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** "Who wins?" — Blue, Gray, or the red Walk Away. */
public class ChoiceScreen extends Screen {
    private static final int BTN_W = 116, BTN_H = 30, GAP = 10;
    private int age;

    public ChoiceScreen() {
        super(Component.translatable("screen.rpduel.choose"));
    }

    private int rowY() {
        return (int) (this.height * 0.88F) - BTN_H - 8;
    }

    @Override
    protected void init() {
        int total = BTN_W * 3 + GAP * 2;
        int x = (this.width - total) / 2;
        int y = rowY();
        addRenderableWidget(new ModernButton(x, y, BTN_W, BTN_H, Component.translatable("button.rpduel.blue"),
                ModernUI.BLUE, true, b -> choose(DuelManager.CHOICE_BLUE)));
        addRenderableWidget(new ModernButton(x + BTN_W + GAP, y, BTN_W, BTN_H, Component.translatable("button.rpduel.gray"),
                ModernUI.GRAY, true, b -> choose(DuelManager.CHOICE_GRAY)));
        addRenderableWidget(new ModernButton(x + (BTN_W + GAP) * 2, y, BTN_W, BTN_H, Component.translatable("button.rpduel.escape"),
                ModernUI.RED, true, b -> choose(DuelManager.CHOICE_ESCAPE)));
    }

    private void choose(int choice) {
        ModNetwork.CHANNEL.sendToServer(new ChoicePacket(choice));
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 0.8F));
            this.minecraft.setScreen(null);
        }
    }

    @Override
    public void tick() {
        age++;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float k = ModernUI.ease((age + partialTick) / 10F);
        g.fillGradient(0, this.height / 3, this.width, this.height, 0x00000000, ModernUI.alpha(0xCC0B1118, k));
        int y = rowY();
        ModernUI.title(g, this.title, this.width / 2F, y - 30 + (1 - k) * 10, 2.0F, ModernUI.alpha(ModernUI.TEXT, k));
        ModernUI.accent(g, this.width / 2 - 40, y - 10, this.width / 2 + 40, 2);
        g.pose().pushPose();
        g.pose().translate(0, (1 - k) * 14, 0);
        super.render(g, mouseX, mouseY, partialTick);
        g.pose().popPose();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
