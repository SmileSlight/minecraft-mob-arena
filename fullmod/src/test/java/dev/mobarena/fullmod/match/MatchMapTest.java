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

    @Test public void pondIsBetweenBlueAndSideLaneAndOpensTowardBlue() {
        for (int side = 0; side < 2; side++) {
            int sign = side == 0 ? 1 : -1;
            Vec3 frog = camp(map, "gromp_" + side).pos();
            Vec3 blue = camp(map, "blue_" + side).pos();
            assertTrue((frog.x - blue.x) * sign < 0);
            assertTrue((frog.z - blue.z) * sign < 0);
            assertTrue(map.wall(map.at(-81 * sign, -32 * sign)));
            for (int i = 0; i <= 100; i++)
                assertFalse(map.wall(frog.lerp(blue, i / 100.0)));
        }
        var old = map.alpha3Layout();
        assertEquals(map.at(-75, -16), camp(old, "gromp_0").pos());
        assertTrue(old.wall(map.at(-64, -10)));
        assertFalse(old.wall(map.at(-81, -32)));
    }

    @Test public void campsAndLanesAreClearAndSymmetric() {
        assertEquals(16, map.camps().size());
        for (var site : map.camps()) {
            for (int z = -5; z <= 5; z++) for (int x = -5; x <= 5; x++) {
                if (x * x + z * z > 30) continue;
                Vec3 point = site.pos().add(x, 0, z);
                assertFalse(site.id() + " touches wall at " + point, map.wall(point));
                assertFalse(site.id() + " touches brush at " + point, map.brush(point));
            }
        }
        for (int z = -MatchMap.HALF; z <= MatchMap.HALF; z++) {
            for (int x = -MatchMap.HALF; x <= MatchMap.HALF; x++) {
                Vec3 point = map.at(x, z);
                assertEquals(map.wall(point), map.wall(map.at(-x, -z)));
                if (map.distanceToLane(point.x, point.z) <= 5.5) assertFalse(map.wall(point));
            }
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
