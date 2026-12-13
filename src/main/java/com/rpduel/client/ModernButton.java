package com.rpduel.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Rounded glass button with an animated hover glow and an accent colour. */
public class ModernButton extends Button {
    private final int accent;
    private final boolean filled;
    private float hover;

    public ModernButton(int x, int y, int w, int h, Component label, int accent, boolean filled, OnPress onPress) {
        super(x, y, w, h, ModernUI.t(label), onPress, DEFAULT_NARRATION);
        this.accent = accent;
        this.filled = filled;
    }

    public ModernButton(int x, int y, int w, int h, Component label, OnPress onPress) {
        this(x, y, w, h, label, ModernUI.TEAL, false, onPress);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        boolean hot = this.active && isHoveredOrFocused();
        hover += ((hot ? 1F : 0F) - hover) * 0.35F;
        int x1 = getX(), y1 = getY(), x2 = x1 + width, y2 = y1 + height;
        if (hover > 0.02F) ModernUI.round(g, x1 - 2, y1 - 2, x2 + 2, y2 + 2, 5, ModernUI.alpha(accent, 0.25F * hover));
        int body;
        if (!this.active) body = 0xC0202833;
        else if (filled) body = ModernUI.mix(ModernUI.alpha(accent, 0.75F), accent, hover);
        else body = ModernUI.mix(0xE01A2430, 0xF0243040, hover);
        int border = this.active ? ModernUI.mix(ModernUI.alpha(accent, 0.45F), accent, hover) : 0x40FFFFFF;
        ModernUI.round(g, x1 - 1, y1 - 1, x2 + 1, y2 + 1, 4, border);
        ModernUI.round(g, x1, y1, x2, y2, 4, body);
        if (!filled && this.active) g.fill(x1 + 1, y1 + 3, x1 + 3, y2 - 3, accent); // accent tab
        int textColor = !this.active ? 0xFF6A7682 : (filled ? 0xFF0B1118 : ModernUI.mix(ModernUI.TEXT, 0xFFFFFFFF, hover));
        var font = ModernUI.font();
        g.drawString(font, getMessage(), x1 + (width - font.width(getMessage())) / 2, y1 + (height - 8) / 2, textColor, false);
    }
}
