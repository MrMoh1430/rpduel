package com.rpduel.client;

import com.rpduel.RpDuel;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;

/** Jump-scare: a giant skull with a scream, then back to the choice. There is no escape. */
public class SkullScreen extends Screen {
    private static final ResourceLocation SKULL = new ResourceLocation(RpDuel.MODID, "textures/gui/skull.png");
    private static final int TEX = 256;
    private static final int DURATION = 60; // 3 seconds

    private final Screen back;
    private final RandomSource random = RandomSource.create();
    private int age;

    public SkullScreen(Screen back) {
        super(Component.empty());
        this.back = back;
    }

    @Override
    protected void init() {
        if (age == 0 && this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WITHER_SPAWN, 0.7F, 1.0F));
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.GHAST_SCREAM, 0.6F, 1.0F));
        }
    }

    @Override
    public void tick() {
        age++;
        if (age >= DURATION && this.minecraft != null) {
            this.minecraft.setScreen(back);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float t = age + partialTick;
        g.fill(0, 0, this.width, this.height, 0xFF000000);
        // pulsing red glow
        int pulse = (int) (60 + 50 * Math.sin(t * 0.6));
        g.fill(0, 0, this.width, this.height, (pulse << 24) | 0x8B0000);

        // skull zooms in quickly, then shakes
        float grow = Math.min(1.0F, t / 6.0F);
        int size = (int) (Math.min(this.width, this.height) * (0.35F + 0.55F * grow));
        int shake = age < DURATION - 10 ? 6 : 2;
        int ox = random.nextInt(shake * 2 + 1) - shake;
        int oy = random.nextInt(shake * 2 + 1) - shake;
        int x = (this.width - size) / 2 + ox;
        int y = (this.height - size) / 2 + oy - 10;
        g.blit(SKULL, x, y, size, size, 0, 0, TEX, TEX, TEX, TEX);

        Component text = Component.translatable("screen.rpduel.no_escape").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD);
        g.pose().pushPose();
        g.pose().translate(this.width / 2.0F, this.height - 30.0F, 0);
        g.pose().scale(2.0F, 2.0F, 1.0F);
        g.drawCenteredString(this.font, text, 0, 0, 0xFFFFFF);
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
