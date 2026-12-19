package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.server.MatchTerrain.ColumnPlan;
import java.util.Arrays;
import java.util.BitSet;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.BeforeClass;
import org.junit.Test;

import static dev.mobarena.fullmod.server.MatchTerrain.ColumnPlan.Action.*;
import static org.junit.Assert.*;

/** Safe replacement of the old rift slots and isolated, sparse bridge slots. No world is opened. */
public class ImportedTerrainMigrationTest {
    private static final int HALF = MatchMap.HALF;

    @BeforeClass public static void bootstrapBlocks() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static void load(ColumnPlan plan, BasinPalette source, int x, int z) {
        source.prepare(x, z);
        plan.above = null;
        for (int y = BasinPalette.MIN; y <= BasinPalette.MAX; y++) {
            var state = source.at(y);
            plan.observed[y - BasinPalette.MIN] = state == null ? Blocks.AIR.defaultBlockState() : state;
        }
    }

    @Test public void allThreePreviousRiftsUpgradeWithoutTouchingTheWorldBelowThem() {
        var map = new MatchMap(8192 + 3 * 512, 276, 8192, "rift");
        var plan = new ColumnPlan(map);
        var current = new BasinPalette(map);
        assertEquals(-2, plan.min);
        for (var source : new MatchMap[] {map.alpha3Layout(), map.alpha4Layout(), map.basinLayout()}) {
            var old = new BasinPalette(source);
            int changed = 0;
            for (int z = map.centerZ() - HALF; z <= map.centerZ() + HALF; z++) {
                for (int x = map.centerX() - HALF; x <= map.centerX() + HALF; x++) {
                    load(plan, old, x, z);
                    // An unrelated roof below the original footprint is not bridge scenery.
                    plan.observed[-3 - BasinPalette.MIN] = Blocks.CHEST.defaultBlockState();
                    if (z == map.centerZ() - HALF && x < map.centerX() - HALF + 2)
                        assertTrue(plan.isMarker(x, z));
                    var action = plan.inspect(x, z, true);
                    if (action == CONFLICT) fail("Cannot migrate layout " + source.layoutVersion() + " at " + x + ", " + z);
                    if (action == PAINT) {
                        changed++;
                        load(plan, current, x, z);
                        assertEquals(CLEAN, plan.inspect(x, z, true));
                    }
                }
            }
            assertTrue(changed > 0);
        }
    }

    @Test public void aForeignBlockInTheMigrationOrBetweenPassesStopsThePaint() {
        var map = new MatchMap(8192, 276, 8192, "rift");
        var plan = new ColumnPlan(map);
        var source = new BasinPalette(map.basinLayout());
        int z = map.centerZ();
        for (int x = map.centerX() - HALF; x <= map.centerX() + HALF; x++) {
            load(plan, source, x, z);
            if (plan.inspect(x, z, false) != CONFLICT) continue;
            assertEquals(PAINT, plan.inspect(x, z, true));
            plan.observed[BasinPalette.MAX - BasinPalette.MIN] = Blocks.CHEST.defaultBlockState();
            assertEquals(CONFLICT, plan.inspect(x, z, true));
            load(plan, source, x, z);
            plan.above = Blocks.STONE.defaultBlockState();
            assertEquals(CONFLICT, plan.inspect(x, z, true));
            assertEquals(BasinPalette.MAX + 1, plan.conflictHeight);
            return;
        }
        fail("No old terrain at the centre crossed the rift migration guard");
    }

