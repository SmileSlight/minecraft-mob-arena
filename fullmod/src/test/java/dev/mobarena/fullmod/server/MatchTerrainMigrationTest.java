package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.server.MatchTerrain.ColumnPlan;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.BeforeClass;
import org.junit.Test;

import static dev.mobarena.fullmod.server.MatchTerrain.ColumnPlan.Action.*;
import static org.junit.Assert.*;

/** Exercise the production migration guard against generated columns without opening a save. */
public class MatchTerrainMigrationTest {
    private final MatchMap map = new MatchMap(8192 + 512, 276, 8192);
    private final ColumnPlan plan = new ColumnPlan(map);

    @BeforeClass public static void bootstrapBlocks() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private void load(BasinPalette source, int x, int z) {
        source.prepare(x, z);
        for (int y = BasinPalette.MIN; y <= BasinPalette.MAX; y++) {
            var block = source.at(y);
            plan.observed[y - BasinPalette.MIN] = block == null ? Blocks.AIR.defaultBlockState() : block;
        }
    }

    @Test public void bothOlderMapsAndInterruptedUpgradesCanResumeColumnByColumn() {
        var current = new BasinPalette(map);
        int cornerX = map.centerX() - MatchMap.HALF, cornerZ = map.centerZ() - MatchMap.HALF;
        for (var layout : new MatchMap[]{map.alpha3Layout(), map.alpha4Layout()}) {
            var old = new BasinPalette(layout);
            int changed = 0, unchanged = 0;
            for (int x = cornerX; x <= map.centerX() + MatchMap.HALF; x++) {
                for (int z = cornerZ; z <= map.centerZ() + MatchMap.HALF; z++) {
                    load(old, x, z);
                    var result = plan.inspect(x, z, true);
                    assertNotEquals(CONFLICT, result);
                    if (z == cornerZ && x <= cornerX + 1) assertEquals(CLEAN, result);
                    if (result == CLEAN) {
                        unchanged++;
                    } else {
                        changed++;
                        load(current, x, z);
                        assertEquals(CLEAN, plan.inspect(x, z, true));
                    }
                }
            }
            assertTrue(changed > 0 && unchanged > 0);
        }
    }

    @Test public void onlyWholeMarkedLegacyColumnsPermitReplacement() {
        int x = map.centerX() - 73, z = map.centerZ() - 32;
        load(new BasinPalette(map.alpha4Layout()), x, z);
        assertTrue(plan.observed[-1 - BasinPalette.MIN].is(Blocks.MOSS_BLOCK));
        // A foreign block above the old pond must stop migration even if the floor matches.
        plan.observed[3 - BasinPalette.MIN] = Blocks.CHEST.defaultBlockState();
        assertEquals(CONFLICT, plan.inspect(x, z, true));
        // The same materials elsewhere in the map do not authorize replacing a hand-built column.
        plan.observed[3 - BasinPalette.MIN] = Blocks.TUFF.defaultBlockState();
        assertEquals(CONFLICT, plan.inspect(x, z, true));
        x = map.centerX() - 49;
        z = map.centerZ() - 49;
        load(new BasinPalette(map.alpha3Layout()), x, z);
        assertTrue(plan.observed[-1 - BasinPalette.MIN].is(Blocks.AMETHYST_BLOCK));
        assertEquals(CONFLICT, plan.inspect(x, z, false));
        assertEquals(PAINT, plan.inspect(x, z, true));
        // Re-inspecting just before painting catches an edit made after preflight.
        plan.observed[-1 - BasinPalette.MIN] = Blocks.GOLD_BLOCK.defaultBlockState();
        assertEquals(CONFLICT, plan.inspect(x, z, true));
    }

    @Test public void allowSurfaceWeatherButNeverRemoveManmadeWaterOrReplaceWallsWithSnow() {
        int x = map.centerX(), z = map.centerZ();
        var current = new BasinPalette(map);
        load(current, x, z);
        plan.observed[-BasinPalette.MIN] = Blocks.SNOW.defaultBlockState();
        assertEquals(PAINT, plan.inspect(x, z, true));
        assertEquals(CONFLICT, plan.inspect(x, z, false));
        plan.observed[-BasinPalette.MIN] = Blocks.WATER.defaultBlockState();
        assertEquals(CONFLICT, plan.inspect(x, z, true));
        x -= MatchMap.HALF;
        load(current, x, z);
        plan.observed[-BasinPalette.MIN] = Blocks.SNOW.defaultBlockState();
        assertEquals(CONFLICT, plan.inspect(x, z, true));
    }

    @Test public void bothShopsAndFountainsAndThePhysicalWallsFollowTheNavigationGrid() {
        var current = new BasinPalette(map);
        for (int side = 0; side < 2; side++) {
            var spawn = map.fountain(side);
            current.prepare((int) spawn.x, (int) spawn.z);
            assertTrue(current.at(-1).is(side == 0 ? Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.RED_STAINED_GLASS));
            var shop = map.shop(side);
            current.prepare((int) shop.x, (int) shop.z);
            assertTrue(current.at(-1).is(Blocks.DARK_OAK_PLANKS));
        }
        for (int dx = -MatchMap.HALF; dx <= MatchMap.HALF; dx++) {
            for (int dz = -MatchMap.HALF; dz <= MatchMap.HALF; dz++) {
                int x = map.centerX() + dx, z = map.centerZ() + dz;
                current.prepare(x, z);
                assertTrue(solid(current.at(-1)));
                boolean blocked = solid(current.at(0)) || solid(current.at(1));
                if (blocked != map.wall(x, z)) fail("Unexpected collision at " + dx + ", " + dz);
            }
        }
    }

    private static boolean solid(BlockState state) {
        return state != null && !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }
}
