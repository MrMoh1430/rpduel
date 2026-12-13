package com.rpduel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** A big flat button with its own colour (used for Blue / Gray / Escape). */
public class ColoredButton extends Button {
    private final int color;
    private final int hoverColor;

    public ColoredButton(int x, int y, int width, int height, Component message, int color, int hoverColor, OnPress onPress) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
        this.color = color;
        this.hoverColor = hoverColor;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        boolean hot = isHoveredOrFocused();
        g.fill(x - 1, y - 1, x + width + 1, y + height + 1, hot ? 0xFFFFFFFF : 0xFF000000);
        g.fill(x, y, x + width, y + height, hot ? hoverColor : color);
        // subtle shine on the top half
        g.fill(x, y, x + width, y + height / 2, 0x22FFFFFF);
        var font = Minecraft.getInstance().font;
        g.drawCenteredString(font, getMessage(), x + width / 2, y + (height - 8) / 2, 0xFFFFFF);
    }
}
