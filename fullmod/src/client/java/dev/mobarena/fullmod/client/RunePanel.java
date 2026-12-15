package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.HeroRoles;
import dev.mobarena.fullmod.match.RuneBook;
import dev.mobarena.fullmod.match.RuneBook.Path;
import dev.mobarena.fullmod.match.RuneBook.Rune;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dev.mobarena.fullmod.client.ClientRoster.flag;
import static dev.mobarena.fullmod.client.ClientRoster.number;
import static dev.mobarena.fullmod.client.ClientRoster.string;
import static dev.mobarena.fullmod.client.MatchScreen.diamond;

/** The same 768 × 460 editor is used in the court and after the last hero pick. */
final class RunePanel {
    private static final int GOLD = 0xffffdd97, IVORY = 0xfffff4de, MUTED = 0xffa0b5c9;
    private static final int TEAL = 0xff77f3da, BLUE = 0xff8ddcff;
    private static final int MAIN = 355, SECOND = 625;
    private static final String[] ROLES = {"持续输出", "追猎爆发", "技能压制", "生存防守", "团队支援"};
    private static final String[] DIGITS = {"一", "二", "三", "四"};
    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("mobarena", "textures/gui/match/runes.png");
    private static final Identifier SKY = Identifier.fromNamespaceAndPath("mobarena", "textures/gui/match/rune_sky.png");
    private static final List<String> LANES = List.of("top", "jungle", "mid", "bot", "support");
    private static final int GLOW = 0, RING = 1, CROWN = 2, SPARK = 3;

    private final String[] saved = new String[RuneBook.SLOTS];
    private final Map<String, String> shortStats = new HashMap<>();
    private String code = "", recommended = "", hero = "skeleton", lane = "bot", notice = "";
    private int defaultSlot, armedSlot = -1, ready, total;
    private long armedUntil, noticeUntil;
    private boolean locked, hub;
    private Font font;
    private List<MatchScreen.Region> actions;
    private double mx, my;
    private String title, detail;
    private int titleColor, preview;
    private float pulse;
    private int highlighted = -2;

    boolean locked() { return locked; }

    void update(JsonObject snapshot, boolean changed) {
        var data = ClientRoster.object(snapshot, "runes");
        hub = string(snapshot, "phase", "").equals("hub");
        if (changed || code.isEmpty()) {
            armedSlot = -1;
            code = "";
            hero = string(data, "hero", "skeleton");
            lane = primaryLane(hero);
            recommended = string(data, "recommended", RuneBook.recommend(hero, lane));
            notice = "";
        }
        locked = !hub && flag(data, "locked");
        // A reply to an earlier edit must not revert a newer selection.
        if (!hub) recommended = string(data, "recommended", recommended);
        if (code.isEmpty() || locked) {
            code = string(data, "code", "");
            highlighted = (int)number(data, "defaultSlot", -1);
        }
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
        if (hub) {
            String message = string(snapshot, "message", "");
            if (!message.isBlank()) notice(message);
        }
    }

    private void notice(String message) {
        notice = message;
        noticeUntil = System.nanoTime() + 2_600_000_000L;
    }

    private void edit(String next) {
        armedSlot = -1;
        if (locked || code.equals(next) || !RuneBook.valid(next)) return;
        code = next;
        highlighted = -2;
        if (!hub) MatchClient.send("rune_edit", code);
    }

    private void save(int slot) {
        if (locked || saved[slot].equals(code)) return;
        if (!saved[slot].isEmpty() && (armedSlot != slot || System.nanoTime() >= armedUntil)) {
            armedSlot = slot;
            armedUntil = System.nanoTime() + 3_000_000_000L;
            return;
        }
        armedSlot = -1;
        highlighted = slot;
        MatchClient.send(hub ? "hub_rune_save" : "rune_save", slot + code);
    }

    private void setDefault(int slot) {
        armedSlot = -1;
        MatchClient.send(hub ? "hub_rune_default" : "rune_default", Integer.toString(slot == defaultSlot ? -1 : slot));
    }

    // MatchScreen owns its header and the two line-ups. Paint this before the portraits.
    void backdrop(GuiGraphics g) {
        if (hub) tile(g, 0, 0, 768, 460, 0, 0, 768, 460, -1);
        else tile(g, 5, 55, 758, 349, 5, 55, 758, 349, -1);
        if (RuneBook.valid(code)) {
            mask(g, GLOW, MAIN, 208, 270, alpha(path(0).color(), 44));
            mask(g, GLOW, SECOND, 208, 257, alpha(path(5).color(), 42));
        }
    }

