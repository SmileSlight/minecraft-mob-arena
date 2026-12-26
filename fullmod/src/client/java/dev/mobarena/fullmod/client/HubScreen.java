package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.HeroRoles;
import dev.mobarena.fullmod.match.HubCatalog;
import dev.mobarena.fullmod.match.HubCatalog.Frame;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static dev.mobarena.fullmod.client.ClientRoster.flag;
import static dev.mobarena.fullmod.client.ClientRoster.number;
import static dev.mobarena.fullmod.client.ClientRoster.object;
import static dev.mobarena.fullmod.client.ClientRoster.string;

/** The hub never changes local ownership. Purchases and equipment resolve in a fresh server view. */
public final class HubScreen extends Screen {
    private static final int W = 720, H = 424, PER_PAGE = ClientRoster.GRID_PAGE_SIZE;
    private static final int GOLD = 0xfff3d596, BRASS = 0xff987e51, IVORY = 0xfff3eee1, MUTED = 0xffa0b4cb;
    private static final int BLUE = 0xff8cdbff, MINT = 0xff76ebc8, CORAL = 0xffffaa96;
    private static final int LINE = 0xff32495c, INK = 0xff081624;
    private static final List<String> DESTINATIONS = List.of("menu", "battle", "training", "runes", "social", "shop", "parkour", "outside");
    private static final List<String> TITLES = List.of("首页", "对战", "训练", "符文", "组队", "商店", "跑酷", "旧练习场");
    private static final List<String> LANES = List.of("auto", "top", "jungle", "mid", "bot", "support");
    private static final List<String> TABS = List.of("英雄", "皮肤", "头像框");
    private static final int[] SKILL_SLOTS = {6, 2, 3, 4, 5};
    private static final String[] SKILL_KEYS = {"被动", "Q", "W", "E", "R"};
    private record Order(String action, String value, String title, int price) {}

    private final List<MatchScreen.Region> buttons = new ArrayList<>();
    private final RunePanel runePanel = new RunePanel();
    private final Map<String, Identifier> icons = new HashMap<>();
    private final Set<String> frames = new LinkedHashSet<>();
    private List<Component> tooltip = List.of();
    private List<String> roster = List.of(), visible = List.of(), rotation = List.of();
    private JsonObject wallet = new JsonObject(), heroes = new JsonObject();
    private boolean op, ownedOnly, newOnly;
    private String page = "", lane = "auto", hero = "", skin = "default", frame = "default";
    private String notice = "", nextHero = "";
    private int gold, ownedCount, skinCount, tab, nextTab, index, rotationPage;
    private int left, top;
    private double mx, my;
    private float scale;
    private long noticeUntil, busyUntil;
    private Order order;
    private Frame prize;

    public HubScreen(JsonObject snapshot) {
        super(Component.literal("裂晶大厅"));
        update(snapshot);
    }

    public void update(JsonObject snapshot) {
        String next = string(snapshot, "page", "home");
        if (next.equals("runes")) {
            boolean entering = !runes();
            page = next;
            order = null;
            prize = null;
            busyUntil = 0;
            buttons.clear();
            runePanel.update(snapshot, entering);
            if (entering && width > 0) layout();
            return;
        }
        boolean leavingRunes = runes();
        wallet = object(snapshot, "hubEconomy");
        heroes = object(wallet, "heroes");
        op = flag(snapshot, "op");
        gold = (int)number(wallet, "gold", 0);
        busyUntil = 0;
        buttons.clear();
        Set<String> oldFrames = Set.copyOf(frames);
        frames.clear();
        var ownedFrames = wallet.getAsJsonArray("frames");
        if (ownedFrames != null) for (var entry : ownedFrames) frames.add(entry.getAsString());
        if (!page.equals(next)) {
            page = next;
            if (leavingRunes && width > 0) layout();
            frame = equippedFrame();
            select(nextHero);
            tab = shop() ? nextTab : 0;
            nextHero = "";
            nextTab = index = 0;
            order = null;
            prize = null;
            ownedOnly = newOnly = false;
            lane = "auto";
            notice = "";
        } else if (shop() && tab == 2 && !oldFrames.isEmpty()) {
            frames.stream().filter(id -> !oldFrames.contains(id)).findFirst().ifPresent(id -> {
                frame = id;
                prize = HubCatalog.frame(id);
            });
        }
        roster = ClientRoster.visibleHeroes();
        recount();
        refresh();
        String message = string(snapshot, "message", "");
        if (!message.isBlank()) {
            notice = message;
            noticeUntil = System.nanoTime() + 4_000_000_000L;
        }
    }

