package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.movement.MotionCurve;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.BeforeClass;
import org.junit.Test;

import static dev.mobarena.fullmod.server.HubLaunchPads.PADS;
import static org.junit.Assert.*;

public class HubLaunchPadsTest {
    private static final Vec3 ORIGIN = HubTerrain.point(0, 0, 0);

    @BeforeClass public static void bootstrapBlocks() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private final Map<Long, HubBuilder.Column> plan = new HashMap<>();

    private HubBuilder.Column column(int x, int z) {
        long key = ((long)x << 32) | (z & 0xffffffffL);
        return plan.computeIfAbsent(key, ignored -> {
            var c = new HubBuilder.Column(-18, 77);
            CrownCourt.paint(x, z, c);
            return c;
        });
    }

    private void bodyClear(Vec3 point, String route) {
        Vec3 local = point.subtract(ORIGIN);
        for (int x = (int)Math.floor(local.x + .2); x <= Math.floor(local.x + .8); x++) {
            for (int z = (int)Math.floor(local.z + .2); z <= Math.floor(local.z + .8); z++) {
                var col = column(x, z);
                for (int y = (int)Math.floor(local.y + 1e-6); y < local.y + 1.8; ++y) {
                    if (col.at(y) != null) fail(route + " hit " + col.at(y) + " at " + x + "," + y + "," + z);
                }
            }
        }
    }

    private void supported(Vec3 feet) {
        var pos = BlockPos.containing(feet).subtract(BlockPos.containing(ORIGIN));
        var floor = column(pos.getX(), pos.getZ()).at(pos.getY() - 1);
        assertNotNull(floor);
        assertTrue(floor.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP));
    }

    @Test public void allTakeoffEdgesAndLandingsClearTheRealCourt() {
        assertEquals(10, PADS.size());
        for (var pad : PADS) {
            assertTrue(pad.ticks() > 0 && pad.ticks() <= 40 && pad.lift() > 0 && pad.lift() <= 16);
            assertTrue(HubTerrain.inside(pad.landing()));
            supported(pad.landing());
            for (double side : new double[]{-.799, 0, .799}) {
                for (double along : new double[]{-.899, 0, .899}) {
                    Vec3 start = pad.point(side, 0, along);
                    assertTrue(pad.covers(start, 0));
                    supported(start);
                    assertTrue(start.distanceToSqr(pad.landing()) <= 32 * 32);
                    for (int i = 0; i <= 192; ++i)
                        bodyClear(MotionCurve.sample(start, pad.landing(), i / 192.0, pad.lift()), pad.destination());
                }
            }
        }
    }

    @Test public void portalsSpawnAndOtherLaunchesNeverReceiveAnAutomaticEntry() {
        for (var pad : PADS) {
            assertTrue(pad.base().distanceToSqr(HubTerrain.spawn()) > 25);
            for (var other : PADS) assertTrue(pad.landing().distanceToSqr(other.base()) > 9);
            for (String key : List.of("battle", "shop", "social", "parkour", "training")) {
                var gate = HubTerrain.gate(key);
                for (int i = 0; i <= 100; i++) {
                    var d = MotionCurve.sample(pad.base(), pad.landing(), i / 100.0, pad.lift()).subtract(gate);
                    boolean side = key.equals("shop") || key.equals("social");
                    double depth = Math.abs(side ? d.x : d.z);
                    double width = Math.abs(side ? d.z : d.x);
                    assertTrue(pad.destination(), depth > 2.8 || width > (key.equals("battle") ? 8.2 : 5.2));
                }
            }
        }
    }

    @Test public void chevronsPointFromTheirWingTipsTowardTheLanding() {
        for (var pad : PADS) {
            var dir = pad.forward();
            var nose = new Vector3f(0, 0, 1).rotate(pad.rotation(0));
            assertEquals(dir.x, nose.x, 1e-6);
            assertEquals(dir.z, nose.z, 1e-6);
            for (int side : new int[]{-1, 1}) {
                var inward = new Vector3f(-side, 0, 0).rotate(pad.rotation(side));
                assertTrue(inward.x * dir.x + inward.z * dir.z > .5);
            }
        }
    }

    @Test public void sneakingTeleportingOrWaitingOnAnEdgeCannotAutoLaunch() {
        var pad = PADS.getFirst();
        var approach = pad.point(0, 0, -1.4);
        var feet = pad.base();
        assertFalse(pad.covers(pad.point(0, .1, 0), 0));
        assertFalse(pad.covers(pad.point(.9, 0, 0), 0));
        var visit = new HubLaunchPads.Visit();
        assertFalse(visit.step(feet, pad, true));
        assertFalse(visit.step(approach, null, true));
        assertFalse(visit.step(feet, pad, false));
        assertFalse(visit.step(pad.point(.91, 0, 0), null, true));
        assertFalse(visit.step(feet, pad, true));
        assertFalse(visit.step(HubTerrain.spawn(), null, true));
        assertFalse(visit.step(feet, pad, true));
        assertFalse(visit.step(approach, null, true));
        assertTrue(visit.step(feet, pad, true));
        visit.launched(pad);
        assertFalse(visit.step(approach, null, true));
        assertFalse(visit.step(feet, pad, true));
        for (int i = 0; i < 60; i++) assertFalse(visit.step(feet, pad, true));
        assertFalse(visit.step(approach, null, true));
        assertTrue(visit.step(feet, pad, true));
    }
}
