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
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Shop and recipe viewer. Inventory and purchase availability come from the private match snapshot. */
final class MatchShopScreen extends Screen {
    private static final int WIDTH = 502, HEIGHT = 288, COLS = 3, PAGE = 12;
    private static final int GOLD = 0xfff2d18a, TEXT = 0xffe4eee7, SOFT = 0xff9fb7b9;
    private static final int AQUA = 0xff8ce5cf, LINE = 0xff39515a, DIM = 0xff768d97;
    private static final int GRID_X = 12, GRID_Y = 60, STRIDE_X = 92, STRIDE_Y = 36;
    private static final int POCKET_X = 65, POCKET_Y = 246, POCKET_STEP = 35;
    private static final List<String> TABS = List.of("推荐", "全部", "基础", "攻击", "法术", "防御", "辅助", "鞋靴");
    private final List<String> owned = new ArrayList<>(MatchItems.SLOTS);
    private final List<RunnableArea> buttons = new ArrayList<>();
    private List<Item> products = MatchItems.ALL;
    private Item selected = MatchItems.ALL.getFirst();
    private int tab, page, gold, controls, respawn;
    private int selling = -1;
    private int left, top;
    private float scale;
    private boolean atShop, singleLane;
    private long lastOrder;
    private String note = "";
    private String hero = "", lane = "auto";
    private MatchBuilds.Advice advice;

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
        singleLane = MatchPreview.read(state).singleLane();
        String self = ClientRoster.string(state, "self", "");
        if (state.has("players")) for (var value : state.getAsJsonArray("players")) {
            var seat = value.getAsJsonObject();
            if (self.equals(ClientRoster.string(seat, "id", ""))) {
                hero = ClientRoster.string(seat, "hero", "");
                lane = singleLane ? HeroRoles.bridgeRole(hero) : ClientRoster.string(seat, "lane", "auto");
                break;
            }
        }
        gold = (int)ClientRoster.number(state, "gold", 0);
        respawn = (int)ClientRoster.number(state, "respawn", 0);
        int previousWards = controls;
        controls = (int)ClientRoster.number(state, "controlWards", 0);
        note = ClientRoster.string(state, "shopNote", "");
        atShop = ClientRoster.flag(state, "atShop");
        var equipment = state.getAsJsonArray("equipment");
        var previous = List.copyOf(owned);
        owned.clear();
        for (int i = 0; i < MatchItems.SLOTS; i++)
            owned.add(equipment != null && i < equipment.size() ? equipment.get(i).getAsString() : "");
        if (selling >= 0 && !owned.get(selling).equals(selected.id())) selling = -1;
        advice = MatchBuilds.recommend(hero, lane, owned, gold, controls);
        if (tab == 0 && selling < 0 && (!previous.equals(owned) || controls != previousWards))
            choose(advice.selection());
    }

    @Override protected void init() {
        scale = Math.min(1.2f, Math.min((width - 8f) / WIDTH, (height - 8f) / HEIGHT));
        left = Math.round((width - WIDTH * scale) / 2f);
        top = Math.round((height - HEIGHT * scale) / 2f);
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
        if (vertical != 0) turn(vertical < 0 ? 1 : -1);
        return true;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        for (var button : buttons) {
            if (button.contains((event.x() - left) / scale, (event.y() - top) / scale)) {
                button.invoke().run();
                return true;
            }
        }
        return false;
    }

    private void category(int index) {
        tab = index;
        page = 0;
        if (tab == 0) { choose(advice.selection()); return; }
        products = tab == 1 ? MatchItems.ALL
                : MatchItems.ALL.stream().filter(item -> item.category().equals(TABS.get(tab))).toList();
        if (!products.isEmpty()) choose(products.getFirst());
    }

    private void choose(Item item) { selected = item; selling = -1; }
    private int pages() { return Math.max(1, (products.size() + PAGE - 1) / PAGE); }

    private void turn(int direction) {
        if (tab == 0) return;
        int target = Math.clamp(page + direction, 0, pages() - 1);
        if (target != page) {
            page = target;
            choose(products.get(page * PAGE));
        }
    }

    private String unavailable() {
        if (!atShop) return "回己方泉水交易";
        if (selling >= 0) return "";
        if (selected.id().equals(MatchItems.CONTROL_WARD)) {
            if (controls >= MatchItems.WARD_LIMIT) return "探隐守卫已满";
        } else {
            var consumed = MatchItems.recipe(selected, owned).consumed();
            if (!selected.parts().isEmpty() && owned.contains(selected.id())) return "已持有这件成装";
            if (consumed.isEmpty() && !owned.contains("")) return "装备栏已满";
            if (selected.category().equals("鞋靴")) {
                for (int slot = 0; slot < owned.size(); slot++) {
                    Item item = MatchItems.find(owned.get(slot));
                    if (!consumed.contains(slot) && item != null && item.category().equals("鞋靴"))
                        return "已装备其他鞋靴";
                }
            }
        }
        int cost = MatchItems.cost(selected, owned);
        return cost > gold ? "还差 " + (cost - gold) + " 金" : "";
    }

    private void order() {
        long now = System.nanoTime();
        if (!unavailable().isEmpty() || now - lastOrder < 200_000_000L) return;
        lastOrder = now;
        if (selling >= 0) {
            if (selected.id().equals(owned.get(selling))) MatchClient.send("sell", Integer.toString(selling));
        } else MatchClient.send("buy", selected.id());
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
        g.drawString(font, "泉水商店", 13, 11, GOLD, false);
        String status = !atShop ? "浏览中 · 回泉水购买" : respawn > 0
                ? "可交易 · " + respawn + " 秒后复活，装备届时生效" : "可交易";
        MatchArt.icon(g, singleLane ? "mid" : lane, 73, 5, 19);
        String title = (singleLane ? "大乱斗" : HeroRoles.laneName(lane)) + " · " + ClientRoster.name(hero);
        g.drawString(font, font.plainSubstrByWidth(title, 102), 95, 11, TEXT, false);
        g.drawString(font, font.plainSubstrByWidth(status, 194), 202, 11, atShop ? AQUA : SOFT, false);
        String balance = gold + " 金";
        g.drawString(font, balance, WIDTH - 43 - font.width(balance), 11, GOLD, false);
        if (action(470, 6, 22, 17, this::onClose, mx, my)) g.fill(470, 6, 492, 23, 0xff3c5158);
        center(g, "×", 481, 10, TEXT);
        for (int i = 0; i < TABS.size(); i++) {
            int x = GRID_X + i * 34, index = i;
            boolean hover = action(x, 35, 33, 19, () -> category(index), mx, my);
            if (hover || tab == i) g.fill(x, 35, x + 33, 54, tab == i ? 0xff22464b : 0xff23404a);
            if (tab == i) g.fill(x + 3, 53, x + 30, 54, AQUA);
            center(g, TABS.get(i), x + 16, 40, tab == i ? AQUA : TEXT);
        }
        Item hovered = tab == 0 ? suggested(g, mx, my) : grid(g, mx, my);
        g.fill(293, 36, 294, HEIGHT - 12, LINE);
        g.fill(12, 236, 284, 237, LINE);
        g.drawString(font, "已装备", 14, 256, SOFT, false);
        for (int i = 0; i < owned.size(); i++) {
            int x = POCKET_X + i * POCKET_STEP, slot = i;
            var item = MatchItems.find(owned.get(i));
            boolean hover = item != null && action(x, POCKET_Y, 31, 31, () -> {
                selected = item;
                selling = slot;
            }, mx, my);
            tile(g, x, POCKET_Y, 31, 31, i == selling, hover);
            if (item != null) {
                MatchItemArt.icon(g, item, x + 5, POCKET_Y + 3, 21);
                if (hover) hovered = item;
            }
            if (CombatPreferences.leagueControls())
                center(g, BattleKeys.equipmentLabel(i), x + 15, POCKET_Y + (item == null ? 11 : 21), SOFT);
        }
        Item ingredient = detail(g, mx, my);
        g.pose().popMatrix();
        if (ingredient != null) hovered = ingredient;
        if (hovered != null && hovered != selected) {
            var info = new ArrayList<Component>();
            info.add(SkeletonGuide.text(hovered.name() + "   " + hovered.price() + " 金", GOLD));
            MatchItemArt.details(info, hovered);
            var lines = info.stream().flatMap(line -> font.split(line, Math.min(190, width - 25)).stream()).toList();
            g.setTooltipForNextFrame(lines, mouseX, mouseY);
        }
    }

    private Item suggested(GuiGraphics g, int mx, int my) {
        var target = advice.target();
        String goal = target == null ? "装备已满" : "下件  " + target.name() + "  ·  " + MatchItems.cost(target, owned) + " 金";
        Item hovered = group(g, "配件与视野", goal, advice.parts(), 58, mx, my);
        Item core = group(g, "核心路线", advice.style(), advice.core(), 105, mx, my);
        Item counter = group(g, "灵活替换", "根据对手调整", advice.alternatives(), 185, mx, my);
        return hovered != null ? hovered : core != null ? core : counter;
    }

    private Item group(GuiGraphics g, String title, String hint, List<Item> choices, int y, int mx, int my) {
        g.drawString(font, title, GRID_X, y, GOLD, false);
        int start = GRID_X + font.width(title) + 6, end = 284 - font.width(hint);
        if (end > start + 8) g.fill(start, y + 4, end - 6, y + 5, LINE);
        g.drawString(font, hint, end, y, SOFT, false);
        if (choices.isEmpty()) g.drawString(font, "暂无需要补充的装备", GRID_X + 4, y + 24, DIM, false);
        Item hovered = null;
        for (int i = 0; i < choices.size(); i++) {
            var item = choices.get(i);
            if (product(g, item, GRID_X + i % COLS * STRIDE_X, y + 12 + i / COLS * 33, mx, my)) hovered = item;
        }
        return hovered;
    }

    private boolean product(GuiGraphics g, Item item, int x, int y, int mx, int my) {
        boolean hover = action(x, y, 88, 31, () -> choose(item), mx, my);
        tile(g, x, y, 88, 31, item == selected && selling < 0, hover);
        MatchItemArt.icon(g, item, x + 4, y + 5, 21);
        int price = MatchItems.cost(item, owned);
        boolean bought = owned.contains(item.id()) && (!item.parts().isEmpty() || item.category().equals("鞋靴"));
        if (tab == 0 && item == advice.target()) g.fill(x, y + 2, x + 2, y + 29, AQUA);
        g.drawString(font, font.plainSubstrByWidth(item.name(), 57), x + 28, y + 5, bought ? AQUA : TEXT, false);
        g.drawString(font, bought ? "已装备" : price + " 金", x + 28, y + 17,
                bought ? AQUA : price > gold ? SOFT : GOLD, false);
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
            if (action(55, 208, 48, 20, () -> turn(-1), mx, my) && page > 0)
                g.fill(55, 208, 103, 228, 0xff24424a);
            if (action(195, 208, 48, 20, () -> turn(1), mx, my) && page < pages() - 1)
                g.fill(195, 208, 243, 228, 0xff24424a);
            center(g, "上一页", 79, 213, page > 0 ? AQUA : DIM);
            center(g, (page + 1) + " / " + pages(), 149, 213, TEXT);
            center(g, "下一页", 219, 213, page < pages() - 1 ? AQUA : DIM);
        }
        return hovered;
    }

    private Item detail(GuiGraphics g, int mx, int my) {
        int x = 306;
        tile(g, x, 42, 34, 34, true, false);
        MatchItemArt.icon(g, selected, x + 4, 46, 26);
        g.drawString(font, selected.name(), x + 43, 48, GOLD, false);
        g.drawString(font, selected.category() + "   " + selected.price() + " 金", x + 43, 63, SOFT, false);
        var description = new ArrayList<Component>();
        MatchItemArt.details(description, selected);
        int lineY = 86;
        for (Component line : description) {
            for (var part : font.split(line, 181)) {
                g.drawString(font, part, x, lineY, TEXT, false);
                lineY += 11;
            }
            lineY += 3;
        }
        Item hovered = null;
        if (!selected.parts().isEmpty()) {
            int due = MatchItems.cost(selected, owned);
            String label = due == selected.price() ? "合成配件" : "合成配件   已抵 " + (selected.price() - due) + " 金";
            g.drawString(font, label, x, 185, SOFT, false);
            var remaining = new ArrayList<>(owned);
            for (int i = 0; i < selected.parts().size(); i++) {
                Item item = MatchItems.find(selected.parts().get(i));
                int position = x + i * 61;
                boolean ownedPart = remaining.remove(item.id());
                boolean hover = action(position, 199, 57, 28, () -> choose(item), mx, my);
                tile(g, position, 199, 57, 28, ownedPart, hover);
                MatchItemArt.icon(g, item, position + 4, 205, 16);
                g.drawString(font, ownedPart ? "已有" : Integer.toString(item.price()), position + 24, 209,
                        ownedPart ? AQUA : GOLD, false);
                if (hover) hovered = item;
            }
        } else if (selected.id().equals(MatchItems.CONTROL_WARD)) {
            g.drawString(font, "携带 " + controls + " / " + MatchItems.WARD_LIMIT + "    X 放置真眼", x, 201, AQUA, false);
        }
        String blocked = unavailable();
        boolean canTransact = blocked.isEmpty();
        boolean hover = canTransact && action(x, 246, 183, 30, this::order, mx, my);
        String label = selling >= 0 ? "出售   +" + MatchItems.sellPrice(selected) + " 金"
                : "购买   " + MatchItems.cost(selected, owned) + " 金";
        if (!note.isEmpty()) g.drawString(font, font.plainSubstrByWidth(note, 182), x, 232, AQUA, false);
        else if (selling >= 0) g.drawString(font, "出售返还原价的 70%", x, 232, SOFT, false);
        g.fill(x, 246, x + 183, 276, canTransact ? (hover ? GOLD : 0xffa88c57) : LINE);
        g.fillGradient(x + 1, 247, x + 182, 275, canTransact ? (hover ? 0xff527360 : 0xff34594f)
                : 0xff263b44, 0xff14252c);
        center(g, canTransact ? label : blocked, x + 91, 257, canTransact ? GOLD : SOFT);
        return hovered;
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
