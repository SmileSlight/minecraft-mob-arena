package dev.mobarena.fullmod.movement;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class LandingPathTest {
    private static final Vec3 FEET = new Vec3(-12, 64, 8);

    @Test public void blockedArcRetreatsAlongTheSameBearingAndKeepsTheLocalSupportHeight() {
        var probes = new ArrayList<Vec3>();
        Vec3 result = LandingPath.find(FEET, FEET.add(-3, 70, 4), guess -> {
            probes.add(guess);
            return guess.distanceTo(FEET) > 4.1 ? null : guess.add(0, -.5, 0);
        });
        assertEquals(3, probes.size());
        for (int i = 0; i < probes.size(); i++) {
            Vec3 expected = FEET.add(-3 + .3 * i, 0, 4 - .4 * i);
            assertEquals(0, expected.distanceTo(probes.get(i)), 1e-8);
        }
        assertEquals(0, FEET.add(-2.4, -.5, 3.2).distanceTo(result), 1e-8);
    }

    @Test public void blockedLongJumpCannotFallBackToAnUnrequestedSelfCast() {
        var probes = new ArrayList<Double>();
        assertNull(LandingPath.find(FEET, FEET.add(2, 0, 0), guess -> {
            double distance = guess.distanceTo(FEET);
            probes.add(distance);
            return distance < .5 ? guess : null;
        }));
        assertEquals(List.of(2.0, 1.5, 1.0, .5), probes);
    }

    @Test public void deliberateSelfAndSubBlockPicksCheckTheExactPointOnce() {
        for (double distance : new double[]{0, .001, .25, .499, .5}) {
            Vec3 pick = FEET.add(distance, 0, 0);
            var probes = new ArrayList<Vec3>();
            assertEquals(pick, LandingPath.find(FEET, pick, guess -> { probes.add(guess); return guess; }));
            assertEquals(List.of(pick), probes);
            assertNull(LandingPath.find(FEET, pick, guess -> null));
        }
    }

    @Test public void invalidOrExcessiveHorizontalOffsetsNeverProbeTheWorld() {
        for (double x : new double[]{Double.NaN, Double.NEGATIVE_INFINITY, 32.01, -1000}) {
            assertNull(LandingPath.find(FEET, FEET.add(x, 0, 0), guess -> {
                fail("Invalid path must be rejected before a floor lookup");
                return guess;
            }));
        }
    }
}
