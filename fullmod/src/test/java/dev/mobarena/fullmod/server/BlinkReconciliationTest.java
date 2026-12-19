package dev.mobarena.fullmod.server;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static org.junit.Assert.*;

public class BlinkReconciliationTest {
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
