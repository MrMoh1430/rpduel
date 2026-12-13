package com.rpduel.client;

import com.rpduel.RpDuel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.List;

/** The opening of the story, told line by line on a black screen. */
public class PrologueScreen extends Screen {
    private static final int LINES = 9;
    private static final int PER_LINE = 80;
    private static final ResourceLocation VIGNETTE = new ResourceLocation(RpDuel.MODID, "textures/gui/vignette.png");

    private final boolean thenChooseTeam;
    private int line = 1;
    private int t;

    public PrologueScreen(boolean thenChooseTeam) {
        super(Component.translatable("screen.rpduel.prologue"));
        this.thenChooseTeam = thenChooseTeam;
    }

    @Override
    protected void init() {
        if (t == 0 && this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMBIENT_CAVE.value(), 0.7F, 0.8F));
        }
    }

    @Override
    public void tick() {
        if (++t >= PER_LINE) next();
    }

    private void next() {
        t = 0;
        line++;
        if (line > LINES) finish();
        else if (this.minecraft != null && line == LINES) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BELL_RESONATE, 0.6F, 0.6F));
        }
    }

    private void finish() {
        if (this.minecraft == null) return;
        this.minecraft.setScreen(thenChooseTeam ? new TeamScreen() : null);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (t > 15) next();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 32 || key == 257) { // space / enter
            if (t > 15) next();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float time = t + partialTick;
        g.fill(0, 0, this.width, this.height, 0xFF000000);
        float glow = 0.5F + 0.5F * (float) Math.sin((line * PER_LINE + time) * 0.03F);
        g.fillGradient(0, 0, this.width / 2, this.height, ((int) (glow * 40) << 24) | 0x2FE6C0, 0x00000000);
        g.fillGradient(this.width / 2, 0, this.width, this.height, 0x00000000, ((int) ((1 - glow) * 40) << 24) | 0x777777);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(VIGNETTE, 0, 0, this.width, this.height, 0, 0, 256, 256, 256, 256);

        if (line <= LINES) {
            float a = Math.min(1F, time / 15F) * Math.min(1F, (PER_LINE - time) / 12F);
            int alpha = Mth.clamp((int) (a * 255), 5, 255);
            Component text = ModernUI.tr("story.rpduel.prologue." + line);
            boolean title = line == LINES;
            float scale = title ? 2.4F : 1.4F;
            List<FormattedCharSequence> lines = this.font.split(text, (int) (this.width * 0.75F / scale));
            g.pose().pushPose();
            g.pose().translate(this.width / 2F, this.height / 2F - lines.size() * 6 * scale, 0);
            g.pose().scale(scale, scale, 1F);
            for (int i = 0; i < lines.size(); i++) {
                g.drawString(this.font, lines.get(i), -this.font.width(lines.get(i)) / 2, i * 11, (alpha << 24) | (title ? 0x2FE6C0 : 0xE8EEF2), false);
            }
            g.pose().popPose();
        }
        ModernUI.center(g, Component.translatable("screen.rpduel.prologue.hint"), this.width / 2, this.height - 18, 0x88FFFFFF);
        if (line <= LINES) {
            int bw = 80;
            g.fill(this.width / 2 - bw / 2, this.height - 26, this.width / 2 + bw / 2, this.height - 25, 0x33FFFFFF);
            g.fill(this.width / 2 - bw / 2, this.height - 26, this.width / 2 - bw / 2 + (int) (bw * ((line - 1) + time / PER_LINE) / LINES), this.height - 25, ModernUI.TEAL);
        }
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