    @Test public void bridgeMarkersRequireBlocksAndProtectTheLowerCliffFromForeignEdits() {
        var map = new MatchMap(8192, 276, 8704, "abyss");
        var plan = new ColumnPlan(map);
        var bridge = new BasinPalette(map);
        int z = map.centerZ() - HALF;
        assertEquals(BasinPalette.MIN, plan.min);
        for (int x = map.centerX() - HALF; x < map.centerX() - HALF + 2; x++) {
            Arrays.fill(plan.observed, Blocks.AIR.defaultBlockState());
            assertFalse(plan.isMarker(x, z));
            assertTrue(plan.needsBlocks(x, z));
            load(plan, bridge, x, z);
            assertTrue(plan.isMarker(x, z));
            assertEquals(CLEAN, plan.inspect(x, z, true));
            plan.observed[1] = Blocks.AIR.defaultBlockState();
            assertFalse(plan.isMarker(x, z));
            assertEquals(CONFLICT, plan.inspect(x, z, false));
            assertEquals(PAINT, plan.inspect(x, z, true));
            load(plan, bridge, x, z);
            plan.observed[2] = Blocks.SNOW.defaultBlockState();
            assertTrue(plan.isMarker(x, z));
            assertEquals(PAINT, plan.inspect(x, z, true));
            assertEquals(CONFLICT, plan.inspect(x, z, false));
            plan.observed[2] = Blocks.CHEST.defaultBlockState();
            assertFalse(plan.isMarker(x, z));
            assertEquals(CONFLICT, plan.inspect(x, z, true));
            // Even a fully recognised old rift never authorizes replacement in a bridge slot.
            load(plan, new BasinPalette(map.basinLayout()), x, z);
            assertEquals(CONFLICT, plan.inspect(x, z, true));
        }
    }

    @Test public void bridgeReusesFinishedColumnsAtBothDeckAndCliffHeights() {
        var map = new MatchMap(8192 + 512, 276, 8704, "abyss");
        var plan = new ColumnPlan(map);
        var bridge = new BasinPalette(map);
        int sunken = 0, solid = 0;
        for (int z = map.centerZ() - HALF; z <= map.centerZ() + HALF; z++) {
            for (int x = map.centerX() - HALF; x <= map.centerX() + HALF; x++) {
                Arrays.fill(plan.observed, Blocks.AIR.defaultBlockState());
                boolean needed = plan.needsBlocks(x, z);
                if (needed) solid++;
                assertEquals(needed ? PAINT : CLEAN, plan.inspect(x, z, false));
                load(plan, bridge, x, z);
                if (needed && bridge.at(-1) == null) sunken++;
                assertEquals(CLEAN, plan.inspect(x, z, true));
            }
        }
        assertTrue(solid > sunken);
        assertTrue(sunken > 0);
    }

    @Test public void riftSaveRecognitionKeepsTheReleasedV6GridIndependentOfTheLiveLayout() {
        var current = new MatchMap(8192, 276, 8192, "rift");
        var old = current.riftV6Layout();
        assertEquals(8, current.layoutVersion());
        assertEquals(7, new MatchMap(8192, 276, 8704, "abyss").layoutVersion());
        assertEquals(6, old.layoutVersion());
        assertNotSame(current.voxels(), old.voxels());
        assertEquals(old.at(-96, 104), old.shop(0));
        assertEquals(old.at(-94, -44), old.tower(0, 0, 0));
        int brush = 0, walls = 0;
        for (int z = -HALF; z <= HALF; z++) for (int x = -HALF; x <= HALF; x++) {
            var point = old.at(x, z);
            if (old.brush(point)) brush++;
            if (old.wall(point)) walls++;
        }
        assertEquals(1178, brush);
        assertEquals(14923, walls);
    }

    @Test public void priorHeightFieldsCanBeReplacedOneCompleteColumnAtATime() {
        for (String key : new String[] {"rift", "abyss"}) {
            var map = new MatchMap(8192 + 512, 276, "rift".equals(key) ? 8192 : 8704, key);
            var plan = new ColumnPlan(map);
            var previous = map.singleLane() ? BasinPalette.heightField(map) : new BasinPalette(map.riftV6Layout());
            var current = new BasinPalette(map);
            int changed = 0;
            for (int z = map.centerZ() - HALF; z <= map.centerZ() + HALF; z++) {
                for (int x = map.centerX() - HALF; x <= map.centerX() + HALF; x++) {
                    load(plan, previous, x, z);
                    var action = plan.inspect(x, z, true);
                    if (action == CONFLICT) fail("Cannot migrate old " + key + " at " + x + ", " + z);
                    if (action == CLEAN) continue;
                    if (changed++ == 0) {
                        assertEquals(CONFLICT, plan.inspect(x, z, false));
                        // Never remove a foreign block added after initial survey.
                        plan.observed[-BasinPalette.MIN] = Blocks.CHEST.defaultBlockState();
                        assertEquals(CONFLICT, plan.inspect(x, z, true));
                    }
                    load(plan, current, x, z);
                    assertEquals(CLEAN, plan.inspect(x, z, true));
                }
            }
            assertTrue("Expected changed terrain for " + key, changed > 0);
        }
    }

