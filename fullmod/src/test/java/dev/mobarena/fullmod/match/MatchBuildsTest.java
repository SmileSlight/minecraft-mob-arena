package dev.mobarena.fullmod.match;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

public class MatchBuildsTest {
    private static final List<String> EMPTY = List.of("", "", "", "", "", "");

    @Test public void componentCreditNeverCreatesGoldEvenForFreeSupportEvolutions() {
        var keys = new HashSet<String>();
        for (var item : MatchItems.ALL) {
            assertTrue(keys.add(item.id()));
            if (item.id().equals("biscuit")) {
                assertEquals(0, item.price());
                assertEquals(5, MatchItems.sellPrice(item));
                assertFalse(MatchItems.restriction(item.id(), EMPTY, "mid").isEmpty());
                assertTrue(item.parts().isEmpty());
                continue;
            }
            assertTrue(item.price() > 0);
            assertTrue(MatchItems.sellPrice(item) < item.price());
            if (!item.id().equals(MatchItems.CONTROL_WARD)) assertFalse(MatchItems.statText(item).isBlank());
            int credit = 0;
            boolean evolution = MatchItems.support(item.id()) && !"atlas".equals(item.id());
            assertTrue(item.parts().size() <= 3);
            for (String id : item.parts()) {
                var part = MatchItems.find(id);
                assertNotNull(part);
                assertTrue(part.price() > 0);
                if (evolution) assertTrue(MatchItems.support(id));
                else assertTrue(part.parts().isEmpty());
                credit += part.price();
            }
            if (evolution) assertEquals(400, credit);
            else assertTrue(item.id(), credit < item.price());
            assertEquals(item.price() - credit, MatchItems.cost(item, item.parts()));
        }
        for (var spell : MatchItems.SPELLS)
            assertTrue(keys.add(spell.id()));
        assertEquals(135, keys.size());
    }

    @Test public void allHeroesHaveSixUniqueEndItemsOnePairOfBootsAndAnAffordableStart() throws IOException {
        Set<String> heroes;
        try (var stream = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(stream);
            heroes = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions").keySet();
        }
        for (var hero : heroes) for (var lane : List.of("jungle", "support", "mid", "bot", "top")) {
            assertTrue(hero + "/" + lane, RuneBook.valid(RuneBook.recommend(hero, lane)));
            var advice = MatchBuilds.recommend(hero, lane, EMPTY, 500, 0);
            assertEquals(6, new HashSet<>(advice.core()).size());
            assertEquals(1, advice.core().stream().filter(i -> i.category().equals("鞋靴")).count());
            assertTrue(advice.core().stream().allMatch(i -> !i.parts().isEmpty()));
            assertTrue(advice.selection().price() <= 500);
            assertEquals(advice.target(), advice.selection());
            assertTrue(advice.parts().contains(advice.selection()));
            assertEquals("", MatchItems.restriction(advice.selection().id(), EMPTY, lane));
            assertEquals(switch (lane) {
                case "jungle" -> "打野";
                case "support" -> "工资";
                default -> "出门";
            }, advice.selection().category());
            assertTrue(advice.alternatives().stream().noneMatch(advice.core()::contains));
            assertEquals(3, advice.alternatives().size());
            assertTrue(advice.parts().size() <= 3);
        }
    }

    @Test public void spareComponentsAreCountedBySlotAndShopCanUpgradeFromFullInventory() {
        var owned = List.of("shard", "spindle", "spindle", "spindle", "dial", "boots");
        var kraken = MatchItems.find("kraken");
        var recipe = MatchItems.recipe(kraken, owned);
        assertEquals(List.of(0, 1, 2), recipe.consumed());
        assertEquals(2150, recipe.cost());
        var advice = MatchBuilds.recommend("skeleton", "bot", owned, recipe.cost(), 2);
        assertEquals(kraken, advice.selection());
        assertTrue(advice.parts().isEmpty());
    }

    @Test public void otherBootsAndWardLimitChangeTheShoppingList() {
        var owned = List.of("kraken", "mercury", "", "", "", "");
        var advice = MatchBuilds.recommend("skeleton", "bot", owned, 500, 2);
        assertEquals("mercury", advice.core().get(1).id());
        assertEquals("phantom_dancer", advice.target().id());
        assertFalse(advice.parts().contains(MatchItems.find("boots")));
        assertFalse(advice.parts().contains(MatchItems.find(MatchItems.CONTROL_WARD)));
        var full = advice.core().stream().map(MatchItems.Item::id).toList();
        assertNull(MatchBuilds.recommend("skeleton", "bot", full, 9000, 2).target());
    }

    @Test public void rangedSpecialistsUseArtilleryBurstOrStackingRoutes() {
        var guns = MatchBuilds.recommend("parched", "bot", EMPTY, 500, 0);
        assertEquals("collector", guns.core().getFirst().id());
        assertEquals("first_strike", RuneBook.chosen(RuneBook.recommend("parched", "bot")).getFirst().id());
        assertEquals("eclipse", MatchBuilds.recommend("stray", "bot", EMPTY, 500, 0).core().getFirst().id());
        assertEquals("comet", RuneBook.chosen(RuneBook.recommend("stray", "bot")).getFirst().id());
        for (String id : List.of("bogged", "illusioner")) {
            var order = MatchBuilds.recommend(id, "bot", EMPTY, 500, 0).core();
            assertEquals(id.equals("illusioner") ? "ruined_king" : "kraken", order.getFirst().id());
            assertEquals("berserker", order.get(1).id());
            assertTrue(order.get(2).stats().containsKey("attack_speed"));
        }
        assertEquals("pta", RuneBook.chosen(RuneBook.recommend("illusioner", "bot")).getFirst().id());
        assertEquals("tempo", RuneBook.chosen(RuneBook.recommend("bogged", "bot")).getFirst().id());
        assertEquals("hail", RuneBook.chosen(RuneBook.recommend("bogged", "jungle")).getFirst().id());
    }

