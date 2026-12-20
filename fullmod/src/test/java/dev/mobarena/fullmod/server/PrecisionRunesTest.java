package dev.mobarena.fullmod.server;

import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

import static dev.mobarena.fullmod.server.PrecisionRunes.*;
import static org.junit.Assert.*;

public final class PrecisionRunesTest {
    private static final double EPS = 1e-8;
    private static final UUID A = new UUID(0, 1), B = new UUID(0, 2);

    @Test public void pressTheAttackTracksOneVictimAndOnlyBurstsOnceUntilCombatEnds() {
        var mark = new Pressure();
        assertFalse(mark.basic(A, 0, 360));
        assertFalse(mark.basic(A, 40, 360));
        assertFalse(mark.basic(B, 80, 360));
        assertEquals(1, mark.stacks(80));
        assertFalse(mark.basic(B, 120, 360));
        assertTrue(mark.basic(B, 160, 360));
        assertFalse(mark.active(A, 160));
        assertTrue(mark.active(B, 160));
        assertFalse(mark.basic(B, 200, 360));
        assertTrue(mark.extend(B, 559, 360));
        assertFalse(mark.extend(A, 900, 360));
        assertTrue(mark.active(B, 918));
        assertFalse(mark.active(B, 919));
        assertFalse(mark.basic(B, 919, 360));
        assertEquals(1, mark.stacks(919));
        mark.clear();
        assertFalse(mark.marked(B));
    }

    @Test public void lethalTempoCapsRefreshesAndExpiresAfterSixSecondsWithoutHits() {
        var tempo = new Momentum();
        for (int i = 1; i <= 6; i++) assertFalse(tempo.gain(i * 40, 360, 1, 6));
        assertEquals(6, tempo.stacks(240));
        assertTrue(tempo.gain(599, 360, 1, 6));
        assertFalse(tempo.expired(958));
        assertTrue(tempo.expired(959));
        assertEquals(0, tempo.stacks(960));
        assertFalse(tempo.expired(960));
        assertEquals(39, tempoDamage(30, 1.04, .8), EPS);
        assertEquals(29.76, tempoDamage(24, .992, .8), EPS);
        assertEquals(9, tempoDamage(9, .5, .8), EPS);
        assertEquals(10, tempoDamage(10, 0, 0), EPS);
    }

    @Test public void conquerorCountsRangedBasicsAndSkillsAndCannotKeepExpiredStacks() {
        var conq = new Momentum();
        assertFalse(conq.gain(0, 300, 1, 12));
        for (int i = 1; i <= 5; i++) assertFalse(conq.gain(i, 300, 2, 12));
        assertEquals(11, conq.stacks(6));
        assertFalse(conq.gain(6, 300, 2, 12));
        assertEquals(12, conq.stacks(6));
        assertTrue(conq.gain(7, 300, 1, 12));
        assertFalse(conq.gain(307, 300, 2, 12));
        assertEquals(2, conq.stacks(308));
    }

    @Test public void fleetEnergizesByMovementAndOnlyPenalizesRangedMinionHealing() {
        double charge = MarksmanGear.energized(0, 0, true);
        for (int i = 0; i < 3; i++) charge = MarksmanGear.energized(charge, 6, false);
        assertEquals(81, charge, EPS);
        assertEquals(81, MarksmanGear.energized(charge, 50, false), EPS);
        assertEquals(100, MarksmanGear.energized(charge, 5, false), EPS);
        assertEquals(10, fleetHeal(10, 0, 0, false), EPS);
        assertEquals(150, fleetHeal(130, 100, 200, false), EPS);
        assertEquals(15, fleetHeal(130, 100, 200, true), EPS);
    }

    @Test public void presenceLimitsResourceRefundsToManaAndEnergyAndTriumphUsesMissingHp() {
        assertEquals(6, restore("mana", 500, 6, false, false), EPS);
        assertEquals(40, restore("mana", 500, 50, true, false), EPS);
        assertEquals(6, restore("energy", 100, 50, true, false), EPS);
        assertEquals(15, restore("energy", 100, 50, true, true), EPS);
        assertEquals(75, restore("mana", 500, 50, false, true), EPS);
        assertEquals(0, restore("rage", 100, 50, false, true), EPS);
        assertEquals(0, restore("heat", 100, 50, true, false), EPS);
        assertEquals(95, triumph(1100, 2000), EPS);
        assertEquals(50, triumph(2000, 2000), EPS);
    }

    @Test public void legendPointsDistinguishEscortsLaneUnitsAndEpicMonsters() {
        String prefix = "mobarena.object.unit.";
        assertEquals(4, points(prefix + "FRONT.1"));
        assertEquals(4, points(prefix + "CANNON.0"));
        assertEquals(25, points(prefix + "WOLVES.-1"));
        assertEquals(0, points(prefix + "SMALL_WOLF.-1"));
        assertEquals(100, points(prefix + "HERALD.-1"));
        assertEquals(100, points(prefix + "BARON.-1"));
        assertEquals(100, points(prefix + "DRAGON.-1"));
        assertEquals(0, points(prefix + "TOWER.1"));
        assertEquals(0, points(""));
    }

    @Test public void legendCapsAreDifferentAndStatsAddToTheExistingBuild() {
        var stats = new HashMap<String, Double>();
        legendStats(stats, 99, true, false, false);
        assertEquals(.03, stats.get("attack_speed"), EPS);
        stats.put("attack_speed", .5);
        legendStats(stats, 1500, true, false, false);
        assertEquals(.68, stats.get("attack_speed"), EPS);
        legendStats(stats, 1499, false, true, false);
        assertEquals(.049, stats.get("life_steal"), EPS);
        assertFalse(stats.containsKey("health"));
        stats.clear();
        legendStats(stats, 1600, false, true, false);
        assertEquals(.0525, stats.get("life_steal"), EPS);
        assertEquals(85, stats.get("health"), EPS);
        legendStats(stats, 1500, false, false, true);
        assertEquals(15, stats.get("basic_haste"), EPS);
        assertFalse(stats.containsKey("ability_haste"));
        assertFalse(stats.containsKey("ultimate_haste"));
    }

    @Test public void aLockedPageEnablesOnlyItsSelectedLegendAndClearsFleetOnDeath() {
        var gear = new Gear(null, List.of(), new LaneQuest());
        var precision = gear.effect(PrecisionRunes.class);
        gear.runes = new RuneEffects("020001110000");
        assertTrue(gear.runes.has("fleet"));
        assertTrue(gear.runes.has("alacrity"));
        var stats = new HashMap<String, Double>();
        precision.stats(gear, stats);
        assertEquals(1, stats.size());
        assertEquals(.03, stats.get("attack_speed"), EPS);
        gear.runes.display(gear, "fleet", 99, 0);
        assertEquals(99, gear.runes.layers(2000));
        precision.death(gear, null);
        assertEquals(0, gear.runes.layers(2001));
    }

    @Test public void finishersUseStrictHealthThresholdsAndLastStandScalesToElevenPercent() {
        assertEquals(1, finisher(true, false, false, .4, .1), EPS);
        assertEquals(1.08, finisher(true, false, false, .399, .1), EPS);
        assertEquals(1, finisher(false, true, false, .6, .1), EPS);
        assertEquals(1.08, finisher(false, true, false, .601, .1), EPS);
        assertEquals(1, finisher(false, false, true, .7, .6), EPS);
        assertEquals(1.08, finisher(false, false, true, .7, .45), EPS);
        assertEquals(1.11, finisher(false, false, true, .7, .3), EPS);
        assertEquals(1.11, finisher(false, false, true, .7, .1), EPS);
    }
}
