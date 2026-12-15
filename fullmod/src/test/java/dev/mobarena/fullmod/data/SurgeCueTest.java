package dev.mobarena.fullmod.data;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SurgeCueTest {
    @Test public void arcLengthPreservesRankAndHitFlagsAcrossTheFullBounceRange() {
        for (int step = 1; step <= 4096; step++) {
            double distance = step / 1024.;
            int encoded = SurgeCue.lengthFlags(distance);
            assertEquals(0, encoded & 0xfff);
            assertEquals(distance, SurgeCue.distance(encoded | 0xfff), 1.0 / 256);
        }
    }

    @Test public void verticalOffsetsSurviveAndOldCuesKeepTheirOneBlockDirection() {
        assertEquals(1, SurgeCue.distance(256), 0);
        assertEquals(5, SurgeCue.distance(SurgeCue.lengthFlags(Math.hypot(4, 3))), 0);
        assertTrue(SurgeCue.distance(SurgeCue.lengthFlags(0)) < .01);
    }
}
