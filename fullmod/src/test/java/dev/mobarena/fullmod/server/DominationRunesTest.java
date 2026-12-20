package dev.mobarena.fullmod.server;

import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public class DominationRunesTest {
    private static final UUID A = new UUID(0, 1), B = new UUID(0, 2);
    private static final double EPS = 1e-8;

    @Test public void threeIndependentContactsOnOneChampionAndGlobalProcReset() {
        var combo = new DominationRunes.Combo();
        assertEquals(1, combo.add(A, 0, 180));
        assertEquals(1, combo.add(B, 1, 180));
        assertEquals(2, combo.add(A, 90, 180));
        assertEquals(2, combo.add(B, 91, 180));
        assertEquals(3, combo.add(A, 180, 180));
        assertEquals(1, combo.add(B, 181, 180));
    }

    @Test public void electrocuteDropsOnlyExpiredHitsAndResetsWhenEitherPlayerDies() {
        var combo = new DominationRunes.Combo();
        assertEquals(1, combo.add(A, 0, 180));
        assertEquals(2, combo.add(A, 100, 180));
        assertEquals(2, combo.add(A, 181, 180));
        assertEquals(3, combo.add(A, 280, 180));
        combo.add(A, 1500, 180);
        combo.add(B, 1501, 180);
        combo.forget(A);
        assertEquals(1, combo.add(A, 1502, 180));
        assertEquals(2, combo.add(B, 1503, 180));
        combo.clear();
        assertEquals(1, combo.add(B, 1504, 180));
        assertEquals(1, combo.add(B, 1685, 180));
    }

    @Test public void darkHarvestOnlyProcsBelowHalfAndSpendsPriorSouls() {
        var harvest = new DominationRunes.Harvest();
        double scaling = DominationRunes.ratio(100, 200);
        assertEquals(20, scaling, EPS);
        assertFalse(harvest.available(0, 500, 1000));
        assertFalse(harvest.available(0, 0, 1000));
        assertTrue(harvest.available(0, 499, 1000));
        assertEquals(40, harvest.consume(0, 2100, scaling), EPS);
        assertFalse(harvest.available(2099, 499, 1000));
        assertTrue(harvest.available(2100, 499, 1000));
        assertEquals(49, harvest.consume(2100, 2100, scaling), EPS);
        assertEquals(0, DominationRunes.ratio(-15, 0), EPS);
    }

    @Test public void darkHarvestTakedownNeverExtendsRemainingCooldown() {
        var harvest = new DominationRunes.Harvest();
        assertFalse(harvest.takedown(0, 90));
        harvest.consume(1, 2100, 0);
        // A kill caused by Harvest itself shortens the new 35s cooldown in the same engine tick.
        assertTrue(harvest.takedown(1, 90));
        assertFalse(harvest.takedown(2, 90));
        assertFalse(harvest.available(90, 1, 3));
        assertTrue(harvest.available(91, 1, 3));
        assertEquals(29, harvest.consume(91, 2100, 0), EPS);
    }

    @Test public void hailBuffsExactlyThreeDrawsAndNeedsTenSecondsOutOfCombat() {
        var hail = new DominationRunes.Hail();
        assertEquals(1.10, DominationRunes.attackSpeed(false), EPS);
        assertEquals(.80, DominationRunes.attackSpeed(true), EPS);
        assertEquals(1, hail.attack(0, -1, 180, 600));
        assertEquals(2, hail.attack(180, 15, 180, 600));
        assertEquals(3, hail.attack(360, 195, 180, 600));
        assertEquals(0, hail.attack(361, 195, 180, 600));
        assertEquals(0, hail.attack(960, 376, 180, 600));
        assertEquals(1, hail.attack(976, 376, 180, 600));
        assertEquals(0, hail.attack(1157, 976, 180, 600));
        assertEquals(1, hail.attack(1576, 976, 180, 600));
        hail.stop();
        assertEquals(0, hail.attack(1577, 1576, 180, 600));
    }

    @Test public void visionStackCapAndAdaptiveMilestoneIncludeTheFinalBonusOnce() {
        for (int i = 0; i < 10; i++) assertEquals(i * 2, DominationRunes.visionForce(i));
        assertEquals(30, DominationRunes.visionForce(10));
        assertEquals(18, DominationRunes.visionForce(11) * .6, EPS);
    }

    @Test public void wardsOnlyFeedTheirOwnRowAndPermanentBonusesSurviveDeath() {
        var gear = new Gear(null, List.of("shard"), new LaneQuest());
        gear.runes = new RuneEffects("100020110000");
        assertTrue(gear.runes.has("zombie_ward"));
        assertTrue(gear.runes.has("ultimate_hunter"));
        var path = gear.effect(DominationRunes.class);
        path.ward(gear, false);
        assertFalse(gear.dirty);
        for (int i = 0; i < 12; i++) path.ward(gear, true);
        assertTrue(gear.dirty);
        path.death(gear, null);
        var stats = new HashMap<String, Double>();
        path.stats(gear, stats);
        assertEquals(18, stats.get("attack_damage"), EPS);
        assertEquals(6, stats.get("ultimate_haste"), EPS);
        assertFalse(stats.containsKey("ability_power"));

        var mage = new Gear(null, List.of("spark"), new LaneQuest());
        mage.runes = new RuneEffects("100120110000");
        assertTrue(mage.runes.has("ghost_poro"));
        var magePath = mage.effect(DominationRunes.class);
        magePath.ward(mage, true);
        assertFalse(mage.dirty);
        magePath.ward(mage, false);
        stats.clear();
        magePath.stats(mage, stats);
        assertEquals(2, stats.get("ability_power"), EPS);
        assertFalse(stats.containsKey("attack_damage"));
    }

    @Test public void huntersCountDistinctVictimsAcrossKillsAndAssistsForTheEntireMatch() {
        var hunters = new DominationRunes.Hunters();
        int gold = 0;
        assertEquals(6, DominationRunes.ultimateHaste(hunters.distinct()));
        for (int i = 1; i <= 5; i++) {
            UUID victim = new UUID(0, i);
            int n = hunters.acquire(victim);
            assertEquals(i, n);
            gold += DominationRunes.treasure(n);
            assertEquals(0, DominationRunes.treasure(hunters.acquire(victim)));
            assertEquals(6 + 5 * i, DominationRunes.ultimateHaste(hunters.distinct()));
        }
        assertEquals(450, gold);
        assertEquals(0, hunters.acquire(new UUID(0, 6)));
        assertEquals(5, hunters.distinct());
        assertEquals(31, DominationRunes.ultimateHaste(hunters.distinct()));
    }
}