    void render(GuiGraphics g, Font font, double x, double y, List<MatchScreen.Region> actions) {
        this.font = font;
        this.actions = actions;
        mx = x;
        my = y;
        long now = System.nanoTime();
        if (now >= armedUntil) armedSlot = -1;
        pulse = (float)(.5 + .5 * Math.sin(now / 520_000_000.0));
        if (hub) backdrop(g);
        if (!RuneBook.valid(code)) {
            center(g, "正在同步符文页", 483, 215, GOLD);
            return;
        }
        int key = digit(code, 1);
        describe(path(0).keys().get(key), digit(code, 0) * 8 + key, path(0).color(), "当前基石");
        if (hub) court(g);
        tree(g, true);
        tree(g, false);
        shards(g);
        templates(g);
        footer(g);
        this.actions = null;
    }

    private Path path(int index) { return RuneBook.PATHS.get(digit(code, index)); }

    private void tree(GuiGraphics g, boolean primary) {
        int x = primary ? MAIN : SECOND;
        int selector = primary ? 0 : 5;
        int p = digit(code, selector);
        Path path = path(selector);
        int ink = path.color();
        title(g, (primary ? "主系  ·  " : "副系  ·  ") + path.name(), x, 68, ink, 1.34f, 104);
        for (int i = 0; i < RuneBook.PATHS.size(); i++) {
            int pick = i, cx = x + (i - 2) * 49;
            Path candidate = RuneBook.PATHS.get(i);
            boolean active = i == p, swap = i == digit(code, primary ? 5 : 0);
            boolean hot = over(cx - 23, 86, 46, 52);
            int accent = candidate.color(), size = active ? 29 : hot ? 26 : 23;
            if (active || hot) {
                mask(g, GLOW, cx, 105, 58, alpha(accent, active ? 137 : 87));
                mask(g, RING, cx, 105, size + 11, active ? accent : IVORY);
            }
            icon(g, 49 + i, cx - size / 2, 105 - size / 2, size, hot || active ? -1 : 0xff969fb2);
            center(g, candidate.name(), cx, 125, hot || active ? accent : MUTED);
            if (hot) explain(49 + i, candidate.name() + "  ·  " + ROLES[i], accent, swap
                    ? "点击交换主系与副系。只有主系提供基石效果。"
                    : primary ? "主系提供一枚基石及三枚小符文。每行从两枚符文中选择一枚。"
                    : "从不同行选择两枚副系符文。点击已选中的符文可将这一行换成未选行。");
            if (!active) link(cx - 23, 86, 46, 52, () -> edit(RuneBook.pick(code, selector, pick)));
        }
        int last = primary ? 387 : 266;
        g.fillGradient(x, 144, x + 1, last, alpha(ink, 90), alpha(ink, 183));
        mask(g, SPARK, x, last, 11, ink);
        if (primary) row(g, x, 182, 1, p * 8, path.keys(), ink);
        for (int r = 0; r < 3; r++) {
            row(g, x, primary ? 245 + r * 56 : 164 + r * 42, (primary ? 2 : 6) + r,
                    p * 8 + 2 + r * 2, path.rows().get(r), ink);
        }
    }

    private void row(GuiGraphics g, int x, int y, int index, int base, List<Rune> pair, int ink) {
        boolean key = index == 1, minor = index >= 6;
        int chosen = digit(code, index);
        int offset = key ? 46 : minor ? 38 : 39;
        int size = key ? 49 : minor ? 28 : 35;
        int half = key ? 30 : minor ? 20 : 26;
        int mid = minor && chosen == 0 ? 0xff52687e : ink;
        diamond(g, x, y, key ? 4 : 3, mid);
        diamond(g, x, y, 1, IVORY);
        for (int col = 0; col < 2; col++) {
            int sign = col == 0 ? -1 : 1;
            int center = x + offset * sign, value = minor ? col + 1 : col;
            int left = col == 0 ? x - 124 : x + 5;
            boolean active = chosen == value;
            boolean hot = over(left, y - half, 119, half * 2);
            var rune = pair.get(col);
            int branch = active ? ink : hot ? IVORY : 0xff586881;
            g.fill(Math.min(x, center), y, Math.max(x, center), y + 1, alpha(branch, active ? 225 : 135));
            if (active) {
                mask(g, SPARK, x + 10 * sign, y, 10, alpha(ink, 151 + (int)(pulse * 100)));
            }
            node(g, base + col, center, y, size, ink, active, hot, key);
            int tx = x + sign * (key ? 98 : 93);
            int accent = hot ? IVORY : active ? ink : 0xffc2cede;
            if (key) {
                center(g, "基石", tx, y - 12, active ? GOLD : MUTED);
                title(g, rune.name(), tx, y + 2, accent, 1.21f, 48);
            } else {
                title(g, rune.name(), tx, y - 11, accent, 1.1f, 51);
                title(g, compact(rune), tx, y + 3, active || hot ? IVORY : MUTED, 1f, 62);
            }
            if (hot) {
                String type = key ? "基石" : minor ? "副系" : "主系";
                String state = active ? minor && !locked ? "  ·  点击替换此行" : "  ·  已选" : "";
                describe(rune, base + col, ink, type + state);
            }
            if (!active || minor) link(left, y - half, 119, half * 2,
                    () -> edit(RuneBook.pick(code, index, active ? 0 : value)));
        }
    }

