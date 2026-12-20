package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.BattleKeys;
import dev.mobarena.fullmod.match.HeroRoles;
import dev.mobarena.fullmod.match.MatchBuilds;
import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.MatchItems.Item;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

import static dev.mobarena.fullmod.client.MatchShopInventory.*;

/** Shop and recipe viewer. Inventory and purchase availability come from the private match snapshot. */
final class MatchShopScreen extends Screen {
    private static final int WIDTH = 570, HEIGHT = 330, COLS = 3, PAGE = 12;
    private static final int GOLD = 0xfff2d18a, TEXT = 0xffe4eee7, SOFT = 0xff9fb7b9;
    private static final int AQUA = 0xff8ce5cf, LINE = 0xff39515a, DIM = 0xff768d97;
    private static final int GRID_X = 12, GRID_Y = 80, STRIDE_X = 103, STRIDE_Y = 36;
    private static final int DIVIDER = 328, DETAIL_X = DIVIDER + 12, DETAIL_W = WIDTH - DETAIL_X - 12;
    private static final int BODY_Y = 86, POCKET_Y = 287;
    private final List<RunnableArea> buttons = new ArrayList<>();
    private MatchShopInventory shop;
    private MatchBuilds.Advice advice;
    private List<Item> products = List.of();
    private List<FormattedCharSequence> detailText = List.of();
    private String detailExtra;
    private Item selected;
    private String tab = RECOMMENDED;
    private int selling = -1, page, detailLine, maxScroll;
    private int left, top;
    private float scale;
    private long lastOrder;
    private Drag held;
    private int pressX, pressY;
    private boolean dragging;

    private record RunnableArea(int x, int y, int w, int h, Runnable invoke) {
        boolean contains(double mx, double my) {
            return mx >= x && my >= y && mx < x + w && my < y + h;
        }
    }

    MatchShopScreen() {
        super(Component.literal("泉水商店"));
        update(MatchClient.state());
    }

    void update(JsonObject state) {
        var previous = shop;
        shop = MatchShopInventory.read(state);
        advice = shop.advice();
        if (held != null && !shop.holds(held.item(), held.from())) held = null;
        if (selling >= 0 && !shop.holds(selected, selling)) selling = -1;
        if (shop.canEvolve() && (previous == null || !previous.canEvolve())) category(EVOLVE);
        else if (EVOLVE.equals(tab) && previous != null && previous.canEvolve() && !shop.canEvolve())
            category(RECOMMENDED);
        else if (RECOMMENDED.equals(tab) && selling < 0 && (previous == null || !previous.slots().equals(shop.slots())
                || shop.controls() != previous.controls() || shop.petDone() != previous.petDone()))
            choose(advice.selection());
    }

    // The CJK glyphs are 16 px bitmaps. Fractional scaling below two physical pixels per GUI
    // unit drops whole strokes. Keep the inventory and recipe hit tests in this same transform.
    static final class Layout {
        static int slot(double x, double y) {
            if (y < POCKET_Y || y >= POCKET_Y + 33 || x < GRID_X) return -1;
            int slot = (int) ((x - GRID_X) / 38);
            return slot < MatchItems.SLOTS && x < GRID_X + slot * 38 + 33 ? slot : -1;
        }

        static float scale(int width, int height, float guiScale) {
            float fit = Math.min((width - 8f) / WIDTH, (height - 8f) / HEIGHT);
            float pixels = fit * guiScale;
            return pixels < 2 ? fit : Math.min((float) Math.floor(pixels), Math.max(2, guiScale)) / guiScale;
        }
    }

