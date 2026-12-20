package dev.mobarena.fullmod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.MatchItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;
import org.junit.Test;
import static org.junit.Assert.*;

public class MatchShopInventoryTest {
    private static JsonObject state(String lane, int gold, String... ids) {
        JsonObject root = new JsonObject();
        root.addProperty("atShop", true);
        root.addProperty("self", "A");
        root.addProperty("gold", gold);
        JsonObject me = new JsonObject();
        me.addProperty("id", "A");
        me.addProperty("hero", lane.equals("support") ? "bee" : "skeleton");
        me.addProperty("lane", lane);
        JsonArray players = new JsonArray();
        players.add(me);
        root.add("players", players);
        JsonArray slots = new JsonArray();
        for (String value : ids) slots.add(value);
        root.add("equipment", slots);
        return root;
    }

    private static String blocked(MatchShopInventory shop, String id) {
        return shop.unavailable(shop.quote(MatchItems.find(id), -1));
    }

    @Test public void hotkeyDropBoundsExcludeGapsBootsAndWards() {
        for (int i = 0; i < 6; i++) {
            int x = 12 + 38 * i;
            assertEquals(i, MatchShopScreen.Layout.slot(x, 287));
            assertEquals(i, MatchShopScreen.Layout.slot(x + 32.99, 319.99));
            assertEquals(-1, MatchShopScreen.Layout.slot(x + 33, 310));
            assertEquals(-1, MatchShopScreen.Layout.slot(x, 320));
        }
        for (int x : new int[] {0, 11, 240, 283, 330})
            assertEquals(-1, MatchShopScreen.Layout.slot(x, 305));
    }

    @Test public void dragCanBeUsedAwayFromSpawnAndIncludesBothExpectedItems() {
        var data = state("bot", 0, "zhonya", "luden");
        data.addProperty("atShop", false);
        data.addProperty("bootSlot", true);
        data.addProperty("boots", "berserker");
        var view = MatchShopInventory.read(data);
        var drag = view.press(0);
        assertEquals("0:1:zhonya:luden", drag.request(view, 1));
        assertEquals("0:5:zhonya:", drag.request(view, 5));
        assertEquals("zhonya", view.slots().get(0));
        assertEquals("", drag.request(view, 0));
        assertEquals("", drag.request(view, -1));
        assertEquals("", drag.request(view, 6));
        assertNull(view.press(6));
        assertNull(view.press(3));
        assertNull(view.press(-1));
        assertEquals("", drag.request(MatchShopInventory.read(state("bot", 0, "heart", "luden")), 1));
        assertEquals("", drag.request(MatchShopInventory.read(state("bot", 0, "zhonya", "spark")), 1));
    }

    @Test public void shopKeepsChineseGlyphsIntactAt720pAndStaysInsideSmallerWindows() {
        for (int gui = 1; gui <= 3; gui++)
            assertEquals(2f, gui * MatchShopScreen.Layout.scale(1280 / gui, 720 / gui, gui), .001f);
        for (int gui = 1; gui <= 4; gui++) {
            float scale = MatchShopScreen.Layout.scale(480, 270, gui);
            assertTrue(570 * scale <= 472.01f);
            assertTrue(330 * scale <= 262.01f);
        }
    }

    @Test public void completeShopCategoryAndRecipeCoverage() {
        assertEquals(14, MatchShopInventory.TABS.size());
        assertEquals(MatchItems.ALL, MatchShopInventory.products("全部"));
        var categories = MatchShopInventory.TABS.stream().skip(2)
                .filter(tab -> !MatchShopInventory.EVOLVE.equals(tab)).toList();
        for (var category : categories) assertFalse(category, MatchShopInventory.products(category).isEmpty());
        var visible = categories.stream().flatMap(tab -> MatchShopInventory.products(tab).stream()).toList();
        assertEquals(MatchItems.ALL.size(), visible.size());
        assertTrue(visible.containsAll(MatchItems.ALL));
        for (var item : visible) {
            assertTrue(item.id(), item.parts().size() <= 4);
            for (var part : item.parts()) assertTrue(part, visible.contains(MatchItems.find(part)));
            assertNotNull(item.id(), MatchItemArt.region(item.id(), 24));
        }
    }

