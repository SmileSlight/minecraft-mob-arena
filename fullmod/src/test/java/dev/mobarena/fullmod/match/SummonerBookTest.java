package dev.mobarena.fullmod.match;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class SummonerBookTest {
    @Test public void allOrderedPairsRoundTripAndPickingAPartnerSwapsTheSlots() {
        int count = 0;
        for (String q : SummonerBook.IDS) for (String e : SummonerBook.IDS) {
            List<String> selected = SummonerBook.parse(q + "," + e);
            if (q.equals(e)) {
                assertTrue(selected.isEmpty());
                continue;
            }
            count++;
            assertEquals(List.of(q, e), selected);
            assertEquals(List.of(e, q), SummonerBook.pick(selected, 0, e));
            assertEquals(List.of(e, q), SummonerBook.pick(selected, 1, q));
            for (int slot = 0; slot < 2; slot++) for (String next : SummonerBook.IDS) {
                var result = SummonerBook.pick(selected, slot, next);
                assertTrue(SummonerBook.valid(result));
                assertEquals(next, result.get(slot));
            }
            assertThrows(UnsupportedOperationException.class, () -> selected.set(0, e));
        }
        assertEquals(72, count);
    }

    @Test public void selectionRejectsShopItemsExtraSlotsDuplicatesAndRuneOnlySpells() {
        for (var message : Arrays.asList(null, "", "ignite", "blink,", ",heal", "smite,smite", "heal,blink,",
                "ghost,barrier,smite", "ghost, barrier", "heal,boots", "hexflash,heal", "heal,hexflash",
                "heal," + "x".repeat(80))) assertTrue(message, SummonerBook.parse(message).isEmpty());
        assertFalse(SummonerBook.valid(Arrays.asList("blink", null)));
        var pair = List.of("heal", "blink");
        assertEquals(pair, SummonerBook.pick(pair, -1, "smite"));
        assertEquals(pair, SummonerBook.pick(pair, 2, "smite"));
        assertEquals(pair, SummonerBook.pick(pair, 0, "hexflash"));
        assertEquals(pair, SummonerBook.pick(pair, 0, "control_ward"));
        assertEquals(pair, SummonerBook.pick(pair, 1, null));
    }

    @Test public void recommendationsMatchTheLaneAndAreNotRestrictions() {
        var suggestions = new HashSet<String>();
        for (var hero : List.of("skeleton", "iron_golem", "stray", "enderman", "ghast", "unknown")) {
            for (var lane : List.of("top", "jungle", "mid", "bot", "support", "auto")) {
                var pair = SummonerBook.recommend(hero, lane);
                assertTrue(hero + " " + lane, SummonerBook.valid(pair));
                assertEquals("jungle".equals(lane), pair.contains("smite"));
                suggestions.addAll(pair);
            }
        }
        assertEquals(new HashSet<>(SummonerBook.IDS), suggestions);
        assertEquals(List.of("blink", "heal"), SummonerBook.recommend("skeleton", "bot"));
        assertTrue(SummonerBook.valid(List.of("barrier", "smite")));
    }

    @Test public void cooldownsMatchTheActionBarAndUnlockAtTenMinutes() {
        assertEquals(List.of("blink", "teleport", "ignite", "barrier", "heal", "exhaust", "cleanse", "ghost", "smite"),
                SummonerBook.IDS);
        assertEquals(List.of(300, 300, 180, 180, 240, 240, 240, 240, 15),
                SummonerBook.IDS.stream().map(id -> SummonerBook.cooldown(id, 0)).toList());
        assertEquals(300, SummonerBook.cooldown("teleport", 599));
        assertEquals(240, SummonerBook.cooldown("teleport", 600));
        assertEquals(20, SummonerBook.cooldown("hexflash", 0));
        assertEquals(0, SummonerBook.cooldown("zhonya", 0));
        assertEquals(4, SummonerBook.range("blink"), 0);
        assertEquals(4.25, SummonerBook.range("hexflash"), 0);
        assertEquals(8.5, SummonerBook.range("heal"), 0);
        assertTrue(Double.isInfinite(SummonerBook.range("teleport")));
    }

    @Test public void growthClampsToTheHeroLevelRangeAndSmiteUsesPetProgress() {
        for (int level = 1; level <= 18; level++) {
            assertEquals(70 + (level - 1) * 20, SummonerBook.ignite(level));
            assertEquals(80 + (level - 1) * 14, SummonerBook.heal(level));
        }
        assertEquals(120, SummonerBook.barrier(0));
        assertEquals(311, SummonerBook.barrier(10));
        assertEquals(480, SummonerBook.barrier(19));
        assertEquals(.24, SummonerBook.ghost(1), 1e-7);
        assertEquals(.48, SummonerBook.ghost(18), 1e-7);
        assertEquals(600, SummonerBook.smite(19));
        assertEquals(900, SummonerBook.smite(20));
        assertEquals(900, SummonerBook.smite(34));
        assertEquals(1200, SummonerBook.smite(35));
    }

    @Test public void consumablesHaveIndividualPurchaseAndResaleRules() {
        assertEquals("", MatchItems.restriction("potion", List.of("potion"), "top"));
        assertFalse(MatchItems.restriction("refillable", List.of("refillable"), "mid").isBlank());
        assertFalse(MatchItems.restriction("biscuit", List.of(), "bot").isBlank());
        assertEquals(5, MatchItems.sellPrice(MatchItems.find("biscuit")));
        assertEquals(50, MatchItems.find("potion").price());
        assertEquals(150, MatchItems.find("refillable").price());
        for (var item : MatchItems.SPELLS) {
            assertFalse(MatchItems.consumable(item.id()));
            assertFalse(MatchItems.restriction(item.id(), List.of(), "").isBlank());
            assertFalse(MatchItems.ALL.contains(item));
        }
    }
}
