package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static org.junit.Assert.*;

public final class MinionMotionTest {
    private static final double FLOOR = 276;
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final double[] RADII = {.3 * .68, .3 * .61, .3 * .88, .3 * 1.13};

    /** Flat lane, one optional block wall, and the production live-tower obstruction solver. */
    private static final class Lane implements MinionMotion.Body {
        final MatchTowerPath towers = new MatchTowerPath();
        final MinionMotion motion = new MinionMotion(this, FLOOR);
        final double radius;
        Vec3 pos = new Vec3(0, FLOOR, 0);
        double wall = Double.POSITIVE_INFINITY;
        Lane(double radius) { this.radius = radius; }
        @Override public Vec3 position() { return pos; }
        @Override public void moveTo(Vec3 desired) {
            Vec3 clipped = towers.clip(pos, desired, radius);
            pos = new Vec3(Math.min(wall - radius, clipped.x), clipped.y, clipped.z);
        }
    }

    @Test public void allFourWaveBodiesArePushedThenLandBeforeMarching() {
        for (double radius : RADII) {
            Lane lane = new Lane(radius);
            assertTrue(lane.motion.impulse(EAST, .95, MotionCurve.DASH_ARC));
            for (int i = 1; i <= MotionCurve.DASH_TICKS; i++) {
                double oldX = lane.pos.x;
                assertTrue(lane.motion.tick());
                assertTrue(lane.pos.x > oldX);
                if (i < MotionCurve.DASH_TICKS) assertTrue(lane.pos.y > FLOOR);
            }
            assertEquals(MotionCurve.dashDistance(.95), lane.pos.x, 1e-8);
            assertEquals(FLOOR, lane.pos.y, 1e-8);
            assertFalse(lane.motion.tick());
        }
    }

    @Test public void knockupAndKnockbackComposeInEitherOrder() {
        for (boolean launchFirst : new boolean[] {true, false}) {
            Lane lane = new Lane(.22);
            if (launchFirst) assertTrue(lane.motion.launch(Vec3.ZERO, .55, 14));
            assertTrue(lane.motion.impulse(EAST, .45, MotionCurve.DASH_ARC));
            if (!launchFirst) assertTrue(lane.motion.launch(Vec3.ZERO, .55, 14));
            for (int i = 1; i <= 14; i++) {
                assertTrue(lane.motion.tick());
                if (i == 7) assertEquals(FLOOR + .55 * 14 / 4, lane.pos.y, 1e-8);
                if (i >= 6) assertEquals(MotionCurve.dashDistance(.45), lane.pos.x, 1e-8);
            }
            assertEquals(FLOOR, lane.pos.y, 1e-8);
            assertFalse(lane.motion.tick());
        }
    }

    @Test public void boundedPullAndUpheavalStopAtTheirAnchors() {
        Lane lane = new Lane(.22);
        assertTrue(lane.motion.impulse(EAST, .58, MotionCurve.DASH_ARC, .72));
        for (int i = 0; i < 6; i++) assertTrue(lane.motion.tick());
        assertEquals(.72, lane.pos.x, 1e-8);
        assertTrue(lane.motion.launch(new Vec3(-.72, 0, 1.2), .4, 13));
        for (int i = 0; i < 13; i++) assertTrue(lane.motion.tick());
        assertEquals(0, lane.pos.x, 1e-8);
        assertEquals(1.2, lane.pos.z, 1e-8);
        assertEquals(FLOOR, lane.pos.y, 1e-8);
        assertFalse(lane.motion.tick());
    }

    @Test public void towerStopsArcAndCarryThenMarchSkirtsThePlinth() {
        for (double radius : RADII) {
            Lane lane = new Lane(radius);
            Vec3 tower = lane.pos.add(4, 0, 0);
            lane.towers.add(tower, () -> true);
            var march = new MatchUnits.LaneMarch(List.of(lane.pos.add(-4, 0, 0), lane.pos,
                    tower, tower.add(12, 0, 0), tower.add(24, 0, 0)), 0);
            assertTrue(lane.motion.travel(EAST.scale(8), 12, 1.25));
            for (int i = 0; i < 12; i++) {
                assertTrue(lane.motion.tick());
                assertTrue(lane.pos.x <= tower.x - MatchTowerPath.PLINTH - radius);
            }
            assertEquals(FLOOR, lane.pos.y, 1e-8);
            lane.motion.carry(tower.add(5, 0, 0));
            assertTrue(lane.motion.tick());
            assertFalse(lane.motion.tick());
            assertTrue(lane.pos.x <= tower.x - MatchTowerPath.PLINTH - radius);
            for (int i = 0; i < 100 && lane.pos.x < tower.x + 4; i++) {
                march.observe(lane.pos);
                Vec3 step = lane.towers.step(lane.pos, march.goal(lane.pos), .2, 3.15 / 20,
                        radius, 0, march.heading());
                lane.pos = lane.pos.add(step);
                assertTrue(lane.pos.distanceTo(tower) >= MatchTowerPath.PLINTH + radius);
            }
            assertTrue(lane.pos.x >= tower.x + 4);
        }
    }

    @Test public void wallCollisionNeverDefersResidualDistanceOrSuspendsTheBody() {
        Lane lane = new Lane(.25);
        lane.wall = 1.25;
        assertTrue(lane.motion.impulse(EAST, 1, MotionCurve.DASH_ARC));
        assertTrue(lane.motion.tick());
        assertTrue(lane.motion.tick());
        assertEquals(1, lane.pos.x, 1e-8);
        lane.wall = Double.POSITIVE_INFINITY;
        for (int i = 2; i < 6; i++) assertTrue(lane.motion.tick());
        assertEquals(1, lane.pos.x, 1e-8);
        assertEquals(FLOOR, lane.pos.y, 1e-8);
        assertFalse(lane.motion.tick());
    }

    @Test public void steeringUsesEngineTimeAndGrabSupersedesTheOldPlan() {
        Lane lane = new Lane(.22);
        for (int i = 0; i < EngineClock.targetTps(); i++) {
            lane.motion.steer(EAST.scale(EngineClock.perLegacyTickToEngine(.09)));
            if ((i + 1) % EngineClock.scale() == 0) assertTrue(lane.motion.tick());
        }
        assertEquals(1.8, lane.pos.x, 1e-8);
        assertFalse(lane.motion.tick());
        assertTrue(lane.motion.impulse(EAST, 1.2, MotionCurve.DASH_ARC));
        assertTrue(lane.motion.tick());
        lane.motion.carry(new Vec3(-1, FLOOR + 1, 2));
        assertTrue(lane.motion.tick());
        assertFalse(lane.motion.tick());
        assertEquals(new Vec3(-1, FLOOR, 2), lane.pos);
    }
}