    private boolean shop() { return page.equals("shop"); }
    private boolean runes() { return page.equals("runes"); }
    private boolean training() { return page.equals("training"); }
    private JsonObject state(String id) { return object(heroes, id); }
    private String equippedFrame() { return string(wallet, "frame", "default"); }
    private boolean owned(String id) { return flag(state(id), "owned"); }
    private boolean free(String id) { return flag(state(id), "free"); }
    private int games(String id) { return (int)number(state(id), "games", 0); }
    private int mastery(String id) { return (int)number(state(id), "mastery", HubCatalog.mastery(games(id))); }
    private String equippedSkin() { return string(state(hero), "skin", "default"); }
    private boolean hasSkin(String id) {
        if (id.equals("default")) return true;
        var skins = state(hero).getAsJsonArray("skins");
        if (skins != null) for (var entry : skins) if (id.equals(entry.getAsString())) return true;
        return false;
    }

    private void recount() {
        rotation = roster.stream().filter(this::free).toList();
        rotationPage = Math.clamp(rotationPage, 0, Math.max(0, (rotation.size() - 1) / 5));
        ownedCount = skinCount = 0;
        for (String id : roster) {
            if (owned(id)) ownedCount++;
            var skins = state(id).getAsJsonArray("skins");
            if (skins != null) for (var entry : skins) if (!entry.getAsString().equals("default")) skinCount++;
        }
    }

    private void refresh() {
        visible = roster.stream().filter(id -> ClientRoster.matches(id, lane, "", newOnly))
                .filter(id -> !ownedOnly || owned(id)).toList();
        if (!visible.contains(hero)) select(visible.isEmpty() ? "" : visible.getFirst());
        index = Math.max(0, visible.indexOf(hero) / PER_PAGE);
    }

    private void select(String id) {
        hero = id;
        skin = equippedSkin();
    }

    private int pages() { return ClientRoster.pageCount(visible.size(), PER_PAGE); }

    private boolean turn(int delta) {
        if (order != null || prize != null) return false;
        if (page.equals("home") && over(17, 274, 422, 94) && rotation.size() > 5) {
            rotationPage = Math.clamp(rotationPage + delta, 0, (rotation.size() - 1) / 5);
            buttons.clear();
            return true;
        }
        if (!(training() || shop() && tab != 2) || pages() <= 1) return false;
        int next = Math.clamp(index + delta, 0, pages() - 1);
        if (next != index) {
            index = next;
            select(visible.get(index * PER_PAGE));
            buttons.clear();
        }
        return true;
    }

    private void navigate(String target) { navigate(target, 0, ""); }
    private void navigate(String target, int section, String preview) {
        nextTab = section;
        nextHero = preview;
        MatchClient.send("hub", target);
    }

    @Override protected void init() {
        layout();
        buttons.clear();
    }

