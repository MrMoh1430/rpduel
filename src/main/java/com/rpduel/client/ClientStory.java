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
    public static final KeyMapping[] ACT_KEYS = {
            new KeyMapping("key.rpduel.act_punch", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, "key.categories.rpduel"),
            new KeyMapping("key.rpduel.act_kick", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, "key.categories.rpduel"),
            new KeyMapping("key.rpduel.act_spin", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, "key.categories.rpduel"),
            new KeyMapping("key.rpduel.act_pose", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.rpduel")};
    public static boolean possessing, puppet;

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
                possessing = d.getBoolean("possessing");
                puppet = d.getBoolean("puppet");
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
            case StoryPacket.MUSIC -> {
                Cutscene.stopAllMusic();
                mc.getSoundManager().play(new net.minecraft.client.resources.sounds.SimpleSoundInstance(
                        new net.minecraft.resources.ResourceLocation(d.getString("sound")),
                        net.minecraft.sounds.SoundSource.RECORDS, 0.9F, 1.0F, net.minecraft.util.RandomSource.create(),
                        false, 0, net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE, 0, 0, 0, true));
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
        for (int i = 0; i < ACT_KEYS.length; i++) {
            while (ACT_KEYS[i].consumeClick()) {
                if (possessing && mc.screen == null) {
                    CompoundTag t = new CompoundTag();
                    t.putInt("act", i);
                    sendAction(StoryActionPacket.POSSESS_ACTION, t);
                }
            }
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
        if (possessing || puppet) {
            Component tip = Component.translatable(possessing ? "hud.rpduel.possessing" : "hud.rpduel.puppet");
            int tw = font.width(ModernUI.t(tip)) + 20;
            ModernUI.card(g, w / 2 - tw / 2, h - 58, w / 2 + tw / 2, h - 42, 0xD0111821, possessing ? ModernUI.GOLD : 0xFFB565D8);
            ModernUI.center(g, tip, w / 2, h - 54, ModernUI.TEXT);
        }
        if (current != null) drawNarration(g, font, w, h, currentTicks + e.getPartialTick());
    }

    private static void drawHud(GuiGraphics g, Font font, int w) {
        int x = 6, y = 6;
        ModernUI.card(g, x, y, x + 138, y + 34, 0xC8111821, 0x4429E0C0);
        for (int t = 0; t < 2; t++) {
            int ry = y + 4 + t * 15;
            int accent = t == 0 ? ModernUI.BLUE : ModernUI.GRAY;
            g.fill(x + 4, ry + 1, x + 6, ry + 10, accent);
            ModernUI.text(g, Component.translatable(t == 0 ? "team.rpduel.blue" : "team.rpduel.gray"), x + 9, ry + 1, accent);
            int dx = x + 52;
            for (Shard s : Shard.values()) {
                boolean has = (mask[t] & s.bit()) != 0;
                ModernUI.round(g, dx, ry + 3, dx + 9, ry + 8, 2, has ? 0xFF000000 | s.color : 0x33FFFFFF);
                dx += 11;
            }
            ModernUI.text(g, Component.literal(String.valueOf(score[t])), x + 110, ry + 1, ModernUI.GOLD);
            if (awake[t]) ModernUI.text(g, Component.literal("\u2605"), x + 127, ry + 1, ModernUI.TEAL);
        }
        if (team >= 0) {
            Component mine = Component.translatable("hud.rpduel.your_team",
                    Component.translatable(team == 0 ? "team.rpduel.blue" : "team.rpduel.gray")
                            .withStyle(team == 0 ? ChatFormatting.BLUE : ChatFormatting.GRAY));
            ModernUI.text(g, mine, x + 2, y + 38, ModernUI.MUTED);
        }
        if (phase == 1 && countdown > 0) {
            Component c = Component.translatable("hud.rpduel.countdown", countdown);
            int cw = font.width(ModernUI.t(c)) + 20;
            ModernUI.card(g, w / 2 - cw / 2, 6, w / 2 + cw / 2, 22, 0xD0111821, ModernUI.RED);
            ModernUI.center(g, c, w / 2, 10, ModernUI.TEXT);
        }
    }

    private static void drawNarration(GuiGraphics g, Font font, int w, int h, float t) {
        float a = Math.min(1F, t / 10F) * Math.min(1F, (currentDuration - t) / 15F);
        if (a <= 0.02F) return;
        List<FormattedCharSequence> lines = font.split(ModernUI.t(current), (int) (w * 0.6F));
        int lh = 11;
        int maxW = 0;
        for (FormattedCharSequence l : lines) maxW = Math.max(maxW, font.width(l));
        int boxW = maxW + 28, boxH = lines.size() * lh + 12;
        int y0 = (int) (h * 0.70F) - boxH / 2 + (int) ((1 - Math.min(1F, t / 8F)) * 6);
        ModernUI.round(g, w / 2 - boxW / 2, y0, w / 2 + boxW / 2, y0 + boxH, 4, ModernUI.alpha(0xD8111821, a));
        g.fill(w / 2 - boxW / 2 + 6, y0 + boxH - 2, w / 2 + boxW / 2 - 6, y0 + boxH - 1, ModernUI.alpha(ModernUI.TEAL, a));
        int alpha = Mth.clamp((int) (a * 255), 5, 255);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), w / 2 - font.width(lines.get(i)) / 2, y0 + 7 + i * lh, (alpha << 24) | 0xE8EEF2, false);
        }
    }

    @Mod.EventBusSubscriber(modid = RpDuel.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Keys {
        private Keys() {}

        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent e) {
            e.register(ADMIN_KEY);
            for (KeyMapping k : ACT_KEYS) e.register(k);
        }
    }
}
