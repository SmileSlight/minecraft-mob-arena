package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class TankGearTest {
    @Test public void heartsteelNeedsContinuousProximityAndUsesItemHealth() {
        long start = 178;
        long three = EngineClock.secondsToTicks(3);
        assertFalse(TankGear.charged(-1, start + three, three));
        assertFalse(TankGear.charged(start, start + three - 1, three));
        assertTrue(TankGear.charged(start, start + three, three));
        assertFalse(TankGear.charged(start + three, start + three, three));
        assertEquals(124, TankGear.steelDamage(900), .0001);
        assertEquals(9.92, TankGear.steelDamage(900) * .08, .0001);
    }

    @Test public void immolateAndRadianceUseDistinctDamageAndOnlySunfireBonusesMonsters() {
        assertEquals(30, TankGear.sunfireDamage(1000, false), .001);
        assertEquals(45, TankGear.sunfireDamage(1000, true), .001);
        assertEquals(25, TankGear.radianceDamage(1000, false), .001);
        assertEquals(55, TankGear.radianceDamage(1000, true), .001);
        assertEquals(60, TankGear.drainDamage(1, 1000), .001);
        assertEquals(80, TankGear.drainDamage(18, 1000), .001);
    }

    @Test public void defensesIgnoreBaseArmorAndNonCriticalDamage() {
        assertEquals(27.5, TankGear.thorns(75), .001);
        assertEquals(20, TankGear.thorns(-25), .001);
        assertEquals(70, TankGear.criticalDamage(100, true), .001);
        assertEquals(100, TankGear.criticalDamage(100, false), .001);
    }

    @Test public void natureRefreshesItsEightLayerCapAndJakshoCannotScaleItself() {
        assertEquals(1, TankGear.nextNature(7, 100, 100));
        assertEquals(8, TankGear.nextNature(7, 100, 99));
        assertEquals(8, TankGear.nextNature(8, 100, 99));
        double previous = 0;
        for (int i = 0; i < 50; i++) {
            previous = TankGear.resistanceBonus(100 + previous, previous);
            assertEquals(30, previous, .001);
        }
        assertEquals(51, TankGear.resistanceBonus(100 + previous + 70, previous), .001);
    }

    @Test public void warmogNeedsBothThresholdAndEightSecondsOutOfCombat() {
        assertEquals(0, TankGear.warmogHealing(1999.9, 5000, false), 0);
        assertEquals(0, TankGear.warmogHealing(2000, 5000, true), 0);
        assertEquals(125, TankGear.warmogHealing(2000, 5000, false), .001);
    }

    @Test public void momentumCountsDistanceOnceAndSkipsTeleports() {
        assertEquals(0, TankGear.advance(0, 100), 0);
        assertEquals(80, TankGear.advance(80, 0), 0);
        double stacks = 0;
        for (int i = 0; i < 50; i++) stacks = TankGear.advance(stacks, .25);
        assertEquals(100, stacks, 0);
        assertEquals(100, TankGear.advance(stacks, 1), 0);
    }

    @Test public void winterUsesBonusManaForHealthButCurrentManaForShield() {
        assertEquals(129, TankGear.winterHealth(860), .001);
        assertEquals(100, TankGear.winterShield(1, 0, 1), .001);
        assertEquals(225, TankGear.winterShield(18, 1000, 1), .001);
        assertEquals(405, TankGear.winterShield(18, 1000, 2), .001);
        assertEquals(585, TankGear.winterShield(18, 1000, 3), .001);
        for (String name : List.of("slow", "grab", "sleep", "suppression", "root", "airborne"))
            assertTrue(name, TankGear.winterTrigger(name));
        for (String name : List.of("attack_slow", "disarm", "grievous", "blind", "ignite"))
            assertFalse(name, TankGear.winterTrigger(name));
    }

    @Test public void kaenicIsPermanentAndInterceptsOnlyMagic() {
        var ward = new ArenaShields.Layer(null, "kaenic", "kaenic", "gear", "", "", "",
                ArenaShields.Type.MAGIC, 300, 0, 0, -1, 0, false);
        assertTrue(ward.live(EngineClock.secondsToTicks(60)));
        try (var physical = ArenaShields.reserve(null, 350, "physical", true, true, null, List.of(ward));
             var spell = ArenaShields.reserve(null, 350, "magic", true, false, null, List.of(ward))) {
            assertEquals(350, physical.remaining(), 0);
            assertEquals(50, spell.remaining(), 0);
        }
    }
}
