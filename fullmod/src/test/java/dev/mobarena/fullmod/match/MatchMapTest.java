package dev.mobarena.fullmod.match;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class MatchMapTest {
    private final MatchMap map = new MatchMap(8192 + 3 * 512, 276, 8192);

    private static MatchMap.Camp camp(MatchMap basin, String id) {
        return basin.camps().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    @Test public void tacticalSheetPositionsSurviveTranslationAndRounding() {
        assertEquals(5, map.layoutVersion());
        // Independent expected grid cells, in each side's fountain / core / guard /
        // top-mid-bottom order. The tactics sheet is not exactly centrosymmetric.
        int[][][] expected = {
            {{-103,104}, {-87,86}, {-84,77}, {-78,83},
             {-93,57}, {-96,-45}, {-88,11}, {-93,47},
             {-62,63}, {-23,15}, {-35,39}, {-56,55},
             {-59,92}, {47,95}, {-7,88}, {-46,92}},
            {{105,-103}, {88,-86}, {78,-84}, {85,-77},
             {58,-93}, {-46,-96}, {8,-89}, {46,-92},
             {63,-63}, {24,-16}, {36,-40}, {56,-56},
             {93,-58}, {97,43}, {89,-12}, {93,-47}}
        };
        for (int side = 0; side < 2; side++) {
            var cells = expected[side];
            matchesCell(cells[0], map.fountain(side));
            matchesCell(cells[1], map.nexus(side));
            matchesCell(cells[2], map.baseTower(side, 0));
            matchesCell(cells[3], map.baseTower(side, 1));
            assertTrue(map.fountain(side).distanceTo(map.shop(side)) < 8);
            assertFalse(map.wall(map.shop(side)));
            assertTrue(map.wall(map.shop(side).add(0, 0, side == 0 ? 3 : -3)));
            for (int i = 0; i < 3; i++) {
                matchesCell(cells[4 + i * 4], map.inhibitor(side, i));
                var route = map.lane(side, i);
                assertEquals(map.nexus(side), route.getFirst());
                assertEquals(map.inhibitor(side, i), route.get(1));
                assertEquals(map.tower(side, i, 2), route.get(2));
                assertEquals(map.nexus(1 - side), route.getLast());
                for (int tier = 0; tier < 3; tier++) {
                    Vec3 tower = map.tower(side, i, tier);
                    matchesCell(cells[5 + i * 4 + tier], tower);
                    assertTrue(route.contains(tower));
                }
            }
        }
        int[][] sites = {
            {-52,-7}, {-79,-15}, {-54,15}, {6,51}, {15,70}, {-6,31},
            {54,7}, {80,15}, {55,-14}, {-4,-51}, {-14,-71}, {7,-31},
            {-44,-32}, {47,34}, {-35,-45}, {37,45}
        };
        assertEquals(sites.length, map.camps().size());
        for (int i = 0; i < sites.length; i++) matchesCell(sites[i], map.camps().get(i).pos());
        assertTrue(map.lane(0).contains(map.at(-77, -80)));
        assertTrue(map.lane(1).contains(map.at(0, 0)));
        assertTrue(map.lane(2).contains(map.at(78, 78)));
    }

    private void matchesCell(int[] cell, Vec3 actual) {
        assertEquals(map.at(cell[0], cell[1]), actual);
        assertFalse(map.wall(actual));
    }

    @Test public void pondIsBetweenBlueAndSideLaneAndOpensTowardBlue() {
        for (int side = 0; side < 2; side++) {
            int sign = side == 0 ? 1 : -1;
            Vec3 frog = camp(map, "gromp_" + side).pos();
            Vec3 blue = camp(map, "blue_" + side).pos();
            assertTrue((frog.x - blue.x) * sign < 0);
            assertTrue((frog.z - blue.z) * sign < 0);
            assertTrue(map.wall(map.at(-87 * sign, -16 * sign)));
            for (int i = 0; i <= 100; i++)
                assertFalse(map.wall(frog.lerp(blue, i / 100.0)));
        }
    }

    @Test public void historicalFootprintsRemainAvailableForSlotMigration() {
        MatchMap old = map.alpha3Layout(), previous = map.alpha4Layout();
        assertEquals(3, old.layoutVersion());
        assertEquals(4, previous.layoutVersion());
        assertEquals(map.at(-75, -16), camp(old, "gromp_0").pos());
        assertTrue(old.wall(map.at(-64, -10)));
        assertFalse(old.wall(map.at(-81, -32)));
        assertEquals(map.at(-73, -32), camp(previous, "gromp_0").pos());
        assertTrue(previous.wall(map.at(-81, -32)));
        assertFalse(map.wall(map.at(-81, -32)));
        for (MatchMap prior : new MatchMap[]{old, previous}) {
            assertEquals(map.at(-97, 97), prior.fountain(0));
            assertEquals(map.at(101, -101), prior.shop(1));
            assertEquals(map.at(-92, -20), prior.tower(0, 0, 0));
            assertTrue(prior.brush(map.at(-102, -57)));
            assertTrue(prior.wall(map.at(-101, 104)));
        }
    }

    @Test public void campsAndLanesAreClear() {
        assertEquals(16, map.camps().size());
        for (var site : map.camps()) {
            double radius = site.kind().equals("baron") || site.kind().equals("dragon") ? 9.5 : 5.5;
            for (int z = -9; z <= 9; z++) for (int x = -9; x <= 9; x++) {
                if (x * x + z * z > radius * radius) continue;
                Vec3 point = site.pos().add(x, 0, z);
                assertFalse(site.id() + " touches wall at " + point, map.wall(point));
                assertFalse(site.id() + " touches brush at " + point, map.brush(point));
            }
        }
        for (int z = -MatchMap.HALF; z <= MatchMap.HALF; z++) {
            for (int x = -MatchMap.HALF; x <= MatchMap.HALF; x++) {
                Vec3 point = map.at(x, z);
                if (map.brush(point)) assertFalse(map.wall(point));
                if (map.distanceToLane(point.x, point.z) <= 5.5) assertFalse(map.wall(point));
            }
        }
    }

    @Test public void crabPatrolsStayInChannelAndPitsOpenTowardRiver() {
        for (var point : new Vec3[]{map.at(-19, -20), map.at(21, 20)})
            assertEquals(0, map.distanceToRiver(point.x, point.z), 1e-6);
        for (int sign : new int[]{1, -1}) {
            var crab = camp(map, sign == 1 ? "scuttle_north" : "scuttle_south").pos();
            var pit = camp(map, sign == 1 ? "baron" : "dragon").pos();
            for (int t = -9; t <= 9; t++) {
                Vec3 target = crab.add(t, 0, t);
                assertTrue(map.river(target.x, target.z));
                for (int z = -2; z <= 2; z++) for (int x = -2; x <= 2; x++)
                    assertFalse(map.wall(target.add(x, 0, z)));
            }
            for (int i = 0; i <= 100; i++) assertFalse(map.wall(crab.lerp(pit, i / 100.0)));
            assertTrue(map.wall(pit.add(8 * sign, 0, -8 * sign)));
        }
    }

    @Test public void bothBasesAndAllCampsReachEachOtherWithClearance() {
        // Walk a 3x3 footprint in whole blocks. A diagonal corner squeeze cannot pass this check.
        Map<Vec3, Boolean> walkable = new HashMap<>();
        var queue = new ArrayDeque<Vec3>();
        queue.add(map.fountain(0));
        while (!queue.isEmpty()) {
            Vec3 next = queue.removeFirst();
            if (walkable.containsKey(next)) continue;
            boolean open = map.inside(next);
            for (int z = -1; z <= 1 && open; z++) for (int x = -1; x <= 1; x++)
                if (map.wall(next.add(x, 0, z))) open = false;
            walkable.put(next, open);
            if (!open) continue;
            queue.add(next.add(1, 0, 0));
            queue.add(next.add(-1, 0, 0));
            queue.add(next.add(0, 0, 1));
            queue.add(next.add(0, 0, -1));
        }
        assertEquals(Boolean.TRUE, walkable.get(map.fountain(1)));
        for (var site : map.camps()) assertEquals(site.id(), Boolean.TRUE, walkable.get(site.pos()));
    }
}