    private void layout() {
        int w = runes() ? 768 : W, h = runes() ? 460 : H;
        scale = runes() ? RunePanel.layoutScale(width, height, minecraft.getWindow().getGuiScale())
                : Math.min(1.6f, Math.min((width - 8f) / w, (height - 8f) / h));
        left = Math.round((width - w * scale) / 2f);
        top = Math.round((height - h * scale) / 2f);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() {
        if (runes()) navigate("menu");
        else if (training() && !SkeletonClient.active()) {
            // Leaving training hero selection before choosing a hero returns cleanly to the Hub!
            navigate("home");
            minecraft.setScreen(null);
        } else minecraft.setScreen(null);
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (order != null || prize != null) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
                prize = null;
                order = null;
                buttons.clear();
            }
            return true;
        }
        if (event.key() == GLFW.GLFW_KEY_PAGE_DOWN || event.key() == GLFW.GLFW_KEY_RIGHT) return turn(1);
        if (event.key() == GLFW.GLFW_KEY_PAGE_UP || event.key() == GLFW.GLFW_KEY_LEFT) return turn(-1);
        return super.keyPressed(event);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return vertical != 0 && turn(vertical > 0 ? -1 : 1);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        mx = (event.x() - left) / scale;
        my = (event.y() - top) / scale;
        for (var b : buttons) {
            if (!b.contains(mx, my)) continue;
            buttons.clear();
            b.onClick().run();
            return true;
        }
        return false;
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        buttons.clear();
        tooltip = List.of();
        mx = (mouseX - left) / scale;
        my = (mouseY - top) / scale;
        g.fill(0, 0, width, height, 0xb8050c16);
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        if (runes()) {
            runePanel.render(g, font, mx, my, buttons);
            g.pose().popMatrix();
            return;
        }
        g.fillGradient(0, 0, W, H, 0xff112438, 0xff060f1a);
        g.renderOutline(1, 1, W - 2, H - 2, BRASS);
        g.renderOutline(4, 4, W - 8, H - 8, 0xff434248);
        navigation(g);
        if (training() || shop()) collection(g);
        else home(g);
        g.fill(5, 379, W - 5, 380, LINE);
        button(g, "返回大厅出生点", 18, 387, 111, 24, true, false, () -> navigate("home"));
        boolean message = !notice.isBlank() && System.nanoTime() < noticeUntil;
        String hint = training() ? "木桩显示本轮总伤害与秒伤，停手 5 秒重新计数。"
                : shop() ? "局外金币用于收藏，局内装备请到己方泉水购买。" : "每周一零点刷新轮免英雄和对局金币额度。";
        label(g, fit(message ? notice : hint, 487), 150, 395, message ? GOLD : MUTED);
        label(g, training() && !SkeletonClient.active() ? "Esc  返回大厅" : "Esc  关闭", 640, 395, MUTED);
        if (order != null) confirm(g);
        else if (prize != null) reveal(g);
        g.pose().popMatrix();
        if (!tooltip.isEmpty()) g.setComponentTooltipForNextFrame(font, tooltip, mouseX, mouseY);
    }

    private void navigation(GuiGraphics g) {
        g.fillGradient(5, 5, W - 5, 49, 0xff1b364d, 0xff0b1828);
        g.fill(5, 49, W - 5, 50, LINE);
        MatchArt.icon(g, "pick", 15, 11, 33);
        title(g, "裂晶大厅", 53, 21, GOLD, 1.3f);
        for (int i = 0; i < DESTINATIONS.size(); i++) {
            String key = DESTINATIONS.get(i);
            int x = 117 + i * 54, w = i == DESTINATIONS.size() - 1 ? 72 : 53;
            boolean active = page.equals(key) || page.equals("home") && i == 0;
            boolean hover = area(x, 7, w, 42, () -> navigate(key));
            if (hover && key.equals("parkour")) parkourTip();
            if (active || hover) {
                g.fillGradient(x, 8, x + w, 49, 0x00386578, active ? 0xbb285772 : 0x994a697b);
                g.fill(x + 5, 48, x + w - 5, 50, active ? GOLD : BLUE);
            }
            center(g, TITLES.get(i), x + w / 2, 23, active ? GOLD : hover ? IVORY : MUTED);
        }
        MatchArt.icon(g, "normal", 575, 15, 23);
        label(g, fit(gold + " 金", 71), 602, 23, GOLD);
        if (over(573, 9, 98, 37)) walletTip();
        button(g, "×", 680, 15, 24, 23, true, false, this::onClose);
    }

    private void home(GuiGraphics g) {
        panel(g, 17, 62, 422, 202, BRASS);
        MatchPreview.preferred.draw(g, 246, 71, 184, "");
        g.fill(236, 77, 237, 249, LINE);
        title(g, "5 对 5 对战", 38, 81, IVORY, 1.9f);
        for (int i = 0; i < MatchPreview.OPTIONS.size(); i++) {
            var option = MatchPreview.OPTIONS.get(i);
            int y = 111 + i * 36;
            boolean active = option == MatchPreview.preferred;
            boolean hover = area(35, y, 186, 32, () -> MatchPreview.preferred = option);
            panel(g, 35, y, 186, 32, active ? GOLD : hover ? option.accent : LINE);
            option.thumbnail(g, 39, y + 4, 24);
            label(g, option.title, 71, y + 12, active ? GOLD : IVORY);
            right(g, option.mode, 213, y + 12, active ? option.accent : MUTED);
        }
        button(g, "进入对战", 35, 191, 186, 31, true, true, () -> navigate("battle"));
        button(g, "组队", 35, 229, 58, 23, true, false, () -> navigate("social"));
        button(g, "训练场", 99, 229, 58, 23, true, false, () -> navigate("training"));
        button(g, "符文", 163, 229, 58, 23, true, false, () -> navigate("runes"));
        if (over(163, 229, 58, 23)) tip("我的符文", "预览英雄搭配，保存四套符文页，星标设为对局默认。");
        panel(g, 17, 274, 422, 94, LINE);
        label(g, "本周轮免   " + rotation.size() + " 位", 30, 285, GOLD);
        right(g, "点击头像进入训练", 426, 285, MUTED);
        int start = rotationPage * 5;
        int count = Math.min(5, rotation.size() - start);
        button(g, "‹", 27, 313, 22, 27, rotationPage > 0, false, () -> rotationPage--);
        button(g, "›", 407, 313, 22, 27, start + count < rotation.size(), false, () -> rotationPage++);
        for (int i = 0; i < count; i++) {
            String id = rotation.get(start + i);
            int x = 228 - count * 35 + i * 70;
            boolean hover = area(x, 299, 70, 65, () -> navigate("training", 0, id));
            portrait(g, id, x + 12, 300, 46, hover ? "ring_gold" : "ring_blue");
            center(g, fit(ClientRoster.name(id), 68), x + 35, 351, hover ? GOLD : IVORY);
            if (hover) heroTip(id);
        }
        panel(g, 451, 62, 251, 91, LINE);
        face(g, equippedFrame(), 461, 74, 67);
        if (area(458, 68, 76, 78, () -> navigate("shop", 2, ""))) tip("更换头像框", HubCatalog.frame(equippedFrame()).name());
        String name = minecraft.player == null ? "玩家" : minecraft.player.getGameProfile().name();
        title(g, fit(name, 102), 542, 76, IVORY, 1.35f);
        label(g, "英雄 " + ownedCount + " / " + roster.size() + "     皮肤 " + skinCount, 542, 99, MUTED);
        button(g, "查看收藏", 542, 118, 143, 23, true, false, () -> navigate("shop"));
        panel(g, 451, 163, 251, 205, LINE);
        label(g, "本周对局金币", 466, 180, GOLD);
        int weekly = (int)number(wallet, "weekly", 0), cap = (int)number(wallet, "weeklyCap", HubCatalog.WEEKLY_CAP);
        right(g, weekly + " / " + cap, 685, 180, IVORY);
        meter(g, 467, 198, 218, weekly, cap, GOLD);
        label(g, "首胜和跑酷奖励不占用周额度", 467, 213, MUTED);
        if (over(461, 168, 232, 60)) walletTip();
        g.fill(466, 235, 686, 236, LINE);
        label(g, "今日任务", 466, 249, GOLD);
        daily(g, "对局首胜", "firstWin", "battle", HubCatalog.FIRST_WIN_GOLD, 269);
        daily(g, "跑酷通关", "parkour", "parkour", HubCatalog.PARKOUR_GOLD, 298);
        button(g, "头像框盲盒    " + HubCatalog.BLIND_PRICE + " 金", 466, 330, 220, 26, true, false, () -> navigate("shop", 2, ""));
    }

    private void daily(GuiGraphics g, String task, String key, String target, int reward, int y) {
        boolean claimed = flag(wallet, key);
        MatchArt.icon(g, claimed ? "ready" : "pick", 466, y + 1, 20);
        label(g, task, 492, y + 7, IVORY);
        label(g, "+" + reward + " 金", 554, y + 7, claimed ? MUTED : GOLD);
        button(g, claimed ? "已领取" : "前往", 622, y, 63, 22, !claimed, false, () -> navigate(target));
        if (target.equals("parkour") && over(466, y, 219, 22)) parkourTip();
    }

    private void parkourTip() {
        int best = (int)number(wallet, "parkourBest", 0);
        tip("天穹跑酷  ·  八段试炼", "冰川滑行、低檐潜行、落谷跳和独木桥。",
                "红台限时离开，信号台等绿灯起跳。",
                "水晶台和青色小台保存进度，失足可重试。",
                "每日首通 +" + HubCatalog.PARKOUR_GOLD + " 金币" + (best > 0 ? "   最佳 " + best + " 秒" : ""));
    }

    private void walletTip() {
        tip("局外金币   " + gold, "胜利 +" + HubCatalog.WIN_GOLD + "   战败 +" + HubCatalog.LOSS_GOLD
                        + "   MVP / SVP +" + HubCatalog.STAR_GOLD,
                "首胜和跑酷奖励每日刷新。", "对局额度每周一 00:00（香港时间）重置。");
    }

    private void collection(GuiGraphics g) {
        if (shop()) {
            for (int i = 0; i < TABS.size(); i++) {
                int category = i;
                int x = 18 + i * 141;
                boolean hover = area(x, 61, 139, 27, () -> tab = category);
                if (hover || tab == i) g.fillGradient(x, 61, x + 139, 88, 0xff122437, 0xff224359);
                g.fill(x, 87, x + 139, 88, tab == i ? GOLD : hover ? BLUE : LINE);
                center(g, TABS.get(i), x + 69, 70, tab == i ? GOLD : IVORY);
            }
            if (tab == 2) { frameCollection(g); return; }
        } else {
            title(g, "训练场", 22, 69, GOLD, 1.5f);
            right(g, "全部 " + roster.size() + " 位英雄均可直接试用", 432, 72, MINT);
        }
        for (int i = 0; i < LANES.size(); i++) {
            String id = LANES.get(i);
            int x = 18 + i * 70;
            boolean active = lane.equals(id);
            boolean hover = area(x, 94, 69, 27, () -> { lane = id; refresh(); });
            if (active || hover) g.fill(x, 94, x + 69, 121, active ? 0xff1e4254 : 0xff173046);
            MatchArt.icon(g, id, x + 8, 96, 22);
            label(g, i == 0 ? "全部" : HeroRoles.laneName(id), x + 34, 103, active ? GOLD : IVORY);
        }
        for (int i = index * PER_PAGE; i < Math.min(visible.size(), (index + 1) * PER_PAGE); i++) {
            int slot = i % PER_PAGE;
            String id = visible.get(i);
            int x = 18 + slot % ClientRoster.GRID_COLUMNS * 70, y = 125 + slot / ClientRoster.GRID_COLUMNS * 70;
            boolean active = id.equals(hero), hover = area(x, y, 68, 68, () -> select(id));
            if (active || hover) {
                g.fillGradient(x, y, x + 68, y + 68, 0x003b5360, active ? 0x994f4635 : 0x9821455d);
                g.fill(x + 6, y + 67, x + 62, y + 68, active ? GOLD : BLUE);
            }
            portrait(g, id, x + 9, y, 50, active ? "ring_gold" : hover ? "ring_blue" : "ring_idle");
            if (shop() && !owned(id)) MatchArt.icon(g, free(id) ? "pick" : "lock", x + 47, y + 32, 17);
            center(g, fit(ClientRoster.name(id), 66), x + 34, y + 53, active ? GOLD : IVORY);
            if (hover) heroTip(id);
        }
        if (shop()) button(g, ownedOnly ? "取消拥有筛选" : "只看已拥有", 20, 342, 86, 24, true, ownedOnly,
                () -> { ownedOnly = !ownedOnly; refresh(); });
        button(g, newOnly ? "取消新英雄筛选" : "只看新英雄", 114, 342, 92, 24, true, newOnly,
                () -> { newOnly = !newOnly; refresh(); });
        label(g, visible.size() + " 位英雄", 220, 350, MUTED);
        if (visible.isEmpty()) {
            center(g, "没有符合条件的英雄", 228, 199, MUTED);
            button(g, "清除筛选", 182, 225, 92, 25, true, false,
                    () -> { lane = "auto"; newOnly = ownedOnly = false; refresh(); });
        }
        button(g, "‹", 303, 342, 31, 24, index > 0, false, () -> turn(-1));
        center(g, (index + 1) + " / " + pages(), 370, 350, IVORY);
        button(g, "›", 404, 342, 31, 24, index + 1 < pages(), false, () -> turn(1));
        panel(g, 450, 62, 252, 306, LINE);
        if (hero.isBlank()) center(g, "没有符合条件的英雄", 576, 201, MUTED);
        else detail(g);
    }

    private void detail(GuiGraphics g) {
        String shown = shop() && tab == 1 ? skin : equippedSkin();
        int tone = HeroSkins.color(hero, shown);
        g.fillGradient(453, 65, 699, 218, (tone & 0xffffff) | 0x50000000, 0x00000000);
        title(g, fit(ClientRoster.name(hero), 94), 464, 76, IVORY, 1.45f);
        right(g, HeroRoles.role(hero), 687, 80, GOLD);
        HeroSkins.preview(g, hero, shown, 488, 96, 176, 112);
        center(g, HeroRoles.specialty(hero), 576, 214, IVORY);
        if (shop() && tab == 1) variants(g);
        else skillStrip(g);
        int games = games(hero), level = mastery(hero), next = HubCatalog.masteryThreshold(level + 1);
        label(g, "熟练度 " + level + " 级", 465, 282, MINT);
        right(g, level >= HubCatalog.MASTERY_MAX ? games + " 场  ·  已满级" : games + " / " + next + " 场", 687, 282, MUTED);
        int start = HubCatalog.masteryThreshold(level);
        meter(g, 465, 296, 222, games - start, next - start, MINT);
        if (over(465, 278, 222, 24)) tip("英雄熟练度", "完成 " + HubCatalog.masteryThreshold(HubCatalog.MASTERY_MAX)
                + " 场对局可达满级。", "达到满级后可购买该英雄的传说皮肤。");
        if (training()) {
            center(g, "悬停技能查看效果，按住 Ctrl 查看详情", 576, 310, MUTED);
            button(g, "使用 " + ClientRoster.name(hero) + " 开始训练", 465, 328, 222, 29, true, true,
                    () -> MatchClient.send("train", hero));
        } else if (tab == 0) {
            center(g, owned(hero) ? "已永久拥有" : free(hero) ? "本周免费使用" : "训练场可免费试用", 576, 310, owned(hero) ? MINT : BLUE);
            if (owned(hero)) button(g, "查看皮肤", 465, 328, 222, 29, true, true, () -> tab = 1);
            else buy(g, "解锁英雄", "store_buyHero", hero, ClientRoster.name(hero), HubCatalog.heroPrice(hero), "");
        } else {
            String label = ClientRoster.name(hero) + "  ·  " + HubCatalog.skinName(skin);
            if (hasSkin(skin)) {
                boolean active = equippedSkin().equals(skin);
                center(g, label, 576, 310, GOLD);
                button(g, active ? "已装备" : "装备皮肤", 465, 328, 222, 29, !active, true,
                        () -> MatchClient.send("store_equipSkin", hero + ":" + skin));
            } else {
                String requirement = !owned(hero) && !op ? "需永久拥有该英雄" :
                        skin.equals("legend") && level < HubCatalog.MASTERY_MAX ? "需达到满级熟练度" : "";
                center(g, requirement.isEmpty() ? label : requirement, 576, 310, requirement.isEmpty() ? GOLD : CORAL);
                buy(g, "购买皮肤", "store_buySkin", hero + ":" + skin, label, HubCatalog.skinPrice(skin), requirement);
            }
        }
    }

    private void skillStrip(GuiGraphics g) {
        for (int i = 0; i < SKILL_SLOTS.length; i++) {
            String id = ClientRoster.skillId(hero, SKILL_SLOTS[i], false);
            if (id.isEmpty()) continue;
            String asset = ClientRoster.assetKey(hero) + "/" + ClientRoster.assetKey(id);
            var texture = icons.computeIfAbsent(asset, key -> Identifier.fromNamespaceAndPath("mobarena", "textures/item/skill/" + key + ".png"));
            int x = 478 + i * 42;
            boolean hover = over(x - 3, 230, 35, 45);
            g.renderOutline(x - 1, 230, 30, 30, hover ? GOLD : BRASS);
            g.blit(RenderPipelines.GUI_TEXTURED, texture, x, 231, 0, 0, 28, 28, 16, 16, 16, 16);
            center(g, SKILL_KEYS[i], x + 14, 264, hover ? GOLD : MUTED);
            if (hover) {
                var lines = new ArrayList<Component>();
                SkeletonGuide.tooltip("skill_icon/" + asset, lines);
                tooltip = lines;
            }
        }
    }

    private void variants(GuiGraphics g) {
        for (int i = 0; i < HubCatalog.SKINS.size(); i++) {
            String id = HubCatalog.SKINS.get(i);
            int x = 464 + i * 57;
            boolean active = id.equals(skin);
            boolean hover = area(x, 231, 53, 40, () -> skin = id);
            int tint = HeroSkins.color(hero, id);
            g.fillGradient(x, 231, x + 53, 271, (tint & 0xffffff) | (active ? 0x9a000000 : 0x4c000000), INK);
            g.renderOutline(x, 231, 53, 40, active ? GOLD : hover ? IVORY : LINE);
            center(g, HubCatalog.skinName(id), x + 26, 239, active ? GOLD : IVORY);
            boolean equipped = equippedSkin().equals(id);
            String state = equipped ? "已装备" : hasSkin(id) ? "已拥有" : Integer.toString(HubCatalog.skinPrice(id));
            center(g, state, x + 26, 255, equipped ? MINT : MUTED);
        }
    }

    private void frameCollection(GuiGraphics g) {
        for (int i = 0; i < HubCatalog.FRAMES.size(); i++) {
            Frame item = HubCatalog.FRAMES.get(i);
            int x = 18 + i % 6 * 70, y = 98 + i / 6 * 81;
            boolean active = item.id().equals(frame);
            boolean hover = area(x, y, 68, 79, () -> frame = item.id());
            if (active || hover) {
                g.fillGradient(x, y, x + 68, y + 79, 0x00254451, 0xbb22435a);
                g.fill(x + 4, y + 78, x + 64, y + 79, active ? GOLD : BLUE);
            }
            face(g, item.id(), x + 6, y + 2, 56);
            if (!frames.contains(item.id())) MatchArt.icon(g, "lock", x + 46, y + 38, 17);
            else if (item.id().equals(equippedFrame())) MatchArt.icon(g, "ready", x + 45, y + 38, 18);
            center(g, item.name(), x + 34, y + 63, active ? GOLD : frames.contains(item.id()) ? IVORY : MUTED);
        }
        label(g, "已收集  " + frames.size() + " / " + HubCatalog.FRAMES.size(), 22, 351, GOLD);
        right(g, "每次获得一款未拥有的头像框", 434, 351, MUTED);
        panel(g, 450, 62, 252, 306, BRASS);
        Frame item = HubCatalog.frame(frame);
        g.fillGradient(453, 65, 699, 250, item.primary() | 0x52000000, 0);
        face(g, frame, 505, 78, 142);
        title(g, item.name(), 576 - Math.round(font.width(item.name()) * .8f), 232, item.secondary() | 0xff000000, 1.6f);
        boolean equipped = equippedFrame().equals(frame), owned = frames.contains(frame);
        button(g, equipped ? "已装备" : owned ? "装备头像框" : "尚未获得", 494, 258, 164, 26, owned && !equipped, false,
                () -> MatchClient.send("store_equipFrame", frame));
        g.fill(465, 297, 687, 298, LINE);
        int left = HubCatalog.FRAMES.size() - frames.size();
        center(g, left > 0 ? "剩余 " + left + " 款可抽取" : "全部收集完毕", 576, 310, left > 0 ? MUTED : MINT);
        buy(g, "开启盲盒", "store_buyFrame", Integer.toString(frames.size()), "随机头像框", HubCatalog.BLIND_PRICE,
                left <= 0 ? "已集齐" : "");
    }

    private void buy(GuiGraphics g, String action, String packet, String value, String title, int price, String blocked) {
        String cost = action + "    " + price + " 金";
        boolean enough = gold >= price;
        button(g, cost, 465, 328, 222, 29, blocked.isEmpty() && enough && System.nanoTime() >= busyUntil, true,
                () -> order = new Order(packet, value, title, price));
        if (over(465, 328, 222, 29)) {
            if (!blocked.isEmpty()) tip(title, blocked);
            else if (!enough) tip(title, "还差 " + (price - gold) + " 金");
        }
    }

    private void confirm(GuiGraphics g) {
        buttons.clear();
        tooltip = List.of();
        g.fill(3, 3, W - 3, H - 3, 0xc5030a13);
        panel(g, 210, 137, 300, 150, GOLD);
        center(g, "确认购买", 360, 155, GOLD);
        title(g, order.title, 360 - Math.round(font.width(order.title) * .75f), 176, IVORY, 1.5f);
        center(g, "花费 " + order.price + " 金    余额 " + gold + " → " + (gold - order.price), 360, 207, MUTED);
        button(g, "取消", 234, 241, 118, 29, true, false, () -> order = null);
        button(g, "确认", 368, 241, 118, 29, gold >= order.price, true, () -> {
            busyUntil = System.nanoTime() + 3_000_000_000L;
            MatchClient.send(order.action, order.value);
            order = null;
        });
    }

    private void reveal(GuiGraphics g) {
        buttons.clear();
        tooltip = List.of();
        g.fill(3, 3, W - 3, H - 3, 0xd9030a13);
        panel(g, 210, 70, 300, 284, GOLD);
        g.fillGradient(212, 72, 508, 269, prize.primary() | 0x55000000, 0);
        center(g, "获得新头像框", 360, 92, GOLD);
        face(g, prize.id(), 291, 111, 138);
        title(g, prize.name(), 360 - Math.round(font.width(prize.name()) * .85f), 258,
                prize.secondary() | 0xff000000, 1.7f);
        center(g, "收藏进度   " + frames.size() + " / " + HubCatalog.FRAMES.size(), 360, 284, MUTED);
        button(g, "收下", 234, 307, 118, 29, true, false, () -> prize = null);
        button(g, "立即装备", 368, 307, 118, 29, true, true, () -> {
            MatchClient.send("store_equipFrame", prize.id());
            prize = null;
        });
    }

    private void face(GuiGraphics g, String frame, int x, int y, int size) {
        HubFrames.face(g, minecraft.player == null ? null : minecraft.player.getSkin(), frame, x, y, size);
    }

    private void portrait(GuiGraphics g, String id, int x, int y, int size, String ring) {
        Identifier path = icons.computeIfAbsent(id, key -> {
            var main = CostumePortrait.texture(ClientRoster.assetKey(key));
            return minecraft.getResourceManager().getResource(main).isPresent() ? main : CostumePortrait.texture(ClientRoster.artHero(key));
        });
        g.blit(RenderPipelines.GUI_TEXTURED, path, x, y, 0, 0, size, size, 192, 192, 192, 192);
        MatchArt.icon(g, ring, x, y, size);
    }

    private void heroTip(String id) {
        String lanes = HeroRoles.lanes(id).stream().map(HeroRoles::laneName).collect(Collectors.joining(" / "));
        tip(ClientRoster.name(id) + "    " + HeroRoles.role(id), lanes + "   ·   " + HeroRoles.specialty(id),
                "熟练度 " + mastery(id) + " 级     已完成 " + games(id) + " 场",
                owned(id) ? "已永久拥有" : (free(id) ? "本周轮免    " : "") + "永久解锁 " + HubCatalog.heroPrice(id) + " 金");
    }

    private void tip(String title, String... body) {
        var lines = new ArrayList<Component>();
        lines.add(SkeletonGuide.text(title, GOLD));
        for (String text : body) lines.add(SkeletonGuide.text(text, IVORY));
        tooltip = lines;
    }

    private static void meter(GuiGraphics g, int x, int y, int w, int current, int total, int color) {
        int n = total <= 0 ? w : Math.clamp((long)w * current / total, 0, w);
        g.fill(x, y, x + w, y + 4, LINE);
        if (n > 0) g.fill(x, y, x + n, y + 4, color);
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h, int edge) {
        g.fillGradient(x, y, x + w, y + h, 0xff142b40, INK);
        g.renderOutline(x, y, w, h, edge);
        g.fill(x + 1, y + 1, x + 17, y + 2, BRASS);
        g.fill(x + w - 17, y + 1, x + w - 1, y + 2, BRASS);
    }

    private boolean over(int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    private boolean area(int x, int y, int w, int h, Runnable action) {
        buttons.add(new MatchScreen.Region(x, y, w, h, action));
        return over(x, y, w, h);
    }

    private void button(GuiGraphics g, String text, int x, int y, int w, int h, boolean enabled, boolean primary, Runnable action) {
        boolean hover = enabled && area(x, y, w, h, action);
        int edge = !enabled ? LINE : hover ? IVORY : primary ? GOLD : 0xff60819b;
        int top = !enabled ? 0xff162633 : hover ? 0xff326785 : primary ? 0xff245870 : 0xff1d384e;
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, top, primary && enabled ? 0xff10334a : INK);
        g.renderOutline(x, y, w, h, edge);
        if (enabled && primary) g.fill(x + 6, y + 2, x + w - 6, y + 3, 0x6484d2e6);
        center(g, fit(text, w - 6), x + w / 2, y + (h - font.lineHeight) / 2, !enabled ? MUTED : primary ? GOLD : IVORY);
    }

    private String fit(String text, int max) {
        return font.width(text) <= max ? text : font.plainSubstrByWidth(text, Math.max(0, max - font.width("…"))) + "…";
    }
    private void label(GuiGraphics g, String text, int x, int y, int color) { g.drawString(font, text, x, y, color, false); }
    private void right(GuiGraphics g, String text, int x, int y, int color) { label(g, text, x - font.width(text), y, color); }
    private void center(GuiGraphics g, String text, int x, int y, int color) { label(g, text, x - font.width(text) / 2, y, color); }
    private void title(GuiGraphics g, String text, int x, int y, int color, float size) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(size, size);
        label(g, text, 0, 0, color);
        g.pose().popMatrix();
    }
}