    @Test public void bothVolumesKeepTheWalkableFloorAndClearanceOfTheNavigationGrid() {
        for (String key : new String[] {"rift", "abyss"}) {
            var map = new MatchMap(8192, 276, "rift".equals(key) ? 8192 : 8704, key);
            var palette = new BasinPalette(map);
            for (int z = -HALF; z <= HALF; z++) {
                for (int x = -HALF; x <= HALF; x++) {
                    var pos = map.at(x, z);
                    palette.prepare(map.centerX() + x, map.centerZ() + z);
                    if (map.inside(pos) && map.wall(pos)) {
                        if (!collides(palette.at(0)) && !collides(palette.at(1)))
                            fail("Missing collision in " + key + " at " + x + ", " + z);
                    } else if (map.inside(pos)) {
                        if (!collides(palette.at(-1)) || collides(palette.at(0)) || collides(palette.at(1)))
                            fail("Blocked walkable cell in " + key + " at " + x + ", " + z);
                        if (map.brush(pos)) assertTrue(palette.at(-1).is(Blocks.MOSS_BLOCK));
                    }
                    for (int y = BasinPalette.min(map); y <= BasinPalette.MAX; y++) {
                        var state = palette.at(y);
                        if (state != null && state.hasProperty(BlockStateProperties.PERSISTENT))
                            assertTrue(state.getValue(BlockStateProperties.PERSISTENT));
                    }
                }
            }
        }
    }

    private static boolean collides(BlockState state) {
        return state != null && !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    /** Check the final painter, since a replaced marker or shop can sever an otherwise valid branch. */
    @Test public void everyStructureConnectsByBlockFacesToTheDeckOrDeepCliffs() {
        // An air border on all six faces keeps the neighbour walk from wrapping across a row.
        int width = HALF * 2 + 3, height = BasinPalette.MAX - BasinPalette.MIN + 3;
        int row = width * height;
        int[] steps = {-row, row, -height, height, -1, 1};
        for (String key : new String[] {"rift", "abyss"}) {
            var map = new MatchMap(8192, 276, "rift".equals(key) ? 8192 : 8704, key);
            var palette = new BasinPalette(map);
            var remaining = new BitSet(width * row);
            for (int z = -HALF; z <= HALF; z++) {
                for (int x = -HALF; x <= HALF; x++) {
                    palette.prepare(map.centerX() + x, map.centerZ() + z);
                    int base = (z + HALF + 1) * row + (x + HALF + 1) * height + 1;
                    for (int y = BasinPalette.min(map); y <= BasinPalette.MAX; y++)
                        if (palette.at(y) != null) remaining.set(base + y - BasinPalette.MIN);
                }
            }
            int[] queue = new int[remaining.cardinality()];
            int deck = (HALF + 1) * (row + height) - BasinPalette.MIN;
            assertTrue(remaining.get(deck));
            int count = 0;
            if (!map.singleLane()) {
                remaining.clear(deck);
                queue[count++] = deck;
            } else {
                // The two deep cliffs and the ownership marker are separate from the main bridge.
                for (int i = 1; i < width * row; i += height) if (remaining.get(i)) {
                    remaining.clear(i);
                    queue[count++] = i;
                }
            }
            for (int i = 0; i < count; i++) for (int step : steps) {
                int next = queue[i] + step;
                if (!remaining.get(next)) continue;
                remaining.clear(next);
                queue[count++] = next;
            }
            int i = remaining.nextSetBit(0);
            if (i >= 0) fail("Floating " + key + " block at " + (i / height % width - HALF - 1)
                    + ", " + (i % height + BasinPalette.MIN - 1) + ", " + (i / row - HALF - 1));
        }
    }
}
