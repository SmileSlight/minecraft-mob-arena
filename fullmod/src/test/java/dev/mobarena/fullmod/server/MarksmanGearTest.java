package dev.mobarena.fullmod.server;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.MatchItems;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.Test;
import static dev.mobarena.fullmod.server.MarksmanGear.*;
import static org.junit.Assert.*;

public final class MarksmanGearTest {
    private static final double EPS = 1e-7;

    @Test public void everyHeroHasSeasonCriticalDamageWithAndWithoutInfinity() throws IOException {
        try (var input = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(input);
            var heroes = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions");
            assertFalse(heroes.entrySet().isEmpty());
            for (var hero : heroes.entrySet()) {
                var stats = hero.getValue().getAsJsonObject().getAsJsonObject("stats");
                double multiplier = stats.get("crit_multiplier").getAsDouble();
                assertEquals(hero.getKey(), 1.75, multiplier, EPS);
                assertEquals(hero.getKey(), 2.15, multiplier + MatchItems.find("infinity").stats().get("crit_multiplier"), EPS);
            }
        }
    }

    @Test public void seasonCatalogSuppliesThePassiveAttributesUsedByTheEffects() {
        assertEquals(Set.of("infinity", "kraken", "dominik", "mortal", "bloodthirster", "collector", "essence",
                        "phantom_dancer", "hurricane", "rapidfire", "statikk", "ruined_king", "guinsoo", "nashor", "terminus"),
                MatchItems.ALL.stream().filter(row -> "射手".equals(row.category())).map(MatchItems.Item::id)
                        .collect(Collectors.toSet()));
        assertEquals(.35, MatchItems.find("dominik").stats().get("armor_penetration_percent"), EPS);
        assertEquals(.30, MatchItems.find("mortal").stats().get("armor_penetration_percent"), EPS);
        assertEquals(.15, MatchItems.find("bloodthirster").stats().get("life_steal"), EPS);
        double ap = MatchItems.find("guinsoo").stats().get("ability_power") + MatchItems.find("nashor").stats().get("ability_power");
        assertEquals(61.5, magicDamage(true, true, false, ap), EPS);
        assertEquals(21, essence(MatchItems.find("essence").stats().get("attack_damage")), EPS);
    }

    @Test public void mortalWoundsApplyToSecondaryPhysicalDamageButNotMagicOrExecutions() {
        assertTrue(inflictsWounds("physical"));
        assertTrue(inflictsWounds("physical_periodic"));
        assertTrue(inflictsWounds("physical_projectile"));
        assertFalse(inflictsWounds("magic"));
        assertFalse(inflictsWounds("magic_periodic"));
        assertFalse(inflictsWounds("true_execute"));
    }

    @Test public void krakenUsesPreImpactHealthMissingFractionAndTheRangedPenalty() {
        assertEquals(150, krakenDamage(1, false, 1), EPS);
        assertEquals(120, krakenDamage(1, true, 1), EPS);
        assertEquals(200, krakenDamage(18, true, .5), EPS);
        assertEquals(300, krakenDamage(18, false, 0), EPS);
        assertEquals(240, krakenDamage(30, true, -.1), EPS);
        assertEquals(150, krakenDamage(0, false, 1.2), EPS);
    }

    @Test public void collectorRequiresPositiveLifeStrictlyBelowFivePercent() {
        assertFalse(executable(0, 800));
        assertFalse(executable(40, 800));
        assertTrue(executable(39.99, 800));
        assertFalse(executable(401, 8000));
        assertTrue(executable(399, 8000));
    }

    @Test public void onlyTheUnspentPartOfLifestealCanRefillTheShield() {
        assertEquals(50, bloodCap(1), EPS);
        assertEquals(165, bloodCap(18), EPS);
        assertEquals(10, overheal(40, 45, 10, 1), EPS);
        assertEquals(25, overheal(40, 25, 10, 1), EPS);
        assertEquals(50, overheal(60, 0, 3, 1), EPS);
        assertEquals(165, overheal(60, 0, 150, 18), EPS);
        assertEquals(70, overheal(60, 0, 10, 18), EPS);
    }

    @Test public void rapidFireCountsMovementAndAttacksWithoutChargingFromRecall() {
        double accumulated = 0;
        for (int i = 0; i < 240; i++) accumulated = energized(accumulated, .1, false);
        assertEquals(100, accumulated, 0);
        assertEquals(31, energized(25, 0, true), EPS);
        assertEquals(31, energized(25, 22, true), EPS);
        assertEquals(100, energized(98, 0, true), EPS);
        assertEquals(.7, rapidRange(2), EPS);
        assertEquals(1.5, rapidRange(7.5), EPS);
    }

    @Test public void onlyConsecutiveHitsAgainstTheSameChampionStealSpeed() {
        var counter = new ThreeHits();
        UUID first = new UUID(0, 1), second = new UUID(0, 2);
        long lease = EngineClock.secondsToTicks(6);
        assertFalse(counter.hit(first, 0, lease));
        assertFalse(counter.hit(first, 1, lease));
        assertFalse(counter.hit(second, 2, lease));
        assertFalse(counter.hit(second, 3, lease));
        assertFalse(counter.hit(second, 3 + lease, lease));
        assertFalse(counter.hit(second, 4 + lease, lease));
        assertTrue(counter.hit(second, 5 + lease, lease));
        assertFalse(counter.hit(second, 6 + lease, lease));
        counter.clear();
        assertFalse(counter.hit(second, 7 + lease, lease));
        assertFalse(counter.hit(second, 8 + lease, lease));
    }

    @Test public void ragebladePhantomStrikeStartsAfterFourStacksAndCannotCrossAnExpiredWindow() {
        var rage = new Rageblade();
        long window = EngineClock.secondsToTicks(3);
        for (int i = 1; i <= 10; i++) {
            assertEquals(i == 7 || i == 10, rage.attack(i, window));
            assertEquals(.08 * Math.min(i, 4), rage.speed(), EPS);
        }
        assertFalse(rage.attack(10 + window, window));
        assertEquals(.08, rage.speed(), EPS);
        rage.clear();
        assertEquals(0, rage.speed(), EPS);
    }

    @Test public void terminusAlternatesDoubleResistanceAndDoublePenetrationAndCapsEachAtThree() {
        var bow = new Balance();
        long window = EngineClock.secondsToTicks(5);
        for (int i = 1; i <= 9; i++) {
            bow.hit(i, window);
            int light = Math.min(3, (i + 1) / 2), dark = Math.min(3, i / 2);
            assertEquals(7 * light, bow.resist(1), EPS);
            assertEquals(8 * light, bow.resist(18), EPS);
            assertEquals(.1 * dark, bow.penetration(), EPS);
        }
        bow.hit(9 + window, window);
        assertEquals(8, bow.resist(18), EPS);
        assertEquals(0, bow.penetration(), EPS);
    }

    @Test public void onHitBonusesUseTheCorrectApBonusAdAndCurrentHealthScaling() {
        assertEquals(15, essence(0), EPS);
        assertEquals(25, essence(100), EPS);
        assertEquals(80, bladeDamage(1000, false), EPS);
        assertEquals(50, bladeDamage(1000, true), EPS);
        assertEquals(45, toothDamage(200), EPS);
        assertEquals(105, magicDamage(true, true, true, 200), EPS);
        assertEquals(60, magicDamage(true, false, true, 200), EPS);
        assertEquals(0, magicDamage(false, false, false, 100), EPS);
    }
}
