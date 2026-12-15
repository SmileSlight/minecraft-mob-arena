package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.data.PlanarGeometry;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class ProjectileSweepTest {
    private static boolean touches(Vec3 from, Vec3 to, double x, double z, double radius) {
        return Double.isFinite(PlanarGeometry.segmentContact(from.x, from.z, to.x, to.z, x, z, radius));
    }

    @Test public void grazingBoltKeepsAllSubstepsAtTheAuthoredPulseAndStopsAtPreviewRange() {
        // Piglin Q, 0.55 radius against a 0.65 hero. Only the first third overlaps this target.
        double speed = 1.3, radius = .55 + .65;
        assertFalse(touches(Vec3.ZERO, Vec3.ZERO, .4, 1.1995, radius));
        assertFalse(touches(new Vec3(speed * 2 / 3, 0, 0), new Vec3(speed, 0, 0), .4, 1.1995, radius));
        for (int scale : new int[]{1, 3, 6}) {
            int until = ProjectileRules.flightTicks(9, scale);
            int lastScan = 0, contacts = 0;
            Vec3 center = Vec3.ZERO, previous = center;
            for (int now = 1; now < until; now++) {
                previous = ProjectileRules.sweepOrigin(previous, center, true, lastScan, now);
                center = center.add(speed / scale, 0, 0);
                if (now % scale != 0 && !ProjectileRules.endsSegment(false, false, now, until)) continue;
                assertEquals(lastScan + scale, now);
                assertEquals(speed * lastScan / scale, previous.x, 1e-9);
                if (touches(previous, center, .4, 1.1995, radius)) {
                    assertEquals(scale, now);
                    contacts++;
                }
                assertFalse(touches(previous, center, 10.4 + radius + .001, 0, radius));
                lastScan = now;
            }
            assertEquals(1, contacts);
            assertEquals(10.4, center.x, 1e-9);
            assertEquals(1, ProjectileRules.flightTicks(1, scale));
        }
    }

    @Test public void wallAndFiniteEndpointFlushWithoutExtendingBeyondContact() {
        Vec3 start = Vec3.ZERO, partial = new Vec3(.4, 0, 0);
        Vec3 clipped = ArenaGeometry.beforeWall(partial, new Vec3(.7, 0, 0));
        Vec3 from = ProjectileRules.sweepOrigin(start, partial, true, 0, 2);
        assertFalse(ProjectileRules.endsSegment(false, false, 1, 25));
        assertTrue(ProjectileRules.endsSegment(false, false, 2, 3));
        assertTrue(touches(from, clipped, .2, .05, .05));
        assertTrue(touches(from, clipped, .68, 0, .01));
        assertFalse(touches(from, clipped, .71, 0, .01));
    }

    @Test public void redirectsAndPathVerticesSeparateOutgoingAndReturnLegs() {
        Vec3 turn = new Vec3(.52, 0, 0);
        assertTrue(ProjectileRules.endsSegment(true, false, 2, 6));
        assertTrue(ProjectileRules.endsSegment(false, true, 2, 6));
        Vec3 from = ProjectileRules.sweepOrigin(Vec3.ZERO, turn, true, 2, 3);
        assertEquals(turn, from);
        assertTrue(touches(from, new Vec3(.3, 0, 0), .4, 0, .05));
        assertFalse(touches(from, new Vec3(.3, 0, 0), .1, 0, .05));
        assertEquals(turn, ProjectileRules.sweepOrigin(Vec3.ZERO, turn, false, Long.MIN_VALUE, 2));
    }
}
