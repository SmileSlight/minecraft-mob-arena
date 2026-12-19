package dev.mobarena.fullmod.server;

import java.util.HashSet;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchBotFormationTest {
    @Test public void allBridgeSeatsShareOneRoadButKeepFiveDistinctPositions() {
        var strips = new HashSet<Double>();
        for (String role : MatchDraft.LANES) {
            var seat = MatchBotFormation.of(true, role);
            assertEquals(role, 1, seat.lane());
            assertFalse(role, seat.jungle());
            assertTrue(role, Math.abs(seat.lateral()) <= 6);
            assertTrue(role, strips.add(seat.lateral()));
        }
        assertEquals(5, strips.size());
    }

    @Test public void bothFountainLinesStayInShopRangeAndLeaveTheHumanSpawnFree() {
        for (int sign : new int[]{1, -1}) {
            Vec3 home = new Vec3(-90 * sign, 276, 90 * sign);
            Vec3 nexus = new Vec3(-80 * sign, 276, 80 * sign);
            var spawns = new HashSet<Vec3>();
            for (String role : MatchDraft.LANES) {
                Vec3 spawn = MatchBotFormation.of(true, role).bridgeSpawn(home, nexus);
                assertTrue(spawn.distanceTo(home) >= 1.5 && spawn.distanceTo(home) < 7);
                assertTrue(spawns.stream().noneMatch(p -> p.distanceTo(spawn) < 2));
                spawns.add(spawn);
            }
        }
    }

    @Test public void facingMirrorsTheFanAndItsEdgesStayInMeleeAndRangedReach() {
        Vec3 target = new Vec3(41, 276, 29);
        Vec3 direction = new Vec3(1, 0, -1).normalize();
        for (double reach : List.of(1.5, 3.0, 8.0, 13.0)) {
            var points = new HashSet<Vec3>();
            for (String role : MatchDraft.LANES) {
                var seat = MatchBotFormation.of(true, role);
                Vec3 fromBlue = seat.approach(target, direction, reach);
                Vec3 fromRed = seat.approach(target, direction.reverse(), reach);
                assertEquals(reach, fromBlue.distanceTo(target), 1e-8);
                assertEquals(0, fromBlue.lerp(fromRed, .5).distanceTo(target), 1e-8);
                assertTrue(fromBlue.subtract(target).dot(direction) < 0);
                assertTrue(points.add(fromBlue));
            }
        }
    }

    @Test public void threeLaneRolesAndBottomDuoSpacingStayIntact() {
        assertEquals(0, MatchBotFormation.of(false, "top").lane());
        assertEquals(1, MatchBotFormation.of(false, "mid").lane());
        assertEquals(2, MatchBotFormation.of(false, "bot").lane());
        assertEquals(2, MatchBotFormation.of(false, "support").lane());
        assertEquals(-1.3, MatchBotFormation.of(false, "bot").lateral(), 0);
        assertEquals(2.3, MatchBotFormation.of(false, "support").lateral(), 0);
        for (String role : MatchDraft.LANES)
            assertEquals("jungle".equals(role), MatchBotFormation.of(false, role).jungle());
    }
}