    private void shards(GuiGraphics g) {
        center(g, "属性碎片  ·  每行一枚", SECOND, 275, GOLD);
        for (int r = 0; r < 3; r++) {
            int index = 9 + r, cy = 306 + r * 35;
            for (int col = 0; col < 3; col++) {
                int pick = col, x = SECOND + (col - 1) * 82;
                int emblem = 40 + r * 3 + col;
                boolean active = digit(code, index) == col;
                boolean hot = over(x - 39, cy - 16, 78, 32);
                Rune rune = RuneBook.SHARDS.get(r).get(col);
                node(g, emblem, x - 20, cy, 23, GOLD, active, hot, false);
                center(g, rune.name(), x + 13, cy - 10, active ? GOLD : hot ? IVORY : MUTED);
                center(g, compact(rune), x + 13, cy + 2, active || hot ? IVORY : MUTED);
                if (hot) describe(rune, emblem, GOLD, "属性碎片" + (active ? "  ·  已选" : ""));
                if (!active) link(x - 39, cy - 16, 78, 32, () -> edit(RuneBook.pick(code, index, pick)));
            }
        }
    }

    private String compact(Rune rune) {
        return shortStats.computeIfAbsent(rune.id(), id -> {
            String shortText = rune.description().split("，", 2)[0].replace("攻击力", "攻击").replace("法术强度", "法强")
                    .replace("移动速度", "移速").replace("每秒回复 ", "+").replace(" 点生命", " 生命/秒")
                    .replace(" 点法力", " 法力/秒").replace("魔法抗性", "魔抗").replace("护甲穿透", "穿甲")
                    .replace("法术穿透", "法穿").replace("治疗和护盾强度", "治疗护盾")
                    .replace("技能急速", "急速").replace("攻击速度", "攻速").replace("最大生命", "生命");
            if (RuneBook.SHARDS.stream().anyMatch(row -> row.contains(rune)) && shortText.contains("+"))
                return shortText.substring(shortText.indexOf('+'));
            return shortText;
        });
    }

    private void node(GuiGraphics g, int emblem, int cx, int cy, int size, int ink,
                      boolean active, boolean hot, boolean key) {
        if (active || hot) {
            int tint = hot ? IVORY : ink;
            mask(g, GLOW, cx, cy, size * 2 + 9, alpha(tint, active ? 148 : 90));
            mask(g, key ? CROWN : RING, cx, cy, size * 14 / 10, tint);
            if (key && active) mask(g, SPARK, cx + size / 2, cy - size / 3, 19, alpha(GOLD, 142 + (int)(pulse * 112)));
        }
        int edge = active || hot ? size : size - 4;
        icon(g, emblem, cx - edge / 2, cy - edge / 2, edge, active || hot ? -1 : 0xff7888a0);
    }

    private static String primaryLane(String id) {
        var lanes = HeroRoles.lanes(id);
        return lanes.isEmpty() ? "bot" : lanes.getFirst();
    }

    private void browse(int step) {
        var heroes = ClientRoster.visibleHeroes();
        if (heroes.isEmpty()) return;
        hero = heroes.get(Math.floorMod(heroes.indexOf(hero) + step, heroes.size()));
        lane = primaryLane(hero);
        suggest();
    }

    private void suggest() {
        boolean following = code.equals(recommended);
        recommended = RuneBook.recommend(hero, lane);
        // Browsing heroes must never discard an edited page.
        if (following) edit(recommended);
        else notice("已更新英雄推荐，点击左侧的推荐页即可套用");
    }

