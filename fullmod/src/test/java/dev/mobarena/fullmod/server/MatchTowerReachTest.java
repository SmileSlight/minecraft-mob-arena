package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.data.CombatRadii;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.StructureProfile;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchTowerReachTest {
    private static final MatchMap RIFT = new MatchMap(8192, 276, -16384, "rift");
    private static final MatchMap BRIDGE = new MatchMap(-4096, 298, 8704, "abyss");

    @Test public void allThirtySocketsCoverBothPavedShouldersWithoutBlanketExpansion() {
        int checks = 0;
        for (var map : new MatchMap[]{RIFT, BRIDGE}) for (int side = 0; side < 2; side++) {
            for (int lane : map.activeLanes()) for (int tier = 0; tier < map.laneTowerCount(); tier++) {
                Vec3 at = map.tower(side, lane, tier);
                var path = map.lane(side, lane);
                int i = path.indexOf(at);
                Vec3 vector = path.get(i+1).subtract(at).normalize().add(at.subtract(path.get(i-1)).normalize()).normalize();
                Vec3 across = new Vec3(vector.z, 0, -vector.x);
                var reach = MatchTowerReach.at(map, side, lane, tier);
                assertEquals(reach, MatchTowerReach.at(map, 1 - side, 2 - lane, tier));
                assertTrue(reach.radius() >= 10.5 && reach.radius() <= (map.singleLane() ? 16.5 : 14));
                double width = map.singleLane() ? 17 : tier == 2 ? 10.5 : 14;
                checkShoulder(map, at, across, width, reach);
                checkShoulder(map, at, across.scale(-1), width, reach);
                checks++;
            }
            for (int guard = 0; guard < 2; guard++) {
                Vec3 at = map.baseTower(side, guard);
                var reach = MatchTowerReach.at(map, side, -1, guard);
                Vec3 outward = at.subtract(map.baseTower(side, 1-guard)).normalize();
                checkShoulder(map, at, outward, map.singleLane() ? 14 : 10.5, reach);
                assertTrue(reach.radius() <= (map.singleLane() ? 12.25 : 10.5));
                checks++;
            }
        }
        assertEquals(30, checks);
    }

    private static void checkShoulder(MatchMap map, Vec3 tower, Vec3 dir, double halfWidth, MatchTowerReach reach) {
        var field = new MatchSightField(map);
        field.addTower(tower, reach);
        for (double d = .025; d < halfWidth; d += .025) {
            Vec3 p = tower.add(dir.scale(d));
            if (map.wall(p) || !map.inside(p)) break;
            String label = map.key() + " " + tower + " to " + p;
            assertTrue(label + " shot", reach.against(CombatRadii.MIN_RADIUS) >= d);
            assertTrue(label + " sight", field.unitVisible(p, false));
        }
    }

    @Test public void bridgeOuterRecessHasTowerSightWithoutControlWardDetection() {
        var at = BRIDGE.tower(0, 1, 0);
        var reach = MatchTowerReach.at(BRIDGE, 0, 1, 0);
        var field = new MatchSightField(BRIDGE);
        Vec3 brush = at.add(5, 0, 5);
        if (!BRIDGE.brush(brush)) brush = at.add(-5, 0, -5);
        assertTrue(BRIDGE.brush(brush));
        field.add(at, 17);
        assertFalse(field.unitVisible(brush, false));
        field.addTower(at, reach);
        assertTrue(field.unitVisible(brush, false));
        assertFalse(field.detected(brush));
        assertTrue(reach.radius() >= 16);
        assertTrue(MatchTowerReach.at(BRIDGE, 0, 1, 1).radius() < 11);
        field.clear();
        assertFalse(field.unitVisible(brush, false));
    }

    @Test public void widerSightStillStopsAtStoneAndDoesNotLightDistantBrush() {
        var field = new MatchSightField(BRIDGE);
        Vec3 at = BRIDGE.tower(0, 1, 0);
        field.addTower(at, MatchTowerReach.at(BRIDGE, 0, 1, 0));
        Vec3 blocked = at.add(9, 0, 9);
        if (!BRIDGE.wall(blocked)) blocked = at.add(-9, 0, -9);
        assertTrue(BRIDGE.wall(blocked));
        assertFalse(field.visible(blocked));
        field.clear();
        field.addTower(at, new MatchTowerReach(4));
        Vec3 brush = at.add(5, 0, 5);
        if (!BRIDGE.brush(brush)) brush = at.add(-5, 0, -5);
        assertTrue(BRIDGE.brush(brush));
        assertFalse(field.unitVisible(brush, false));
    }

    @Test public void towerMissileCanCatchARetreatingUnitAtMaximumBridgeReach() {
        Vec3 tower = BRIDGE.tower(0, 1, 0);
        var reach = MatchTowerReach.at(BRIDGE, 0, 1, 0);
        var missile = new MatchMissile(1, 0, MatchMissile.Kind.TOWER, tower.add(0, StructureProfile.TOWER_LENS, 0));
        Vec3 path = new Vec3(1, 0, -1).normalize();
        for (int tick = 1; tick <= 32; tick++) {
            Vec3 target = tower.add(path.scale(reach.against(CombatRadii.MAX_RADIUS) + tick * .15)).add(0, 1, 0);
            var flight = missile.advance(target);
            assertNotNull(flight);
            if (flight.hit()) {
                assertEquals(target, flight.to());
                assertTrue(tick > 1);
                return;
            }
        }
        fail("The widest tower contact must not time out before reaching a retreating unit");
    }

    @Test public void siegePreviewAndAttackCapUseTheSameTargetRadiusExactlyOnce() {
        for (var tower : new MatchTowerReach[]{MatchTowerReach.at(RIFT, 0, 0, 0), MatchTowerReach.at(BRIDGE, 0, 1, 0)}) {
            for (double target : new double[]{.05, .55, .65, 1.7, CombatRadii.MAX_RADIUS}) {
                assertEquals(tower.radius() + target, tower.against(target), 1e-9);
                assertEquals(tower.siegeLimit(target), tower.siegeRange(35, .507) + .507 + target, 1e-9);
                assertEquals(tower.against(target) - .5, tower.siegeLimit(target), 1e-9);
                assertEquals(4.25, tower.siegeRange(4.25, .507), 1e-9);
                assertTrue(tower.sight() >= tower.against(target) + Math.sqrt(.5));
                assertTrue(tower.acquisition() >= tower.against(target));
            }
        }
    }
}
