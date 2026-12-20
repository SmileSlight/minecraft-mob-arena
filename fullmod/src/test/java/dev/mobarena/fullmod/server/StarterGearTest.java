package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class StarterGearTest {
    private static final double EPS = 1e-8;
    private static final long SECOND = EngineClock.targetTps();

    @Test public void cullPaysExactlyOneBonusAndOnlyForLaneMinions() {
        var items = new StarterGear();
        int total = 0;
        for (int i = 1; i <= 99; i++) {
            int award = items.cullGold();
            assertEquals(1, award);
            total += award;
        }
        int last = items.cullGold();
        assertEquals(351, last);
        assertEquals(450, total + last);
        for (int i = 0; i < 100; i++) assertEquals(0, items.cullGold());
        for (String type : List.of("FRONT", "BACK", "SUPER", "CANNON"))
            assertTrue(StarterGear.laneUnit("mobarena.object.unit." + type + ".1"));
        for (String type : List.of("WOLVES", "DRAGON", "HERALD", "TOWER", "CANNONBALL"))
            assertFalse(StarterGear.laneUnit("mobarena.object.unit." + type + ".0"));
    }

    @Test public void darkSealCapsAndDeathsNeverGoNegative() {
        var items = new StarterGear();
        assertEquals(2, items.sealChange(2));
        assertEquals(3, items.sealChange(1));
        assertEquals(0, items.sealChange(-5));
        for (int i = 0; i < 8; i++) items.sealChange(2);
        assertEquals(10, items.sealChange(1));
        assertEquals(5, items.sealChange(-5));
    }

    @Test public void shieldRefreshesWithoutSuppressingPeriodicRecoveryOrStackingIt() {
        var recovery = new StarterGear.Recovery();
        recovery.start(0, SECOND, .5, false);
        recovery.start(SECOND - 1, SECOND, 1, false);
        assertEquals(0, recovery.tick(SECOND - 1, SECOND), EPS);
        assertEquals(5, recovery.tick(SECOND, SECOND), EPS);
        assertEquals(35, recovery.tick(8 * SECOND, SECOND), EPS);
        assertEquals(0, recovery.tick(9 * SECOND, SECOND), EPS);
        recovery.start(9 * SECOND, SECOND, .5, true);
        assertEquals(13.2, recovery.tick(17 * SECOND, SECOND), EPS);
        var catalog = ArenaCatalog.snapshot();
        assertTrue(StarterGear.area(catalog.skill("bee", "dust")));
        assertTrue(StarterGear.area(catalog.skill("shulker", "w")));
        assertFalse(StarterGear.area(catalog.skill("shulker", "q")));
        assertFalse(StarterGear.area(null));
    }

    @Test public void tearHasFourChargesAnEightSecondRechargeAndABoundedManaPool() {
        var tear = new StarterGear.Tear();
        long interval = 8 * SECOND;
        assertTrue(tear.hit(0, interval, "q", false));
        assertEquals(3, tear.mana());
        assertTrue(tear.hit(0, interval, "q", true));
        assertEquals(6, tear.mana());
        assertEquals(3, tear.charges(0, interval));
        assertFalse(tear.hit(0, interval, "q", true));
        for (int i = 1; i <= 3; i++) assertTrue(tear.hit(i, interval, "q", true));
        assertEquals(24, tear.mana());
        assertFalse(tear.hit(interval - 1, interval, "q", true));
        assertEquals(1, tear.charges(interval, interval));
        assertEquals(4, tear.charges(interval * 5, interval));
        for (int i = 6; i < 70; i++) tear.hit(i * interval, interval, "q", true);
        assertEquals(360, tear.mana());
        assertFalse(tear.hit(71 * interval, interval, "w", true));
    }

    @Test public void threePetsScaleBurnGuardAndBrushSpeedIndependently() {
        assertEquals(60, StarterGear.burnTick(1500) * 4, EPS);
        assertEquals(180, StarterGear.shell(1), EPS);
        assertEquals(240, (StarterGear.shell(9) + StarterGear.shell(10)) / 2, EPS);
        assertEquals(300, StarterGear.shell(18), EPS);
        assertEquals(.45, StarterGear.blueSpeed(true, true, 0), EPS);
        assertEquals(.30, StarterGear.blueSpeed(true, false, 0), EPS);
        assertEquals(.15, StarterGear.blueSpeed(false, false, .5), EPS);
        assertEquals(0, StarterGear.blueSpeed(false, false, 0), EPS);
    }

    @Test public void footwearExcludesTeleportsAndNonBasicDamage() {
        assertEquals(1499, StarterGear.walked(1499, 30), EPS);
        assertEquals(1499.5, StarterGear.walked(1499, .5), EPS);
        assertEquals(1500, StarterGear.walked(1499.5, 1), EPS);
        assertEquals(90, StarterGear.steelcaps(100, true, true), EPS);
        assertEquals(100, StarterGear.steelcaps(100, false, true), EPS);
        assertEquals(100, StarterGear.steelcaps(100, true, false), EPS);
    }
}