    private void court(GuiGraphics g) {
        icon(g, 49 + digit(code, 0), 21, 13, 31);
        label(g, "水晶王城", 60, 16, GOLD);
        label(g, "个人配置", 60, 32, MUTED);
        title(g, "我的符文", 384, 18, IVORY, 1.75f, 164);
        for (int s : new int[]{-1,1}) {
            int a = 384 + s * 57, b = 384 + s * 140;
            g.fill(Math.min(a,b), 26, Math.max(a,b), 27, 0xff6c5838);
            diamond(g, a, 26, 2, GOLD);
        }
        String hint = System.nanoTime() < noticeUntil ? notice : "保存符文页后，点亮星标设为对局默认";
        title(g, hint, 629, 23, System.nanoTime() < noticeUntil ? TEAL : MUTED, 1f, 235);
        center(g, "英雄推荐预览", 112, 65, GOLD);
        var portrait = CostumePortrait.texture(ClientRoster.assetKey(hero));
        g.blit(RenderPipelines.GUI_TEXTURED, portrait, 88, 80, 0, 0, 49, 49, 192, 192, 192, 192);
        MatchArt.icon(g, "ring_gold", 88, 80, 49);
        for (int s : new int[]{-1,1}) {
            int x = 112 + s * 61;
            boolean hot = over(x - 20, 85, 40, 39);
            diamond(g, x, 104, 10, hot ? GOLD : 0xff796340);
            diamond(g, x, 104, 9, hot ? 0xff23405a : 0xff0b1727);
            for (int j = 0; j <= 4; j++) {
                int px = x + s * (2 - j);
                g.fill(px, 104 - j, px + 2, 105 - j, IVORY);
                g.fill(px, 104 + j, px + 2, 105 + j, IVORY);
            }
            link(x - 20, 85, 40, 39, () -> browse(s));
            if (hot) explain(49 + digit(recommended, 0), s < 0 ? "上一位英雄" : "下一位英雄", GOLD,
                    "查看不同英雄的推荐搭配。已修改的配置会保留，点击推荐页可套用新组合。");
        }
        title(g, ClientRoster.name(hero) + "  ·  " + HeroRoles.profession(hero), 112, 136, IVORY, 1.17f, 171);
        for (int i = 0; i < LANES.size(); i++) {
            String name = LANES.get(i);
            int x = 112 + (i - 2) * 37;
            boolean active = lane.equals(name), hot = over(x - 17, 151, 34, 39);
            if (active || hot) mask(g, GLOW, x, 166, 42, alpha(GOLD, 77));
            MatchArt.icon(g, name, x - 10, 153, 20);
            center(g, HeroRoles.laneName(name), x, 176, active ? GOLD : hot ? IVORY : MUTED);
            if (active) g.fill(x - 11, 188, x + 11, 189, GOLD);
            if (!active) link(x - 17, 151, 34, 39, () -> {
                lane = name;
                suggest();
            });
            if (hot) explain(49 + digit(recommended, 0), "预览分路  ·  " + HeroRoles.laneName(name), GOLD,
                    "英雄推荐会根据分路调整。正式对局中，星标模板优先于英雄推荐。");
        }
        boolean back = over(20, 414, 115, 33);
        button(g, 20, 414, 115, 33, "返回大厅", back, false);
        link(20, 414, 115, 33, () -> MatchClient.send("hub", "menu"));
    }

    private int selectedTemplate() {
        if (highlighted >= 0 && highlighted < saved.length && code.equals(saved[highlighted])) return highlighted;
        return code.equals(recommended) ? -1 : Arrays.asList(saved).indexOf(code);
    }

    private void templates(GuiGraphics g) {
        slot(g, -1, recommended, 216);
        label(g, "我的符文页", 22, 245, GOLD);
        String hint = "星标设为默认";
        label(g, hint, 204 - Math.round(font.width(hint) * captionScale(g)), 245, MUTED);
        for (int i = 0; i < saved.length; i++) slot(g, i, saved[i], 278 + 34 * i);
    }

