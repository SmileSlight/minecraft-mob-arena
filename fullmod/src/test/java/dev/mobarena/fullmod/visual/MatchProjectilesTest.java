package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.match.MatchPackets.Flight;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class MatchProjectilesTest {
    private static final long MS = 1_000_000L;
    private static final Vec3 A = new Vec3(3, 4, 2), B = new Vec3(4, 3, 2), C = new Vec3(5, 2, 2);

    @Test public void waitsForDirectionAndNeverExtrapolatesOrInventsAnImpact() {
        var shot = new MatchProjectiles.Track();
        shot.advance(new Flight(4, 0, 0, A, A, false), 0);
        assertEquals(A, shot.head(45 * MS));
        shot.advance(new Flight(4, 0, 0, A, B, false), 50 * MS);
        assertEquals(A.lerp(B, .5), shot.head(75 * MS));
        assertEquals(B, shot.head(123 * MS));
        assertTrue(shot.impact(123 * MS) < 0);
        assertTrue(shot.expired(150 * MS));
    }

    @Test public void contactFlashStartsAtTheLastConfirmedPointAndDecays() {
        for (int kind = 0; kind < 3; kind++) {
            var shot = new MatchProjectiles.Track();
            shot.advance(new Flight(7, kind, 1, B, C, true), 0);
            assertTrue(shot.impact(49 * MS) < 0);
            assertEquals(C, shot.head(50 * MS));
            assertEquals(0, shot.impact(50 * MS), 0);
            assertFalse(shot.expired(100 * MS));
            assertTrue(shot.expired(250 * MS));
            shot.advance(new Flight(8, kind, 1, C, C, true), 270 * MS);
            assertEquals(0, shot.impact(270 * MS), 0);
        }
    }

    @Test public void lostSightAndMissingStepsNeverBridgeWithATrail() {
        var shot = new MatchProjectiles.Track();
        shot.advance(new Flight(5, 0, 1, A, B, false), 0);
        assertTrue(shot.visibleAt(25 * MS, p -> true));
        assertFalse(shot.visibleAt(25 * MS, p -> !p.equals(A)));
        assertFalse(shot.visibleAt(25 * MS, p -> !p.equals(B)));
        assertFalse(shot.visibleAt(25 * MS, p -> !p.equals(A.lerp(B, .5))));
        shot.advance(new Flight(5, 0, 1, B, C, false), 50 * MS);
        assertEquals(A, shot.past[0]);
        var g = new GpuSkillFx.Geometry(Vec3.ZERO);
        MatchProjectiles.draw(g, shot, 75 * MS, true, p -> !p.equals(A));
        assertNull(shot.past[0]);
        shot.advance(new Flight(5, 0, 1, A, B, false), 100 * MS);
        assertNull(shot.past[0]);
    }

    @Test public void towerChaseFollowsChangingServerStepsEvenAfterTheTowerLeavesSight() {
        var shot = new MatchProjectiles.Track();
        var base = new Vec3(0, 6, 0);
        var point = base;
        shot.advance(new Flight(33, 0, 1, base, base, false), 0);
        for (int tick = 1; tick <= 42; tick++) {
            // The retreating player can no longer see the turret. The projectile remains in sight.
            double minX = Math.max(0, tick * .35 - 6);
            var next = point.add(.45 + tick * .008, -.10, 0);
            long now = tick * 50 * MS;
            shot.advance(new Flight(33, 0, 1, point, next, false), now);
            assertTrue(shot.visibleAt(now + 25 * MS, pos -> pos.x >= minX));
            assertEquals(point.lerp(next, .5), shot.head(now + 25 * MS));
            assertTrue(shot.impact(now + 25 * MS) < 0);
            point = next;
        }
        // A timeout must never be turned into a fabricated hit.
        assertTrue(shot.expired(2200 * MS));
        assertTrue(shot.impact(2200 * MS) < 0);
    }

    @Test public void hidingTheOldWakeDoesNotRemoveTheVisibleTowerOrb() {
        var shot = new MatchProjectiles.Track();
        shot.advance(new Flight(8, 0, 1, A, B, false), 0);
        shot.advance(new Flight(8, 0, 1, B, C, false), 50 * MS);
        var g = new GpuSkillFx.Geometry(new Vec3(0, 12, 0));
        java.util.function.Predicate<Vec3> seen = point -> point.x >= B.x;
        assertTrue(shot.visibleAt(75 * MS, seen));
        MatchProjectiles.draw(g, shot, 75 * MS, false, seen);
        assertNull(shot.past[0]);
        assertTrue(g.quads.stream().anyMatch(q -> q.a().v() == 174)); // PLASMA
        assertTrue(shot.visibleAt(99 * MS, seen));
    }

    @Test public void verticalShotsStayFiniteAndRespectTheSharedGeometryBudget() {
        for (int kind = 0; kind < 3; kind++) for (int side = 0; side < 2; side++) {
            var shot = new MatchProjectiles.Track();
            shot.advance(new Flight(2, kind, side, A, A.add(0, -1, 0), false), 0);
            for (int budget : new int[]{0, 6, 24}) {
                var g = new GpuSkillFx.Geometry(A.add(0, 14, 0));
                g.limit = budget;
                MatchProjectiles.draw(g, shot, 24 * MS, true, p -> true);
                assertTrue(g.quads.size() <= budget);
                if (budget > 0) assertFalse(g.quads.isEmpty());
                for (var q : g.quads) for (var v : new GpuSkillFx.Vertex[]{q.a(), q.b(), q.c(), q.d()}) {
                    assertTrue(Float.isFinite(v.x() + v.y() + v.z() + v.u() + v.v()));
                }
            }
        }
    }
}
