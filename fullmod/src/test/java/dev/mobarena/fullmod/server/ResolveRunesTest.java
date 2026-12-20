package dev.mobarena.fullmod.server;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.api.stat.StatModifier;
import dev.mobarena.combat.engine.stat.DirtyStatBlock;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

import static org.junit.Assert.*;

public final class ResolveRunesTest {
    private static final double EPS = 1e-8;

    @Test public void graspRequiresCombatAndOneHeroBasicEachCycle() {
        var clock = new ResolveRunes.Grasp();
        assertFalse(clock.contact(0, 240, 300, true));
        assertFalse(clock.contact(239, 240, 300, true));
        assertFalse(clock.contact(240, 240, 300, false));
        assertTrue(clock.contact(240, 240, 300, true));
        assertFalse(clock.contact(240, 240, 300, true));
        assertTrue(clock.contact(480, 240, 300, true));
        assertFalse(clock.contact(780, 240, 300, true));
        clock.reset();
        assertFalse(clock.armed(1050, 240));
        assertEquals(35, ResolveRunes.graspDamage(false, 1000), EPS);
        assertEquals(21, ResolveRunes.graspDamage(true, 1000), EPS);
        assertEquals(13, ResolveRunes.graspHeal(false, 1000), EPS);
        assertEquals(7.8, ResolveRunes.graspHeal(true, 1000), EPS);
        assertEquals(7, ResolveRunes.graspHealth(false));
        assertEquals(4, ResolveRunes.graspHealth(true));
    }

    @Test public void aftershockAndFontDistinguishRootsFromSlowsAndOtherCrowdControl() {
        for (var control : List.of("sleep", "root", "airborne", "taunt", "suppression", "stun", "grab")) {
            assertTrue(control, ResolveRunes.immobilizes(control));
            assertTrue(control, ResolveRunes.fontTrigger(control));
        }
        assertTrue(ResolveRunes.fontTrigger("slow"));
        assertFalse(ResolveRunes.immobilizes("slow"));
        for (var control : List.of("grounded", "attack_slow", "blind", "silence", "disarm"))
            assertFalse(control, ResolveRunes.fontTrigger(control));
        assertEquals(35, ResolveRunes.resist(-20, 80), EPS);
        assertEquals(75, ResolveRunes.resist(50, 80), EPS);
        assertEquals(80, ResolveRunes.resist(200, 80), EPS);
        assertEquals(150, ResolveRunes.resist(200, 150), EPS);
        assertEquals(105, ResolveRunes.shockDamage(25, 1000), EPS);
        assertEquals(200, ResolveRunes.shockDamage(120, 1000), EPS);
    }

    @Test public void guardianUsesRollingDamageOrAThreatOfImmediateDeath() {
        var first = new ResolveRunes.Pressure();
        var second = new ResolveRunes.Pressure();
        assertFalse(first.threatened(1, 150, 45, 90, 500));
        assertFalse(first.threatened(151, 150, 45, 90, 500));
        assertFalse(second.threatened(151, 150, 45, 90, 500));
        assertTrue(first.threatened(300, 150, 45, 90, 500));
        assertTrue(second.threatened(305, 150, 35, 90, 35));
        assertEquals(150, ResolveRunes.ward(45, 200, 1000), EPS);
        assertEquals(225, ResolveRunes.ward(120, 200, 1000), EPS);
        var simultaneous = new ResolveRunes.Pressure();
        assertFalse(simultaneous.threatened(0, 150, 40, 90, 85));
        assertFalse(simultaneous.threatened(0, 150, 40, 90, 45));
        assertTrue(simultaneous.threatened(0, 150, 10, 90, 30));
    }

