package dev.mobarena.fullmod.server;

import org.junit.Test;

import static org.junit.Assert.*;

public final class StatusPulseTest {
    private static int count(int duration, int interval) {
        long born = 500;
        StatusPulse pulse = new StatusPulse(born, interval);
        int hits = 0;
        for (long now = born; now < born + duration; now++) {
            if (pulse.claim(now, born + duration)) hits++;
        }
        assertFalse(pulse.claim(born + duration, born + duration));
        return hits;
    }

    @Test public void fullIntervalsIncludeTheLastLiveTickOnly() {
        for (int hz : new int[]{20, 60, 120}) {
            assertEquals(2, count(2 * hz, hz));     // ignite, drain
            assertEquals(3, count(3 * hz, hz));     // wither
            assertEquals(4, count(4 * hz, hz));     // poison
            assertEquals(6, count(6 * hz, hz));     // missing health regeneration
            assertEquals(2, count(5 * hz / 2, hz)); // partial drain interval
            assertEquals(0, count(hz - 1, hz));
        }
    }

    @Test public void refreshAndFallbackKeepTheCadenceWithoutDoublePayment() {
        StatusPulse pulse = new StatusPulse(10, 60);
        assertFalse(pulse.claim(68, 130));
        assertTrue(pulse.claim(69, 130));
        assertFalse(pulse.claim(69, 189)); // refreshed in a damage callback
        assertFalse(pulse.claim(70, 189)); // a weaker layer takes over
        assertTrue(pulse.claim(129, 189));
        assertFalse(pulse.claim(189, 189)); // expired before the next full interval
    }

    @Test public void freshAndIndependentLayersWaitForTheirOwnFirstPulse() {
        StatusPulse first = new StatusPulse(0, 60);
        StatusPulse second = new StatusPulse(33, 60);
        assertTrue(first.claim(59, 360));
        assertFalse(second.claim(59, 393));
        assertTrue(second.claim(92, 393));
        assertFalse(first.claim(119, 119)); // first layer cleansed early
        assertTrue(second.claim(152, 393));
    }

    @Test public void suppressedTicksDoNotCauseAnAccumulatedBurst() {
        StatusPulse pulse = new StatusPulse(0, 60);
        assertTrue(pulse.claim(125, 360));
        assertFalse(pulse.claim(126, 360));
        assertFalse(pulse.claim(184, 360));
        assertTrue(pulse.claim(185, 360));
    }
}
