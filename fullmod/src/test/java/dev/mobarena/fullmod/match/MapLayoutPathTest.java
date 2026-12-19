package dev.mobarena.fullmod.match;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class MapLayoutPathTest {
    @Test public void staticCellsAreSharedByLayoutAndNeverBySlotOrTeam() {
        var rift = new MatchMap(8192, 276, 8192, "rift");
        var abyss = new MatchMap(8192, 276, 8704, "abyss");
        assertNotSame(SightMask.terrain(rift), SightMask.terrain(abyss));
        assertNotSame(SightMask.terrain(rift), SightMask.terrain(new MatchMap(8192, 276, 8192)));
        for (var room : new MatchMap[]{abyss, rift}) {
            var grid = SightMask.terrain(room);
            var shifted = new MatchMap(-9051, 42, -5259, room.key());
            assertSame(grid, SightMask.terrain(shifted));
            for (int i = 0; i < SightMask.CELLS; i++) {
                Vec3 at = shifted.at(i % SightMask.WIDTH - MatchMap.HALF, i / SightMask.WIDTH - MatchMap.HALF);
                assertEquals(!shifted.inside(at) || shifted.wall(at), grid.wall(i));
                assertEquals(shifted.brushId(at), grid.brush(i));
                if (grid.wall(i)) assertEquals(-1, grid.brush(i));
            }
            connectedFloor(room, 0);
            connectedFloor(room, 1);
        }
    }

    /** A narrow neck can join two floor patches while isolating the larger hero footprint. */
    private static int connectedFloor(MatchMap map, int pad) {
        var terrain = SightMask.terrain(map);
        int width = SightMask.WIDTH;
        boolean[] open = new boolean[SightMask.CELLS];
        int count = 0;
        for (int i = 0; i < open.length; i++) {
            if (terrain.wall(i)) continue;
            boolean clear = true;
            for (int dz = -pad; dz <= pad; dz++) for (int dx = -pad; dx <= pad; dx++)
                if (terrain.wall(i + dz * width + dx)) clear = false;
            if (clear) { open[i] = true; count++; }
        }
        int[] queue = new int[open.length];
        int center = queue[0] = open.length / 2;
        assertTrue(map.key(), open[center]);
        open[center] = false;
        int tail = 1;
        int[] steps = {-1, 1, -width, width};
        for (int i = 0; i < tail; i++) for (int step : steps) {
            int next = queue[i] + step;
            if (open[next]) {
                open[next] = false;
                queue[tail++] = next;
            }
        }
        assertEquals(map.key() + " unreachable floor, pad " + pad, count, tail);
        return count;
    }

    @Test public void bridgeRejectsChasmClicksAndCanBeCrossedInBothDirections() {
        var map = new MatchMap(8704, 276, 8704, "abyss");
        var path = new MatchPath(map);
        assertNull(path.clickGoal(map.fountain(0), map.at(75, 75), .3, .35));
        for (int side = 0; side < 2; side++) {
            walk(path, map, map.fountain(side), map.fountain(1 - side), .50);
        }
    }

    @Test public void noLaneDoublesBackAtAnImportedBend() {
        for (String key : new String[]{"rift", "abyss"}) {
            var map = new MatchMap(8192, 276, 8192, key);
            for (int lane : map.activeLanes()) {
                var points = map.lane(0, lane);
                for (int i = 1; i < points.size() - 1; i++) {
                    var previous = points.get(i).subtract(points.get(i - 1));
                    var next = points.get(i + 1).subtract(points.get(i));
                    assertTrue(key + " lane " + lane + " at " + points.get(i), previous.dot(next) > 0);
                }
            }
        }
    }

    @Test public void largeHeroesReachEachJungleCampFromEitherSpawn() {
        var map = new MatchMap(-8192, 276, 8192, "rift");
        var path = new MatchPath(map);
        assertFalse(map.camps().isEmpty());
        for (var camp : map.camps()) {
            for (int side = 0; side < 2; side++) walk(path, map, map.fountain(side), camp.pos(), .50);
        }
    }

    @Test public void riftKeepsAllSixteenDistinctCampsAndTheirSpawnFootprints() {
        var map = new MatchMap(-8192, 276, 8192, "rift");
        var missing = new HashSet<>(List.of("baron", "dragon", "scuttle_north", "scuttle_south"));
        for (String kind : List.of("blue", "gromp", "wolves", "red", "krugs", "raptors"))
            for (int side = 0; side < 2; side++) missing.add(kind + "_" + side);
        var sites = new HashSet<Vec3>();
        for (var camp : map.camps()) {
            assertTrue(camp.id(), missing.remove(camp.id()));
            assertTrue(camp.id(), sites.add(camp.pos()));
            if (camp.id().startsWith("scuttle_")) {
                assertEquals("scuttle", camp.kind());
                assertEquals(-1, camp.side());
            } else if (camp.id().equals("baron") || camp.id().equals("dragon")) {
                assertEquals(camp.id(), camp.kind());
                assertEquals(-1, camp.side());
            } else {
                assertEquals(camp.id(), camp.kind() + "_" + camp.side());
            }
            // Pack members spawn up to 1.65 blocks away from the camp centre.
            assertFloor(map, camp.pos(), 2, camp.id());
        }
        assertEquals(16, sites.size());
        assertTrue(missing.toString(), missing.isEmpty());
    }

    @Test public void bothTeamsHaveClearLanesThroughEveryTowerInSiegeOrder() {
        for (String key : List.of("rift", "abyss")) {
            var map = new MatchMap(8192, 276, -8192, key);
            for (int side = 0; side < 2; side++) for (int lane : map.activeLanes()) {
                var path = map.lane(side, lane);
                assertEquals(map.nexus(side), path.getFirst());
                assertEquals(map.inhibitor(side, lane), path.get(1));
                for (int i = 0; i < map.laneTowerCount(); i++)
                    assertEquals(map.tower(side, lane, map.laneTowerCount() - i - 1), path.get(i + 2));
                assertEquals(map.nexus(1 - side), path.getLast());
                String label = key + " side " + side + " lane " + lane;
                for (int i = 1; i < path.size(); i++) {
                    var a = path.get(i - 1);
                    var b = path.get(i);
                    int steps = (int)Math.ceil(a.distanceTo(b) * 4);
                    assertTrue(label, steps > 0);
                    for (int step = 0; step <= steps; step++)
                        assertFloor(map, a.lerp(b, (double)step / steps), 1, label);
                }
            }
        }
    }

    private static void assertFloor(MatchMap map, Vec3 centre, int pad, String label) {
        for (int x = -pad; x <= pad; x++) for (int z = -pad; z <= pad; z++) {
            var point = centre.add(x, 0, z);
            if (!map.inside(point) || map.wall(point)) fail(label + " blocked at " + point);
        }
    }

    /** Optional exhaustive sweep on the test runtime classpath. No server or client is needed. */
    public static void main(String[] args) {
        var report = new JsonObject();
        report.addProperty("bodyRadius", .3);
        report.addProperty("step", .2);
        report.addProperty("tickLimit", 2500);
        int total = 0;
        for (String key : List.of("rift", "abyss")) {
            var map = new MatchMap(-8132, 276, 8233, key);
            var path = new MatchPath(map);
            var points = new ArrayList<Vec3>();
            for (int side : new int[]{0, 1}) {
                points.add(map.fountain(side));
                points.add(map.nexus(side));
                points.add(map.shop(side));
                points.add(map.baseTower(side, 0));
                points.add(map.baseTower(side, 1));
                for (int lane : map.activeLanes()) {
                    points.add(map.inhibitor(side, lane));
                    for (int i = 0; i < map.laneTowerCount(); i++) points.add(map.tower(side, lane, i));
                }
            }
            for (var camp : map.camps()) points.add(camp.pos());
            assertEquals(key, points.size(), points.stream().distinct().count());
            var summary = new JsonObject();
            summary.addProperty("anchors", points.size());
            summary.addProperty("connected1x1", connectedFloor(map, 0));
            summary.addProperty("connected3x3", connectedFloor(map, 1));
            for (double push : new double[]{.35, .50}) {
                int passed = 0;
                for (var from : points) for (var goal : points) {
                    if (from.equals(goal)) continue;
                    walk(path, map, from, goal, push);
                    passed++;
                }
                summary.addProperty("push" + push, passed);
                total += passed;
            }
            report.add(key, summary);
        }
        report.addProperty("passed", total);
        System.out.println(report);
    }

    private static void walk(MatchPath path, MatchMap map, Vec3 from, Vec3 goal, double push) {
        String label = map.key() + " " + from + " -> " + goal;
        assertEquals(label, goal, path.clickGoal(from, goal, .3, push));
        for (int tick = 0; tick < 2500 && from.distanceToSqr(goal) > .09; tick++) {
            Vec3 step = path.steer(from, goal, tick, .3, push, () -> {});
            assertEquals(label, 1, step.horizontalDistance(), .00001);
            from = from.add(step.scale(.2));
            assertTrue(label, map.inside(from));
            for (int x = -1; x <= 1; x += 2) for (int z = -1; z <= 1; z += 2)
                assertFalse(label, map.wall(from.x + x * .3, from.z + z * .3));
        }
        assertTrue(label, from.distanceToSqr(goal) <= .09);
    }
}
