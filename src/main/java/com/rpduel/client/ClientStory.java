package com.rpduel.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.rpduel.RpDuel;
import com.rpduel.network.ModNetwork;
import com.rpduel.network.StoryActionPacket;
import com.rpduel.network.StoryPacket;
import com.rpduel.story.Shard;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.List;

/** Client copy of the story state, the HUD, narration subtitles and the admin key. */
@Mod.EventBusSubscriber(modid = RpDuel.MODID, value = Dist.CLIENT)
public final class ClientStory {
    private ClientStory() {}

    public static final KeyMapping ADMIN_KEY = new KeyMapping("key.rpduel.admin",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.rpduel");

    public static int[] mask = {0, 0};
    public static int[] score = {0, 0};
    public static boolean[] awake = new boolean[2];
    public static int phase, ending = -1, countdown, team = -1;
    public static boolean admin, hasState;

    private static final ArrayDeque<Component> QUEUE = new ArrayDeque<>();
    private static Component current;
    private static int currentTicks, currentDuration;

    public static void handle(int type, CompoundTag d) {
        Minecraft mc = Minecraft.getInstance();
        switch (type) {
            case StoryPacket.OPEN_TEAM -> {
                boolean prologue = d.getBoolean("prologue");
                boolean choose = d.getBoolean("choose");
                if (prologue) mc.setScreen(new PrologueScreen(choose));
                else if (choose) mc.setScreen(new TeamScreen());
            }
            case StoryPacket.STATE -> {
                int[] m = d.getIntArray("mask");
                int[] s = d.getIntArray("score");
                if (m.length == 2) mask = m;
                if (s.length == 2) score = s;
                awake[0] = d.getBoolean("awake0");
                awake[1] = d.getBoolean("awake1");
                phase = d.getInt("phase");
                ending = d.getInt("ending");
                countdown = d.getInt("countdown");
                team = d.getInt("team");
                admin = d.getBoolean("admin");
                hasState = true;
            }
            case StoryPacket.NARRATE -> {
                if (d.contains("text")) {
                    QUEUE.add(Component.literal(d.getString("text")));
                } else {
                    String prefix = d.getString("prefix");
                    for (int i = 1; i <= d.getInt("count"); i++) QUEUE.add(Component.translatable(prefix + "." + i));
                }
            }
            case StoryPacket.ADMIN_OPEN -> {
                if (mc.screen instanceof AdminScreen a) a.update(d);
                else mc.setScreen(new AdminScreen(d));
            }
            default -> {
            }
        }
    }

    public static void sendAction(int type, CompoundTag tag) {
        ModNetwork.CHANNEL.sendToServer(new StoryActionPacket(type, tag));
    }

    // ------------------------------------------------------------------ ticking

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        while (ADMIN_KEY.consumeClick()) {
            if (mc.player != null) sendAction(StoryActionPacket.ADMIN_REQUEST, new CompoundTag());
        }
        if (mc.level == null) {
            QUEUE.clear();
            current = null;
            return;
        }
        if (Cutscene.isActive() || mc.screen instanceof PrologueScreen) return; // wait for the film to end
        if (current == null) {
            current = QUEUE.poll();
            if (current != null) {
                currentTicks = 0;
                currentDuration = Mth.clamp(60 + current.getString().length(), 70, 160);
            }
        } else if (++currentTicks > currentDuration) {
            current = null;
        }
    }

    // ------------------------------------------------------------------ drawing

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (Cutscene.isActive() || mc.options.hideGui || mc.player == null) return;
        GuiGraphics g = e.getGuiGraphics();
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight();
        if (hasState) drawHud(g, font, w);
        if (current != null) drawNarration(g, font, w, h, currentTicks + e.getPartialTick());
    }

    private static void drawHud(GuiGraphics g, Font font, int w) {
        int x = 4, y = 4;
        g.fill(x - 2, y - 2, x + 128, y + 30, 0x88000000);
        for (int t = 0; t < 2; t++) {
            int ry = y + t * 14;
            Component name = Component.translatable(t == 0 ? "team.rpduel.blue" : "team.rpduel.gray");
            g.drawString(font, name, x, ry + 1, t == 0 ? 0xFF5B8CFF : 0xFFBDBDBD, true);
            int dx = x + 50;
            for (Shard s : Shard.values()) {
                boolean has = (mask[t] & s.bit()) != 0;
                g.fill(dx, ry + 1, dx + 7, ry + 8, 0xFF000000);
                g.fill(dx + 1, ry + 2, dx + 6, ry + 7, has ? 0xFF000000 | s.color : 0xFF333333);
                dx += 9;
            }
            String pts = String.valueOf(score[t]);
            g.drawString(font, pts, x + 98, ry + 1, 0xFFFFD700, true);
            if (awake[t]) g.drawString(font, "★", x + 118, ry + 1, 0xFFFFD700, true);
        }
        if (team >= 0) {
            Component mine = Component.translatable("hud.rpduel.your_team",
                    Component.translatable(team == 0 ? "team.rpduel.blue" : "team.rpduel.gray")
                            .withStyle(team == 0 ? ChatFormatting.BLUE : ChatFormatting.GRAY));
            g.drawString(font, mine, x, y + 32, 0xFFDDDDDD, true);
        }
        if (phase == 1 && countdown > 0) {
            Component c = Component.translatable("hud.rpduel.countdown", countdown);
            g.pose().pushPose();
            g.pose().translate(w / 2F, 22, 0);
            g.pose().scale(1.6F, 1.6F, 1F);
            g.drawCenteredString(font, c, 0, 0, 0xFFFF5555);
            g.pose().popPose();
        }
    }

    private static void drawNarration(GuiGraphics g, Font font, int w, int h, float t) {
        float a = Math.min(1F, t / 10F) * Math.min(1F, (currentDuration - t) / 15F);
        if (a <= 0.02F) return;
        List<FormattedCharSequence> lines = font.split(current, (int) (w * 0.7F));
        int lh = 12;
        int boxH = lines.size() * lh + 12;
        int y0 = (int) (h * 0.68F) - boxH / 2;
        g.fill(0, y0, w, y0 + boxH, ((int) (a * 150) << 24));
        g.fill(w / 2 - 60, y0, w / 2 + 60, y0 + 1, ((int) (a * 255) << 24) | 0xC9A227);
        g.fill(w / 2 - 60, y0 + boxH - 1, w / 2 + 60, y0 + boxH, ((int) (a * 255) << 24) | 0xC9A227);
        int alpha = Mth.clamp((int) (a * 255), 5, 255);
        for (int i = 0; i < lines.size(); i++) {
            g.drawCenteredString(font, lines.get(i), w / 2, y0 + 7 + i * lh, (alpha << 24) | 0xF2E6C8);
        }
    }

    @Mod.EventBusSubscriber(modid = RpDuel.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Keys {
        private Keys() {}

        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent e) {
            e.register(ADMIN_KEY);
        }
    }
}
