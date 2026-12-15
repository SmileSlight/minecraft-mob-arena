package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.CampTiming;
import dev.mobarena.fullmod.match.MatchMap;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchJungleTest {
    private final MatchMap map = new MatchMap(8192 + 512 * 3, 276, 8192);

    @Test public void ordinaryPacksStartBeforeTheTwoOuterPacksOnEachSide() {
        int early = 0, outer = 0;
        for (var site : map.camps()) {
            var timing = CampTiming.of(site.kind());
            if (site.side() < 0) {
                assertTrue(timing.firstSpawn() >= 210);
            } else if (site.kind().equals("gromp") || site.kind().equals("krugs")) {
                assertEquals(102, timing.firstSpawn());
                assertEquals(135, timing.respawn());
                outer++;
            } else {
                assertEquals(90, timing.firstSpawn());
                early++;
            }
        }
        assertEquals(8, early);
        assertEquals(4, outer);
    }

    @Test public void riverPatrolAndPitApproachStayInOpenWater() {
        int patrols = 0, pits = 0;
        for (var site : map.camps()) {
            if (site.kind().equals("scuttle")) {
                Vec3 axis = MatchJungle.patrolAxis(map, site.pos());
                assertEquals(1, axis.length(), 1e-6);
                for (double d = -6; d <= 6; d += .25) {
                    Vec3 p = site.pos().add(axis.scale(d));
                    assertTrue(map.river(p.x, p.z));
                    assertFalse(map.wall(p));
                }
                patrols++;
            } else if (site.side() < 0) {
                Vec3 mouth = MatchJungle.mouth(map, site.pos());
                assertEquals(6, mouth.distanceTo(site.pos()), 1e-6);
                assertTrue(map.distanceToRiver(mouth.x, mouth.z) < map.distanceToRiver(site.pos().x, site.pos().z));
                assertFalse(map.wall(mouth));
                pits++;
            }
        }
        assertEquals(2, patrols);
        assertEquals(2, pits);
    }

    @Test public void botsCoverAlliedBrushAndPlaceMidWardsOnTheRiver() {
        Vec3 center = map.at(0, 0);
        for (int side = 0; side < 2; side++) {
            Vec3 entrance = MatchJungle.guard(map, side, true), red = MatchJungle.guard(map, side, false);
            assertNotEquals(entrance, red);
            for (var point : new Vec3[]{entrance, red}) {
                assertTrue(map.brush(point));
                assertFalse(map.wall(point));
                assertTrue(point.distanceToSqr(map.fountain(side)) < point.distanceToSqr(map.fountain(1 - side)));
            }
            var ward = MatchJungle.riverWard(map, side, center);
            assertNotNull(ward);
            assertTrue(map.river(ward.x, ward.z));
            assertFalse(map.wall(ward));
            assertEquals(side == 0, ward.z > center.z);
            assertTrue(ward.distanceTo(center) <= 9);
            assertNull(MatchJungle.riverWard(map, side, map.fountain(side)));
        }
    }
}
