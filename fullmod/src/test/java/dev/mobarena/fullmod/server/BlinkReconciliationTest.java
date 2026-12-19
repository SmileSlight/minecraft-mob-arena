package dev.mobarena.fullmod.server;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static org.junit.Assert.*;

public class BlinkReconciliationTest {
    @Test public void shortCursorBlinkStillRejectsPreCastWalking() {
        var from = new Vec3(12, 270, -16);
        for (double distance : new double[] {.125, .2, .5, 1, 1.9, 2}) {
            var to = from.add(0, 0, distance);
            var blink = new ServerMotion.Blink(100, from, to);
            assertTrue(blink.stale(95, from));
            assertTrue(blink.stale(95, from.add(0, 0, -.03)));
            assertFalse(blink.stale(96, to));
            assertFalse(blink.stale(96, to.add(0, 0, -.03)));
            assertFalse(blink.stale(100, from));
        }
    }

    @Test public void onlyPacketsLeftAtTheDepartureAreStale() {
        var start = new Vec3(10, 276, 7);
        var end = start.add(5, 0, 0);
        var blink = new ServerMotion.Blink(100, start, end);
        assertTrue(blink.stale(95, start.add(.19, 0, .1)));
        assertFalse(blink.stale(96, end));
        assertFalse(blink.stale(96, end.add(-.15, 0, 0)));
        assertFalse(blink.stale(96, start.add(0, 5, 0)));
        assertFalse(blink.stale(100, start));
    }
}
