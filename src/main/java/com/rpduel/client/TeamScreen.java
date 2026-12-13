package com.rpduel.client;

import com.rpduel.ModEntities;
import com.rpduel.entity.DuelFighter;
import com.rpduel.network.StoryActionPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** "Choose your side": the Resistance or the Ash Corporation. */
public class TeamScreen extends Screen {
    private DuelFighter blueModel, grayModel;
    private int cardW, cardH, top, age;

    public TeamScreen() {
        super(Component.translatable("screen.rpduel.team.title"));
    }

    @Override
    protected void init() {
        cardW = Math.min(200, this.width / 2 - 26);
        cardH = Math.min(220, this.height - 76);
        top = 52;
        int lx = this.width / 2 - cardW - 10;
        int rx = this.width / 2 + 10;
        addRenderableWidget(new ModernButton(lx + 12, top + cardH - 34, cardW - 24, 24,
                Component.translatable("screen.rpduel.team.join_blue"), ModernUI.BLUE, true, b -> pick(0)));
        addRenderableWidget(new ModernButton(rx + 12, top + cardH - 34, cardW - 24, 24,
                Component.translatable("screen.rpduel.team.join_gray"), ModernUI.GRAY, true, b -> pick(1)));
        if (this.minecraft != null && this.minecraft.level != null) {
            blueModel = ModEntities.BLUE_FIGHTER.get().create(this.minecraft.level);
            grayModel = ModEntities.GRAY_FIGHTER.get().create(this.minecraft.level);
        }
    }

    private void pick(int team) {
        CompoundTag t = new CompoundTag();
        t.putInt("team", team);
        ClientStory.sendAction(StoryActionPacket.TEAM_CHOICE, t);
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.0F));
            this.minecraft.setScreen(null);
        }
    }

    @Override
    public void tick() {
        age++;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float k = ModernUI.ease((age + partialTick) / 12F);
        g.fill(0, 0, this.width, this.height, ModernUI.BG);
        g.fillGradient(0, 0, this.width / 2, this.height, 0x221E4FD8, 0x00000000);
        g.fillGradient(this.width / 2, 0, this.width, this.height, 0x00000000, 0x18888888);
        ModernUI.title(g, this.title, this.width / 2F, 14, 2.2F, ModernUI.TEXT);
        ModernUI.center(g, Component.translatable("screen.rpduel.team.subtitle"), this.width / 2, 36, ModernUI.MUTED);

        g.pose().pushPose();
        g.pose().translate(0, (1 - k) * 18, 0);
        int lx = this.width / 2 - cardW - 10;
        int rx = this.width / 2 + 10;
        card(g, lx, 0, mouseX, mouseY, blueModel);
        card(g, rx, 1, mouseX, mouseY, grayModel);
        super.render(g, mouseX, mouseY, partialTick);
        g.pose().popPose();
    }

    private void card(GuiGraphics g, int x, int team, int mouseX, int mouseY, DuelFighter model) {
        boolean blue = team == 0;
        boolean hot = mouseX >= x && mouseX <= x + cardW && mouseY >= top && mouseY <= top + cardH;
        int accent = blue ? ModernUI.BLUE : ModernUI.GRAY;
        if (hot) ModernUI.round(g, x - 3, top - 3, x + cardW + 3, top + cardH + 3, 6, ModernUI.alpha(accent, 0.25F));
        ModernUI.card(g, x, top, x + cardW, top + cardH, ModernUI.PANEL, ModernUI.alpha(accent, hot ? 1F : 0.5F));
        g.fill(x + 8, top + 22, x + cardW - 8, top + 23, ModernUI.alpha(accent, 0.6F));
        ModernUI.center(g, Component.translatable(blue ? "team.rpduel.blue.full" : "team.rpduel.gray.full"),
                x + cardW / 2, top + 9, accent | 0xFF000000);
        if (model != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, x + cardW / 2, top + 100, 36,
                    (float) (x + cardW / 2 - mouseX), (float) (top + 45 - mouseY), model);
        }
        ModernUI.paragraph(g, Component.translatable(blue ? "team.rpduel.blue.desc" : "team.rpduel.gray.desc"),
                x + cardW / 2, top + 108, cardW - 20, 0xFFC9D3DC, 10);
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
