package com.rpduel.client;

import com.rpduel.network.StoryActionPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** The narrator's control panel (key K, admins only). Tabs: Players / Story / Narrator. */
public class AdminScreen extends Screen {
    private static int tab = 0;
    private static int page = 0;
    private static String narrScope = "all";

    private CompoundTag data;
    private EditBox textBox;
    private String draft = "";
    private boolean confirmReset;

    private record Row(String name, UUID id, int team, boolean frozen, boolean op, int points) {}
    private final List<Row> rows = new ArrayList<>();

    /** Built-in story beats the narrator can replay at any time: key, line count. */
    private static final Object[][] CHAPTERS = {
            {"story.rpduel.ch1", 4}, {"story.rpduel.whisper_blue", 3}, {"story.rpduel.whisper_gray", 3},
            {"story.rpduel.warn", 2}, {"story.rpduel.awake_blue", 4}, {"story.rpduel.awake_gray", 4},
            {"story.rpduel.ch4", 5}, {"story.rpduel.end_blue", 6}, {"story.rpduel.end_gray", 6},
    };

    public AdminScreen(CompoundTag data) {
        super(Component.translatable("admin.rpduel.title"));
        update0(data);
    }

    public void update(CompoundTag d) {
        if (textBox != null) draft = textBox.getValue();
        update0(d);
        rebuildWidgets();
    }

    private void update0(CompoundTag d) {
        this.data = d;
        rows.clear();
        for (Tag t : d.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            rows.add(new Row(c.getString("name"), c.getUUID("id"), c.getInt("team"), c.getBoolean("frozen"), c.getBoolean("op"), c.getInt("points")));
        }
    }

    private void act(String a, Consumer<CompoundTag> extra) {
        CompoundTag t = new CompoundTag();
        t.putString("a", a);
        extra.accept(t);
        ClientStory.sendAction(StoryActionPacket.ADMIN_ACTION, t);
    }

    private Button btn(int x, int y, int w, String key, Button.OnPress press) {
        return addRenderableWidget(new ModernButton(x, y, w, 20, Component.translatable(key), press));
    }

    private Button btn(int x, int y, int w, Component label, Button.OnPress press) {
        int accent = ModernUI.TEAL;
        var c = label.getStyle().getColor();
        if (c != null) accent = 0xFF000000 | c.getValue();
        return addRenderableWidget(new ModernButton(x, y, w, 20, label, accent, false, press));
    }

    private Button tabBtn(int x, int y, int w, String key, boolean active, Button.OnPress press) {
        return addRenderableWidget(new ModernButton(x, y, w, 20, Component.translatable(key), ModernUI.TEAL, active, press));
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        String[] tabs = {"admin.rpduel.tab.players", "admin.rpduel.tab.story", "admin.rpduel.tab.narrator"};
        for (int i = 0; i < 3; i++) {
            int idx = i;
            tabBtn(cx - 165 + i * 112, 22, 106, tabs[i], tab == i, x -> { tab = idx; rebuildWidgets(); });
        }
        switch (tab) {
            case 0 -> initPlayers(cx);
            case 1 -> initStory(cx);
            default -> initNarrator(cx);
        }
        btn(cx - 50, this.height - 24, 100, "gui.done", b -> onClose());
    }

    // ------------------------------------------------------------------ Players tab

    private static final int PER_PAGE = 7;

