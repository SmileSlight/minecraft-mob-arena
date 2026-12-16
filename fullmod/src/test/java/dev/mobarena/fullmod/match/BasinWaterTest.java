package dev.mobarena.fullmod.match;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class BasinWaterTest {
    private static boolean water(MatchMap map, Vec3 feet, boolean glass) {
        return BasinWater.riverTile(map, (int) Math.floor(feet.x), feet.y, (int) Math.floor(feet.z), glass);
    }

    @Test public void onlyTheSurfaceOfAnActiveRoomCountsAsWater() {
        for (int offset : new int[]{-3200, 0, 3200}) {
            var map = new MatchMap(offset, 73, -offset);
            int cyan = 0, blue = 0;
            for (int x = -MatchMap.HALF; x <= MatchMap.HALF; x++) {
                for (int z = -MatchMap.HALF; z <= MatchMap.HALF; z++) {
                    Vec3 feet = map.at(x, z);
                    if (!water(map, feet, true)) continue;
                    if (map.distanceToRiver(feet.x, feet.z) < 3.5) cyan++;
                    else blue++;
                    assertFalse(water(null, feet, true));
                    assertFalse(water(map, feet, false));
                    assertFalse(water(map, feet.add(0, .1, 0), true));
                    assertFalse(water(map, feet.add(0, -1, 0), true));
                    assertTrue(map.distanceToRiver(feet.x, feet.z) < 6);
                    assertTrue(map.distanceToLane(feet.x, feet.z) > 4.15);
                    assertFalse(map.wall(feet.x, feet.z) || map.brush(feet));
                }
            }
            assertTrue(cyan > 100 && blue > 100);
        }
    }

    @Test public void dryFordCampsBaseAndOffMapGlassAreExcluded() {
        var map = new MatchMap(-514, 80, 290);
        assertFalse(water(map, map.at(0, 0), true));
        assertFalse(water(map, map.at(130, 130), true));
        for (int side = 0; side < 2; side++) assertFalse(water(map, map.fountain(side), true));
        for (var camp : map.camps()) {
            if (camp.kind().equals("gromp")) assertFalse(water(map, camp.pos().add(3, 0, 1), true));
            if (camp.kind().equals("blue")) assertFalse(water(map, camp.pos(), true));
        }
    }
}
