package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchLaneMarchTest {
    private static final List<Vec3> ROAD = List.of(new Vec3(-10, 0, 0), Vec3.ZERO,
            new Vec3(10, 0, 0), new Vec3(20, 0, 0), new Vec3(30, 0, 0));

    @Test public void chasePastWaypointsRejoinsAheadInOriginalFile() {
        var march = new MatchUnits.LaneMarch(ROAD, -1.22);
        march.observe(new Vec3(8, 0, -1.22));
        Vec3 afterChase = new Vec3(15, 0, 3);
        march.observe(afterChase);
        Vec3 goal = march.goal(afterChase);
        assertEquals(18.5, goal.x, .0001);
        assertEquals(-1.22, goal.z, .0001);
        march.observe(new Vec3(24, 0, 3));
        assertTrue(march.goal(new Vec3(24, 0, 3)).x > 24);
    }

    @Test public void noReverseChaseButEnemiesWithinReachCanStillBeHit() {
        var march = new MatchUnits.LaneMarch(ROAD, 0);
        Vec3 from = new Vec3(4, 0, 0);
        assertTrue(march.canPursue(from, new Vec3(9, 0, 0), 2));
        assertTrue(march.canPursue(from, new Vec3(2, 0, 0), 2));
        assertFalse(march.canPursue(from, new Vec3(1, 0, 0), 2));
        assertFalse(march.canPursue(from, new Vec3(3, 0, 4), 2));
    }

    @Test public void bothTeamsReachEnemyCoreInAllThreeFilesOfEachLane() {
        MatchMap map = new MatchMap(8192, 276, 8192);
        for (int side = 0; side < 2; side++) for (int lane = 0; lane < 3; lane++) {
            List<Vec3> path = map.lane(side, lane);
            for (double offset : new double[]{-1.22, 0, 1.22}) {
                var march = new MatchUnits.LaneMarch(path, offset);
                Vec3 position = path.get(1);
                Vec3 destination = map.nexus(1 - side);
                int remaining = 3000;
                while (position.distanceToSqr(destination) > 2 * 2 && remaining-- > 0) {
                    march.observe(position);
                    Vec3 step = march.goal(position).subtract(position);
                    assertTrue(step.horizontalDistance() > .2);
                    position = position.add(step.normalize().scale(3.15 / 20));
                    assertFalse(map.wall(position));
                }
                assertTrue("Stalled on side " + side + " lane " + lane, remaining > 0);
            }
        }
    }
}
