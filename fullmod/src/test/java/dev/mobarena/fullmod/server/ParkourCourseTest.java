package dev.mobarena.fullmod.server;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.BeforeClass;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ParkourCourse.*;
import static org.junit.Assert.*;

public class ParkourCourseTest {
    @BeforeClass public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private final ParkourIslands islands = new ParkourIslands(false);
    private final Map<Integer, HubBuilder.Column> columns = new HashMap<>();

    private HubBuilder.Column column(int x, int z) {
        return columns.computeIfAbsent((x + HALF) * (2 * HALF + 1) + z + HALF, key -> {
            var col = new HubBuilder.Column(LOW, HIGH);
            islands.paint(x, z, col);
            return col;
        });
    }

    private void bodyClear(Vec3 feet, double height) {
        Vec3 at = feet.subtract(X, Y, Z);
        var body = new AABB(at.x - .3, at.y, at.z - .3, at.x + .3, at.y + height, at.z + .3);
        for (int x = (int)Math.floor(body.minX); x <= body.maxX; x++) {
            for (int z = (int)Math.floor(body.minZ); z <= body.maxZ; z++) {
                for (int y = (int)Math.floor(body.minY); y <= body.maxY; y++) {
                    var block = column(x, z).at(y);
                    if (block == null) continue;
                    var shape = block.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                    for (var box : shape.toAabbs())
                        if (body.intersects(box.move(x, y, z))) fail(feet + " hit " + block);
                }
            }
        }
    }

