package dev.mobarena.fullmod.server;

import java.util.HashSet;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class TrainingPatrolTest {
    private static final Vec3 ORIGIN = new Vec3(3840.5, 224, 4096.5);

    @Test public void generatedCourtSupportsEveryLaneAndTheStrawModel() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (var lane : TrainingPatrol.lanes(Vec3.ZERO)) {
            Vec3 start = lane.destination(false), end = lane.destination(true);
            int length = (int) start.distanceTo(end);
            for (int i = 0; i <= length; i++) {
                Vec3 at = start.lerp(end, (double) i / length);
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                    var col = new HubBuilder.Column(-8, 29);
                    TrainingCourt.paint((int)at.x + dx, (int)at.z + dz, col);
                    assertNotNull(col.at(-1));
                    assertFalse(col.at(-1).isAir());
                    for (int y = 0; y <= 2; y++) assertTrue(col.at(y) == null || col.at(y).isAir());
                }
            }
        }
    }

    @Test public void lanesLeaveSpawnAndTheStationaryRangeClear() {
        var lanes = TrainingPatrol.lanes(ORIGIN);
        assertEquals(3, lanes.size());
        var labels = new HashSet<String>();
        var speeds = new HashSet<Double>();
        for (var lane : lanes) {
            assertTrue(labels.add(lane.label()));
            assertTrue(speeds.add(lane.speed()));
            for (int i = -20; i <= 20; i++) {
                var point = lane.center().add(lane.halfSpan().scale(i / 20.0));
                assertTrue(point.distanceTo(ORIGIN) >= 10);
                assertTrue(point.distanceTo(ORIGIN) < 15);
                assertTrue(point.distanceTo(ORIGIN.add(0, 0, -13)) > 10);
            }
        }
    }

    @Test public void targetsReverseAtBothEndsAtTwentyAndSixtyTicks() {
        for (var lane : TrainingPatrol.lanes(ORIGIN)) for (int tps : new int[]{20, 60}) {
            Vec3 p = lane.center();
            boolean out = true;
            int turns = 0;
            for (int i = 0; i < 15 * tps; i++) {
                if (p.distanceToSqr(lane.destination(out)) < .0001) {
                    out = !out;
                    turns++;
                }
                var step = lane.step(p, out, 1, tps);
                assertTrue(step.length() > 0 && step.length() <= lane.speed() / tps + 1e-8);
                p = p.add(step);
                assertTrue(p.distanceTo(lane.center()) <= lane.halfSpan().length() + 1e-8);
                if (i == tps - 1) assertEquals(lane.speed(), p.distanceTo(lane.center()), 1e-7);
            }
            assertTrue(turns >= 3);
        }
    }

    @Test public void slowStopAndDisplacementRecoverWithoutTeleporting() {
        for (var lane : TrainingPatrol.lanes(ORIGIN)) {
            var from = lane.center();
            assertEquals(0, lane.step(from, true, 0, 60).length(), 0);
            assertEquals(.5 * lane.speed() / 60, lane.step(from, true, .5, 60).length(), 1e-8);
            var offset = lane.halfSpan().cross(new Vec3(0, 1, 0)).normalize().scale(4);
            var pushed = from.add(offset).add(0, 1.6, 0);
            var step = lane.step(pushed, true, 1, 60);
            assertEquals(0, step.y, 0);
            assertTrue(step.dot(offset) < 0);
            assertEquals(lane.speed() / 60, step.length(), 1e-8);
            for (int tick = 0; tick < 120 && pushed.subtract(from).horizontalDistance() > .01; tick++)
                pushed = pushed.add(lane.step(pushed, true, 1, 60));
            assertEquals(0, pushed.subtract(from).horizontalDistance(), .01);
        }
    }
}