    @Override protected void init() {
        held = null;
        scale = Layout.scale(width, height, minecraft.getWindow().getGuiScale());
        left = Math.round((width - WIDTH * scale) / 2f);
        top = Math.round((height - HEIGHT * scale) / 2f);
        detailExtra = null;
        buttons.clear();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_P) { onClose(); return true; }
        if (event.key() == GLFW.GLFW_KEY_LEFT) { turn(-1); return true; }
        if (event.key() == GLFW.GLFW_KEY_RIGHT) { turn(1); return true; }
        return super.keyPressed(event);
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (held != null) return true;
        if (vertical == 0) return false;
        int direction = vertical < 0 ? 1 : -1;
        if ((x - left) / scale >= DIVIDER)
            detailLine = Math.clamp(detailLine + 2 * direction, 0, maxScroll);
        else turn(direction);
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (held != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            held = null;
            return true;
        }
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        pressX = (int)Math.floor((event.x() - left) / scale);
        pressY = (int)Math.floor((event.y() - top) / scale);
        held = shop.press(Layout.slot(pressX, pressY));
        dragging = false;
        if (held != null) return true;
        for (var button : buttons) {
            if (button.contains((event.x() - left) / scale, (event.y() - top) / scale)) {
                button.invoke().run();
                return true;
            }
        }
        return false;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (held == null || event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        dragging |= Math.abs((event.x() - left) / scale - pressX) >= 3
                || Math.abs((event.y() - top) / scale - pressY) >= 3;
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (held == null || event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        Drag drop = held;
        held = null;
        int to = Layout.slot((event.x() - left) / scale, (event.y() - top) / scale);
        if (!dragging && to == drop.from() && shop.holds(drop.item(), to)) {
            choose(drop.item());
            selling = to;
        } else {
            String request = drop.request(shop, to);
            if (!request.isEmpty()) {
                selling = -1;
                MatchClient.send("move_gear", request);
            }
        }
        return true;
    }

    private void category(String name) {
        tab = name;
        page = 0;
        products = MatchShopInventory.products(tab);
        choose(products.isEmpty() ? advice.selection() : products.getFirst());
    }

    private void choose(Item item) {
        selected = item;
        selling = -1;
        detailExtra = null;
        detailLine = maxScroll = 0;
    }

    private int pages() { return Math.max(1, Math.ceilDiv(products.size(), PAGE)); }

    private void turn(int direction) {
        if (RECOMMENDED.equals(tab)) return;
        int target = Math.clamp(page + direction, 0, pages() - 1);
        if (target != page) {
            page = target;
            choose(products.get(page * PAGE));
        }
    }

    private void order(Order shown) {
        long now = System.nanoTime();
        if (!shop.valid(shown, selected, selling) || lastOrder != 0 && now - lastOrder < 200_000_000L) return;
        lastOrder = now;
        MatchClient.send(shown.action(), shown.value());
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int mx = (int)Math.floor((mouseX - left) / scale), my = (int)Math.floor((mouseY - top) / scale);
        buttons.clear();
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        g.fill(0, 0, WIDTH, HEIGHT, 0xff9e8357);
        g.fillGradient(1, 1, WIDTH - 1, HEIGHT - 1, 0xff18303b, 0xff0b1821);
        g.fill(2, 29, WIDTH - 2, 30, LINE);
        g.fill(DIVIDER, 36, DIVIDER + 1, HEIGHT - 12, LINE);
        header(g, mx, my);
        Item hovered = RECOMMENDED.equals(tab) ? suggested(g, mx, my) : grid(g, mx, my);
        Item owned = pockets(g, mx, my);
        Item ingredient = detail(g, mx, my);
        if (owned != null) hovered = owned;
        if (ingredient != null) hovered = ingredient;
        if (held != null && dragging) {
            g.nextStratum();
            int x = Math.clamp(mx - 14, 0, WIDTH - 28), y = Math.clamp(my - 14, 0, HEIGHT - 28);
            g.fill(x - 1, y - 1, x + 29, y + 29, 0xee0c1921);
            MatchItemArt.icon(g, held.item(), x + 1, y + 1, 26);
        } else if (hovered != null && hovered != selected) {
            var info = new ArrayList<Component>();
            info.add(SkeletonGuide.text(hovered.name() + "   " + price(hovered), GOLD));
            MatchItemArt.details(info, hovered, shop.gear().detail(hovered.id()));
            hoverCard(g, info, mx, my);
        }
        g.pose().popMatrix();
    }

    /** Use the same font scale as the cards. Keep the buy and sell controls unobstructed. */
    private void hoverCard(GuiGraphics g, List<Component> info, int mx, int my) {
        var lines = info.stream().flatMap(line -> font.split(line, 212).stream()).toList();
        int w = 16 + lines.stream().mapToInt(font::width).max().orElse(0);
        int h = 15 + lines.size() * 12;
        int x = mx < DIVIDER ? Math.min(mx + 10, WIDTH - w - 4) : mx - w - 10;
        int y = Math.clamp(my - h / 2, 4, Math.max(4, HEIGHT - 52 - h));
        g.nextStratum();
        g.fill(x + 2, y + 2, x + w + 2, y + h + 2, 0x66000000);
        g.fill(x, y, x + w, y + h, 0xff907852);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, 0xff173039, 0xff0c1921);
        for (int i = 0; i < lines.size(); i++)
            g.drawString(font, lines.get(i), x + 8, y + (i == 0 ? 6 : 9) + 12 * i, TEXT, false);
    }

