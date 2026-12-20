package dev.mobarena.fullmod.server;

import com.mojang.serialization.JsonOps;
import dev.mobarena.fullmod.match.RuneBook;
import java.util.HashSet;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class MatchRunesTest {
    private static final String WALL = "300000110020";
    private static final double EPS = 1e-8;

    @Test public void invalidPagesCannotBeSavedOrUsed() {
        assertTrue(RuneBook.valid(WALL));
        for (String value : List.of("", WALL + "0", "31000/110020", "300003110020", "300000000020",
                "300000111020", "300000410020", "300000110030", "330000110020", "30000011002０")) {
            assertFalse(value, RuneBook.valid(value));
            assertTrue(RuneBook.chosen(value).isEmpty());
            assertSame(RuneTemplates.EMPTY, RuneTemplates.EMPTY.save(0, value));
        }
    }

    @Test public void persistentPagesRoundTripAndRecoverFromDamagedSlots() {
        var page = RuneTemplates.EMPTY.save(0, WALL).use(0);
        String second = RuneBook.recommend("skeleton", "bot");
        var multiple = page.save(3, second);
        assertEquals(WALL, multiple.select(second));
        assertEquals(second, multiple.use(3).select(WALL));
        assertEquals(second, multiple.use(-1).select(second));
        assertSame(multiple, multiple.use(2));
        assertSame(multiple, multiple.save(4, second));
        var json = RuneTemplates.CODEC.encodeStart(JsonOps.INSTANCE, multiple).getOrThrow();
        assertEquals(multiple, RuneTemplates.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        var bad = new RuneTemplates(List.of("bad", second), 0);
        assertEquals(-1, bad.defaultSlot());
        assertEquals(List.of("", second, "", ""), bad.pages());
        assertEquals(WALL, bad.select(WALL));
        assertEquals("", page.pages().get(3));
    }

    @Test public void pathsSwapAndEachPairOfSecondaryRowsCanBeChosen() {
        String code = RuneBook.pick(WALL, 5, 3);
        assertEquals('0', code.charAt(0));
        assertEquals('3', code.charAt(5));
        var pairs = new HashSet<Integer>();
        for (int i = 0; i < 3; i++) {
            int skip = code.substring(6, 9).indexOf('0');
            pairs.add(skip);
            code = RuneBook.pick(code, 6 + skip, 2);
            assertTrue(RuneBook.valid(code));
        }
        assertEquals(3, pairs.size());
        for (String hero : List.of("skeleton", "pillager", "zombie", "slime", "ghast", "bee",
                "warden", "guardian", "elder_guardian", "wither", "cave_spider", "spider", "unknown")) {
            for (String lane : List.of("top", "mid", "bot", "support", "jungle", "auto")) {
                String page = RuneBook.recommend(hero, lane);
                assertTrue(hero + " " + lane, RuneBook.valid(page));
                for (int index = 0; index < page.length(); index++) for (int choice = -1; choice <= 5; choice++) {
                    String edited = RuneBook.pick(page, index, choice);
                    assertTrue(edited, RuneBook.valid(edited));
                    var selected = RuneBook.chosen(edited);
                    assertEquals(9, selected.stream().map(RuneBook.Rune::id).distinct().count());
                }
            }
        }
    }

    @Test public void shardsAlwaysFollowTheCurrentLevelAndDamagePreference() {
        var runes = new RuneEffects("300000110000");
        var stats = new java.util.HashMap<String,Double>();
        runes.shards(stats, 18, false);
        assertEquals(10.8, stats.get("attack_damage"), EPS);
        assertEquals(65, stats.get("health"), EPS);
        stats.clear();
        runes.shards(stats, 1, true);
        assertEquals(18, stats.get("ability_power"), EPS);
        assertFalse(stats.containsKey("attack_damage"));
        var growth = new RuneEffects("300000110122");
        for (int level : List.of(1, 6, 11, 18)) {
            stats.clear();
            growth.shards(stats, level, true);
            assertEquals(.1, stats.get("attack_speed"), EPS);
            assertEquals(20 * level, stats.get("health"), EPS);
        }
    }

    @Test public void tenacityShardIncludesSlowResistanceAndTheSecondRowGrantsMovement() {
        var stats = new java.util.HashMap<String,Double>();
        new RuneEffects("300000110211").shards(stats, 10, false);
        assertEquals(.025, stats.get("move_speed"), EPS);
        assertEquals(8, stats.get("ability_haste"), EPS);
        assertEquals(.15, stats.get("slow_resist"), EPS);
        assertEquals(.15, stats.get("tenacity"), EPS);
    }

    @Test public void repeatedHitsOfOneCastDoNotCountAsIndependentAttacks() {
        var hit = new RuneEffects.Contact();
        var one = java.util.UUID.randomUUID();
        hit.land(one);
        assertTrue(hit.first);
        assertTrue(hit.independent);
        hit.land(one);
        assertFalse(hit.first);
        assertFalse(hit.independent);
        hit.land(java.util.UUID.randomUUID());
        assertFalse(hit.first);
        assertTrue(hit.independent);
    }
}
