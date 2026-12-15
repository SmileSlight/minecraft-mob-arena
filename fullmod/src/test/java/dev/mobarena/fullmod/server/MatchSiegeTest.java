package dev.mobarena.fullmod.server;

import org.junit.Test;
import static org.junit.Assert.*;

public final class MatchSiegeTest {
    @Test public void directMeleeAndRangedBasicsOnly() {
        assertTrue(MatchUnits.Siege.directBasic(true, null, "physical"));
        assertTrue(MatchUnits.Siege.directBasic(true, null, "physical_projectile"));
        assertFalse(MatchUnits.Siege.directBasic(false, "grove", "true_execute"));
        assertFalse(MatchUnits.Siege.directBasic(false, "shaft", "physical_projectile"));
        assertFalse(MatchUnits.Siege.directBasic(false, null, "magic_periodic"));
        assertFalse(MatchUnits.Siege.directBasic(true, "draw_impact", "physical"));
        assertFalse(MatchUnits.Siege.directBasic(true, null, "physical_area_critical_fixed"));
        assertFalse(MatchUnits.Siege.directBasic(true, null, "physical_projectile_critical_fixed"));
    }

    @Test public void heroAndLaneStrikesObeyTheSameSideAndStructureOrder() {
        for (int side = 0; side <= 1; side++) {
            assertTrue(MatchUnits.Siege.canDamage(side, 1 - side, true, true, false));
            assertTrue(MatchUnits.Siege.canDamage(side, 1 - side, true, false, true));
            assertFalse(MatchUnits.Siege.canDamage(side, 1 - side, true, false, false));
            assertFalse(MatchUnits.Siege.canDamage(side, 1 - side, false, true, false));
            assertFalse(MatchUnits.Siege.canDamage(side, 1 - side, false, false, true));
            assertFalse(MatchUnits.Siege.canDamage(side, side, true, true, false));
            assertFalse(MatchUnits.Siege.canDamage(side, side, true, false, true));
            assertFalse(MatchUnits.Siege.canDamage(-1, side, true, false, true));
        }
    }

    @Test public void protectionPersistsUntilTheWaveGracePeriodIsCleared() {
        assertEquals(.30, MatchUnits.Siege.multiplier(Integer.MIN_VALUE), .00001);
        assertEquals(1, MatchUnits.Siege.multiplier(0), .00001);
        assertEquals(1, MatchUnits.Siege.multiplier(13_600), .00001);
    }
}