    private void header(GuiGraphics g, int mx, int my) {
        g.drawString(font, "泉水商店", 13, 11, GOLD, false);
        String status = !shop.atShop() ? "浏览中 · 回己方泉水购买" : shop.respawn() > 0
                ? "可交易 · " + shop.respawn() + " 秒后复活，装备届时生效" : "可交易";
        MatchArt.icon(g, shop.lane(), 73, 5, 19);
        String title = (shop.singleLane() ? "大乱斗" : HeroRoles.laneName(shop.lane())) + " · " + ClientRoster.name(shop.hero());
        g.drawString(font, fit(title, 123), 95, 11, TEXT, false);
        g.drawString(font, fit(status, 210), 227, 11, shop.atShop() ? AQUA : SOFT, false);
        String balance = shop.gold() + " 金";
        g.drawString(font, balance, WIDTH - 43 - font.width(balance), 11, GOLD, false);
        if (action(WIDTH - 32, 6, 22, 17, this::onClose, mx, my)) g.fill(WIDTH - 32, 6, WIDTH - 10, 23, 0xff3c5158);
        center(g, "×", WIDTH - 21, 10, TEXT);
        for (int i = 0; i < TABS.size(); i++) {
            int x = GRID_X + i % 7 * 44, y = 34 + i / 7 * 20;
            String name = TABS.get(i);
            boolean hover = action(x, y, 42, 18, () -> category(name), mx, my);
            boolean active = tab.equals(name), ready = EVOLVE.equals(name) && shop.canEvolve();
            if (hover || active || ready) g.fill(x, y, x + 42, y + 18, ready ? 0xff564425 : active ? 0xff22464b : 0xff23404a);
            if (active) g.fill(x + 3, y + 17, x + 39, y + 18, ready ? GOLD : AQUA);
            center(g, name, x + 21, y + 5, ready ? GOLD : active ? AQUA : TEXT);
        }
    }

