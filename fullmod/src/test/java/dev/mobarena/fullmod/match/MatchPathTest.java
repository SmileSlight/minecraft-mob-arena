package dev.mobarena.fullmod.match;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

/** No loaded world, entity tracking or enemy data should be needed to plan a distant route. */
public class MatchPathTest {
    private final MatchMap map = new MatchMap(8192 + 512 * 3, 276, 8192);
    private final MatchPath path = new MatchPath(map);

    @Test public void routesFromBothFountainsAroundTheBasinWalls() {
        for (var camp : map.camps()) {
            for (int side = 0; side <= 1; side++) {
                Vec3 from = map.fountain(side);
                Vec3 goal = path.clickGoal(from, camp.pos(), .3, .35);
                assertEquals(camp.pos(), goal);
                int tick = 0;
                while (tick < 2000 && from.distanceToSqr(goal) > .09) {
                    Vec3 heading = path.steer(from, goal, tick++, .3, .35, () -> {});
                    assertEquals(1, heading.horizontalDistance(), .00001);
                    from = from.add(heading.scale(.2));
                    assertFalse(map.wall(from));
                }
                assertTrue(camp.id(), from.distanceToSqr(goal) <= .09);
            }
        }
    }

    @Test public void clicksOnWallsResolveToOpenFloorAndBadPointsAreRejected() {
        var start = map.fountain(0);
        var corner = map.at(-MatchMap.HALF, MatchMap.HALF);
        assertTrue(map.wall(corner));
        var goal = path.clickGoal(start, corner, .3, .35);
        assertNotNull(goal);
        assertTrue(map.inside(goal));
        assertFalse(map.wall(goal));
        assertTrue(goal.distanceTo(corner) <= 6);
        assertNull(path.clickGoal(start, map.at(Double.NaN, 0), .3, .35));
        assertNull(path.clickGoal(start, map.at(0, Double.POSITIVE_INFINITY), .3, .35));
    }

    @Test public void aNewClickChangesDirectionImmediatelyBetweenLocalScans() {
        var start = map.at(0, 0);
        var east = path.clickGoal(start, map.at(6, 0), .3, .35);
        assertTrue(path.steer(start, east, 5, .3, .35, () -> {}).x > .99);
        var west = path.clickGoal(start, map.at(-6, 0), .3, .35);
        assertTrue(path.steer(start, west, 5, .3, .35, () -> {}).x < -.99);
    }
}