    @Test public void flexPicksAdaptToTheChosenLane() {
        var jungle = MatchBuilds.recommend("charged_creeper", "jungle", EMPTY, 500, 0);
        assertEquals("pet_red", jungle.target().id());
        assertEquals("trinity", jungle.core().getFirst().id());
        assertEquals("conqueror", RuneBook.chosen(RuneBook.recommend("charged_creeper", "top")).getFirst().id());
        var ambush = MatchBuilds.recommend("creeper", "jungle", EMPTY, 500, 0);
        var support = MatchBuilds.recommend("creeper", "support", EMPTY, 500, 0);
        assertEquals("pet_red", ambush.target().id());
        assertEquals("atlas", support.target().id());
        assertEquals("liandry", ambush.core().getFirst().id());
        assertEquals("rylai", support.core().getFirst().id());
        assertEquals("harvest", RuneBook.chosen(RuneBook.recommend("creeper", "jungle")).getFirst().id());
        assertEquals("glacial", RuneBook.chosen(RuneBook.recommend("creeper", "support")).getFirst().id());
        assertEquals("roa", MatchBuilds.recommend("shulker", "top", EMPTY, 500, 0).core().getFirst().id());
        assertEquals("locket", MatchBuilds.recommend("shulker", "support", EMPTY, 500, 0).core().getFirst().id());
        for (String hero : List.of("drowned", "shulker", "zombie_nautilus", "zombie_horse")) {
            assertEquals(hero, "atlas", MatchBuilds.recommend(hero, "support", EMPTY, 500, 0).target().id());
            assertEquals(hero, "glacial", RuneBook.chosen(RuneBook.recommend(hero, "support")).getFirst().id());
        }
        assertEquals("comet", RuneBook.chosen(RuneBook.recommend("zombie_nautilus", "mid")).getFirst().id());
        for (String hero : List.of("vex", "creeper")) {
            var page = RuneBook.chosen(RuneBook.recommend(hero, "mid"));
            assertTrue(hero, page.stream().anyMatch(r -> r.id().equals("adaptive2")));
            assertFalse(hero, page.stream().anyMatch(r -> r.stats().containsKey("attack_damage")));
        }
        for (String hero : List.of("witch", "zombie_villager")) {
            assertEquals("moonstone", MatchBuilds.recommend(hero, "support", EMPTY, 500, 0).core().getFirst().id());
            assertEquals("blackfire", MatchBuilds.recommend(hero, "mid", EMPTY, 500, 0).core().getFirst().id());
            assertEquals("aery", RuneBook.chosen(RuneBook.recommend(hero, "support")).getFirst().id());
            assertEquals("comet", RuneBook.chosen(RuneBook.recommend(hero, "mid")).getFirst().id());
        }
    }

    @Test public void freeUpgradeIsActionableImmediatelyEvenWithZeroGoldAndAllSlotsFilled() {
        for (var choice : java.util.Map.of("bee", "dreammaker", "iron_golem", "celestial", "silverfish", "zaz",
                "slime", "sleigh", "zombie", "bloodsong").entrySet()) {
            var owned = List.of("bounty_world", "locket", "lucidity", "redemption", "vow", "zeke");
            var advice = MatchBuilds.recommend(choice.getKey(), "support", owned, 0, 2);
            assertEquals(choice.getValue(), advice.selection().id());
            assertEquals(advice.selection(), advice.target());
            assertEquals(0, MatchItems.cost(advice.selection(), owned));
            assertEquals(List.of(0), MatchItems.recipe(advice.selection(), owned).consumed());
        }
    }

    @Test public void dedicatedBootSlotUpgradesOutOfFullInventoryWithoutHidingSixthLegendary() {
        var full = List.of("kraken", "phantom_dancer", "infinity", "dominik", "bloodthirster", "collector");
        var buy = MatchBuilds.recommend("skeleton", "bot", full, 800, 2, "boots", true);
        assertEquals("berserker", buy.selection().id());
        assertEquals(full, buy.core().stream().map(MatchItems.Item::id).toList());
        var done = MatchBuilds.recommend("skeleton", "bot", full, 9000, 2, "steelcaps", true);
        assertNull(done.target());
        assertTrue(done.parts().isEmpty());
    }

    @Test public void jungleCompanionIsNeverReboughtAfterEvolution() {
        var before = MatchBuilds.recommend("spider", "jungle", EMPTY, 500, 0);
        assertEquals("pet_blue", before.selection().id());
        var after = MatchBuilds.recommend("spider", "jungle", EMPTY, 500, 0, "", false, true);
        assertFalse(MatchItems.pet(after.selection().id()));
        assertEquals("youmuu", after.target().id());
        assertEquals("pet_red", MatchBuilds.recommend("skeleton", "jungle", EMPTY, 500, 0).selection().id());
    }
}