    private Item pockets(GuiGraphics g, int mx, int my) {
        g.fill(GRID_X, 260, DIVIDER - 10, 261, LINE);
        g.drawString(font, "已装备", GRID_X, 270, GOLD, false);
        String task = shop.gear().laneTask();
        int slotUnderMouse = Layout.slot(mx, my);
        boolean moving = held != null && dragging;
        if (moving) {
            String hint = "拖到装备格换位  ·  右键取消";
            if (!held.request(shop, slotUnderMouse).isEmpty())
                hint = (shop.slots().get(slotUnderMouse).isEmpty() ? "移动到第 " : "交换至第 ")
                        + (slotUnderMouse + 1) + " 格  ·  松开确认";
            g.drawString(font, hint, 60, 270, AQUA, false);
        } else if (shop.canEvolve()) {
            boolean hover = action(59, 265, 254, 18, () -> category(EVOLVE), mx, my);
            g.fill(59, 265, 313, 283, hover ? 0xff54422a : 0xff363326);
            center(g, "世界之图已就绪  ·  点击免费进化", 186, 270, GOLD);
        } else {
            String hint = task.isBlank() ? "拖动换位  ·  单击选择出售" : task;
            if (!task.isBlank() && font.width(task + "  ·  拖动换位") <= 252) hint += "  ·  拖动换位";
            g.drawString(font, fit(hint, 252), 60, 270, SOFT, false);
        }
        Item hovered = null;
        for (int i = 0; i < shop.slots().size(); i++) {
            int x = GRID_X + i * 38, slot = i;
            boolean shoe = i == MatchItems.BOOT_SLOT;
            var item = MatchItems.find(shop.slots().get(i));
            boolean hover = !shoe ? slotUnderMouse == i && (item != null || moving)
                    : !moving && item != null && action(x, POCKET_Y, 33, 33, () -> {
                if (shop.holds(item, slot)) {
                    choose(item);
                    selling = slot;
                }
            }, mx, my);
            boolean origin = moving && held.from() == i;
            boolean destination = moving && hover && !held.request(shop, i).isEmpty();
            tile(g, x, POCKET_Y, 33, 33, moving ? destination : i == selling, moving ? destination : hover);
            if (item != null) {
                MatchItemArt.icon(g, item, x + 4, POCKET_Y + 3, 25);
                if (origin) g.fill(x + 1, POCKET_Y + 1, x + 32, POCKET_Y + 32, 0xa00b1821);
                if (hover) hovered = item;
            }
            if (shoe || CombatPreferences.leagueControls()) {
                if (item != null) g.fill(x + 9, POCKET_Y + 21, x + 24, POCKET_Y + 32, 0xce0c1e23);
                center(g, shoe ? "鞋" : BattleKeys.equipmentLabel(i), x + 16, POCKET_Y + (item == null ? 12 : 23),
                        shoe ? AQUA : TEXT);
            }
        }
        Item ward = MatchItems.find(MatchItems.CONTROL_WARD);
        int x = DIVIDER - 45;
        boolean hover = action(x, POCKET_Y, 33, 33, () -> choose(ward), mx, my);
        tile(g, x, POCKET_Y, 33, 33, ward == selected, hover);
        MatchItemArt.icon(g, ward, x + 4, POCKET_Y + 3, 25);
        g.fill(x + 3, POCKET_Y + 21, x + 30, POCKET_Y + 32, 0xce0c1e23);
        center(g, shop.controls() + "/" + MatchItems.WARD_LIMIT, x + 16, POCKET_Y + 23, GOLD);
        return hover ? ward : hovered;
    }

    private Item suggested(GuiGraphics g, int mx, int my) {
        var target = advice.target();
        String goal = target == null ? "暂无推荐购买" : "下件  " + target.name() + "  ·  " + price(target);
        Item hovered = group(g, "配件与视野", goal, advice.parts(), 79, mx, my);
        Item core = group(g, "核心路线", advice.style(), advice.core(), 128, mx, my);
        Item counter = group(g, "灵活替换", "根据对手调整", advice.alternatives(), 210, mx, my);
        return hovered != null ? hovered : core != null ? core : counter;
    }

    private Item group(GuiGraphics g, String title, String hint, List<Item> choices, int y, int mx, int my) {
        g.drawString(font, title, GRID_X, y, GOLD, false);
        int start = GRID_X + font.width(title) + 6;
        String text = fit(hint, DIVIDER - 14 - start);
        int end = DIVIDER - 11 - font.width(text);
        if (end > start + 8) g.fill(start, y + 4, end - 6, y + 5, LINE);
        g.drawString(font, text, end, y, SOFT, false);
        if (choices.isEmpty()) g.drawString(font, "暂无需要补充的装备", GRID_X + 4, y + 24, DIM, false);
        Item hovered = null;
        for (int i = 0; i < choices.size(); i++) {
            var item = choices.get(i);
            if (product(g, item, GRID_X + i % COLS * STRIDE_X, y + 12 + i / COLS * 33, mx, my)) hovered = item;
        }
        return hovered;
    }

    private String price(Item item) {
        if (shop.slots().contains(item.id()) && !"基础".equals(item.category())) return "已装备";
        if (evolution(item)) return shop.canEvolve() ? "免费进化" : "需世界之图";
        if (MatchItems.support(item.id()) && !item.id().equals("atlas")) return "自动升级";
        return shop.cost(item) + " 金";
    }

