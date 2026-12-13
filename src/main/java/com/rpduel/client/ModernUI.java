package com.rpduel.client;

import com.rpduel.RpDuel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.List;

/** Qalaa design system: dark glass, teal accent, gold highlight, rounded corners, modern font. */
public final class ModernUI {
    private ModernUI() {}

    public static final ResourceLocation FONT = new ResourceLocation(RpDuel.MODID, "modern");

    public static final int BG = 0xF0111821;
    public static final int PANEL = 0xD9141C27;
    public static final int PANEL_HI = 0xE61B2633;
    public static final int BORDER = 0x5529E0C0;
    public static final int TEAL = 0xFF2FE6C0;
    public static final int TEAL_DARK = 0xFF1A8FAF;
    public static final int GOLD = 0xFFE8B874;
    public static final int TEXT = 0xFFE8EEF2;
    public static final int MUTED = 0xFF8A99A8;
    public static final int BLUE = 0xFF3D7BFF;
    public static final int GRAY = 0xFF9AA3AD;
    public static final int RED = 0xFFE5484D;

    /** Apply the modern font to any text. */
    public static MutableComponent t(Component c) {
        return c.copy().withStyle(s -> s.withFont(FONT));
    }

    public static MutableComponent tr(String key, Object... args) {
        return t(Component.translatable(key, args));
    }

    public static Font font() {
        return Minecraft.getInstance().font;
    }

    /** Filled rectangle with rounded corners (radius 1..4 px). */
    public static void round(GuiGraphics g, int x1, int y1, int x2, int y2, int r, int color) {
        if (x2 - x1 < 2 * r || y2 - y1 < 2 * r) { g.fill(x1, y1, x2, y2, color); return; }
        g.fill(x1 + r, y1, x2 - r, y2, color);
        for (int i = 0; i < r; i++) {
            int inset = r - (int) Math.round(Math.sqrt(r * r - (r - i - 0.5) * (r - i - 0.5)));
            g.fill(x1 + i, y1 + inset, x1 + i + 1, y2 - inset, color);
            g.fill(x2 - i - 1, y1 + inset, x2 - i, y2 - inset, color);
        }
    }

    /** Glass card: soft shadow, body, thin accent border. */
    public static void card(GuiGraphics g, int x1, int y1, int x2, int y2, int body, int border) {
        round(g, x1 + 2, y1 + 3, x2 + 2, y2 + 3, 4, 0x40000000);
        round(g, x1 - 1, y1 - 1, x2 + 1, y2 + 1, 4, border);
        round(g, x1, y1, x2, y2, 4, body);
    }

    public static void card(GuiGraphics g, int x1, int y1, int x2, int y2) {
        card(g, x1, y1, x2, y2, PANEL, BORDER);
    }

    /** Horizontal teal-to-blue accent line. */
    public static void accent(GuiGraphics g, int x1, int y, int x2, int h) {
        int w = x2 - x1;
        for (int i = 0; i < w; i++) g.fill(x1 + i, y, x1 + i + 1, y + h, mix(TEAL, TEAL_DARK, i / (float) Math.max(1, w)));
    }

    public static int mix(int a, int b, float k) {
        k = Mth.clamp(k, 0F, 1F);
        int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return ((int) (aa + (ba - aa) * k) << 24) | ((int) (ar + (br - ar) * k) << 16)
                | ((int) (ag + (bg - ag) * k) << 8) | (int) (ab + (bb - ab) * k);
    }

    public static int alpha(int color, float a) {
        int base = color >>> 24;
        return (Mth.clamp((int) (base * a), 0, 255) << 24) | (color & 0xFFFFFF);
    }

    public static void text(GuiGraphics g, Component c, int x, int y, int color) {
        g.drawString(font(), t(c), x, y, color, false);
    }

    public static void center(GuiGraphics g, Component c, int cx, int y, int color) {
        Component m = t(c);
        g.drawString(font(), m, cx - font().width(m) / 2, y, color, false);
    }

    /** Big title text, scaled. */
    public static void title(GuiGraphics g, Component c, float cx, float y, float scale, int color) {
        Component m = t(c);
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(scale, scale, 1F);
        g.drawString(font(), m, -font().width(m) / 2, 0, color, false);
        g.pose().popPose();
    }

    /** Wrapped, centered paragraph. Returns height used. */
    public static int paragraph(GuiGraphics g, Component c, int cx, int y, int width, int color, int lineH) {
        List<FormattedCharSequence> lines = font().split(t(c), width);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font(), lines.get(i), cx - font().width(lines.get(i)) / 2, y + i * lineH, color, false);
        }
        return lines.size() * lineH;
    }

    public static float ease(float x) {
        x = Mth.clamp(x, 0F, 1F);
        return 1 - (1 - x) * (1 - x) * (1 - x);
    }
}
