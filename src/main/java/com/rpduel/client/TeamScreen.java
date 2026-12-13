package com.rpduel.client;

import com.rpduel.ModEntities;
import com.rpduel.entity.DuelFighter;
import com.rpduel.network.StoryActionPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/** "Choose your path": the Guardians of Light or the Legion of the Fortified. */
public class TeamScreen extends Screen {
    private DuelFighter blueModel, grayModel;
    private int panelW, panelH, top;

    public TeamScreen() {
        super(Component.translatable("screen.rpduel.team.title"));
    }

    @Override
    protected void init() {
        panelW = Math.min(190, this.width / 2 - 24);
        panelH = Math.min(210, this.height - 70);
        top = 46;
        int lx = this.width / 2 - panelW - 8;
        int rx = this.width / 2 + 8;
        addRenderableWidget(new ColoredButton(lx + 10, top + panelH - 30, panelW - 20, 22,
                Component.translatable("screen.rpduel.team.join_blue").withStyle(ChatFormatting.BOLD),
                0xFF1E4FD8, 0xFF3D6DFF, b -> pick(0)));
        addRenderableWidget(new ColoredButton(rx + 10, top + panelH - 30, panelW - 20, 22,
                Component.translatable("screen.rpduel.team.join_gray").withStyle(ChatFormatting.BOLD),
                0xFF4A4A4A, 0xFF6E6E6E, b -> pick(1)));
        if (this.minecraft != null && this.minecraft.level != null) {
            blueModel = ModEntities.BLUE_FIGHTER.get().create(this.minecraft.level);
            grayModel = ModEntities.GRAY_FIGHTER.get().create(this.minecraft.level);
            if (blueModel != null) blueModel.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
            if (grayModel != null) grayModel.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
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
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, this.width, this.height, 0xF0050510, 0xF0100505);
        g.pose().pushPose();
        g.pose().translate(this.width / 2F, 16, 0);
        g.pose().scale(2.2F, 2.2F, 1F);
        g.drawCenteredString(this.font, this.title.copy().withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), 0, 0, 0xFFFFFF);
        g.pose().popPose();

        int lx = this.width / 2 - panelW - 8;
        int rx = this.width / 2 + 8;
        panel(g, lx, 0, mouseX, mouseY, blueModel);
        panel(g, rx, 1, mouseX, mouseY, grayModel);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void panel(GuiGraphics g, int x, int team, int mouseX, int mouseY, DuelFighter model) {
        boolean blue = team == 0;
        int border = blue ? 0xFF2F6BFF : 0xFF8A8A8A;
        g.fill(x - 1, top - 1, x + panelW + 1, top + panelH + 1, border);
        g.fill(x, top, x + panelW, top + panelH, blue ? 0xEE0B1A40 : 0xEE161616);
        g.drawCenteredString(this.font, Component.translatable(blue ? "team.rpduel.blue.full" : "team.rpduel.gray.full")
                .withStyle(blue ? ChatFormatting.BLUE : ChatFormatting.GRAY, ChatFormatting.BOLD), x + panelW / 2, top + 6, 0xFFFFFF);
        if (model != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, x + panelW / 2, top + 92, 34,
                    (float) (x + panelW / 2 - mouseX), (float) (top + 40 - mouseY), model);
        }
        List<FormattedCharSequence> lines = this.font.split(
                Component.translatable(blue ? "team.rpduel.blue.desc" : "team.rpduel.gray.desc"), panelW - 16);
        int y = top + 100;
        for (FormattedCharSequence line : lines) {
            if (y > top + panelH - 42) break;
            g.drawCenteredString(this.font, line, x + panelW / 2, y, 0xFFDDDDDD);
            y += 10;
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
