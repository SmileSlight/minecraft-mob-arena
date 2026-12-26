package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.match.HeroRoles;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/** An in-place roster for the training court. The current hero always comes from the server. */
public final class TrainingHeroPanel {
    private static final int POS = 6, HEADER = 26, GRID = 50, CELL_W = 56, CELL_H = 42;
    private static final int COLS = 4, ROWS = 3, PER_PAGE = COLS * ROWS, FOOT = GRID + ROWS * CELL_H;
    private static final int GOLD = 0xffffd992, MINT = 0xff81efda, TEXT = 0xffd8e8eb, MUTED = 0xff8da6b1;
    private static final List<String> LANES = List.of("", "top", "jungle", "mid", "bot", "support");
    private static final Map<String, Identifier> PORTRAITS = new HashMap<>();
    private static boolean expanded;
    private static int filter, page;
    private static List<String> roster = List.of(), filtered = List.of();
    private static String pending = "";
    private static long deadline, flashUntil;

    private TrainingHeroPanel() {}

    record Layout(float scale, boolean open) {
        int width() { return open ? 232 : 136; }
        int height() { return open ? 200 : HEADER; }
        int bottom() { return POS + (int)Math.ceil(height() * scale); }
        int right() { return POS + (int)Math.ceil(width() * scale); }
        int local(double p) { return (int)Math.floor((p - POS) / scale); }
        boolean contains(double x, double y) {
            return x >= POS && y >= POS && x < POS + width() * scale && y < POS + height() * scale;
        }
    }

    static Layout bounds(int w, int h, boolean open) {
        float scale = open ? Math.min(w * .46f / 232, h * .62f / 200) : Math.min(w / 422f, h / 290f);
        return new Layout(Math.min(1.1f, scale), open);
    }

    private static boolean eligible(Minecraft mc) {
        return !MatchClient.playing() && mc.player != null && mc.player.isAlive()
                && !mc.player.isSpectator() && SkeletonGuide.inCourt();
    }