    @Test public void descriptionsIncludeStatsEffectsProgressAndActiveCooldown() {
        for (var item : MatchItems.ALL) {
            var lines = new ArrayList<Component>();
            MatchItemArt.details(lines, item, "当前层数 5");
            var plain = lines.stream().map(Component::getString).toList();
            assertEquals("当前层数 5", plain.getFirst());
            String stats = MatchItems.statText(item);
            if (!stats.isBlank()) assertTrue(item.id(), plain.contains(stats));
            assertTrue(item.id(), plain.contains(item.description()));
            if (item.cooldownSeconds() > 0)
                assertEquals("主动冷却 " + item.cooldownSeconds() + " 秒", plain.getLast());
        }
    }

    @Test public void worldAtlasEvolvesIntoExactlyOneOfFiveFreeItemsWithoutAnEmptySlot() {
        var choices = MatchShopInventory.products(MatchShopInventory.EVOLVE);
        assertEquals(Set.of("celestial", "bloodsong", "sleigh", "dreammaker", "zaz"),
                choices.stream().map(MatchItems.Item::id).collect(Collectors.toSet()));
        var empty = MatchShopInventory.read(state("support", 400));
        assertEquals("", blocked(empty, "atlas"));
        assertFalse(blocked(empty, "compass").isEmpty());
        assertFalse(blocked(empty, "bounty_world").isEmpty());
        var shop = MatchShopInventory.read(state("support", 0, "heart", "shard", "bounty_world", "fang", "spring", "veil"));
        assertTrue(shop.canEvolve());
        for (var item : choices) {
            assertFalse(blocked(empty, item.id()).isEmpty());
            assertEquals(List.of(2), MatchItems.recipe(item, shop.slots()).consumed());
            var order = shop.quote(item, -1);
            assertEquals("buy", order.action());
            assertEquals(item.id(), order.value());
            assertEquals(0, order.price());
            assertTrue(shop.valid(order, item, -1));
            var done = MatchShopInventory.read(state("support", 8000, item.id()));
            assertFalse(done.canEvolve());
            for (var other : choices) assertFalse(blocked(done, other.id()).isEmpty());
        }
    }

    @Test public void independentShoeSlotSurvivesSixFullSlotsAndCreditsRegularComponents() {
        var state = state("bot", 600, "heart", "shard", "spindle", "fang", "spring", "veil");
        var full = MatchShopInventory.read(state);
        assertEquals(6, full.slots().size());
        assertFalse(blocked(full, "boots").isEmpty());
        state.addProperty("bootSlot", true);
        assertEquals("", blocked(MatchShopInventory.read(state), "boots"));
        state.addProperty("boots", "boots");
        var shop = MatchShopInventory.read(state);
        assertEquals(7, shop.slots().size());
        var berserker = MatchItems.find("berserker");
        assertEquals(List.of(6, 2), MatchItems.recipe(berserker, shop.slots()).consumed());
        assertEquals(500, shop.cost(berserker));
        assertEquals("", blocked(shop, "berserker"));
        assertFalse(blocked(shop, "heart").isEmpty());
        var shoes = MatchItems.find("boots");
        var sale = shop.quote(shoes, 6);
        assertEquals("sell", sale.action());
        assertEquals("6", sale.value());
        assertEquals(210, sale.price());
        assertTrue(shop.valid(sale, shoes, 6));
        assertFalse(full.valid(sale, shoes, 6));
        state.addProperty("boots", "steelcaps");
        var changed = MatchShopInventory.read(state);
        assertFalse(changed.valid(sale, shoes, 6));
        assertFalse(blocked(changed, "berserker").isEmpty());
        assertEquals(6, changed.advice().core().size());
    }

