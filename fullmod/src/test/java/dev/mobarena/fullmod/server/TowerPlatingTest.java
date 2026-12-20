package dev.mobarena.fullmod.server;

import org.junit.Test;
import static org.junit.Assert.*;

public final class TowerPlatingTest {
    @Test public void exactThresholdsAndHealingCannotPayTwice() {
        for (int maximum : new int[] {1024, 3350}) {
            var tower = new TowerPlating();
            assertEquals(5, tower.remaining());
            for (int i = 4; i >= 0; i--) {
                float threshold = maximum * i / 5f;
                assertEquals(0, tower.breakThrough(Math.nextUp(threshold), maximum));
                assertEquals(1, tower.breakThrough(threshold, maximum));
                assertEquals(i, tower.remaining());
                assertEquals(0, tower.breakThrough(threshold, maximum));
                assertEquals(0, tower.breakThrough(maximum, maximum));
            }
        }
    }

    @Test public void singleHitCanBreakSeveralIncludingFinalPlate() {
        var tower = new TowerPlating();
        assertEquals(0, tower.breakThrough(Float.NaN, 3350));
        assertEquals(0, tower.breakThrough(0, 0));
        assertEquals(3, tower.breakThrough(1050, 3350));
        assertEquals(2, tower.breakThrough(0, 3350));
        assertEquals(0, tower.breakThrough(-1, 3350));
    }

    @Test public void nearbyChampionsAndRecentContributorsBothQualify() {
        var tower = new TowerPlating();
        var id = java.util.UUID.randomUUID();
        assertTrue(tower.eligible(id, 0, true, 144));
        assertFalse(tower.eligible(id, 0, true, Math.nextUp(144d)));
        assertFalse(tower.eligible(id, 0, false, 1));
        tower.hit(id, 100);
        assertTrue(tower.eligible(id, 300, false, 900));
        assertFalse(tower.eligible(id, 301, false, 900));
    }

    @Test public void onlyOuterLaneTowersLoseResistanceAndGoldWithoutDroppingPlates() {
        var tower = new TowerPlating();
        for (int step = 0; step <= 4; step++) {
            int age = (11 + step) * 60 * 20;
            assertEquals(120 - 10 * step, TowerPlating.price(1, 0, age));
            assertEquals(100.0 / (160 - 15 * step), TowerPlating.resistanceMultiplier(1, 0, age), .00001);
            for (int tier : new int[]{1, 2}) {
                assertEquals(120, TowerPlating.price(2, tier, age));
                assertEquals(1, TowerPlating.resistanceMultiplier(2, tier, age), 0);
            }
        }
        assertEquals(80, TowerPlating.price(0, 0, 32 * 60 * 20));
        assertEquals(5, tower.breakThrough(0, 3350));
    }

    @Test public void allSegmentsSplitExactlyIncludingRemainders() {
        assertEquals(120, TowerPlating.price(0, 0, 0));
        assertEquals(120, TowerPlating.price(1, 1, 0));
        assertEquals(120, TowerPlating.price(2, 2, 0));
        assertEquals(0, TowerPlating.price(-1, 0, 0));
        assertEquals(0, new TowerPlating(false).remaining());
        assertEquals(300, TowerPlating.FIRST_TOWER);
        assertEquals(50, TowerPlating.TEAM_GOLD);
        assertEquals(63, TowerPlating.share(125, 1, 2, 0));
        assertEquals(62, TowerPlating.share(125, 1, 2, 1));
        assertEquals(0, TowerPlating.share(125, 3, 0, 0));
        for (int price : new int[] {80, 90, 100, 110, 120, 300}) for (int count = 1; count <= 5; count++) {
            for (int hits = 1; hits <= 5; hits++) {
                int total = 0;
                for (int i = 0; i < count; i++) total += TowerPlating.share(price, hits, count, i);
                assertEquals(price * hits, total);
            }
        }
    }
}
