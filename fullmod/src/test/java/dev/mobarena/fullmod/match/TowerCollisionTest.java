package dev.mobarena.fullmod.match;

import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class TowerCollisionTest {
    private static final Vec3 CENTER = new Vec3(8192.5, 276, -8192.5);
    private static final List<Vec3> LIVE = List.of(CENTER);

    @Test public void neitherWalkingNorAWholePushPacketCanTunnelThroughTheSkirt() {
        Vec3 from = CENTER.add(-4, 0, 0), to = CENTER.add(4, 1.2, 0);
        // Archer, melee, cannon, super minion and hero bodies.
        for (double radius : new double[]{.183, .204, .264, .339, .30}) {
            var stop = TowerCollision.clip(LIVE, from, to, radius);
            assertEquals(CENTER.x - TowerCollision.RADIUS - radius, stop.x, 1e-8);
            assertEquals(to.y, stop.y, 0);
            assertTrue(TowerCollision.clear(LIVE, stop, radius));
            assertFalse(TowerCollision.clear(LIVE, stop.add(.01, 0, 0), radius));
            assertEquals(stop.x, TowerCollision.walk(LIVE, from, to, radius).x, 1e-8);
            var delta = new Vec3(.28, -.02, 0);
            Vec3 pushed = TowerCollision.movement(LIVE, stop, delta, radius);
            assertEquals(0, pushed.x, 1e-8);
            assertEquals(delta.y, pushed.y, 0);
            assertSame(delta, TowerCollision.movement(List.of(), stop, delta, radius));
            assertSame(to, TowerCollision.clip(List.of(), from, to, radius));
        }
    }

    @Test public void holdingDiagonalMovementSlidesAlongTheEdgeAndCanWalkAway() {
        Vec3 at = CENTER.add(-1.75, 0, 0), delta = new Vec3(.3, -.1, .15);
        Vec3 slide = TowerCollision.movement(LIVE, at, delta, .3);
        assertEquals(0, slide.x, 1e-9);
        assertEquals(delta.z, slide.z, 1e-9);
        assertEquals(delta.y, slide.y, 0);
        assertTrue(TowerCollision.clear(LIVE, at.add(slide), .3));
        Vec3 away = new Vec3(-.12, 0, 0);
        assertSame(away, TowerCollision.movement(LIVE, at, away, .3));
        assertSame(away, TowerCollision.movement(LIVE, at.add(.05, 0, 0), away, .3));
    }

    @Test public void predictedSegmentsAreSafeForTheServerToAcceptFromEveryBearing() {
        for (int i = 0; i < 64; i++) {
            double angle = 2 * Math.PI * i / 64;
            Vec3 bearing = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 from = CENTER.add(bearing.scale(3));
            for (int offset = -6; offset <= 6; offset++) {
                Vec3 intended = bearing.scale(-6).add(-bearing.z * offset, .27, bearing.x * offset);
                Vec3 delta = TowerCollision.movement(LIVE, from, intended, .3);
                Vec3 after = from.add(delta);
                double t = Math.clamp(CENTER.subtract(from).dot(delta) / delta.horizontalDistanceSqr(), 0, 1);
                double closest = CENTER.subtract(from.add(delta.scale(t))).horizontalDistance();
                assertTrue(closest >= TowerCollision.RADIUS + .3 - 1e-7);
                assertTrue(delta.horizontalDistance() <= intended.horizontalDistance() + 1e-7);
                assertSame(after, TowerCollision.walk(LIVE, from, after, .3));
            }
        }
    }
}
