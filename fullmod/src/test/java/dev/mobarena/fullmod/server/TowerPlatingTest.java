package dev.mobarena.fullmod.server;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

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

    @Test public void allSegmentsSplitExactlyIncludingRemainders() {
        assertEquals(125, TowerPlating.price(0, 0));
        assertEquals(75, TowerPlating.price(1, 1));
        assertEquals(50, TowerPlating.price(2, 2));
        assertEquals(50, TowerPlating.price(-1, 0));
        assertEquals(63, TowerPlating.share(125, 1, 2, 0));
        assertEquals(62, TowerPlating.share(125, 1, 2, 1));
        assertEquals(0, TowerPlating.share(125, 3, 0, 0));
        for (int price : new int[] {50, 75, 125}) for (int count = 1; count <= 5; count++) {
            for (int hits = 1; hits <= 5; hits++) {
                int total = 0;
                for (int i = 0; i < count; i++) total += TowerPlating.share(price, hits, count, i);
                assertEquals(price * hits, total);
            }
        }
    }
}