    @Test public void duplicatePartsAndSnapshotChangesCannotOverchargeOrSellOtherItems() {
        var infinity = MatchItems.find("infinity");
        var shop = MatchShopInventory.read(state("bot", 9000, "shard", "shard", "shard"));
        assertEquals(infinity.price() - 700, shop.cost(infinity));
        var shown = shop.quote(infinity, -1);
        assertTrue(shop.valid(shown, infinity, -1));
        assertFalse(shop.valid(shown, MatchItems.find("shard"), -1));
        assertFalse(shop.valid(shown, infinity, 1));
        var changed = MatchShopInventory.read(state("bot", 9000, "shard"));
        assertEquals(infinity.price() - 350, changed.cost(infinity));
        assertFalse(changed.valid(shown, infinity, -1));
        assertFalse(blocked(MatchShopInventory.read(state("bot", 9000, "infinity")), "infinity").isEmpty());
        assertEquals("", blocked(changed, "shard"));
    }

    @Test public void laneAndTaskRulesUseCurrentPrivateFieldsIncludingSingleLane() {
        var state = state("jungle", 500);
        var start = MatchShopInventory.read(state);
        assertTrue(MatchItems.pet(start.advice().target().id()));
        assertEquals("", blocked(start, "pet_red"));
        assertFalse(blocked(start, "atlas").isEmpty());
        state.addProperty("petDone", true);
        state.addProperty("laneTask", "打野任务已完成");
        var info = new JsonObject();
        info.addProperty("pet_red", "累计 35 层");
        state.add("gearInfo", info);
        var done = MatchShopInventory.read(state);
        assertFalse(MatchItems.pet(done.advice().target().id()));
        assertEquals("打野任务已完成", done.gear().laneTask());
        assertEquals("累计 35 层", done.gear().detail("pet_red"));
        for (var id : List.of("pet_red", "pet_green", "pet_blue")) assertFalse(blocked(done, id).isEmpty());
        var bridge = state("support", 9000);
        bridge.addProperty("mapId", "abyss");
        var mid = MatchShopInventory.read(bridge);
        assertEquals("mid", mid.lane());
        assertFalse(blocked(mid, "atlas").isEmpty());
        assertFalse(blocked(mid, "pet_blue").isEmpty());
    }

    @Test public void wardCapGoldAndShopPermissionSurviveDeathAndLeavingSpawn() {
        var state = state("mid", 74, "heart", "shard", "heart", "fang", "spring", "veil");
        state.addProperty("respawn", 8);
        assertEquals("还差 1 金", blocked(MatchShopInventory.read(state), MatchItems.CONTROL_WARD));
        state.addProperty("gold", 75);
        assertEquals("", blocked(MatchShopInventory.read(state), MatchItems.CONTROL_WARD));
        state.addProperty("controlWards", MatchItems.WARD_LIMIT);
        assertFalse(blocked(MatchShopInventory.read(state), MatchItems.CONTROL_WARD).isEmpty());
        state.addProperty("atShop", false);
        state.addProperty("controlWards", 0);
        var away = MatchShopInventory.read(state);
        assertFalse(blocked(away, MatchItems.CONTROL_WARD).isEmpty());
        assertFalse(away.unavailable(away.quote(MatchItems.find("heart"), 0)).isEmpty());
    }

    @Test public void longDynamicDescriptionsScrollToLastLineAndResetWhenContentShrinks() {
        var first = MatchShopScreen.DetailWindow.view(41, -1, 129);
        assertEquals(0, first.first());
        assertEquals(10, first.limit());
        assertEquals(31, first.maxScroll());
        var last = MatchShopScreen.DetailWindow.view(41, 99, 129);
        assertEquals(31, last.first());
        assertEquals(41, last.limit());
        assertEquals(129, last.thumb() + last.offset());
        var shortText = MatchShopScreen.DetailWindow.view(3, last.first(), 129);
        assertEquals(0, shortText.first());
        assertEquals(0, shortText.maxScroll());
        assertEquals(3, shortText.limit());
        assertEquals(0, MatchShopScreen.DetailWindow.view(0, 1, 129).thumb());
    }
}
