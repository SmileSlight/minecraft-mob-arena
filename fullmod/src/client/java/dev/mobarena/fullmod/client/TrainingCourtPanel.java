package dev.mobarena.fullmod.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** Top-right training court quick-teleport and killable-minion spawner panel. */
public final class TrainingCourtPanel {
    private static final int MARGIN = 6, HEADER = 45, PAD = 4;
    private static final int HEADER_W = 246, OPEN_W = 246;
    private static final int BTN_W = 117, BTN_H = 18, BTN_GAP = 4;
    private static final int GOLD = 0xffffd992, MINT = 0xff81efda, CORAL = 0xffff9682, AMBER = 0xffffc66d, TEXT = 0xffd8e8eb, MUTED = 0xff8da6b1;
    private static boolean expanded;
    private static long flashUntil;
    private static String lastAction = "";

    private record Spot(String id, String label, int accent) {}
    private static final List<Spot> SPOTS = List.of(
            new Spot("spawn", "中心原点", GOLD),
            new Spot("jade", "青玉靶", 0xff7cf0c6),
            new Spot("slow", "缓行巡逻靶", 0xff88e878),
            new Spot("mid", "匀速巡逻靶", 0xff74ece5),
            new Spot("fast", "疾行巡逻靶", 0xffffb664),
            new Spot("tide", "碧潮靶", 0xff62d4ff),
            new Spot("amethyst", "紫晶靶", 0xffcf94ff),
            new Spot("gold", "赤金靶", 0xffffcf66),
            new Spot("nw", "北西三靶", TEXT),
            new Spot("ne", "北东三靶", TEXT),
            new Spot("sw", "南西三靶", TEXT),
            new Spot("se", "南东三靶", TEXT)
    );

    private TrainingCourtPanel() {}

    private static int openHeight() {
        int rows = (SPOTS.size() + 1) / 2;
        return HEADER + PAD + rows * (BTN_H + BTN_GAP) + PAD;
    }

    record Layout(int screenW, float scale, boolean open) {
        int width() { return open ? OPEN_W : HEADER_W; }
        int height() { return open ? openHeight() : HEADER; }
        int left() { return screenW - MARGIN - Math.round(width() * scale); }
        int localX(double x) { return (int) Math.floor((x - left()) / scale); }
        int localY(double y) { return (int) Math.floor((y - MARGIN) / scale); }
        boolean contains(double x, double y) {
            int l = left();
            return x >= l && y >= MARGIN && x < l + width() * scale && y < MARGIN + height() * scale;
        }
    }

    private static boolean eligible(Minecraft mc) {
        return !MatchClient.playing() && mc.player != null && mc.player.isAlive()
                && !mc.player.isSpectator() && SkeletonGuide.inCourt();
    }