    private void slot(GuiGraphics g, int slot, String stored, int cy) {
        boolean suggested = slot < 0;
        boolean filled = RuneBook.valid(stored);
        boolean matching = filled && stored.equals(code);
        boolean selected = matching && selectedTemplate() == slot;
        boolean starred = defaultSlot == slot;
        int h = suggested ? 36 : 32, y = cy - h / 2;
        int w = suggested ? 167 : 123;
        boolean hot = over(14, y, w, h);
        if (selected || hot) tile(g, 11, y, 199, h, 456, 544, 260, 48, selected ? 0x9861cbb5 : 0x5976ceff);
        if (filled) {
            int p = digit(stored, 0), k = digit(stored, 1), s = digit(stored, 5);
            icon(g, p * 8 + k, 22, cy - 12, 24);
            icon(g, 49 + s, 37, cy, 14);
            String name = RuneBook.PATHS.get(p).keys().get(k).name();
            label(g, suggested ? "推荐  ·  " + name : DIGITS[slot] + "  ·  " + name,
                    57, cy - 4, selected ? TEAL : IVORY);
            if (selected && suggested) MatchArt.icon(g, "ready", 156, cy - 9, 18);
            if (hot) {
                String names = RuneBook.chosen(stored).stream().map(Rune::name)
                        .collect(java.util.stream.Collectors.joining("  /  "));
                explain(p * 8 + k, (suggested ? "英雄推荐" : "符文页" + DIGITS[slot]) +
                        "  ·  " + RuneBook.PATHS.get(p).name() + " + " + RuneBook.PATHS.get(s).name(),
                        RuneBook.PATHS.get(p).color(), names);
            }
            if (!selected) link(14, y, w, h, () -> {
                edit(stored);
                highlighted = slot;
            });
        } else if (!suggested) {
            diamond(g, 34, cy, 6, 0xff496279);
            diamond(g, 34, cy, 5, 0xff0b1727);
            center(g, "+", 34, cy - 4, MUTED);
            label(g, DIGITS[slot] + "  ·  空白页", 57, cy - 4, MUTED);
            link(14, y, w, h, () -> save(slot));
        }
        if (!suggested) {
            boolean pending = slot == armedSlot;
            boolean saveHot = over(137, y, 43, h);
            int color = pending ? 0xffffaf82 : matching ? TEAL : GOLD;
            if (pending || saveHot) mask(g, GLOW, 158, cy, 42, alpha(color, 81));
            center(g, pending ? "确认" : matching ? "已存" : filled ? "覆盖" : "保存", 158, cy - 4, saveHot ? IVORY : color);
            if (!matching) {
                g.fill(146, cy + 8, 170, cy + 9, alpha(color, saveHot ? 239 : 103));
                link(137, y, 43, h, () -> save(slot));
            }
            if (saveHot || hot && !filled) explain(49 + digit(code, 0), "符文页" + DIGITS[slot], color,
                    matching ? "当前选择已保存在此页。" : filled ? "再次点击确认覆盖此页，下次对局仍可使用。"
                            : "保存当前配置。进入对局后，点击此页即可套用。");
        }
        if (filled) {
            boolean starHot = over(181, y, 32, h);
            if (starred) mask(g, GLOW, 197, cy, 34, alpha(GOLD, 84));
            icon(g, starred || starHot ? 54 : 55, 187, cy - 10, 20);
            if (!starred || !suggested) link(181, y, 32, h, () -> setDefault(slot));
            if (starHot) explain(54, "默认符文页", GOLD, starred && !suggested
                    ? "取消星标。以后每局默认使用英雄推荐，当前选择不变。"
                    : "以后每局自动载入" + (suggested ? "英雄推荐" : "符文页" + DIGITS[slot]) + "，当前选择不变。");
        }
    }

