package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.RuneBook;
import dev.mobarena.fullmod.match.RuneBook.Path;
import dev.mobarena.fullmod.match.RuneBook.Rune;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.Arrays;
import java.util.List;

import static dev.mobarena.fullmod.client.ClientRoster.flag;
import static dev.mobarena.fullmod.client.ClientRoster.number;
import static dev.mobarena.fullmod.client.ClientRoster.string;
import static dev.mobarena.fullmod.client.MatchScreen.diamond;
import static dev.mobarena.fullmod.client.MatchScreen.plate;

/** Final, simultaneous stage of the draft. The active page is private to its owner. */
final class RunePanel {
    private static final int GOLD = 0xffedcf8d, IVORY = 0xfff8efde, MUTED = 0xffa6b8cb;
    private static final int LINE = 0xff314757, INK = 0xff081320, TEAL = 0xff71edcf, BLUE = 0xff7bd7ff;
    private static final int PANEL = 260, MAIN = 224, SECOND = 494;
    private static final String[] ROLES = {"持续输出", "追猎爆发", "技能压制", "生存防守", "团队支援"};
    private static final String[] DIGITS = {"一", "二", "三", "四"};
    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("mobarena", "textures/gui/match/runes.png");

    private final String[] saved = new String[RuneBook.SLOTS];
    private String code = "", recommended = "";
    private int defaultSlot, armedSlot = -1, ready, total;
    private long armedUntil;
    private boolean locked;
    private Font font;
    private List<MatchScreen.Region> actions;
    private double mx, my;
    private String title, detail;
    private int titleColor, preview;

    boolean locked() { return locked; }

    void update(JsonObject snapshot, boolean changed) {
        var data = ClientRoster.object(snapshot, "runes");
        if (changed) {
            armedSlot = -1;
            code = "";
        }
        locked = flag(data, "locked");
        recommended = string(data, "recommended", "");
        // Ordinary room updates may still carry an earlier edit. Only a lock supersedes local input.
        if (code.isEmpty() || locked) code = string(data, "code", "");
        if (!RuneBook.valid(code)) code = recommended;
        defaultSlot = (int)number(data, "defaultSlot", -1);
        ready = (int)number(data, "ready", 0);
        total = (int)number(data, "total", 1);
        Arrays.fill(saved, "");
        if (data.has("templates") && data.get("templates").isJsonArray()) {
            var templates = data.getAsJsonArray("templates");
            for (int i = 0; i < Math.min(saved.length, templates.size()); i++) {
                var raw = templates.get(i);
                if (raw.isJsonPrimitive() && RuneBook.valid(raw.getAsString())) saved[i] = raw.getAsString();
            }
        }
    }

    private void edit(String next) {
        armedSlot = -1;
        if (locked || code.equals(next) || !RuneBook.valid(next)) return;
        code = next;
        MatchClient.send("rune_edit", code);
    }

    private void save(int slot) {
        if (locked) return;
        if (!saved[slot].isEmpty() && (armedSlot != slot || System.nanoTime() >= armedUntil)) {
            armedSlot = slot;
            armedUntil = System.nanoTime() + 3_000_000_000L;
            return;
        }
        armedSlot = -1;
        MatchClient.send("rune_save", slot + code);
    }

    private void setDefault(int slot) {
        armedSlot = -1;
        MatchClient.send("rune_default", Integer.toString(slot == defaultSlot ? -1 : slot));
    }

    void render(GuiGraphics g, Font font, double x, double y, List<MatchScreen.Region> actions) {
        this.font = font;
        this.actions = actions;
        mx = x;
        my = y;
        if (!RuneBook.valid(code)) {
            center(g, "正在同步符文页", 483, 215, GOLD);
            return;
        }
        if (System.nanoTime() >= armedUntil) armedSlot = -1;
        int path = digit(code, 0), key = digit(code, 1);
        Path main = RuneBook.PATHS.get(path);
        describe(main.keys().get(key), path * 8 + key, main.color(), "当前基石");
        column(g, MAIN, true);
        column(g, SECOND, false);
        templates(g);
        footer(g);
        this.actions = null;
    }

