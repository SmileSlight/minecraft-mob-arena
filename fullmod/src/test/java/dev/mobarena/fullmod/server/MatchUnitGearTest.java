package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.server.MatchUnits.Contact;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchUnitGearTest {
    @Test public void hullbreakerIsAnAlliedTenBlockAuraWithAnInclusiveEdge() {
        for (int side = 0; side < 2; side++) {
            assertEquals(30, MatchUnits.escortBonus(side, side, 0));
            assertEquals(30, MatchUnits.escortBonus(side, side, 100));
            assertEquals(0, MatchUnits.escortBonus(side, side, Math.nextUp(100d)));
            assertEquals(0, MatchUnits.escortBonus(1 - side, side, 0));
            assertEquals(0, MatchUnits.escortBonus(-1, side, 0));
        }
    }

    @Test public void steelcapsApplyToDirectMonsterHitsButNotLanesTowersOrSplash() {
        assertEquals(90, Contact.MONSTER.steelcaps(100), 1e-6);
        assertEquals(100, Contact.LANE.steelcaps(100), 0);
        assertEquals(100, Contact.TOWER.steelcaps(100), 0);
        assertEquals(100, Contact.SPLASH.steelcaps(100), 0);
    }

    @Test public void environmentalHitsCannotBeCreditedAsHeroStrikesOrSpells() {
        for (var contact : Contact.values()) {
            var hit = SeasonGear.environment(null, contact.gearBasic());
            assertNull(hit.source());
            assertEquals(contact.gearBasic(), hit.basic());
            assertEquals("physical", hit.kind());
            assertFalse(hit.spell());
            assertFalse(hit.proc());
            assertFalse(hit.siege());
            assertEquals(85, SeasonGear.before(null, null, hit, 85), 0);
            assertEquals(85, SeasonGear.afterArmor(null, null, hit, 85), 0);
            assertFalse(SeasonGear.prevent(null, 85));
            SeasonGear.landed(null, null, hit, 85);
        }
    }

    @Test public void thornsOnlyTriggerForDirectMonsterAndMinionAttacks() {
        assertTrue(Contact.MONSTER.gearBasic());
        assertTrue(Contact.LANE.gearBasic());
        assertFalse(Contact.TOWER.gearBasic());
        assertFalse(Contact.SPLASH.gearBasic());
        assertEquals(20, TankGear.thorns(0), 0);
        assertEquals(27.5, TankGear.thorns(75), 1e-6);
    }
}