    static Layout hud() {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || mc.getOverlay() != null || !eligible(mc)) return null;
        var win = mc.getWindow();
        int w = win.getGuiScaledWidth(), h = win.getGuiScaledHeight();
        float scale = Math.min(1.05f, Math.min(w / 460f, h / 300f));
        return new Layout(w, scale, expanded && MobaCamera.active());
    }

    public static int rightInset(int width, int height) {
        var box = hud();
        return box == null ? 0 : Math.round(box.width() * box.scale()) + MARGIN * 2;
    }

    static void clear() {
        expanded = false;
        flashUntil = 0;
        lastAction = "";
    }

    static boolean collapse() {
        if (!expanded) return false;
        expanded = false;
        return true;
    }

    static boolean contains(double x, double y) {
        if (!MobaCamera.active()) return false;
        var box = hud();
        return box != null && box.contains(x, y);
    }

    // Row 1 (v in [3..21]): [3..73] 演武传送, [76..144] 刷小兵×5, [147..193] 清理, [196..243] 回大厅
    // Row 2 (v in [24..42]): [3..80] +友方白板, [83..161] +敌方近战, [164..243] +敌方远程
    private static int headerZone(int u, int v) {
        if (v >= 3 && v < 21) {
            if (u >= 3 && u < 73) return 0;
            if (u >= 76 && u < 144) return 1;
            if (u >= 147 && u < 193) return 2;
            if (u >= 196 && u < 243) return 3;
            return -1;
        }
        if (v >= 24 && v < 42) {
            if (u >= 3 && u < 80) return 4;
            if (u >= 83 && u < 161) return 5;
            if (u >= 164 && u < 243) return 6;
            return -1;
        }
        return -1;
    }

    private static int spotAt(int u, int v) {
        if (v < HEADER + PAD) return -1;
        int relY = v - (HEADER + PAD);
        int row = relY / (BTN_H + BTN_GAP);
        if (relY % (BTN_H + BTN_GAP) >= BTN_H) return -1;
        int col = u >= PAD && u < PAD + BTN_W ? 0
                : u >= PAD + BTN_W + BTN_GAP && u < PAD + BTN_W * 2 + BTN_GAP ? 1 : -1;
        if (col < 0) return -1;
        int idx = row * 2 + col;
        return idx >= 0 && idx < SPOTS.size() ? idx : -1;
    }

    static boolean click(double x, double y, int button) {
        var box = hud();
        if (box == null || !box.contains(x, y)) return false;
        if (!CombatPanels.cursorAvailable()) return true;
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            if (SkeletonClient.previewSlot() != 0) SkeletonClient.cancelSkillDrag();
            else collapse();
            return true;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return true;
        int u = box.localX(x), v = box.localY(y);
        int hz = headerZone(u, v);
        if (hz == 0) {
            expanded = !expanded;
            if (expanded) {
                TrainingHeroPanel.collapse();
                CombatPanels.collapseSheet();
            }
            return true;
        }
        if (hz == 1) {
            SkeletonClient.interrupt();
            MatchClient.send("train_minions", "spawn");
            lastAction = "minions";
            flashUntil = System.nanoTime() + 700_000_000L;
            return true;
        }
        if (hz == 2) {
            MatchClient.send("train_minions", "clear");
            lastAction = "clear";
            flashUntil = System.nanoTime() + 700_000_000L;
            return true;
        }
        if (hz == 3) {
            SkeletonClient.interrupt();
            collapse();
            TrainingHeroPanel.collapse();
            MatchClient.send("hub", "home");
            return true;
        }
        if (hz >= 4 && hz <= 6) {
            SkeletonClient.interrupt();
            String mode = switch (hz) {
                case 4 -> "ally";
                case 5 -> "enemy_melee";
                default -> "enemy_ranged";
            };
            MatchClient.send("train_bot", mode);
            lastAction = mode;
            flashUntil = System.nanoTime() + 700_000_000L;
            return true;
        }
        if (box.open()) {
            int idx = spotAt(u, v);
            if (idx >= 0) {
                SkeletonClient.interrupt();
                MatchClient.send("train_tp", SPOTS.get(idx).id());
                lastAction = SPOTS.get(idx).id();
                flashUntil = System.nanoTime() + 700_000_000L;
                expanded = false;
                return true;
            }
        }
        return true;
    }

    static void draw(GuiGraphics g, Minecraft mc) {
        var box = hud();
        if (box == null) return;
        if (!MobaCamera.active()) collapse();
        var win = mc.getWindow();
        boolean mouse = CombatPanels.cursorAvailable();
        double mx = mouse ? mc.mouseHandler.xpos() * g.guiWidth() / Math.max(1, win.getScreenWidth()) : -1;
        double my = mouse ? mc.mouseHandler.ypos() * g.guiHeight() / Math.max(1, win.getScreenHeight()) : -1;
        int u = box.localX(mx), v = box.localY(my);
        boolean inside = box.contains(mx, my);
        int hz = inside ? headerZone(u, v) : -1;
        var font = mc.font;
        long now = System.nanoTime();

        g.nextStratum();
        g.pose().pushMatrix();
        g.pose().translate(box.left(), MARGIN);
        g.pose().scale(box.scale(), box.scale());

        int w = box.width(), h = box.height();
        g.fill(0, 0, w, h, 0xf409131e);
        g.fillGradient(1, 1, w - 1, HEADER - 1, 0xff162e3c, 0xff0c1d29);
        g.renderOutline(0, 0, w, h, inside ? GOLD : 0xff8d7650);

        // Row 1 — Button 0: Teleport dropdown
        g.fill(3, 3, 73, 21, hz == 0 || box.open() ? 0xff275662 : 0xff142c39);
        g.renderOutline(3, 3, 70, 18, box.open() ? MINT : hz == 0 ? GOLD : 0xff496670);
        CombatHud.centerFit(g, font, box.open() ? "演武传送 ▲" : "演武传送 ▼", 38, 8, 66);

        // Row 1 — Button 1: Spawn 5 killable minions
        g.fill(76, 3, 144, 21, hz == 1 ? 0xff4e2929 : 0xff2f1a1d);
        g.renderOutline(76, 3, 68, 18, hz == 1 ? CORAL : 0xff8b4f48);
        CombatHud.centerFit(g, font, "刷小兵×5", 110, 8, 64);

        // Row 1 — Button 2: Unified clear (clears summoned minions + allied & enemy blank heroes)
        g.fill(147, 3, 193, 21, hz == 2 ? 0xff28424c : 0xff13242e);
        g.renderOutline(147, 3, 46, 18, hz == 2 ? GOLD : 0xff455b65);
        CombatHud.centerFit(g, font, "清理", 170, 8, 42);

        // Row 1 — Button 3: Return to Hub lobby
        g.fill(196, 3, 243, 21, hz == 3 ? 0xff5a4622 : 0xff362a16);
        g.renderOutline(196, 3, 47, 18, hz == 3 ? 0xffffefbb : GOLD);
        CombatHud.centerFit(g, font, "回大厅", 219, 8, 43);

        // Row 2 — Button 4: Spawn Blank Allied Character
        g.fill(3, 24, 80, 42, hz == 4 ? 0xff1e4d48 : 0xff112c2b);
        g.renderOutline(3, 24, 77, 18, hz == 4 ? MINT : 0xff3e7b73);
        CombatHud.centerFit(g, font, "+友方白板", 41, 29, 73);

        // Row 2 — Button 5: Spawn Blank Enemy Melee Character
        g.fill(83, 24, 161, 42, hz == 5 ? 0xff522629 : 0xff31171a);
        g.renderOutline(83, 24, 78, 18, hz == 5 ? CORAL : 0xff924a4a);
        CombatHud.centerFit(g, font, "+敌方近战", 122, 29, 74);

        // Row 2 — Button 6: Spawn Blank Enemy Ranged Character
        g.fill(164, 24, 243, 42, hz == 6 ? 0xff4f3a1d : 0xff2f2313);
        g.renderOutline(164, 24, 79, 18, hz == 6 ? AMBER : 0xff8e6b3a);
        CombatHud.centerFit(g, font, "+敌方远程", 203, 29, 75);

        if (now < flashUntil) {
            int barColor = lastAction.startsWith("enemy_ranged") ? AMBER
                    : (lastAction.equals("minions") || lastAction.startsWith("enemy")) ? CORAL : MINT;
            g.fill(1, HEADER - 2, w - 1, HEADER - 1, barColor);
        }

        if (box.open()) {
            int hoverIdx = inside ? spotAt(u, v) : -1;
            for (int i = 0; i < SPOTS.size(); i++) {
                Spot spot = SPOTS.get(i);
                int col = i % 2, row = i / 2;
                int bx = PAD + col * (BTN_W + BTN_GAP);
                int by = HEADER + PAD + row * (BTN_H + BTN_GAP);
                boolean over = i == hoverIdx;
                g.fillGradient(bx, by, bx + BTN_W, by + BTN_H,
                        over ? 0xff265866 : 0xff142834, 0xff0b1822);
                g.renderOutline(bx, by, BTN_W, BTN_H, over ? GOLD : 0xff3b5863);
                g.fill(bx + 2, by + 3, bx + 4, by + BTN_H - 3, spot.accent());
                CombatHud.centerFit(g, font, spot.label(), bx + BTN_W / 2 + 2, by + 5, BTN_W - 10);
            }
        }
        g.pose().popMatrix();
    }
}
