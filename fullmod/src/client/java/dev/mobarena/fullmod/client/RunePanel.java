package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.HeroRoles;
import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.RuneBook;
import dev.mobarena.fullmod.match.RuneBook.Path;
import dev.mobarena.fullmod.match.RuneBook.Rune;
import dev.mobarena.fullmod.match.SummonerBook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;

import static dev.mobarena.fullmod.client.ClientRoster.flag;
import static dev.mobarena.fullmod.client.ClientRoster.number;
import static dev.mobarena.fullmod.client.ClientRoster.string;
import static dev.mobarena.fullmod.client.MatchScreen.diamond;

/** The same 768 × 460 editor is used in the court and after the last hero pick. */
final class RunePanel {
    private static final int GOLD = 0xffffdd97, IVORY = 0xfffff4de, MUTED = 0xffa0b5c9;
    private static final int TEAL = 0xff77f3da;
    private static final int MAIN = 355, SECOND = 625;
    private static final String[] ROLES = {"持续输出", "追猎爆发", "技能压制", "生存防守", "节奏与经济"};
    private static final String[] DIGITS = {"一", "二", "三", "四"};
    private static final Identifier SKY = Identifier.fromNamespaceAndPath("mobarena", "textures/gui/match/rune_sky.png");
    private static final List<String> LANES = List.of("top", "jungle", "mid", "bot", "support");
    private static final int GLOW = 0, RING = 1, CROWN = 2, SPARK = 3;

    private final String[] saved = new String[RuneBook.SLOTS];
    private final SummonerDraft spells = new SummonerDraft();
    private boolean templatesOpen, cosmic;
    private MatchItems.Item previewSpell;
    private String code = "", recommended = "", hero = "skeleton", lane = "bot", notice = "";
    private int defaultSlot, armedSlot = -1, ready, total;
    private long armedUntil, noticeUntil;
    private boolean locked, hub;
    private Font font;
    private List<MatchScreen.Region> actions;
    private double mx, my;
    private String title, detail, cachedDetail;
    private List<Component> lines = List.of();
    private float cachedScale, textScale;
    private int titleColor, preview;
    private float pulse;
    private int highlighted = -2;

    boolean locked() { return locked; }

    /** Keep the 768 × 460 artwork at whole physical pixels when space permits. */
    static float layoutScale(int width, int height, float guiScale) {
        float fit = Math.min((width - 8f) / 768, (height - 8f) / 460);
        return fit * guiScale < 2 ? fit : Math.min(4, (float)Math.floor(fit * guiScale)) / guiScale;
    }

