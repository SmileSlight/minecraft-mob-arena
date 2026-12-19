package dev.mobarena.fullmod.server;

import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchMinionAggroTest {
    @Test public void bothSidesEnterCoverageAtTheExactContactRadius() {
        for (int side = 0; side < 2; side++) {
            var order = new MatchUnits.TowerOrder<String>();
            double reach = 9.25, edge = reach * reach;
            assertFalse(order.covers(side, side, true, 1, reach));
            assertFalse(order.covers(side, 1 - side, false, 1, reach));
            assertFalse(order.covers(side, 1 - side, true, Math.nextUp(edge), reach));
            assertFalse(order.covered);
            assertTrue(order.covers(side, 1 - side, true, edge, reach));
            assertTrue(order.covered);
            order.consider("outer", edge, false, true, true);
            assertEquals("outer", order.target);
        }
    }

    @Test public void noHeroPursuitOrIllegalSiegeAtASealedOrOccludedTower() {
        var order = new MatchUnits.TowerOrder<String>();
        assertTrue(order.covers(1, 0, true, 16, 9));
        order.consider("sealed", 16, true, false, true);
        assertTrue(order.covers(1, 0, true, 25, 9));
        order.consider("behind wall", 25, false, true, false);
        assertTrue(order.covered);
        assertNull(order.target);
        order.consider("exposed", 36, false, true, true);
        assertEquals("exposed", order.target);
    }

    @Test public void selectNearestLegalTowerThenKeepTheCurrentWindupOnOverlappingGuards() {
        var order = new MatchUnits.TowerOrder<String>();
        order.consider("left", 36, false, true, true);
        order.consider("right", 16, false, true, true);
        assertEquals("right", order.target);
        order.consider("left", 36, true, true, true);
        order.consider("right", 4, false, true, true);
        assertEquals("left", order.target);
        order.reset();
        assertFalse(order.covered);
        assertNull(order.target);
        order.consider("right", 25, false, true, true);
        assertEquals("right", order.target);
    }
}