    @Test public void everySurfaceHasSupportAndRoomForItsRequiredPose() {
        var kinds = EnumSet.noneOf(Kind.class);
        for (int i = 0; i <= FINISH; i++) {
            var p = COURSE.get(i);
            kinds.add(p.kind());
            if (i > 0) {
                Vec3 marker = p.approachFrom(COURSE.get(i - 1));
                assertTrue(p.over(marker));
                bodyClear(marker, 1.8);
            }
            for (int x = -p.rx(); x <= p.rx(); x++) {
                for (int z = -p.rz(); z <= p.rz(); z++) {
                    var col = column(p.x() + x, p.z() + z);
                    var floor = col.at(p.height() - 1);
                    assertNotNull(floor);
                    assertTrue(floor.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP));
                    if (p.kind() == Kind.ICE) assertTrue(floor.is(Blocks.BLUE_ICE) || floor.is(Blocks.PACKED_ICE));
                    boolean low = p.kind() == Kind.TUNNEL && Math.abs(x) <= 1;
                    if (low) assertEquals(SlabType.TOP, col.at(p.height() + 1).getValue(BlockStateProperties.SLAB_TYPE));
                    bodyClear(p.center().add(x, 0, z), low ? 1.5 : 1.8);
                }
            }
        }
        assertEquals(EnumSet.allOf(Kind.class), kinds);
        assertEquals(8, STAGES.size());
        assertEquals(9, COURSE.stream().filter(Pad::gate).count());
        assertEquals(4, COURSE.stream().filter(p -> p.kind() == Kind.RELAY).count());
    }

    private static double edge(int distance, int radius, int otherRadius) {
        return Math.signum(distance) * radius * Math.min(1, (double)Math.abs(distance) / Math.max(1, radius + otherRadius));
    }

    private static Vec3 facingEdge(Pad pad, Pad target) {
        return pad.center().add(edge(target.x() - pad.x(), pad.rx(), target.rx()), 0,
                edge(target.z() - pad.z(), pad.rz(), target.rz()));
    }

    private static Progress waitingAt(int pad) {
        Progress run = new Progress();
        run.checkpoint = pad;
        Vec3 at = run.reset();
        for (int i = 0; i < 4; i++) assertEquals(Result.MOVING, run.sample(at, true));
        return run;
    }

    @Test public void fullRunWithNormalJumpHeightAndAirTimeClearsThePaintedObstacles() {
        var run = waitingAt(0);
        Vec3 position = COURSE.getFirst().center();
        int saved = 0;
        for (int i = 0; i < FINISH; i++) {
            Pad here = COURSE.get(i), next = COURSE.get(i + 1);
            Vec3 from = facingEdge(here, next), to = facingEdge(next, here);
            boolean crouch = here.kind() == Kind.TUNNEL;
            int steps = (int)Math.ceil(position.distanceTo(from) / (crouch ? .06 : .24));
            for (int n = 1; n <= steps; n++) {
                Vec3 feet = position.lerp(from, (double)n / steps);
                bodyClear(feet, crouch ? 1.5 : 1.8);
                assertEquals(Result.MOVING, run.sample(feet, true));
            }
            // Depart on the final green tick, then fly through the red phase.
            if (here.kind() == Kind.SIGNAL) {
                while (run.sinceLanding < PERIOD - 1) assertEquals(Result.MOVING, run.sample(from, true));
                assertTrue(run.green());
            }
            // Vanilla vertical gravity and drag, with a controlled horizontal line to the far edge.
            double y = from.y, vy = .42;
            int ticks = 0;
            do {
                y += vy;
                vy = (vy - .08) * .98;
                ticks++;
            } while (vy > 0 || y > to.y);
            assertTrue(here.toString(), to.subtract(from).horizontalDistance() / ticks <= .32);
            y = from.y;
            vy = .42;
            Result landing = null;
            for (int n = 1; n <= ticks; n++) {
                y += vy;
                vy = (vy - .08) * .98;
                var point = from.lerp(to, (double)n / ticks);
                position = new Vec3(point.x, n == ticks ? to.y : y, point.z);
                bodyClear(position, 1.8);
                Result result = run.sample(position, n == ticks);
                if (result != Result.MOVING) {
                    assertNull(landing);
                    landing = result;
                }
            }
            Result expected = i + 1 == FINISH ? Result.FINISHED : next.gate() ? Result.STAGE
                    : next.checkpoint() ? Result.SAVED : Result.LANDED;
            assertEquals("Jump " + i + " -> " + (i + 1), expected, landing);
            assertEquals(i + 1, run.pad);
            if (next.checkpoint() && i + 1 < FINISH) saved = i + 1;
            assertEquals(saved, run.checkpoint);
        }
        assertTrue(run.started);
        assertEquals(STAGES.size() - 1, run.stage);
    }

    @Test public void redStopsDeparturesAndTwoPlayersHaveIndependentClocks() {
        int index = COURSE.indexOf(COURSE.stream().filter(p -> p.kind() == Kind.SIGNAL).findFirst().orElseThrow());
        var early = waitingAt(index);
        var late = waitingAt(index);
        var pos = COURSE.get(index).center();
        for (int i = 0; i < FIRST_RED; i++) assertEquals(Result.MOVING, early.sample(pos, true));
        assertTrue(early.green());
        assertFalse(late.green());
        assertEquals(GREEN, early.signalTicks());
        assertEquals(Result.MOVING, early.sample(pos.add(0, .42, 0), false));
        assertEquals(Result.CLOSED, late.sample(pos.add(0, .42, 0), false));
    }

    @Test public void heatDeadlineTightensAndRetryKeepsTheLastRelay() {
        int checks = 0;
        for (int i = 1; i < FINISH; i++) {
            if (COURSE.get(i - 1).kind() != Kind.RELAY || COURSE.get(i).kind() != Kind.EMBER) continue;
            var run = waitingAt(i);
            run.stage = (int)COURSE.subList(0, i).stream().filter(Pad::gate).count() - 1;
            run.checkpoint = i - 1;
            Vec3 at = COURSE.get(i).center();
            int limit = run.stage == 4 ? 46 : 32;
            assertEquals(limit, run.emberTicks());
            for (int n = 1; n < limit; n++) assertEquals(Result.MOVING, run.sample(at, true));
            assertEquals(Result.BURNED, run.sample(at, true));
            assertEquals(COURSE.get(i - 1).center(), run.reset());
            assertEquals(i - 1, run.pad);
            assertEquals(0, run.sinceLanding);
            checks++;
        }
        assertEquals(2, checks);
    }

    @Test public void fallingAndTeleportingDoNotAdvanceTheCourse() {
        var run = waitingAt(0);
        assertEquals(Result.FELL, run.sample(COURSE.getFirst().center().add(0, -3, 0), false));
        assertEquals(0, run.checkpoint);
        assertEquals(Result.OUT_OF_RANGE, waitingAt(0).sample(COURSE.get(1).center(), true));
    }

    @Test public void migrationRequiresTheExactOldBlockAtTheRightHeightAndNoBlockEntity() {
        var col = new HubBuilder.Column(LOW, HIGH);
        new ParkourIslands(true).paint(43, -44, col);
        var lamp = Blocks.SEA_LANTERN.defaultBlockState();
        assertTrue(HubBuilder.matchesLegacy(lamp, col, 4));
        assertFalse(HubBuilder.matchesLegacy(lamp, col, 5));
        assertFalse(HubBuilder.matchesLegacy(lamp, null, 4));
        assertFalse(HubBuilder.matchesLegacy(Blocks.STONE.defaultBlockState(), col, 4));
        col.set(4, Blocks.CHEST);
        assertFalse(HubBuilder.matchesLegacy(Blocks.CHEST.defaultBlockState(), col, 4));
    }
}