    private void column(GuiGraphics g, int x, boolean primary) {
        int selector = primary ? 0 : 5;
        int pathIndex = digit(code, selector);
        Path path = RuneBook.PATHS.get(pathIndex);
        int ink = path.color();
        plate(g, x, 65, PANEL, 330, tint(ink, 15), INK, LINE);
        g.fill(x + 7, 65, x + PANEL - 7, 66, ink);
        diamond(g, x + 15, 81, 3, ink);
        label(g, (primary ? "主系  ·  " : "副系  ·  ") + path.name(), x + 26, 77, ink);
        String hint = primary ? "基石与三枚符文" : "任选两行";
        label(g, hint, x + PANEL - 13 - font.width(hint), 77, MUTED);

        for (int i = 0; i < RuneBook.PATHS.size(); i++) {
            int pick = i;
            Path candidate = RuneBook.PATHS.get(i);
            int tile = x + 7 + i * 49;
            boolean active = i == pathIndex;
            boolean swap = i == digit(code, primary ? 5 : 0);
            boolean hot = over(tile, 92, 48, 52);
            int accent = candidate.color();
            if (active || hot) {
                g.fillGradient(tile, 92, tile + 48, 143, INK, tint(accent, active ? 31 : 16));
                g.fill(tile, 142, tile + 48, 143, accent);
            }
            icon(g, 49 + i, tile + 8, 94, 32);
            center(g, candidate.name(), tile + 24, 129, hot || active ? accent : MUTED);
            if (hot) explain(49 + i, candidate.name() + "  ·  " + ROLES[i], accent, swap
                    ? "点击交换主系与副系。只有主系提供基石效果。"
                    : primary ? "主系提供一枚基石及三枚小符文。每行从两枚符文中选择一枚。"
                    : "副系提供两枚小符文。点击已选中的符文可将该行换成未选行。");
            if (!active) link(tile, 92, 48, 52, () -> edit(RuneBook.pick(code, selector, pick)));
        }

        if (primary) {
            for (int col = 0; col < 2; col++) {
                choice(g, x + 8 + col * 124, 151, 120, 62, path.keys().get(col), pathIndex * 8 + col,
                        ink, 1, col, true);
            }
            g.fill(x + 15, 220, x + PANEL - 15, 221, LINE);
            diamond(g, x + PANEL / 2, 220, 2, ink);
        }
        for (int row = 0; row < 3; row++) {
            int top = primary ? 228 + row * 55 : 151 + row * 41;
            for (int col = 0; col < 2; col++) {
                choice(g, x + 8 + col * 124, top, 120, primary ? 50 : 37, path.rows().get(row).get(col),
                        pathIndex * 8 + 2 + 2 * row + col, ink,
                        (primary ? 2 : 6) + row, primary ? col : col + 1, false);
            }
        }
        if (!primary) {
            label(g, "属性碎片", x + 12, 278, GOLD);
            g.fill(x + 63, 282, x + PANEL - 72, 283, LINE);
            label(g, "每行选一枚", x + PANEL - 60, 278, MUTED);
            for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++) {
                choice(g, x + 8 + col * 82, 295 + row * 32, 79, 29, RuneBook.SHARDS.get(row).get(col),
                        40 + row * 3 + col, GOLD, 9 + row, col, false);
            }
        }
    }

    private void choice(GuiGraphics g, int x, int y, int w, int h, Rune rune, int emblem, int ink,
                        int index, int value, boolean key) {
        boolean active = digit(code, index) == value;
        boolean secondary = index >= 6 && index < 9;
        boolean shard = index >= 9;
        boolean hot = over(x, y, w, h);
        int edge = hot ? IVORY : active ? ink : LINE;
        plate(g, x, y, w, h, active ? tint(ink, 30) : hot ? tint(ink, 19) : 0xff122336,
                active ? tint(ink, 11) : INK, edge);
        int size = key ? 46 : shard ? 23 : h > 40 ? 38 : 30;
        int left = x + (shard ? 5 : 8);
        icon(g, emblem, left, y + (h - size) / 2, size);
        int tx = left + size + (shard ? 5 : 8);
        if (key) label(g, "基石", tx, y + 16, active ? ink : MUTED);
        label(g, rune.name(), tx, y + (h - font.lineHeight) / 2 + (key ? 8 : 0),
                hot ? IVORY : active ? ink : MUTED);
        if (active) {
            diamond(g, x + w - 11, y + h / 2, 3, ink);
            diamond(g, x + w - 11, y + h / 2, 1, IVORY);
        }
        if (hot) {
            String type = key ? "基石" : shard ? "属性碎片" : secondary ? "副系" : "主系";
            describe(rune, emblem, ink, type + (active ? secondary && !locked ? "  ·  点击替换此行" : "  ·  已选" : ""));
        }
        if (!active || secondary) link(x, y, w, h, () -> edit(RuneBook.pick(code, index, active ? 0 : value)));
    }

    private void templates(GuiGraphics g) {
        slot(g, -1, recommended, 199);
        label(g, "我的符文页", 21, 243, GOLD);
        String hint = "星标设为默认";
        label(g, hint, 206 - font.width(hint), 243, MUTED);
        for (int i = 0; i < saved.length; i++) slot(g, i, saved[i], 260 + 34 * i);
    }

    private void slot(GuiGraphics g, int slot, String stored, int y) {
        boolean suggested = slot < 0;
        boolean filled = RuneBook.valid(stored);
        boolean selected = filled && stored.equals(code);
        boolean starred = defaultSlot == slot;
        int w = suggested ? 167 : 123, h = suggested ? 35 : 31;
        boolean hot = over(14, y, w, h);
        plate(g, 14, y, w, h, selected ? 0xff24475b : hot ? 0xff1a374e : 0xff132637,
                INK, selected ? TEAL : hot ? BLUE : LINE);
        int center = y + h / 2;
        if (filled) {
            int p = digit(stored, 0), k = digit(stored, 1), s = digit(stored, 5);
            icon(g, p * 8 + k, 20, center - 12, 24);
            icon(g, 49 + s, 35, center, 14);
            String name = RuneBook.PATHS.get(p).keys().get(k).name();
            label(g, suggested ? "推荐  ·  " + name : DIGITS[slot] + "  ·  " + name,
                    54, center - 4, selected ? TEAL : IVORY);
            if (selected) MatchArt.icon(g, "ready", 14 + w - 22, center - 8, 16);
            if (hot) {
                String names = RuneBook.chosen(stored).stream().map(Rune::name)
                        .collect(java.util.stream.Collectors.joining("  /  "));
                explain(p * 8 + k, (suggested ? "英雄推荐" : "符文页" + DIGITS[slot]) +
                        "  ·  " + RuneBook.PATHS.get(p).name() + " + " + RuneBook.PATHS.get(s).name(),
                        RuneBook.PATHS.get(p).color(), names);
            }
            if (!selected) link(14, y, w, h, () -> edit(stored));
        } else if (!suggested) {
            label(g, DIGITS[slot] + "  ·  空白符文页", 26, center - 4, MUTED);
        }
        if (!suggested) {
            boolean pending = slot == armedSlot;
            boolean saveHot = over(139, y, 42, h);
            int color = pending ? 0xffffaf82 : selected ? MUTED : GOLD;
            plate(g, 139, y, 42, h, pending ? 0xff6c392d : saveHot ? 0xff264b5d : 0xff193144, INK,
                    saveHot ? IVORY : pending ? color : LINE);
            center(g, pending ? "确认" : selected ? "已存" : filled ? "覆盖" : "保存", 160, center - 4, color);
            if (!selected) link(139, y, 42, h, () -> save(slot));
            if (saveHot) explain(49 + digit(code, 0), "符文页" + DIGITS[slot], color,
                    selected ? "当前选择已保存在此页。" : filled ? "再次点击确认覆盖此页，下次对局仍可使用。"
                            : "保存当前配置。下次对局点击此页可立即使用。");
        }
        if (filled) {
            boolean starHot = over(182, y, 31, h);
            icon(g, starred || starHot ? 54 : 55, 185, center - 12, 24);
            if (!starred || !suggested) link(182, y, 31, h, () -> setDefault(slot));
            if (starHot) explain(54, "默认符文页", GOLD, starred && !suggested
                    ? "取消星标。以后每局默认使用英雄推荐，当前对局不变。"
                    : "以后每局自动载入" + (suggested ? "英雄推荐" : "符文页" + DIGITS[slot]) + "，当前对局不变。");
        }
    }

    private void footer(GuiGraphics g) {
        icon(g, preview, 148, 411, 38);
        label(g, title, 193, 412, titleColor);
        int y = 427;
        for (var line : SkeletonGuide.wrapText(detail, 393, font::width)) {
            label(g, line, 193, y, IVORY);
            y += 12;
        }
        boolean hot = !locked && over(600, 413, 144, 33);
        plate(g, 600, 413, 144, 33, locked ? 0xff1c3445 : hot ? 0xff36849e : 0xff205b75, 0xff0d3049,
                locked ? LINE : hot ? IVORY : GOLD);
        center(g, (locked ? "已锁定" : "锁定符文") + "   " + ready + " / " + total, 672, 425, locked ? TEAL : GOLD);
        link(600, 413, 144, 33, () -> MatchClient.send("rune_lock", code));
    }

    private void link(int x, int y, int w, int h, Runnable task) {
        if (!locked) actions.add(new MatchScreen.Region(x, y, w, h, task));
    }

    private void describe(Rune rune, int icon, int color, String category) {
        explain(icon, rune.name() + "  ·  " + category, color, rune.description());
    }

    private void explain(int icon, String label, int color, String description) {
        preview = icon;
        title = label;
        detail = description;
        titleColor = color;
    }

    private boolean over(int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void center(GuiGraphics g, String text, int x, int y, int color) {
        label(g, text, x - font.width(text) / 2, y, color);
    }

    private void label(GuiGraphics g, String text, int x, int y, int color) {
        g.drawString(font, text, x, y, color, false);
    }

    private static int digit(String code, int index) { return code.charAt(index) - '0'; }

    private static int tint(int rgb, int percent) {
        int mixed = 0xff000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int base = INK >>> shift & 255, target = rgb >>> shift & 255;
            mixed |= (base + (target - base) * percent / 100) << shift;
        }
        return mixed;
    }

    static void pathIcon(GuiGraphics g, int index, int x, int y, int size) {
        if (index >= 0 && index < RuneBook.PATHS.size()) icon(g, 49 + index, x, y, size);
    }

    static void keystone(GuiGraphics g, int pathIndex, int keyIndex, int x, int y, int size) {
        if (pathIndex >= 0 && pathIndex < RuneBook.PATHS.size() && (keyIndex == 0 || keyIndex == 1))
            icon(g, 8 * pathIndex + keyIndex, x, y, size);
    }

    // Prefiltered atlas bands keep the fine strokes readable at lower GUI scales.
    private static void icon(GuiGraphics g, int index, int x, int y, int size) {
        float pixels = size * Math.abs(g.pose().m00()) * Minecraft.getInstance().getWindow().getGuiScale();
        int tile = pixels <= 22 ? 16 : pixels <= 42 ? 32 : pixels <= 88 ? 64 : 128;
        int band = switch (tile) { case 16 -> 1216; case 32 -> 1152; case 64 -> 896; default -> 0; };
        int columns = 1024 / tile;
        int u = index % columns * tile, v = band + index / columns * tile;
        g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x, y, u, v, size, size, tile, tile, 1024, 1280);
    }
}