    private boolean product(GuiGraphics g, Item item, int x, int y, int mx, int my) {
        boolean hover = action(x, y, 99, 31, () -> choose(item), mx, my);
        tile(g, x, y, 99, 31, item == selected && selling < 0, hover);
        MatchItemArt.icon(g, item, x + 4, y + 4, 23);
        boolean bought = shop.slots().contains(item.id()) && !"基础".equals(item.category());
        if (RECOMMENDED.equals(tab) && item == advice.target()) g.fill(x, y + 2, x + 2, y + 29, AQUA);
        g.drawString(font, fit(item.name(), 65), x + 31, y + 5, bought ? AQUA : TEXT, false);
        g.drawString(font, price(item), x + 31, y + 17,
                bought ? AQUA : shop.cost(item) > shop.gold() ? SOFT : GOLD, false);
        return hover;
    }

    private Item grid(GuiGraphics g, int mx, int my) {
        Item hovered = null;
        for (int index = 0; index < PAGE && index + page * PAGE < products.size(); index++) {
            var item = products.get(index + page * PAGE);
            int x = GRID_X + index % COLS * STRIDE_X, y = GRID_Y + index / COLS * STRIDE_Y;
            if (product(g, item, x, y, mx, my)) hovered = item;
        }
        if (pages() > 1) {
            if (action(68, 229, 48, 20, () -> turn(-1), mx, my) && page > 0)
                g.fill(68, 229, 116, 249, 0xff24424a);
            if (action(212, 229, 48, 20, () -> turn(1), mx, my) && page < pages() - 1)
                g.fill(212, 229, 260, 249, 0xff24424a);
            center(g, "上一页", 92, 234, page > 0 ? AQUA : DIM);
            center(g, (page + 1) + " / " + pages(), 164, 234, TEXT);
            center(g, "下一页", 236, 234, page < pages() - 1 ? AQUA : DIM);
        } else if (EVOLVE.equals(tab)) {
            g.drawString(font, "辅助任务  ·  五选一", GRID_X + 3, 165, GOLD, false);
            g.drawString(font, "云游图鉴赚取 400 金后升级为符文罗盘。", GRID_X + 3, 183, SOFT, false);
            g.drawString(font, "累计赚取 800 金后自动获得世界之图。", GRID_X + 3, 198, SOFT, false);
            g.drawString(font, "选定一种进化并确认后，消耗世界之图。", GRID_X + 3, 213, AQUA, false);
        }
        return hovered;
    }

