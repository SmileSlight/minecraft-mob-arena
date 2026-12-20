package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.MatchBuilds;
import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.MatchItems.Item;
import java.util.ArrayList;
import java.util.List;

/** A private shop snapshot. Slots are kept in wire order, including the optional seventh slot. */
record MatchShopInventory(String hero, String lane, boolean singleLane, List<String> slots,
                          ClientStats.Gear gear, boolean petDone, int gold, int controls,
                          int respawn, boolean atShop, String note) {
    static final String RECOMMENDED = "推荐", EVOLVE = "进化";
    static final List<String> TABS = List.of(RECOMMENDED, "全部", "基础", "出门", "打野", "工资", EVOLVE,
            "鞋靴", "战士", "射手", "刺客", "法师", "坦克", "辅助");

    static MatchShopInventory read(JsonObject state) {
        boolean single = MatchPreview.read(state).singleLane();
        String self = ClientRoster.string(state, "self", ""), hero = "", lane = "auto";
        if (state.has("players")) for (var value : state.getAsJsonArray("players")) {
            var seat = value.getAsJsonObject();
            if (self.equals(ClientRoster.string(seat, "id", ""))) {
                hero = ClientRoster.string(seat, "hero", "");
                lane = ClientRoster.string(seat, "lane", "auto");
                break;
            }
        }
        var gear = ClientStats.gear(state);
        var equipment = state.getAsJsonArray("equipment");
        var slots = new ArrayList<String>(MatchItems.TOTAL_SLOTS);
        for (int i = 0; i < MatchItems.SLOTS; i++)
            slots.add(equipment != null && i < equipment.size() && equipment.get(i).isJsonPrimitive()
                    ? equipment.get(i).getAsString() : "");
        if (gear.bootSlot()) slots.add(gear.boots());
        return new MatchShopInventory(hero, single ? "mid" : lane, single, List.copyOf(slots), gear,
                ClientRoster.flag(state, "petDone"), (int)ClientRoster.number(state, "gold", 0),
                (int)ClientRoster.number(state, "controlWards", 0), (int)ClientRoster.number(state, "respawn", 0),
                ClientRoster.flag(state, "atShop"), ClientRoster.string(state, "shopNote", ""));
    }

    MatchBuilds.Advice advice() {
        return MatchBuilds.recommend(hero, lane, slots.subList(0, MatchItems.SLOTS), gold, controls,
                gear.boots(), gear.bootSlot(), petDone);
    }

    static List<Item> products(String tab) {
        return switch (tab) {
            case RECOMMENDED -> List.of();
            case "全部" -> MatchItems.ALL;
            case EVOLVE -> MatchItems.ALL.stream().filter(MatchShopInventory::evolution).toList();
            default -> MatchItems.ALL.stream().filter(item -> tab.equals(item.category())).toList();
        };
    }

    static boolean evolution(Item item) { return item.parts().contains("bounty_world"); }
    boolean canEvolve() { return slots.contains("bounty_world"); }
    int cost(Item item) { return MatchItems.cost(item, slots); }

    boolean holds(Item item, int slot) {
        return slot >= 0 && slot < slots.size() && item.id().equals(slots.get(slot));
    }

    /** A left press becomes either a selection or a drag. Keep the authoritative snapshot immutable. */
    record Drag(int from, Item item, List<String> original) {
        String request(MatchShopInventory current, int to) {
            if (to < 0 || to >= MatchItems.SLOTS || to == from || !current.holds(item, from)) return "";
            String other = original.get(to);
            if (item.id().equals(other) || !other.equals(current.slots.get(to))) return "";
            return from + ":" + to + ":" + item.id() + ":" + other;
        }
    }

    Drag press(int slot) {
        if (slot < 0 || slot >= MatchItems.SLOTS) return null;
        Item item = MatchItems.find(slots.get(slot));
        return item == null ? null : new Drag(slot, item, slots);
    }

    record Order(Item item, int sellSlot, int price) {
        boolean selling() { return sellSlot >= 0; }
        String action() { return selling() ? "sell" : "buy"; }
        String value() { return selling() ? Integer.toString(sellSlot) : item.id(); }
    }

    Order quote(Item item, int slot) {
        return new Order(item, slot, slot >= 0 ? MatchItems.sellPrice(item) : cost(item));
    }

    String unavailable(Order order) {
        if (!atShop) return "回己方泉水交易";
        if (order.selling()) return holds(order.item(), order.sellSlot()) ? "" : "装备栏已更新";
        String id = order.item().id();
        if (MatchItems.CONTROL_WARD.equals(id) && controls >= MatchItems.WARD_LIMIT) return "探隐守卫已满";
        if (petDone && MatchItems.pet(id)) return "打野宠物已进化";
        String reason = MatchItems.restriction(id, slots, lane);
        if (!reason.isEmpty()) return reason;
        if (order.price() != cost(order.item())) return "合成价格已更新";
        return order.price() > gold ? "还差 " + (order.price() - gold) + " 金" : "";
    }

    // Between rendering and clicking, quest rewards and purchases can change the selection and price.
    boolean valid(Order rendered, Item selected, int selling) {
        return selected == rendered.item() && selling == rendered.sellSlot() && unavailable(rendered).isEmpty();
    }
}