    private void initPlayers(int cx) {
        int pages = Math.max(1, (rows.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.min(page, pages - 1);
        int x0 = cx - 200;
        int y = 52;
        for (int i = page * PER_PAGE; i < Math.min(rows.size(), (page + 1) * PER_PAGE); i++) {
            Row r = rows.get(i);
            int bx = x0 + 86;
            btn(bx, y, 32, Component.translatable("admin.rpduel.p.blue").withStyle(ChatFormatting.BLUE),
                    b -> act("team", t -> { t.putUUID("u", r.id()); t.putInt("t", 0); }));
            btn(bx += 34, y, 32, Component.translatable("admin.rpduel.p.gray").withStyle(ChatFormatting.GRAY),
                    b -> act("team", t -> { t.putUUID("u", r.id()); t.putInt("t", 1); }));
            btn(bx += 34, y, 24, "admin.rpduel.p.none",
                    b -> act("team", t -> { t.putUUID("u", r.id()); t.putInt("t", -1); }));
            btn(bx += 26, y, 40, "admin.rpduel.p.base", b -> act("tp_base", t -> t.putUUID("u", r.id())));
            btn(bx += 42, y, 36, "admin.rpduel.p.here", b -> act("tp_here", t -> t.putUUID("u", r.id())));
            btn(bx += 38, y, 38, "admin.rpduel.p.goto", b -> act("tp_to", t -> t.putUUID("u", r.id())));
            btn(bx += 40, y, 40, Component.translatable(r.frozen() ? "admin.rpduel.p.unfreeze" : "admin.rpduel.p.freeze")
                    .withStyle(r.frozen() ? ChatFormatting.AQUA : ChatFormatting.WHITE), b -> act("freeze", t -> t.putUUID("u", r.id())));
            btn(bx += 42, y, 44, Component.translatable("admin.rpduel.p.possess").withStyle(ChatFormatting.LIGHT_PURPLE),
                    b -> act("possess_player", t -> t.putUUID("u", r.id())));
            y += 23;
        }
        if (pages > 1) {
            btn(cx - 70, 52 + PER_PAGE * 23 + 2, 30, Component.literal("<"), b -> { page = Math.max(0, page - 1); rebuildWidgets(); });
            btn(cx + 40, 52 + PER_PAGE * 23 + 2, 30, Component.literal(">"), b -> { page = Math.min(pages - 1, page + 1); rebuildWidgets(); });
        }
    }

    // ------------------------------------------------------------------ Story tab

    private void initStory(int cx) {
        int w = 128, x1 = cx - 196, x2 = cx - 64, x3 = cx + 68;
        int y = 56;
        // separation
        btn(x1, y, w, "admin.rpduel.s.base_blue", b -> act("set_base", t -> t.putInt("t", 0)));
        btn(x2, y, w, "admin.rpduel.s.base_gray", b -> act("set_base", t -> t.putInt("t", 1)));
        btn(x3, y, w, "admin.rpduel.s.send_bases", b -> act("send_bases", t -> {}));
        y += 24;
        btn(x1, y, w, "admin.rpduel.s.split", b -> act("split", t -> {}));
        btn(x2, y, w, Component.translatable(data.getBoolean("choose") ? "admin.rpduel.s.choose_on" : "admin.rpduel.s.choose_off"),
                b -> act("choose_toggle", t -> {}));
        btn(x3, y, w, "admin.rpduel.s.team_screen", b -> act("team_screen", t -> {}));
        y += 24;
        btn(x1, y, w, "admin.rpduel.s.freeze_all", b -> act("freeze_all", t -> {}));
        btn(x2, y, w, "admin.rpduel.s.prologue_all", b -> act("prologue", t -> t.putString("scope", "all")));
        btn(x3, y, w, "admin.rpduel.s.demo", b -> act("demo_duel", t -> {}));
        y += 30;
        // progress
        btn(x1, y, w, Component.translatable("admin.rpduel.s.shard_blue").withStyle(ChatFormatting.BLUE),
                b -> act("shard", t -> { t.putInt("t", 0); t.putInt("i", nextShard(0)); }));
        btn(x2, y, w, Component.translatable("admin.rpduel.s.shard_gray").withStyle(ChatFormatting.GRAY),
                b -> act("shard", t -> { t.putInt("t", 1); t.putInt("i", nextShard(1)); }));
        btn(x3, y, 62, Component.literal("+10").withStyle(ChatFormatting.BLUE), b -> act("points", t -> { t.putInt("t", 0); t.putInt("n", 10); }));
        btn(x3 + 66, y, 62, Component.literal("+10").withStyle(ChatFormatting.GRAY), b -> act("points", t -> { t.putInt("t", 1); t.putInt("n", 10); }));
        y += 24;
        btn(x1, y, w, Component.translatable("admin.rpduel.s.awake_blue").withStyle(ChatFormatting.BLUE), b -> act("awaken", t -> t.putInt("t", 0)));
        btn(x2, y, w, Component.translatable("admin.rpduel.s.awake_gray").withStyle(ChatFormatting.GRAY), b -> act("awaken", t -> t.putInt("t", 1)));
        btn(x3, y, w, "admin.rpduel.s.final_altar", b -> act("final_altar", t -> {}));
        y += 24;
        btn(x1, y, w, "admin.rpduel.s.final_here", b -> act("final_here", t -> {}));
        btn(x2, y, w, Component.translatable("admin.rpduel.s.ending_music").withStyle(ChatFormatting.GOLD), b -> act("ending_music", t -> {}));
        y += 30;
        btn(x1, y, w, Component.translatable("admin.rpduel.s.possess_blue").withStyle(ChatFormatting.LIGHT_PURPLE), b -> act("possess_char", t -> t.putInt("t", 0)));
        btn(x2, y, w, Component.translatable("admin.rpduel.s.possess_gray").withStyle(ChatFormatting.LIGHT_PURPLE), b -> act("possess_char", t -> t.putInt("t", 1)));
        btn(x3, y, w, "admin.rpduel.s.possess_stop", b -> act("possess_stop", t -> {}));
        y += 24;
        btn(x1, y, w, Component.translatable("admin.rpduel.s.vision").withStyle(ChatFormatting.RED), b -> act("vision", t -> {}));
        btn(x3, y, w, Component.translatable(confirmReset ? "admin.rpduel.s.reset_confirm" : "admin.rpduel.s.reset")
                .withStyle(ChatFormatting.RED), b -> {
            if (confirmReset) { confirmReset = false; act("reset", t -> {}); }
            else { confirmReset = true; rebuildWidgets(); }
        });
    }

    private int nextShard(int team) {
        int[] mask = data.getIntArray("mask");
        int m = mask.length == 2 ? mask[team] : 0;
        for (int i = 0; i < 5; i++) if ((m & (1 << i)) == 0) return i;
        return 0;
    }

    // ------------------------------------------------------------------ Narrator tab

    private void initNarrator(int cx) {
        textBox = new EditBox(this.font, cx - 196, 60, 392, 20, Component.translatable("admin.rpduel.n.box"));
        textBox.setMaxLength(256);
        textBox.setValue(draft);
        addRenderableWidget(textBox);
        String[] scopes = {"all", "blue", "gray"};
        String[] scopeKeys = {"admin.rpduel.n.all", "admin.rpduel.n.blue", "admin.rpduel.n.gray"};
        for (int i = 0; i < 3; i++) {
            String sc = scopes[i];
            Button b = btn(cx - 196 + i * 96, 86, 92, scopeKeys[i], x -> { narrScope = sc; draft = textBox.getValue(); rebuildWidgets(); });
            b.active = !narrScope.equals(sc);
        }
        btn(cx + 92, 86, 104, Component.translatable("admin.rpduel.n.send").withStyle(ChatFormatting.GOLD), b -> {
            String s = textBox.getValue();
            if (!s.isBlank()) {
                draft = "";
                act("narrate", t -> { t.putString("s", s); t.putString("scope", narrScope); });
            }
        });
        int y = 122;
        for (int i = 0; i < CHAPTERS.length; i++) {
            Object[] ch = CHAPTERS[i];
            int col = i % 3, row = i / 3;
            btn(cx - 196 + col * 132, y + row * 24, 128, Component.translatable("admin.rpduel.ch." + i),
                    b -> act("chapter", t -> { t.putString("key", (String) ch[0]); t.putInt("n", (Integer) ch[1]); t.putString("scope", narrScope); }));
        }
        btn(cx - 196, y + 3 * 24 + 4, 128, "admin.rpduel.s.prologue_all", b -> act("prologue", t -> t.putString("scope", narrScope)));
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int cx = this.width / 2;
        g.fill(0, 0, this.width, this.height, 0xC80B1118);
        ModernUI.card(g, cx - 206, 4, cx + 206, this.height - 30);
        ModernUI.center(g, this.title, cx, 9, ModernUI.TEAL);
        if (tab == 0) {
            int y = 52;
            int x0 = cx - 200;
            if (rows.isEmpty()) ModernUI.center(g, Component.translatable("admin.rpduel.p.empty"), cx, 70, ModernUI.MUTED);
            for (int i = page * PER_PAGE; i < Math.min(rows.size(), (page + 1) * PER_PAGE); i++) {
                Row r = rows.get(i);
                int color = r.team() == 0 ? 0xFF5B8CFF : r.team() == 1 ? 0xFFBDBDBD : 0xFFFFFFFF;
                String name = (r.op() ? "★ " : "") + r.name();
                if (this.font.width(name) > 80) name = this.font.plainSubstrByWidth(name, 76) + "..";
                ModernUI.round(g, x0 - 4, y - 1, cx + 201, y + 21, 3, 0x40FFFFFF & 0x22FFFFFF);
                ModernUI.text(g, Component.literal(name), x0, y + 6, color);
                y += 23;
            }
        } else if (tab == 1) {
            int[] score = data.getIntArray("score");
            int[] mask = data.getIntArray("mask");
            if (score.length == 2 && mask.length == 2) {
                Component line = Component.translatable("admin.rpduel.s.status",
                        Integer.bitCount(mask[0]), score[0], Integer.bitCount(mask[1]), score[1],
                        Component.translatable("admin.rpduel.phase." + data.getInt("phase")));
                ModernUI.center(g, line, cx, 44, ModernUI.GOLD);
            }
            g.drawCenteredString(this.font, Component.translatable("admin.rpduel.s.bases",
                    Component.translatable(data.getBoolean("base0") ? "gui.yes" : "gui.no"),
                    Component.translatable(data.getBoolean("base1") ? "gui.yes" : "gui.no")), cx, this.height - 44, ModernUI.MUTED);
        } else {
            ModernUI.text(g, Component.translatable("admin.rpduel.n.label"), cx - 196, 48, ModernUI.MUTED);
            ModernUI.text(g, Component.translatable("admin.rpduel.n.chapters"), cx - 196, 110, ModernUI.MUTED);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
