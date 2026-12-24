package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchPackets.Flight;
import dev.mobarena.fullmod.match.MatchPackets.Volley;
import dev.mobarena.fullmod.match.StructureProfile;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class MatchMissileTest {
    @Test public void eachKindTravelsAtItsOwnSpeedAndHitsExactlyOnce() {
        for (var kind : MatchMissile.Kind.values()) {
            Vec3 start = new Vec3(12, kind == MatchMissile.Kind.TOWER ? StructureProfile.TOWER_LENS : 1.35, -9);
            Vec3 target = new Vec3(12, .9, -5);
            MatchMissile shot = new MatchMissile(41, 1, kind, start);
            assertFalse(shot.launch().hit());
            double speed = switch (kind) {
                case TOWER -> .87;
                case ARCHER -> .68;
                case CANNON -> .59;
            };
            Vec3 prev = start;
            int count = (int)Math.ceil(start.distanceTo(target) / speed);
            for (int i = 1; i <= count; i++) {
                Flight step = shot.advance(target);
                assertEquals(prev, step.from());
                assertEquals(i == count, step.hit());
                assertEquals(Math.min(speed, prev.distanceTo(target)), prev.distanceTo(step.to()), 1e-7);
                prev = step.to();
            }
            assertEquals(target, prev);
            assertNull(shot.advance(target));
        }
    }

    @Test public void motionReplacesTheOriginalTimeOfImpact() {
        var shot = new MatchMissile(1, 0, MatchMissile.Kind.ARCHER, Vec3.ZERO);
        Vec3 original = new Vec3(1, 0, 0);
        assertFalse(shot.advance(original).hit());
        Flight second = shot.advance(original.add(0, 0, 2));
        assertFalse(second.hit());
        assertTrue(second.to().z > 0);
        Vec3 returned = second.to().add(-.1, .15, 0);
        Flight hit = shot.advance(returned);
        assertTrue(hit.hit());
        assertEquals(returned, hit.to());
    }

    @Test public void towerAcceleratesAndKeepsFollowingAcrossTheRangeBoundary() {
        var shot = new MatchMissile(3, 0, MatchMissile.Kind.TOWER, new Vec3(0, 6, 0));
        double previous = 0;
        for (int tick = 1; tick <= 40; tick++) {
            var target = new Vec3(10 + tick * .30 + (tick > 5 ? 8 : 0), .9, tick * .14);
            var step = shot.advance(target);
            assertNotNull(step);
            if (step.hit()) {
                assertEquals(target, step.to());
                assertTrue(target.x > 22);
                assertNull(shot.advance(target));
                return;
            }
            double speed = step.from().distanceTo(step.to());
            assertTrue(speed + 1e-7 >= previous && speed <= 1.25 + 1e-7);
            if (tick <= 9) assertEquals(.87, speed, 1e-7);
            if (tick > 9) assertTrue(speed > .87);
            previous = speed;
        }
        fail("Tower missile did not catch a fleeing hero");
    }

    @Test public void minionProjectilesKeepTheirOwnLifetimeAndSpeed() {
        for (var kind : List.of(MatchMissile.Kind.ARCHER, MatchMissile.Kind.CANNON)) {
            var shot = new MatchMissile(14, 0, kind, Vec3.ZERO);
            var far = new Vec3(98, 0, 0);
            for (int i = 0; i < 32; i++) {
                var step = shot.advance(far);
                assertEquals(kind == MatchMissile.Kind.ARCHER ? .68 : .59, step.from().distanceTo(step.to()), 1e-7);
            }
            assertNull(shot.advance(far));
        }
    }

    @Test public void aLongTeleportCannotTurnExpiryIntoDamage() {
        var shot = new MatchMissile(1, 0, MatchMissile.Kind.TOWER, Vec3.ZERO);
        Vec3 remote = new Vec3(150, 0, 0);
        Vec3 end = null;
        for (int i = 0; i < 40; i++) {
            Flight segment = shot.advance(remote);
            assertFalse(segment.hit());
            if (i >= 24) assertEquals(1.25, segment.from().distanceTo(segment.to()), 1e-7);
            end = segment.to();
        }
        assertNull(shot.advance(remote));
        assertNull(shot.advance(end));
    }

    @Test public void contactChargesOneTowerAcrossTargetsForFiveSeconds() {
        var tower = new MatchMissile.TowerHeat();
        var other = new MatchMissile.TowerHeat();
        assertEquals(150, tower.contact(10), 0);
        assertEquals(225, tower.contact(34), 0);
        assertEquals(150, other.contact(34), 0);
        assertEquals(300, tower.contact(58), 0);
        assertEquals(375, tower.contact(82), 0);
        assertEquals(375, tower.contact(181), 0);
        assertEquals(150, tower.contact(281), 0);
    }

    @Test public void towerGrowthHasBothBoundsAndUsesRoomTime() {
        assertEquals(150, MatchMissile.TowerHeat.base(0), 0);
        assertEquals(150, MatchMissile.TowerHeat.base(20 * 30), 0);
        assertEquals(195, MatchMissile.TowerHeat.base(20 * 420), 0);
        assertEquals(240, MatchMissile.TowerHeat.base(20 * 810), 0);
        assertEquals(240, MatchMissile.TowerHeat.base(20 * 3600), 0);
    }

    @Test public void wirePreservesBothTeamsAndTerminalSegmentsFarFromSpawn() {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            var pos = new Vec3(12420.55, 221.102, -10815.625);
            for (int side = 0; side <= 1; side++) {
                for (var kind : MatchMissile.Kind.values()) {
                    var shot = new MatchMissile(602, side, kind, pos);
                    var target = pos.add(.94, -.23, .12);
                    var batch = new Volley(22, 41, List.of(shot.launch(), shot.advance(target), shot.advance(target)));
                    Volley.CODEC.encode(buffer, batch);
                    Volley read = Volley.CODEC.decode(buffer);
                    assertFalse(buffer.isReadable());
                    assertEquals(22, read.room());
                    assertEquals(41, read.round());
                    assertEquals(3, read.flights().size());
                    for (int i = 0; i < 3; i++) {
                        Flight expected = batch.flights().get(i), found = read.flights().get(i);
                        assertEquals(602, found.id());
                        assertEquals(side, found.side());
                        assertEquals(kind.wire, found.kind());
                        assertEquals(i == 2, found.hit());
                        assertEquals(expected.from(), found.from());
                        assertTrue(expected.to().distanceTo(found.to()) < 1e-6);
                    }
                }
            }
            buffer.writeVarInt(1);
            buffer.writeVarInt(2);
            buffer.writeVarInt(Volley.LIMIT + 1);
            assertThrows(IllegalArgumentException.class, () -> Volley.CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
    }
}
