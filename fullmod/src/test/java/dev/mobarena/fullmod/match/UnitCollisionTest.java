package dev.mobarena.fullmod.match;

import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class UnitCollisionTest {
    @Test public void headOnWalkBlocksAtCombinedCylinderRadius() {
        var dummy = List.of(new UnitCollision.Blocker(0, 3.0, 0.0, 1.9, 0.475));
        Vec3 end = UnitCollision.walk(dummy, new Vec3(0, 0, 0), new Vec3(0, 0, 4.0), 0.35, 0.0, 1.8);
        assertEquals(0.0, end.x, 1.0e-6);
        assertEquals(3.0 - (0.35 + 0.475), end.z, 1.0e-6);
    }

    @Test public void angledApproachSlidesSmoothlyOutsideBlockerCylinder() {
        var minion = List.of(new UnitCollision.Blocker(0.25, 2.0, 0.0, 1.8, 0.35));
        Vec3 end = UnitCollision.walk(minion, new Vec3(0, 0, 0), new Vec3(0, 0, 2.4), 0.35, 0.0, 1.8);
        double dist = Math.hypot(end.x - 0.25, end.z - 2.0);
        assertTrue("Expected outside combined radius 0.70, got " + dist, dist >= 0.70 - 1.0e-5);
        assertTrue("Expected tangential slide to negative X, got " + end.x, end.x < -0.02);
    }

    @Test public void twinMinionWallStopsForwardWedgeWithoutPenetration() {
        var wall = List.of(
                new UnitCollision.Blocker(-0.32, 2.0, 0.0, 1.8, 0.35),
                new UnitCollision.Blocker(0.32, 2.0, 0.0, 1.8, 0.35)
        );
        Vec3 end = UnitCollision.walk(wall, new Vec3(0, 0, 0), new Vec3(0, 0, 2.5), 0.35, 0.0, 1.8);
        for (var b : wall) {
            double dist = Math.hypot(end.x - b.x(), end.z - b.z());
            assertTrue("Penetrated minion wall: " + dist, dist >= 0.70 - 1.0e-5);
        }
        assertTrue(end.z < 1.45);
    }

    @Test public void overlappingBodiesWalkOutwardFreelyWithoutGettingTrapped() {
        var overlap = List.of(new UnitCollision.Blocker(0, 0.20, 0.0, 1.8, 0.35));
        // Moving away (-Z) must succeed 100% unblocked
        Vec3 outward = UnitCollision.walk(overlap, new Vec3(0, 0, 0), new Vec3(0, 0, -0.8), 0.35, 0.0, 1.8);
        assertEquals(-0.8, outward.z, 1.0e-6);
        // Moving deeper inward (+Z) strips inward component
        Vec3 inward = UnitCollision.walk(overlap, new Vec3(0, 0, 0), new Vec3(0.4, 0, 0.5), 0.35, 0.0, 1.8);
        assertEquals(0.0, inward.z, 1.0e-6);
        assertEquals(0.4, inward.x, 1.0e-6);
    }

    @Test public void highLeapPassesOverGroundUnitsCleanly() {
        var groundUnit = List.of(new UnitCollision.Blocker(0, 2.0, 0.0, 1.8, 0.35));
        Vec3 airborne = UnitCollision.walk(groundUnit, new Vec3(0, 2.1, 0), new Vec3(0, 2.1, 4.0), 0.35, 2.1, 3.9);
        assertEquals(4.0, airborne.z, 1.0e-6);
    }
}