    void update(JsonObject snapshot, boolean changed) {
        var data = ClientRoster.object(snapshot, "runes");
        hub = string(snapshot, "phase", "").equals("hub");
        if (changed || code.isEmpty()) {
            armedSlot = -1;
            code = "";
            templatesOpen = false;
            hero = string(data, "hero", "skeleton");
            lane = primaryLane(hero);
            recommended = string(data, "recommended", RuneBook.recommend(hero, lane));
            notice = "";
        }
        locked = !hub && flag(data, "locked");
        if (!hub) spells.update(data, changed, locked);
        // A reply to an earlier edit must not revert a newer selection.
        if (!hub) recommended = string(data, "recommended", recommended);
        if (code.isEmpty() || locked) {
            code = string(data, "code", "");
            highlighted = (int)number(data, "defaultSlot", -1);
        }
        if (!RuneBook.valid(code)) code = recommended;
        cosmic = RuneBook.chosen(code).stream().anyMatch(rune -> rune.id().equals("cosmic"));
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
        cosmic = RuneBook.chosen(code).stream().anyMatch(rune -> rune.id().equals("cosmic"));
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
        describe(path(0).keys().get(key), RuneAtlas.key(digit(code, 0), key), path(0).color(), "当前基石");
        if (hub) court(g);
        tree(g, true);
        tree(g, false);
        shards(g);
        if (!hub) spells(g);
        if (hub || templatesOpen) templates(g);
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
            icon(g, RuneAtlas.path(i), cx - size / 2, 105 - size / 2, size, hot || active ? -1 : 0xffadb7c8);
            center(g, candidate.name(), cx, 125, hot || active ? accent : MUTED);
            if (hot) explain(RuneAtlas.path(i), candidate.name() + "  ·  " + ROLES[i], accent, swap
                    ? "点击交换主系与副系。只有主系提供基石效果。"
                    : primary ? "主系提供一枚基石及三枚小符文。每行选择一枚。"
                    : "从不同行选择两枚副系符文。点击已选中的符文可将这一行换成未选行。");
            if (!active) link(cx - 23, 86, 46, 52, () -> edit(RuneBook.pick(code, selector, pick)));
        }
        if (primary) row(g, x, 173, 1, path.keys(), ink);
        for (int r = 0; r < 3; r++) {
            row(g, x, primary ? 236 + r * 57 : 156 + r * 43,
                    (primary ? 2 : 6) + r, path.rows().get(r), ink);
        }
    }

    /** Each slot owns its full column including the caption. Some paths have four choices. */
    private void row(GuiGraphics g, int x, int y, int index, List<Rune> choices, int ink) {
        boolean key = index == 1, minor = index >= 6;
        int chosen = digit(code, index);
        int cell = 252 / choices.size();
        int size = key ? 38 : minor ? 22 : 31;
        int top = y - (key ? 29 : minor ? 14 : 19);
        int height = key ? 69 : minor ? 42 : 55;
        int textY = y + (key ? 25 : minor ? 15 : 20);
        int line = minor && chosen == 0 ? 0xff64798a : ink;
        g.fill(x - 113, y, x + 114, y + 1, alpha(line, 45));
        for (int col = 0; col < choices.size(); col++) {
            int left = x - 126 + col * cell, center = left + cell / 2;
            int value = minor ? col + 1 : col;
            boolean active = chosen == value, hot = over(left, top, cell, height);
            var rune = choices.get(col);
            int emblem = RuneAtlas.icon(rune.id());
            node(g, emblem, center, y, size, ink, active, hot, key);
            int accent = hot ? IVORY : active ? ink : 0xffc2cede;
            String label = rune.id().equals("hexflash") ? "海克斯闪现" : rune.name();
            title(g, label, center, textY, accent, key ? 1.22f : 1, cell - 3);
            if (hot) {
                String scope = key ? "基石" : minor ? "副系" : "主系";
                String state = active ? minor && !locked ? "  ·  点击替换此行" : "  ·  已选" : "";
                describe(rune, emblem, ink, scope + state);
            }
            if (!active || minor) link(left, top, cell, height,
                    () -> edit(RuneBook.pick(code, index, active ? 0 : value)));
        }
    }

    private void shards(GuiGraphics g) {
        title(g, "属性碎片", SECOND, 275, GOLD, 1.08f, 81);
        for (int r = 0; r < RuneBook.SHARDS.size(); r++) {
            int index = 9 + r, cy = 305 + r * 35;
            for (int col = 0; col < 3; col++) {
                int pick = col, x = SECOND + (col - 1) * 82;
                Rune rune = RuneBook.SHARDS.get(r).get(col);
                int emblem = RuneAtlas.icon(rune.id());
                boolean active = digit(code, index) == col;
                boolean hot = over(x - 39, cy - 16, 78, 32);
                node(g, emblem, x - 20, cy, 23, GOLD, active, hot, false);
                title(g, rune.name(), x + 13, cy - 10, active ? GOLD : hot ? IVORY : MUTED, 1, 41);
                title(g, compact(rune), x + 13, cy + 2, active || hot ? IVORY : MUTED, 1, 44);
                if (hot) describe(rune, emblem, GOLD, "属性碎片" + (active ? "  ·  已选" : ""));
                if (!active) link(x - 39, cy - 16, 78, 32, () -> edit(RuneBook.pick(code, index, pick)));
            }
        }
    }

    private static String compact(Rune rune) {
        return switch (rune.id()) {
            case "adaptive1", "adaptive2" -> "+9";
            case "attack_speed" -> "+10%";
            case "haste" -> "+8";
            case "move_speed" -> "+2.5%";
            case "scaling2", "scaling3" -> "10~180";
            case "health" -> "+65";
            case "tenacity" -> "+15%";
            default -> "";
        };
    }

    private void node(GuiGraphics g, int emblem, int cx, int cy, int size, int ink,
                      boolean active, boolean hot, boolean key) {
        if (active || hot) {
            int tint = hot ? IVORY : ink;
            mask(g, GLOW, cx, cy, size * 2 + 9, alpha(tint, active ? 148 : 90));
            mask(g, key ? CROWN : RING, cx, cy, size * 14 / 10, tint);
            if (key && active) mask(g, SPARK, cx + size / 2, cy - size / 3, 19, alpha(GOLD, 142 + (int)(pulse * 112)));
        }
        int edge = active || hot ? size : size - 2;
        icon(g, emblem, cx - edge / 2, cy - edge / 2, edge, active || hot ? -1 : 0xffa2acbd);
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
        icon(g, RuneAtlas.path(digit(code, 0)), 21, 13, 31);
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
            if (hot) explain(RuneAtlas.path(digit(recommended, 0)), s < 0 ? "上一位英雄" : "下一位英雄", GOLD,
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
            if (hot) explain(RuneAtlas.path(digit(recommended, 0)), "预览分路  ·  " + HeroRoles.laneName(name), GOLD,
                    "英雄推荐会根据分路调整。正式对局中，星标模板优先于英雄推荐。");
        }
        boolean back = over(20, 414, 115, 33);
        button(g, 20, 414, 115, 33, "返回大厅", back, false);
        link(20, 414, 115, 33, () -> MatchClient.send("hub", "menu"));
    }

    boolean focusSpell(int index) {
        if (locked || hub || !spells.ready() || index < 0 || index > 1) return false;
        templatesOpen = false;
        armedSlot = -1;
        spells.focus(index);
        return true;
    }

    private void submitSpells(String pair) {
        if (!pair.isBlank()) MatchClient.send("spells", pair);
    }

    private void spellPreview(MatchItems.Item item, String action) {
        String seconds = item.cooldownSeconds() + " 秒";
        if (cosmic) seconds += " → " + Math.round(item.cooldownSeconds() * 100 / 1.18) / 100.0 + " 秒";
        title = item.name() + "  ·  " + (item.id().equals("smite") ? "充能 " : "冷却 ") + seconds + action;
        titleColor = GOLD;
        detail = item.description();
        previewSpell = item;
    }

    private void spells(GuiGraphics g) {
        if (!spells.ready()) {
            center(g, "正在同步召唤师技能", 112, 208, GOLD);
            return;
        }
        for (int slot = 0; slot < 2; slot++) {
            int i = slot, x = slot == 0 ? 14 : 127;
            var item = MatchItems.find(spells.id(i));
            boolean active = !templatesOpen && spells.slot() == i && !locked;
            boolean hot = over(x, 196, 83, 36);
            int color = active ? GOLD : hot ? IVORY : 0xff536b81;
            g.fillGradient(x, 196, x + 83, 232, active ? 0xff473523 : 0xff193246, 0xff091320);
            g.renderOutline(x, 196, 83, 36, color);
            MatchItemArt.icon(g, item, x + 4, 200, 28);
            title(g, item.name(), x + 57, 210, active ? GOLD : IVORY, 1, 47);
            keycap(g, i, x + 1, 217, active);
            if (hot) spellPreview(item, locked ? "" : "  ·  点击更换");
            link(x, 196, 83, 36, () -> focusSpell(i));
        }
        boolean swapHot = over(97, 196, 30, 36);
        for (int s : new int[] {-1, 1}) {
            int y = 214 - s * 4, tint = swapHot ? IVORY : locked ? MUTED : GOLD;
            g.fill(104, y, 121, y + 2, tint);
            for (int j = 1; j < 5; j++) {
                int x = 112 + s * (8 - j);
                g.fill(x, y - s * j, x + 1, y + 2 - s * j, tint);
            }
        }
        if (swapHot && !locked) {
            explain(RuneAtlas.path(digit(code, 0)), swapLabel(), GOLD, "交换当前两枚召唤师技能的快捷键。");
        }
        link(97, 196, 30, 36, () -> submitSpells(spells.swap()));
        for (boolean pages : new boolean[] {false, true}) {
            int x = pages ? 113 : 14;
            boolean active = pages == templatesOpen, hot = over(x, 236, 97, 21);
            if (active || hot) g.fill(x, 236, x + 97, 257, active ? 0xff183744 : 0xff15273a);
            if (active) g.fill(x, 256, x + 97, 257, TEAL);
            title(g, pages ? "符文页" : "召唤师技能", x + 48, 242, active ? TEAL : hot ? IVORY : MUTED, 1, 89);
            if (!active) actions.add(new MatchScreen.Region(x, 236, 97, 21, () -> {
                templatesOpen = pages;
                armedSlot = -1;
            }));
        }
        if (templatesOpen) return;
        for (int index = 0; index < SummonerBook.IDS.size(); index++) {
            var id = SummonerBook.IDS.get(index);
            var item = MatchItems.find(id);
            int cx = 46 + index % 3 * 66, y = 261 + index / 3 * 46;
            int slot = spells.position(id);
            boolean hot = over(cx - 32, y, 64, 45);
            int tint = slot >= 0 ? GOLD : hot ? IVORY : 0xff627b8d;
            if (hot || slot >= 0) mask(g, GLOW, cx, y + 14, 53, alpha(tint, 105));
            MatchItemArt.icon(g, item, cx - 12, y + 2, 25);
            g.renderOutline(cx - 13, y + 1, 27, 27, tint);
            if (slot >= 0) keycap(g, slot, cx - 22, y + 15, slot == spells.slot());
            else if (spells.recommended(id)) mask(g, SPARK, cx + 15, y + 4, 12, TEAL);
            title(g, item.name(), cx, y + 31, slot >= 0 ? GOLD : hot ? IVORY : 0xffc2cede, 1, 60);
            if (hot) {
                String hint = locked ? "" : slot == spells.slot() ? "已选择"
                        : slot >= 0 ? swapLabel() : "装备到 " + CombatPreferences.summonerLabel(spells.slot());
                spellPreview(item, (spells.recommended(id) ? "  ·  推荐" : "") + (hint.isEmpty() ? "" : "  ·  " + hint));
            }
            link(cx - 32, y, 64, 45, () -> submitSpells(spells.choose(id)));
        }
    }

    private static String swapLabel() {
        return "交换 " + CombatPreferences.summonerLabel(0) + " 与 " + CombatPreferences.summonerLabel(1);
    }

    private void keycap(GuiGraphics g, int slot, int x, int y, boolean active) {
        g.fill(x, y, x + 14, y + 14, 0xff09131f);
        g.renderOutline(x, y, 14, 14, active ? GOLD : 0xff577483);
        title(g, CombatPreferences.summonerLabel(slot), x + 7, y + 3, active ? GOLD : IVORY, 1, 11);
    }

    private int selectedTemplate() {
        if (highlighted >= 0 && highlighted < saved.length && code.equals(saved[highlighted])) return highlighted;
        return code.equals(recommended) ? -1 : Arrays.asList(saved).indexOf(code);
    }

    private void templates(GuiGraphics g) {
        if (!hub) {
            slot(g, -1, recommended, 274);
            for (int i = 0; i < saved.length; i++) slot(g, i, saved[i], 302 + 27 * i);
            return;
        }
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
        int h = !hub ? 26 : suggested ? 36 : 32, y = cy - h / 2;
        int w = suggested ? 167 : 123;
        boolean hot = over(14, y, w, h);
        if (selected || hot) tile(g, 11, y, 199, h, 456, 544, 260, 48, selected ? 0x9861cbb5 : 0x5976ceff);
        if (filled) {
            int p = digit(stored, 0), k = digit(stored, 1), s = digit(stored, 5);
            int size = hub ? 24 : 21;
            icon(g, RuneAtlas.key(p, k), 22, cy - size / 2, size);
            icon(g, RuneAtlas.path(s), 37, cy, size / 2);
            String name = RuneBook.PATHS.get(p).keys().get(k).name();
            int space = suggested ? 99 : 78;
            title(g, suggested ? "推荐  ·  " + name : DIGITS[slot] + "  ·  " + name,
                    55 + space / 2, cy - 4, selected ? TEAL : IVORY, 1, space);
            if (selected && suggested) MatchArt.icon(g, "ready", 156, cy - 9, 18);
            if (hot) {
                String names = RuneBook.chosen(stored).stream().map(Rune::name)
                        .collect(java.util.stream.Collectors.joining("  /  "));
                explain(RuneAtlas.key(p, k), (suggested ? "英雄推荐" : "符文页" + DIGITS[slot]) +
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
            if (saveHot || hot && !filled) explain(RuneAtlas.path(digit(code, 0)), "符文页" + DIGITS[slot], color,
                    matching ? "当前选择已保存在此页。" : filled ? "再次点击确认覆盖此页，下次对局仍可使用。"
                            : "保存当前配置。进入对局后，点击此页即可套用。");
        }
        if (filled) {
            boolean starHot = over(181, y, 32, h);
            if (starred) mask(g, GLOW, 197, cy, 34, alpha(GOLD, 84));
            icon(g, RuneAtlas.star(starred || starHot), 187, cy - 10, 20);
            if (!starred || !suggested) link(181, y, 32, h, () -> setDefault(slot));
            if (starHot) explain(RuneAtlas.star(true), "默认符文页", GOLD, starred && !suggested
                    ? "取消星标。以后每局默认使用英雄推荐，当前选择不变。"
                    : "以后每局自动载入" + (suggested ? "英雄推荐" : "符文页" + DIGITS[slot]) + "，当前选择不变。");
        }
    }

    /** Chinese text can wrap between glyphs. Keep number ranges, decimal points and % together. */
    static final class Caption {
        private static boolean number(char c) {
            return Character.isDigit(c) || ".+%～–".indexOf(c) >= 0;
        }

        static List<String> split(String text, int width, BiFunction<String, Integer, String> fit) {
            var lines = new ArrayList<String>(3);
            while (!text.isBlank()) {
                int limit = Math.max(1, fit.apply(text, width).length());
                int end = limit;
                while (end > 0 && end < text.length()
                        && ("。，、！？）".indexOf(text.charAt(end)) >= 0
                            || number(text.charAt(end)) && number(text.charAt(end - 1)))) end--;
                if (end == 0) end = limit;
                lines.add(text.substring(0, end).stripTrailing());
                text = text.substring(end).stripLeading();
            }
            return lines;
        }
    }

    private void footer(GuiGraphics g) {
        mask(g, GLOW, 168, 430, 54, alpha(titleColor, 84));
        if (previewSpell != null) {
            MatchItemArt.icon(g, previewSpell, 151, 413, 34);
            g.renderOutline(150, 412, 36, 36, GOLD);
        } else icon(g, preview, 150, 412, 36);
        float scale = captionScale(g);
        if (!detail.equals(cachedDetail) || scale != cachedScale) {
            cachedScale = scale;
            cachedDetail = detail;
            textScale = scale;
            var wrapped = Caption.split(detail, (int)(391 / textScale), font::plainSubstrByWidth);
            while (wrapped.size() > 3 && textScale > .8f) {
                textScale -= .05f;
                wrapped = Caption.split(detail, (int)(391 / textScale), font::plainSubstrByWidth);
            }
            lines = wrapped.stream().map(line -> SkeletonGuide.colored(line, IVORY)).toList();
        }
        int titleWidth = Math.min(391, Math.round(font.width(title) * scale));
        title(g, title, 194 + titleWidth / 2, lines.size() > 2 ? 408 : 411, titleColor, 1f, 391);
        g.pose().pushMatrix();
        g.pose().translate(194, lines.size() > 2 ? 420 : 426);
        g.pose().scale(textScale, textScale);
        for (int i = 0; i < lines.size(); i++)
            g.drawString(font, lines.get(i), 0, i * (lines.size() > 2 ? 9 : 10), IVORY, false);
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
            boolean waiting = !spells.ready();
            String caption = waiting ? "同步中" : (locked ? "已锁定" : "锁定配置") + "   " + ready + " / " + total;
            button(g, 597, 411, 151, 38, caption, hot && !waiting, locked || waiting);
            if (!waiting) link(597, 411, 151, 38, () -> MatchClient.send("rune_lock", code));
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
        previewSpell = null;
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
    static float captionScale(GuiGraphics g) {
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
        icon(g, RuneAtlas.path(index), x, y, size);
    }

    static void keystone(GuiGraphics g, int pathIndex, int keyIndex, int x, int y, int size) {
        icon(g, RuneAtlas.key(pathIndex, keyIndex), x, y, size);
    }

    private static void icon(GuiGraphics g, int index, int x, int y, int size) {
        icon(g, index, x, y, size, -1);
    }

    private static void icon(GuiGraphics g, int index, int x, int y, int size, int tint) {
        RuneAtlas.draw(g, index, x, y, size, tint);
    }
}
