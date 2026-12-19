package dev.mobarena.fullmod.match;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

/** Exercise the shared bot/click planner without any entities loaded to represent towers. */
public class MatchTowerRouteTest {
    private static final double BODY = .3;

    private static List<Vec3> towers(MatchMap map) {
        var towers = new ArrayList<Vec3>();
        for (int team = 0; team < 2; team++) {
            for (int i = 0; i < 2; i++) towers.add(map.baseTower(team, i));
            for (int lane : map.activeLanes()) for (int tier = 0; tier < map.laneTowerCount(); tier++)
                towers.add(map.tower(team, lane, tier));
        }
        return List.copyOf(towers);
    }

    @Test public void detoursAroundEveryStandingTowerInBothDirectionsAndAtBothWidths() {
        for (String key : List.of("rift", "abyss")) {
            var map = new MatchMap(8192, 276, -8192, key);
            var path = new MatchPath(map);
            var live = towers(map);
            path.towers(live);
            for (Vec3 tower : live) for (double push : new double[]{.35, .5}) {
                for (Vec3 offset : List.of(new Vec3(3, 0, 0), new Vec3(0, 0, 3),
                        new Vec3(2, 0, 2), new Vec3(2, 0, -2))) {
                    walk(path, live, tower.add(offset), tower.subtract(offset), push);
                    walk(path, live, tower.subtract(offset), tower.add(offset), push);
                }
            }
        }
    }

    private static void walk(MatchPath path, List<Vec3> live, Vec3 from, Vec3 to, double push) {
        String route = from + " -> " + to;
        assertEquals(route, to, path.clickGoal(from, to, BODY, push));
        for (int tick = 0; tick < 140 && from.distanceToSqr(to) > .09; tick++) {
            Vec3 heading = path.steer(from, to, tick, BODY, push, () -> {});
            assertEquals(route + " stopped at " + from, 1, heading.horizontalDistance(), 1e-6);
            Vec3 step = heading.scale(.2);
            // Check the entire movement segment, not just the two endpoints.
            for (Vec3 tower : live) {
                double t = Math.clamp(tower.subtract(from).dot(step) / step.lengthSqr(), 0, 1);
                double gap = from.add(step.scale(t)).distanceTo(tower);
                if (gap < TowerCollision.RADIUS + BODY - 1e-6) fail(route + " crossed " + tower);
            }
            from = from.add(step);
        }
        assertTrue(route + " did not arrive", from.distanceToSqr(to) <= .09);
    }

    @Test public void towerFallReopensTheCentreImmediatelyWithoutChangingSharedNavigation() {
        var map = new MatchMap(-8192, 276, 8192, "rift");
        var path = new MatchPath(map);
        var otherRoom = new MatchPath(map);
        var live = new ArrayList<>(towers(map));
        Vec3 tower = map.tower(0, 1, 0), from = tower.add(-3, 0, 0), to = tower.add(3, 0, 0);
        path.towers(live);
        assertEquals(tower, otherRoom.clickGoal(from, tower, BODY, .35));
        Vec3 approach = path.clickGoal(from, tower, BODY, .35);
        assertNotNull(approach);
        assertTrue(approach.distanceTo(tower) >= TowerCollision.RADIUS + BODY);
        assertTrue(path.steer(from, to, 10, BODY, .35, () -> {}).x < .99);
        assertTrue(live.remove(tower));
        path.towers(live);
        assertEquals(1, path.steer(from, to, 11, BODY, .35, () -> {}).x, 1e-6);
        assertEquals(tower, path.clickGoal(from, tower, BODY, .35));
    }

    @Test public void canExitTheShoulderMarginWithoutCrossingThePlinth() {
        var map = new MatchMap(8192, 276, 8704, "abyss");
        var path = new MatchPath(map);
        var live = towers(map);
        path.towers(live);
        var tower = map.tower(1, 1, 1);
        walk(path, live, tower.add(0, 0, TowerCollision.RADIUS + BODY), tower.add(0, 0, -3), .5);
    }
}