    static Layout hud() {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || mc.getOverlay() != null || !eligible(mc)) return null;
        var window = mc.getWindow();
        return bounds(window.getGuiScaledWidth(), window.getGuiScaledHeight(), expanded && MobaCamera.active());
    }

    /** The native selector draws over the HUD, so reserve its full width even with a screen open. */
    public static int meterInset(int width, int height) {
        Layout box = Minecraft.getInstance().screen instanceof NativeMenu ? bounds(width, height, true) : hud();
        return box == null ? 0 : box.right() + POS;
    }

    static void clear() {
        expanded = false;
        pending = "";
        flashUntil = 0;
        roster = filtered = List.of();
        PORTRAITS.clear();
        TrainingCourtPanel.clear();
    }

    static boolean contains(double x, double y) {
        if (x < POS || y < POS || !MobaCamera.active()) return false;
        var box = hud();
        return box != null && box.contains(x, y);
    }

    static boolean collapse() {
        if (!expanded) return false;
        expanded = false;
        return true;
    }

    static void open(Minecraft mc) {
        if (!eligible(mc)) return;
        SkeletonClient.interrupt();
        CombatPanels.collapseSheet();
        TrainingCourtPanel.collapse();
        expanded = true;
        applyFilter(0);
        if (!MobaCamera.active()) mc.setScreen(new NativeMenu());
    }

    static List<String> filter(List<String> ids, int index) {
        if (index == 0) return ids;
        String lane = LANES.get(index);
        return ids.stream().filter(hero -> HeroRoles.lanes(hero).contains(lane)).toList();
    }

    private static void applyFilter(int index) {
        filter = index;
        roster = ClientRoster.visibleHeroes();
        filtered = filter(roster, index);
        page = Math.max(0, filtered.indexOf(SkeletonClient.hero())) / PER_PAGE;
    }

    static int tile(int x, int y, int page, int count) {
        if (x < 4 || y < GRID || x >= 4 + COLS * CELL_W || y >= FOOT
                || (x - 4) % CELL_W >= CELL_W - 2 || (y - GRID) % CELL_H >= CELL_H - 2) return -1;
        int index = page * PER_PAGE + (y - GRID) / CELL_H * COLS + (x - 4) / CELL_W;
        return index < count ? index : -1;
    }

    private static int laneAt(int x, int y) {
        return y >= 28 && y < 46 && x >= 5 && x < 227 && (x - 5) % 37 < 36 ? (x - 5) / 37 : -1;
    }

    private static int turnAt(int x, int y) {
        if (y < FOOT + 2 || y >= FOOT + 21) return 0;
        if (x >= 5 && x < 67) return -1;
        return x >= 165 && x < 227 ? 1 : 0;
    }

    private static void turn(int delta) {
        page = Math.clamp(page + delta, 0, ClientRoster.pageCount(filtered.size(), PER_PAGE) - 1);
    }

    static boolean scroll(Minecraft mc, double vertical) {
        if (!expanded || !CombatPanels.cursorAvailable() || !Double.isFinite(vertical) || vertical == 0) return false;
        var win = mc.getWindow();
        if (!contains(mc.mouseHandler.xpos() * win.getGuiScaledWidth() / Math.max(1, win.getScreenWidth()),
                mc.mouseHandler.ypos() * win.getGuiScaledHeight() / Math.max(1, win.getScreenHeight()))) return false;
        turn(vertical < 0 ? 1 : -1);
        return true;
    }

    static boolean click(double x, double y, int button) {
        if (!contains(x, y)) return false;
        if (CombatPanels.cursorAvailable()) click(hud(), x, y, button);
        return true;
    }

    private static void click(Layout box, double x, double y, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            if (SkeletonClient.previewSlot() != 0) SkeletonClient.cancelSkillDrag();
            else collapse();
            return;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return;
        int u = box.local(x), v = box.local(y);
        if (!box.open()) { open(Minecraft.getInstance()); return; }
        if (v < HEADER) { collapse(); return; }
        int next = laneAt(u, v);
        if (next >= 0) { applyFilter(next); return; }
        int delta = turnAt(u, v);
        if (delta != 0) { turn(delta); return; }
        int i = tile(u, v, page, filtered.size());
        if (i < 0 || !pending.isEmpty()) return;
        String id = filtered.get(i);
        if (id.equals(SkeletonClient.hero())) return;
        SkeletonClient.interrupt();
        pending = id;
        deadline = System.nanoTime() + 2_000_000_000L;
        MatchClient.send("train", id);
        collapse();
    }

    static void draw(GuiGraphics g, Minecraft mc) {
        var box = hud();
        if (box == null) return;
        if (!MobaCamera.active()) collapse();
        var win = mc.getWindow();
        boolean mouse = CombatPanels.cursorAvailable();
        render(g, mc, box, mouse ? mc.mouseHandler.xpos() * g.guiWidth() / Math.max(1, win.getScreenWidth()) : -1,
                mouse ? mc.mouseHandler.ypos() * g.guiHeight() / Math.max(1, win.getScreenHeight()) : -1);
    }

    private static void render(GuiGraphics g, Minecraft mc, Layout box, double x, double y) {
        String current = SkeletonClient.hero();
        long now = System.nanoTime();
        if (!pending.isEmpty()) {
            if (current.equals(pending)) { pending = ""; flashUntil = now + 1_200_000_000L; }
            else if (now >= deadline) pending = "";
        }
        if (box.open() && roster != ClientRoster.visibleHeroes()) applyFilter(filter);
        int u = box.local(x), v = box.local(y), w = box.width();
        boolean hover = box.contains(x, y) && v < HEADER;
        var font = mc.font;
        g.nextStratum();
        g.pose().pushMatrix();
        g.pose().translate(POS, POS);
        g.pose().scale(box.scale(), box.scale());
        g.fill(0, 0, w, box.height(), 0xf509131e);
        g.fillGradient(1, 1, w - 1, HEADER - 1, hover ? 0xff295963 : 0xff1a3846, 0xff0c202e);
        g.renderOutline(0, 0, w, box.height(), hover ? GOLD : 0xff8d7650);
        if (!current.isEmpty()) portrait(g, mc, current, 4, 3, 20, "ring_gold");
        else MatchArt.icon(g, "pick", 4, 3, 20);
        g.drawString(font, pending.isEmpty() ? (current.isEmpty() ? "选择英雄" : "切换英雄") : "切换中", 28, 9, GOLD, false);
        if (box.open() || !MobaCamera.active()) {
            String hint = box.open() ? "原地切换  ·  " + filtered.size() + " 位" : "8 号徽记";
            g.drawString(font, hint, w - font.width(hint) - (box.open() ? 23 : 8), 9, TEXT, false);
        }
        if (box.open() || MobaCamera.active()) {
            String heroLabel = current.isEmpty() ? "未选定" : ClientRoster.name(current);
            CombatHud.centerFit(g, font, heroLabel, box.open() ? 100 : 91, 9, box.open() ? 62 : 50);
            int d = box.open() ? -1 : 1;
            for (int t = 0; t < 4; t++) {
                int cy = 12 + d * (t - 1);
                g.fill(w - 16 + t, cy, w - 14 + t, cy + 2, GOLD);
                g.fill(w - 10 - t, cy, w - 8 - t, cy + 2, GOLD);
            }
        }
        if (now < flashUntil) g.fill(1, HEADER - 2, w - 1, HEADER - 1, MINT);
        if (box.open()) grid(g, mc, current, u, v);
        g.pose().popMatrix();
    }

    private static void grid(GuiGraphics g, Minecraft mc, String current, int x, int y) {
        var font = mc.font;
        for (int i = 0; i < LANES.size(); i++) {
            int left = 5 + i * 37;
            boolean selected = i == filter, over = i == laneAt(x, y);
            g.fill(left, 28, left + 36, 46, selected ? 0xff1a4851 : over ? 0xff1c3744 : 0xff101f2c);
            if (selected) g.fill(left, 45, left + 36, 46, MINT);
            if (i != 0) MatchArt.icon(g, LANES.get(i), left + 1, 30, 14);
            g.drawCenteredString(font, i == 0 ? "全部" : HeroRoles.laneName(LANES.get(i)),
                    left + (i == 0 ? 18 : 25), 33, selected ? MINT : over ? GOLD : TEXT);
        }
        int hovered = tile(x, y, page, filtered.size());
        for (int i = 0; i < PER_PAGE; i++) {
            int index = page * PER_PAGE + i;
            if (index >= filtered.size()) break;
            String id = filtered.get(index);
            int left = 4 + i % COLS * CELL_W, top = GRID + i / COLS * CELL_H;
            boolean selected = id.equals(current), over = index == hovered;
            g.fillGradient(left, top, left + CELL_W - 2, top + CELL_H - 2,
                    selected ? 0xff564227 : over ? 0xff245765 : 0xff172d3a, 0xff0b1a25);
            if (selected || over) g.renderOutline(left, top, CELL_W - 2, CELL_H - 2, selected ? GOLD : MINT);
            portrait(g, mc, id, left + 14, top + 1, 26, selected ? "ring_gold" : over ? "ring_blue" : "ring_idle");
            CombatHud.centerFit(g, font, ClientRoster.name(id), left + 27, top + 29, CELL_W - 5);
        }
        int pages = ClientRoster.pageCount(filtered.size(), PER_PAGE);
        g.drawCenteredString(font, (page + 1) + "  /  " + pages, 116, FOOT + 7, GOLD);
        for (int delta = -1; delta <= 1; delta += 2) {
            int left = delta < 0 ? 5 : 165;
            boolean enabled = page + delta >= 0 && page + delta < pages;
            g.fill(left, FOOT + 2, left + 62, FOOT + 21, enabled && turnAt(x, y) == delta ? 0xff27505a : 0xff132430);
            g.drawCenteredString(font, delta < 0 ? "< 上一页" : "下一页 >", left + 31, FOOT + 7, enabled ? TEXT : MUTED);
        }
    }

    private static void portrait(GuiGraphics g, Minecraft mc, String id, int x, int y, int size, String ring) {
        var texture = PORTRAITS.computeIfAbsent(id, key -> {
            var main = CostumePortrait.texture(ClientRoster.assetKey(key));
            return mc.getResourceManager().getResource(main).isPresent() ? main : CostumePortrait.texture(ClientRoster.artHero(key));
        });
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 0, size, size, 192, 192, 192, 192);
        MatchArt.icon(g, ring, x, y, size);
    }

    /** The badge can open the same panel when the native camera owns the cursor. */
    private static final class NativeMenu extends Screen {
        NativeMenu() { super(Component.literal("训练场切换英雄")); }
        @Override public boolean isPauseScreen() { return false; }
        @Override public void tick() { if (!eligible(minecraft)) onClose(); }
        @Override public void onClose() { collapse(); super.onClose(); }
        @Override public void renderBackground(GuiGraphics g, int x, int y, float partial) {}
        @Override public void render(GuiGraphics g, int x, int y, float partial) {
            TrainingHeroPanel.render(g, minecraft, bounds(width, height, true), x, y);
        }
        @Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
            var box = bounds(width, height, true);
            if (box.contains(e.x(), e.y())) click(box, e.x(), e.y(), e.button());
            else collapse();
            if (!expanded) onClose();
            return true;
        }
        @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
            if (dy != 0) turn(dy < 0 ? 1 : -1);
            return true;
        }
    }
}
