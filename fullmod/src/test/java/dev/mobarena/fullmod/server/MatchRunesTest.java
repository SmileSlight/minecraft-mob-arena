package dev.mobarena.fullmod.server;

import com.mojang.serialization.JsonOps;
import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.api.stat.StatModifier;
import dev.mobarena.combat.engine.stat.DirtyStatBlock;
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
                "300000111020", "300000310020", "300000110030", "320000110020", "30000011002０")) {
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

    @Test public void statSourcesStackWithEquipmentAndClearOnExit() {
        var stats = new DirtyStatBlock(MainThreadGuard.ownerThread());
        var attack = new StatKey("attack_damage");
        var health = new StatKey("health");
        var speed = new StatKey("attack_speed");
        var armor = new StatKey("armor");
        stats.setBase(speed, .8);
        stats.put(new StatModifier(new SourceKey("match/economy/slot/2"), attack, StatModifier.Operation.FLAT, 12));
        var effects = new RuneEffects(WALL);
        effects.apply(stats, 0);
        assertEquals(22, stats.value(attack), EPS);
        assertEquals(80, stats.value(health), EPS);
        assertEquals(.8 * 1.06, stats.value(speed), EPS);
        assertEquals(10, stats.value(armor), EPS);
        effects.hit(1, false, false);
        assertTrue(effects.consume());
        effects.apply(stats, 1);
        assertEquals(28, stats.value(armor), EPS);
        assertEquals(18, stats.value(new StatKey("magic_resist")), EPS);
        assertTrue(effects.expire(81));
        stats.clearSourcePrefix(RuneEffects.SOURCE);
        effects.apply(stats, 81);
        assertEquals(10, stats.value(armor), EPS);
        stats.clearSourcePrefix(RuneEffects.SOURCE);
        assertEquals(12, stats.value(attack), EPS);
        assertEquals(0, stats.value(health), EPS);
        assertEquals(.8, stats.value(speed), EPS);
    }

    private static RuneEffects key(int path, int index) {
        return new RuneEffects(RuneBook.pick(RuneBook.pick(WALL, 0, path), 1, index));
    }

    @Test public void flurryAndSparkRespectCadenceCapAndDeath() {
        for (int path : List.of(0, 2)) {
            var effect = key(path, 0);
            int interval = path == 0 ? 8 : 10;
            for (int now = 0; now <= interval * 7; now++) {
                effect.hit(now, true, false);
                assertEquals(Math.min(1 + now / interval, path == 0 ? 5 : 4), effect.layers(now));
            }
            effect.died();
            assertFalse(effect.consume());
            assertEquals(0, effect.layers(interval * 7));
        }
    }

    @Test public void echoRequiresThreeHitsInOneWindowAndCooldownSurvivesDeath() {
        var effect = key(0, 1);
        for (int t : List.of(20, 99, 100, 101)) effect.hit(t, true, false);
        assertFalse(effect.consume());
        effect.hit(102, true, false);
        assertTrue(effect.consume());
        assertEquals(40, effect.remaining(102));
        effect.died();
        for (int t : List.of(130, 155, 261)) effect.hit(t, true, false);
        assertFalse(effect.consume());
        for (int t : List.of(262, 265, 272)) effect.hit(t, true, false);
        assertTrue(effect.consume());
    }

    @Test public void keystonesRequireCorrectSideHealthAndCooldown() {
        for (int path : List.of(1, 2, 3, 4)) for (int index : List.of(0, 1)) {
            RuneEffects effect = key(path, index);
            if (effect.stone.id().equals("spark")) continue;
            if (effect.stone.id().equals("shower")) {
                assertTrue(effect.canHeal(8));
                effect.healed(8);
                assertFalse(effect.canHeal(207));
                assertTrue(effect.canHeal(208));
                continue;
            }
            boolean offense = path < 3;
            effect.hit(1, !offense, true);
            assertFalse(effect.consume());
            if (index == 1 && (path == 1 || path == 3)) {
                effect.hit(2, offense, false);
                assertFalse(effect.consume());
            }
            effect.hit(3, offense, true);
            assertTrue(effect.stone.id(), effect.consume());
            effect.hit(4, offense, true);
            assertFalse(effect.consume());
            effect.hit(403, offense, true);
            assertTrue(effect.consume());
        }
    }
}