    private Item detail(GuiGraphics g, int mx, int my) {
        int x = DETAIL_X;
        tile(g, x, 40, 36, 36, true, false);
        MatchItemArt.icon(g, selected, x + 4, 44, 28);
        g.drawString(font, fit(selected.name(), DETAIL_W - 45), x + 45, 46, GOLD, false);
        g.drawString(font, selected.category() + "   " + selected.price() + " 金", x + 45, 62, SOFT, false);
        boolean ward = selected.id().equals(MatchItems.CONTROL_WARD);
        description(g, selected.parts().isEmpty() ? (ward ? 231 : 266) : 215);
        Item hovered = null;
        if (!selected.parts().isEmpty()) {
            int credit = selected.price() - shop.cost(selected);
            String label = credit == 0 ? "合成配件" : "合成配件   已抵 " + credit + " 金";
            g.drawString(font, label, x, 218, SOFT, false);
            var remaining = new ArrayList<>(shop.slots());
            int stride = (DETAIL_W + 4) / Math.max(3, selected.parts().size());
            for (int i = 0; i < selected.parts().size(); i++) {
                Item item = MatchItems.find(selected.parts().get(i));
                int position = x + i * stride;
                boolean owned = remaining.remove(item.id());
                boolean hover = action(position, 232, stride - 4, 28, () -> choose(item), mx, my);
                tile(g, position, 232, stride - 4, 28, owned, hover);
                MatchItemArt.icon(g, item, position + 4, 237, 18);
                g.drawString(font, owned ? "已有" : Integer.toString(item.price()), position + 26, 242,
                        owned ? AQUA : GOLD, false);
                if (hover) hovered = item;
            }
        } else if (ward) {
            g.drawString(font, "携带 " + shop.controls() + " / " + MatchItems.WARD_LIMIT + "    X 放置真眼", x, 241, AQUA, false);
        }
        var shown = shop.quote(selected, selling);
        String blocked = shop.unavailable(shown);
        boolean available = blocked.isEmpty();
        boolean hover = available && action(x, 287, DETAIL_W, 32, () -> order(shown), mx, my);
        String label = shown.selling() ? "出售   +" + shown.price() + " 金"
                : evolution(selected) ? "免费进化  ·  " + selected.name() : "购买   " + shown.price() + " 金";
        if (!shop.note().isEmpty()) g.drawString(font, fit(shop.note(), DETAIL_W), x, 271, AQUA, false);
        else if (shown.selling()) g.drawString(font, "biscuit".equals(selected.id())
                ? "每次出售 1 块，仍获得永久生命加成" : "出售返还原价的 70%", x, 271, SOFT, false);
        g.fill(x, 287, x + DETAIL_W, 319, available ? (hover ? GOLD : 0xffa88c57) : LINE);
        g.fillGradient(x + 1, 288, x + DETAIL_W - 1, 318, available ? (hover ? 0xff527360 : 0xff34594f)
                : 0xff263b44, 0xff14252c);
        center(g, fit(available ? label : blocked, DETAIL_W - 8), x + DETAIL_W / 2, 299, available ? GOLD : SOFT);
        return hovered;
    }

    record DetailWindow(int first, int limit, int maxScroll, int thumb, int offset) {
        static DetailWindow view(int lines, int requested, int height) {
            int visible = Math.max(1, height / 12);
            int maxScroll = Math.max(0, lines - visible);
            int first = Math.clamp(requested, 0, maxScroll);
            int thumb = maxScroll == 0 ? 0 : Math.max(8, height * visible / lines);
            int offset = maxScroll == 0 ? 0 : (height - thumb) * first / maxScroll;
            return new DetailWindow(first, Math.min(lines, first + visible), maxScroll, thumb, offset);
        }
    }

    private void description(GuiGraphics g, int end) {
        String extra = shop.gear().detail(selected.id());
        if (!extra.equals(detailExtra)) {
            var description = new ArrayList<Component>();
            MatchItemArt.details(description, selected, extra);
            detailText = description.stream().flatMap(line -> font.split(line, DETAIL_W - 9).stream()).toList();
            detailExtra = extra;
        }
        var window = DetailWindow.view(detailText.size(), detailLine, end - BODY_Y);
        maxScroll = window.maxScroll();
        detailLine = window.first();
        for (int i = detailLine; i < window.limit(); i++)
            g.drawString(font, detailText.get(i), DETAIL_X, BODY_Y + (i - detailLine) * 12, TEXT, false);
        if (maxScroll > 0) {
            int y = BODY_Y + window.offset(), x = DETAIL_X + DETAIL_W - 3;
            g.fill(x, BODY_Y, x + 3, end, LINE);
            g.fill(x, y, x + 3, y + window.thumb(), AQUA);
        }
    }

    private String fit(String text, int limit) {
        return font.width(text) <= limit ? text : font.plainSubstrByWidth(text, limit - font.width("…")) + "…";
    }

    private boolean action(int x, int y, int w, int h, Runnable handler, int mx, int my) {
        var area = new RunnableArea(x, y, w, h, handler);
        buttons.add(area);
        return area.contains(mx, my);
    }

    private void center(GuiGraphics g, String text, int x, int y, int color) {
        g.drawString(font, text, x - font.width(text) / 2, y, color, false);
    }

    private static void tile(GuiGraphics g, int x, int y, int w, int h, boolean active, boolean hover) {
        g.fill(x, y, x + w, y + h, active ? GOLD : hover ? AQUA : LINE);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1,
                active ? 0xff314a49 : hover ? 0xff244653 : 0xff1b303d, 0xff101f29);
    }
}
