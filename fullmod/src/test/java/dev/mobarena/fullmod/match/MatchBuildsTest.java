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

    @Test public void equipmentAndSpellsFillTheIllustratedAtlas() {
        var keys = new HashSet<String>();
        for (var item : MatchItems.ALL) {
            assertTrue(keys.add(item.id()));
            assertTrue(item.price() > 0);
            assertTrue(MatchItems.sellPrice(item) < item.price());
            if (!item.id().equals(MatchItems.CONTROL_WARD)) assertFalse(MatchItems.statText(item).isBlank());
            int credit = 0;
            assertTrue(item.parts().size() <= 3);
            for (String id : item.parts()) {
                var part = MatchItems.find(id);
                assertNotNull(part);
                assertTrue(part.price() > 0 && part.parts().isEmpty());
                credit += part.price();
            }
            assertTrue(item.id(), credit < item.price());
            assertEquals(item.price() - credit, MatchItems.cost(item, item.parts()));
        }
        for (var spell : List.of(MatchItems.BLINK, MatchItems.HEAL, MatchItems.SMITE))
            assertTrue(keys.add(spell.id()));
        assertEquals(64, keys.size());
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
            assertTrue(advice.core().getFirst().parts().contains(advice.selection().id()));
            assertTrue(advice.alternatives().stream().noneMatch(advice.core()::contains));
            assertEquals(3, advice.alternatives().size());
            assertTrue(advice.parts().size() <= 3);
        }
    }

    @Test public void spareComponentsAreCountedBySlotAndShopCanUpgradeFromFullInventory() {
        var owned = List.of("shard", "spindle", "spindle", "spindle", "dial", "boots");
        var sunwing = MatchItems.find("sunwing");
        var recipe = MatchItems.recipe(sunwing, owned);
        assertEquals(List.of(0, 1, 2), recipe.consumed());
        assertEquals(1800, recipe.cost());
        var advice = MatchBuilds.recommend("skeleton", "bot", owned, recipe.cost(), 2);
        assertEquals(sunwing, advice.selection());
        assertTrue(advice.parts().isEmpty());
    }

    @Test public void otherBootsAndWardLimitChangeTheShoppingList() {
        var owned = List.of("sunwing", "reef", "", "", "", "");
        var advice = MatchBuilds.recommend("skeleton", "bot", owned, 500, 2);
        assertEquals("reef", advice.core().get(1).id());
        assertEquals("falcon", advice.target().id());
        assertFalse(advice.parts().contains(MatchItems.find("boots")));
        assertFalse(advice.parts().contains(MatchItems.find(MatchItems.CONTROL_WARD)));
        var full = advice.core().stream().map(MatchItems.Item::id).toList();
        assertNull(MatchBuilds.recommend("skeleton", "bot", full, 9000, 2).target());
    }

    @Test public void flexPicksAdaptToTheChosenLane() {
        var jungle = MatchBuilds.recommend("charged_creeper", "jungle", EMPTY, 500, 0);
        var support = MatchBuilds.recommend("charged_creeper", "support", EMPTY, 500, 0);
        assertEquals("rime", jungle.target().id());
        assertEquals("waystone", support.target().id());
        assertEquals("rime", MatchBuilds.recommend("shulker", "top", EMPTY, 500, 0).target().id());
        assertEquals("waystone", MatchBuilds.recommend("shulker", "support", EMPTY, 500, 0).target().id());
        for (String hero : List.of("witch", "zombie_villager", "zombie_nautilus")) {
            assertEquals("bloom", MatchBuilds.recommend(hero, "support", EMPTY, 500, 0).target().id());
            assertEquals("river", MatchBuilds.recommend(hero, "mid", EMPTY, 500, 0).target().id());
            assertEquals("shower", RuneBook.chosen(RuneBook.recommend(hero, "support")).getFirst().id());
            assertEquals("spark", RuneBook.chosen(RuneBook.recommend(hero, "mid")).getFirst().id());
        }
    }
}
