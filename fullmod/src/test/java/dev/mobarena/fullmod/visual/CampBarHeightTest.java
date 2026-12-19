package dev.mobarena.fullmod.visual;

import org.junit.Test;
import static org.junit.Assert.*;

public final class CampBarHeightTest {
    @Test public void everyCampGetsBothVerticalAndOverheadClearance() {
        for (String model : new String[]{"blue", "red", "gromp", "wolves", "small_wolf", "raptors",
                "small_raptor", "krugs", "small_krug", "scuttle", "dragon", "baron"}) {
            double h = MatchCampArt.height(model);
            assertTrue(h > 0);
            for (int pitch = 0; pitch <= 90; pitch++) {
                double vertical = Math.cos(Math.toRadians(pitch));
                assertTrue(model, CampBarHeight.rise(model, vertical) > (h + .28) * vertical);
            }
        }
    }

    @Test public void overlappingNeutralBarsClearLocalNumbersAtDifferentDepths() {
        assertEquals(1.53, CampBarHeight.clearSelf(1, .2, 0, 1), .0001);
        assertEquals(1.34, CampBarHeight.clearSelf(1, .2, 0, .5), .0001);
        assertEquals(1, CampBarHeight.clearSelf(1, 1.5, 0, 1), 0);
        assertEquals(1, CampBarHeight.clearSelf(1, .2, .7, 1), 0);
        assertEquals(1, CampBarHeight.clearSelf(1, .2, -.7, 1), 0);
    }

    @Test public void steepViewsClearWingsCrestsAndTheJumpingToad() {
        assertTrue(CampBarHeight.rise("dragon", 0) > 3.3);
        assertTrue(CampBarHeight.rise("baron", 0) > 2.5);
        assertTrue(CampBarHeight.rise("gromp", 1) > MatchCampArt.height("gromp") * 1.23);
        assertTrue(CampBarHeight.rise("small_raptor", .56) < CampBarHeight.rise("raptors", .56));
    }
}