    private void footer(GuiGraphics g) {
        mask(g, GLOW, 168, 430, 54, alpha(titleColor, 84));
        icon(g, preview, 150, 412, 36);
        label(g, title, 194, 411, titleColor);
        var description = net.minecraft.network.chat.Component.literal(detail);
        float scale = captionScale(g);
        var lines = font.split(description, (int)(391 / scale));
        if (lines.size() > 2) {
            scale = 1;
            lines = font.split(description, 391);
        }
        g.pose().pushMatrix();
        g.pose().translate(194, 426);
        g.pose().scale(scale, scale);
        for (int i = 0; i < lines.size(); i++)
            g.drawString(font, lines.get(i), 0, i * 10, IVORY, false);
        g.pose().popMatrix();
        boolean hot = !locked && over(597, 411, 151, 38);
        if (hub) {
            int empty = Arrays.asList(saved).indexOf("");
            int target = selectedTemplate() >= 0 ? selectedTemplate() : Arrays.asList(saved).indexOf(code);
            String label = target >= 0 ? defaultSlot == target ? "取消默认" : "设为默认"
                    : empty >= 0 ? "保存到第" + DIGITS[empty] + "页" : "选择覆盖位置";
            button(g, 597, 411, 151, 38, label, hot, false);
            link(597, 411, 151, 38, () -> {
                if (target >= 0) setDefault(target);
                else if (empty >= 0) save(empty);
                else notice("请在左侧选择一页，点击覆盖并确认");
            });
        } else {
            button(g, 597, 411, 151, 38, (locked ? "已锁定" : "锁定符文") + "   " + ready + " / " + total, hot, locked);
            link(597, 411, 151, 38, () -> MatchClient.send("rune_lock", code));
        }
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String text, boolean hot, boolean disabled) {
        tile(g, x, y, w, h, 456, 480, 220, 52, disabled ? 0xff758f9f : hot ? -1 : 0xffdddfeb);
        title(g, text, x + w / 2, y + h / 2 - 5, disabled ? TEAL : hot ? IVORY : GOLD, 1.12f, w - 37);
        if (hot) mask(g, SPARK, x + w - 17, y + 4, 16, GOLD);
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
        label(g, text, x - Math.round(font.width(text) * captionScale(g) * .5f), y, color);
    }

    // The built-in Chinese glyphs are 16px tall. A fractional 1.5x screen
    // scale drops whole strokes at 720p. Enlarge text independently of hit regions.
    private static float captionScale(GuiGraphics g) {
        float scale = Math.abs(g.pose().m00()) * Minecraft.getInstance().getWindow().getGuiScale();
        return Math.clamp(2f / scale, 1f, 1.32f);
    }

    private void label(GuiGraphics g, String text, int x, int y, int color) {
        float scale = captionScale(g);
        g.pose().pushMatrix();
        g.pose().translate(x, y - 4 * (scale - 1));
        g.pose().scale(scale, scale);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popMatrix();
    }

    private void title(GuiGraphics g, String text, int x, int y, int color, float scale, int limit) {
        int width = Math.max(1, font.width(text));
        float fitted = Math.min(Math.max(scale, captionScale(g)), (float)limit / width);
        g.pose().pushMatrix();
        g.pose().translate(x - width * fitted * .5f, y - 4 * Math.max(0, fitted - scale));
        g.pose().scale(fitted, fitted);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popMatrix();
    }

    private static int digit(String code, int index) { return code.charAt(index) - '0'; }
    private static int alpha(int ink, int a) { return ink & 0xffffff | a << 24; }

    private static void tile(GuiGraphics g, int x, int y, int w, int h,
                             int u, int v, int tw, int th, int tint) {
        g.blit(RenderPipelines.GUI_TEXTURED, SKY, x, y, u * 2, v * 2, w, h, tw * 2, th * 2, 1536, 1280, tint);
    }

    private static void mask(GuiGraphics g, int shape, int cx, int cy, int size, int tint) {
        tile(g, cx - size / 2, cy - size / 2, size, size, shape * 112, 480, 112, 112, tint);
    }

    static void pathIcon(GuiGraphics g, int index, int x, int y, int size) {
        if (index >= 0 && index < RuneBook.PATHS.size()) icon(g, 49 + index, x, y, size);
    }

    static void keystone(GuiGraphics g, int pathIndex, int keyIndex, int x, int y, int size) {
        if (pathIndex >= 0 && pathIndex < RuneBook.PATHS.size() && (keyIndex == 0 || keyIndex == 1))
            icon(g, 8 * pathIndex + keyIndex, x, y, size);
    }

    private static void icon(GuiGraphics g, int index, int x, int y, int size) {
        icon(g, index, x, y, size, -1);
    }

    // Prefiltered atlas bands keep the fine strokes readable at lower GUI scales.
    private static void icon(GuiGraphics g, int index, int x, int y, int size, int tint) {
        float pixels = size * Math.abs(g.pose().m00()) * Minecraft.getInstance().getWindow().getGuiScale();
        int tile = pixels <= 22 ? 16 : pixels <= 42 ? 32 : pixels <= 88 ? 64 : 128;
        int band = switch (tile) { case 16 -> 1216; case 32 -> 1152; case 64 -> 896; default -> 0; };
        int columns = 1024 / tile;
        int u = index % columns * tile, v = band + index / columns * tile;
        g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x, y, u, v, size, size, tile, tile, 1024, 1280, tint);
    }
}