    @Test public void demolishUsesTotalHealthButShieldBashUsesBonusHealthAndFreshShield() {
        assertFalse(ResolveRunes.towerReady(null, 500, 180, true));
        assertFalse(ResolveRunes.towerReady(15L, 194, 180, true));
        assertTrue(ResolveRunes.towerReady(15L, 195, 180, true));
        assertFalse(ResolveRunes.towerReady(15L, 195, 180, false));
        assertEquals(450, ResolveRunes.towerBonus(1000), EPS);
        assertEquals(90, ResolveRunes.bash(5, 0, 1000), EPS);
        assertEquals(62, ResolveRunes.bash(30, 1000, 200), EPS);
    }

    @Test public void platingOnlyConsumesThreeDirectHitsFromTheOriginalChampionWithinItsWindow() {
        var plates = new ResolveRunes.Plating();
        var attacker = new UUID(1, 1);
        var other = new UUID(1, 2);
        plates.arm(attacker, 90);
        assertEquals(100, plates.protect(other, 10, 100, 30), EPS);
        assertEquals(70, plates.protect(attacker, 15, 100, 30), EPS);
        assertEquals(0, plates.protect(attacker, 20, 20, 30), EPS);
        assertEquals(40, plates.protect(attacker, 89, 100, 60), EPS);
        assertEquals(100, plates.protect(attacker, 89, 100, 60), EPS);
        plates.arm(attacker, 200);
        assertEquals(100, plates.protect(attacker, 200, 100, 60), EPS);
    }

    @Test public void unflinchingOutlastsTheLongestConcurrentControlByTwoSeconds() {
        long first = ResolveRunes.grace(100, 0, 90, 120);
        assertEquals(310, first);
        long shorter = ResolveRunes.grace(130, first, 20, 120);
        assertEquals(first, shorter);
        long extended = ResolveRunes.grace(175, shorter, 90, 120);
        assertEquals(385, extended);
    }

    @Test public void secondWindNeverStacksOrStarvesWhenRefreshesAreMoreFrequentThanTicks() {
        for (int hz : new int[]{20, 60, 120}) {
            var wind = new ResolveRunes.Wind();
            long interval = hz / 2;
            double total = 0;
            for (int t = 0; t < hz; t++) {
                wind.renew(t, hz * 10, interval, 500);
                total += wind.payout(t, interval);
            }
            wind.renew(hz, hz * 10, interval, 1000);
            for (int t = hz; t < 15 * hz; t++) total += wind.payout(t, interval);
            assertEquals(2.3 + 43, total, EPS);
            wind.renew(15 * hz, 10 * hz, interval, 1000);
            wind.reset();
            assertEquals(0, wind.payout(25 * hz, interval), EPS);
        }
    }

    @Test public void overgrowthAndConditioningMultiplyEveryFlatSourceExactlyOnce() {
        assertEquals(0, ResolveRunes.growth(7));
        assertEquals(3, ResolveRunes.growth(8));
        assertEquals(42, ResolveRunes.growth(119));
        assertEquals(45, ResolveRunes.growth(120));
        var stats = new DirtyStatBlock(MainThreadGuard.ownerThread());
        var hp = new StatKey("health");
        var armor = new StatKey("armor");
        var mr = new StatKey("magic_resist");
        stats.setBase(hp, 1000);
        stats.setBase(armor, 100);
        stats.setBase(mr, 50);
        ResolveRunes.percent(stats, false, 119);
        assertEquals(1000, stats.value(hp), EPS);
        assertEquals(100, stats.value(armor), EPS);
        var gear = new SourceKey("match/economy/items");
        stats.put(new StatModifier(gear, hp, StatModifier.Operation.FLAT, 345));
        stats.put(new StatModifier(gear, armor, StatModifier.Operation.FLAT, 8));
        for (int i = 0; i < 10; i++) ResolveRunes.percent(stats, true, 120);
        assertEquals(1345 * 1.035, stats.value(hp), EPS);
        assertEquals(108 * 1.03, stats.value(armor), EPS);
        assertEquals(50 * 1.03, stats.value(mr), EPS);
        stats.clearSourcePrefix(new SourceKey("match/runes"));
        assertEquals(1345, stats.value(hp), EPS);
        assertEquals(108, stats.value(armor), EPS);
    }
}
