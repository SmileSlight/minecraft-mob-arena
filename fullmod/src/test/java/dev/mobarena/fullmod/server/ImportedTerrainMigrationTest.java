package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.server.MatchTerrain.ColumnPlan;
import java.util.Arrays;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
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
}
