package dev.mobarena.fullmod.movement;

import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.TowerCollision;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static org.junit.Assert.*;

/** Exercise the actual navigation grid and the same live-tower predicates used for motion. */
public class TowerLandingTest {
    private static final double BODY = .30;

    private static Vec3 blink(MatchMap map, Vec3 from, Vec3 requested, List<Vec3> towers) {
        return ArenaLanding.find(map, from, requested, 5, BODY, p -> true,
                p -> TowerCollision.clear(towers, p, BODY));
    }

    @Test public void blinkCrossesTowersButNeverEndsInsideEitherTeamOnEitherMap() {
        for (String key : List.of("rift", "abyss")) {
            var map = new MatchMap(8192, 276, 8192, key);
            for (int team = 0; team <= 1; team++) {
                for (int lane : map.activeLanes()) for (int tier = 0; tier < map.laneTowerCount(); tier++)
                    checkBlink(map, map.tower(team, lane, tier));
                for (int i = 0; i < 2; i++) checkBlink(map, map.baseTower(team, i));
            }
        }
    }

    private static void checkBlink(MatchMap map, Vec3 center) {
        var towers = List.of(center);
        Vec3 from = center.add(-2.5, 0, 0), beyond = center.add(2.5, 0, 0);
        assertTrue(ArenaLanding.clear(map, from, BODY));
        assertTrue(ArenaLanding.clear(map, beyond, BODY));
        Vec3 near = blink(map, from, center.add(-.6, 0, 0), towers);
        Vec3 far = blink(map, from, center.add(.6, 0, 0), towers);
        assertNotNull(near);
        assertNotNull(far);
        assertTrue(near.x < center.x && TowerCollision.clear(towers, near, BODY));
        assertTrue(far.x > center.x && TowerCollision.clear(towers, far, BODY));
        assertTrue(TowerCollision.clear(towers, blink(map, from, center, towers), BODY));
        assertEquals(beyond.x, blink(map, from, beyond, towers).x, 1e-6);
        assertEquals(center.x, blink(map, from, center, List.of()).x, 1e-6);
    }

    @Test public void chargeAndPullStopAtTheSkirtAndAnInterruptedVaultCanFallOutsideIt() {
        var center = new MatchMap(-512, 276, 256, "rift").tower(0, 1, 0);
        var towers = List.of(center);
        Vec3 from = center.add(-3, 0, 0), to = center.add(3, 0, 0);
        for (Vec3 start : List.of(from, to)) {
            Vec3 end = start == from ? to : from;
            Vec3 clipped = TowerCollision.clip(towers, start, end, BODY);
            assertFalse(ArenaLanding.reaches(clipped, end));
            assertTrue(TowerCollision.clear(towers, clipped, BODY));
            assertTrue(ArenaLanding.reaches(TowerCollision.clip(List.of(), start, end, BODY), end));
            Vec3 peak = WallFlight.sample(start, end, .5, ArenaLanding.TOWER_RISE + .1f);
            assertFalse(TowerCollision.clear(towers, peak, BODY));
            assertTrue(peak.y > center.y + 6.74);
            Vec3 rim = TowerCollision.clip(towers, start, peak, BODY);
            assertEquals(peak.y, rim.y, 1e-8);
            assertTrue(TowerCollision.clear(towers, rim, BODY));
            assertEquals(clipped.x, rim.x, 1e-8);
        }
    }

    @Test public void rearStrikeUsesAFreeFlankUntilTheTowerIsDestroyed() {
        MatchMap map = new MatchMap(512, 276, -512, "rift");
        Vec3 center = map.tower(1, 1, 0), target = center.add(-2, 0, 0);
        Vec3 from = target.add(-1, 0, 0), facing = new Vec3(-1, 0, 0);
        var towers = List.of(center);
        Vec3 flank = ArenaLanding.rearPoint(map, target, facing, BODY,
                at -> ArenaLanding.reaches(TowerCollision.clip(towers, from, at, BODY), at));
        assertNotNull(flank);
        assertTrue(TowerCollision.clear(towers, flank, BODY));
        assertTrue(Math.abs(flank.z - target.z) > .5);
        Vec3 rear = ArenaLanding.rearPoint(map, target, facing, BODY,
                at -> ArenaLanding.reaches(TowerCollision.clip(List.of(), from, at, BODY), at));
        assertNotNull(rear);
        assertEquals(target.x + 1.5, rear.x, 1e-6);
        assertEquals(target.z, rear.z, 1e-6);
    }
}
