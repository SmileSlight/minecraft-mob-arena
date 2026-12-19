package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchTowerPathTest {
    private static final MatchMap MAP = new MatchMap(8192, 276, -16384);
    private static final double SPEED = 3.15 / 20;
    private static final List<Vec3> TOWERS = towers();

    private static List<Vec3> towers() {
        List<Vec3> result = new ArrayList<>();
        for (int side = 0; side < 2; side++) {
            for (int lane = 0; lane < 3; lane++) for (int tier = 0; tier < 3; tier++)
                result.add(MAP.tower(side, lane, tier));
            for (int index = 0; index < 2; index++) result.add(MAP.baseTower(side, index));
        }
        return result;
    }

    private static MatchTowerPath liveMap() {
        var path = new MatchTowerPath();
        for (Vec3 p : TOWERS) path.add(p, () -> true);
        return path;
    }

    private static void clear(Vec3 from, Vec3 step, double body) {
        assertTrue(step.horizontalDistanceSqr() > 1e-10);
        for (Vec3 t : TOWERS) {
            double x = t.x - from.x, z = t.z - from.z;
            if (Math.abs(x) > 3 || Math.abs(z) > 3) continue;
            double u = Math.clamp((x * step.x + z * step.z) / step.horizontalDistanceSqr(), 0, 1);
            double gap = Math.hypot(x - u * step.x, z - u * step.z);
            if (gap < 1.37 + body - 1e-6) fail("Tower overlap at " + t + " by " + from + " -> " + step);
        }
        for (int x : new int[]{-1, 1}) for (int z : new int[]{-1, 1})
            assertFalse(MAP.wall(from.x + step.x + x * body, from.z + step.z + z * body));
    }

    @Test public void allWaveFilesWalkPastBothTeamsTowersWithoutReversingOrTakingLongDetours() {
        var path = liveMap();
        for (int side = 0; side < 2; side++) for (int lane = 0; lane < 3; lane++) {
            var route = MAP.lane(side, lane);
            var forward = route.get(2).subtract(route.get(1)).normalize();
            var across = new Vec3(-forward.z, 0, forward.x);
            double length = 0;
            for (int i = 2; i < route.size(); i++) length += route.get(i).distanceTo(route.get(i - 1));
            for (int i = 0; i < 10; i++) {
                double file = i < 6 ? (i % 3 - 1) * 1.22 : i == 8 ? -.8 : i == 9 ? .8 : 0;
                double body = .3 * (i < 3 ? .68 : i < 6 ? .61 : i == 6 ? .88 : 1.13);
                Vec3 pos = route.get(1).add(forward.scale(4.4 - Math.min(i / 3, 2) * 1.5)).add(across.scale(file));
                var march = new MatchUnits.LaneMarch(route, file);
                double budget = length * 1.10;
                while (pos.distanceToSqr(route.getLast()) > 4) {
                    march.observe(pos);
                    Vec3 d = path.step(pos, march.goal(pos), .2, SPEED, body, file, march.heading());
                    clear(pos, d, body);
                    if (!march.canPursue(pos, pos.add(d), 0)) fail("Reverse " + side + "/" + lane + "/" + i + " at " + pos + " step " + d);
                    budget -= d.horizontalDistance();
                    assertTrue("Detour or stall on " + side + "/" + lane + "/" + i, budget > 0);
                    pos = pos.add(d);
                }
            }
        }
    }

    @Test public void chaseAndRejoinCanStartOnEitherApproachToEveryLaneTower() {
        var path = liveMap();
        for (int side = 0; side < 2; side++) for (int lane = 0; lane < 3; lane++) {
            var route = MAP.lane(side, lane);
            for (int k = 2; k < route.size() - 1; k++) {
                Vec3 tower = route.get(k);
                if (!TOWERS.contains(tower)) continue;
                Vec3 forward = tower.subtract(route.get(k - 1)).normalize();
                Vec3 right = new Vec3(-forward.z, 0, forward.x);
                for (double offset : new double[]{-1.22, 0, 1.22}) for (int drop : new int[]{7, 21, 34, 60}) {
                    var march = new MatchUnits.LaneMarch(route, offset);
                    for (int index = 2; index < k; index++) march.observe(route.get(index));
                    Vec3 pos = tower.add(forward.scale(-3.5)).add(right.scale(offset));
                    Vec3 target = tower.add(forward.scale(3.5)).add(right.scale(-offset));
                    for (int t = 0; t < drop && pos.distanceTo(target) > 2.2; t++) {
                        march.observe(pos);
                        Vec3 d = path.step(pos, target, 1.98, SPEED, .22, offset, null);
                        clear(pos, d, .22);
                        assertTrue(pos.add(d).distanceTo(target) < pos.distanceTo(target));
                        pos = pos.add(d);
                    }
                    if (drop == 60) assertTrue(pos.distanceTo(target) <= 2.2);
                    int remaining = 90;
                    while (pos.subtract(tower).dot(forward) < 4 && remaining-- > 0) {
                        march.observe(pos);
                        Vec3 d = path.step(pos, march.goal(pos), .2, SPEED, .22, offset, march.heading());
                        clear(pos, d, .22);
                        if (!march.canPursue(pos, pos.add(d), 0)) fail("Reverse on rejoin at " + pos + " -> " + d);
                        pos = pos.add(d);
                    }
                    assertTrue("Stalled on rejoin at " + tower, remaining > 0);
                }
            }
        }
    }

    @Test public void baseGuardsAndLaneTowersStopFastMotionButPermitSiegeAtReach() {
        var path = liveMap();
        for (var center : TOWERS) {
            Vec3 from = center.add(-3, 0, 0);
            var clipped = path.clip(from, center.add(3, 2, 0), .22);
            assertEquals(center.x - 1.37 - .22 - .08, clipped.x, 1e-6);
            assertEquals(center.y + 2, clipped.y, 0);
            assertEquals(SPEED, path.step(from, center, 1.96, SPEED, .22, 0, null).x, 1e-8);
            assertEquals(from, path.clip(center.add(-1, 0, 0), from, .22));
        }
    }

    @Test public void everyTowerAllowsApproachFromAllRoadAndJungleDirections() {
        var path = liveMap();
        for (Vec3 tower : TOWERS) for (int direction = 0; direction < 8; direction++) {
            double angle = direction * Math.PI / 4;
            Vec3 axis = new Vec3(Math.sin(angle), 0, Math.cos(angle));
            Vec3 position = tower.subtract(axis.scale(3.5));
            Vec3 target = tower.add(axis.scale(3.5));
            int budget = 28;
            while (position.distanceTo(target) > 2.3 && budget-- > 0) {
                Vec3 d = path.step(position, target, 2.07, SPEED * 2.5, .34, 0, null);
                clear(position, d, .34);
                assertTrue(d.dot(axis) >= -1e-8);
                position = position.add(d);
            }
            assertTrue("Crossing stalled at " + tower, budget > 0);
        }
    }

    @Test public void crossLanePursuitAtTheNearSkirtRejoinsOnThisSideWithoutATurnaround() {
        var path = liveMap();
        var route = MAP.lane(0, 0);
        Vec3 tower = route.get(2);
        var march = new MatchUnits.LaneMarch(route, -1.22);
        Vec3 from = tower.add(-2.25, 0, 1.05);
        Vec3 across = tower.add(2.2, 0, .7);
        march.observe(from);
        assertTrue(march.canPursue(from, across, 2.2));
        assertFalse(march.forwardStep(path.step(from, across, 1.98, SPEED, .22, -1.22, null)));
        for (double x : new double[]{-.05, .05, .95}) {
            Vec3 position = tower.add(x, 0, 2.06);
            march = new MatchUnits.LaneMarch(route, -1.22);
            for (int tick = 0; tick < 65; tick++) {
                march.observe(position);
                Vec3 d = path.step(position, march.goal(position), .2, SPEED, .22, -1.22, march.heading());
                clear(position, d, .22);
                assertTrue(march.forwardStep(d));
                position = position.add(d);
            }
            assertTrue(position.z < tower.z - 4);
        }
    }

    @Test public void aDeadTowerImmediatelyStopsBlockingAndCanBeReplaced() {
        var path = new MatchTowerPath();
        Vec3 p = MAP.baseTower(0, 0), from = p.add(0, 0, -3), to = p.add(0, 0, 3);
        boolean[] alive = {true};
        path.add(p, () -> alive[0]);
        var live = path.centers();
        assertEquals(List.of(p), live);
        assertSame(live, path.centers());
        Vec3 forward = new Vec3(0, 0, 1);
        assertNotEquals(0, path.step(from, to, .2, SPEED, .2, 0, forward).x, 1e-6);
        alive[0] = false;
        assertTrue(path.centers().isEmpty());
        assertEquals(List.of(p), live);
        assertEquals(to, path.clip(from, to, .2));
        assertEquals(0, path.step(from, to, .2, SPEED, .2, 0, forward).x, 0);
        path.add(p, () -> true);
        assertEquals(List.of(p), path.centers());
        assertNotEquals(to, path.clip(from, to, .2));
        path.remove(p);
        assertTrue(path.centers().isEmpty());
        assertEquals(to, path.clip(from, to, .2));
    }
}
