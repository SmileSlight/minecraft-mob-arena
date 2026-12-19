package dev.mobarena.fullmod.server;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.*;

/** Generate the real courts in memory, including the underside of the suspended decks. */
public class HubLandingTest {
    @BeforeClass public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final class Court implements CollisionGetter {
        final Vec3 spawn;
        final HubBuilder.Painter paint;
        final Map<BlockPos, BlockState> edits = new HashMap<>();
        final WorldBorder border = new WorldBorder();

        Court(Vec3 spawn, HubBuilder.Painter paint) {
            this.spawn = spawn;
            this.paint = paint;
        }

        @Override public int getHeight() { return 384; }
        @Override public int getMinY() { return -64; }
        @Override public WorldBorder getWorldBorder() { return border; }
        @Override public BlockGetter getChunkForCollisions(int x, int z) { return this; }
        @Override public List<VoxelShape> getEntityCollisions(Entity e, AABB area) { return List.of(); }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }

        @Override public BlockState getBlockState(BlockPos pos) {
            if (edits.containsKey(pos)) return edits.get(pos);
            var local = pos.subtract(BlockPos.containing(spawn));
            var col = new HubBuilder.Column(-18, 77);
            paint.paint(local.getX(), local.getZ(), col);
            var state = col.at(local.getY());
            return state == null ? Blocks.AIR.defaultBlockState() : state;
        }

        boolean clear(Vec3 feet) {
            var box = EntityType.PLAYER.getDimensions().makeBoundingBox(feet).expandTowards(0, .0625, 0);
            return HubLanding.clear(this, feet, box);
        }

        void replace(int dy, Block block) {
            edits.put(BlockPos.containing(spawn).above(dy), block.defaultBlockState());
        }

        Vec3 find(Vec3 previous) { return HubLanding.find(spawn, previous, this::clear); }

        boolean stuck(Vec3 position, boolean flying) {
            var body = EntityType.PLAYER.getDimensions().makeBoundingBox(position);
            return HubLanding.stuck(this, null, body, spawn.y, flying);
        }
    }

    private final Court hub = new Court(HubTerrain.spawn(), CrownCourt::paint);

    @Test public void bothSpawnsAndTheirEntireFallbackDeckSupportStandingPlayers() {
        for (var court : List.of(hub, new Court(HubTraining.spawn(), TrainingCourt::paint))) {
            assertEquals(court.spawn, court.find(null));
            for (int x = -4; x <= 4; ++x) for (int z = -4; z <= 4; ++z)
                assertTrue(court.clear(court.spawn.add(x, 0, z)));
        }
    }

    @Test public void holesHazardsAndObstructionsUseAnAdjacentTileAtDeckHeight() {
        for (var block : List.of(Blocks.AIR, Blocks.QUARTZ_SLAB, Blocks.WATER, Blocks.MAGMA_BLOCK)) {
            hub.replace(-1, block);
            assertEquals(1, hub.spawn.distanceToSqr(hub.find(null)), 0);
        }
        hub.replace(-1, Blocks.GOLD_BLOCK);
        hub.replace(0, Blocks.STONE);
        assertEquals(1, hub.spawn.distanceToSqr(hub.find(null)), 0);
        hub.replace(0, Blocks.AIR);
        hub.replace(1, Blocks.STONE);
        assertEquals(1, hub.spawn.distanceToSqr(hub.find(null)), 0);
    }

    @Test public void neverUseAnUndergroundSupportOrTheRoofWhenEveryTileIsBlocked() {
        for (int x = -4; x <= 4; ++x) for (int z = -4; z <= 4; ++z)
            hub.edits.put(BlockPos.containing(hub.spawn.add(x, 1, z)), Blocks.STONE.defaultBlockState());
        assertNull(hub.find(null));
        assertNull(hub.find(hub.spawn));
    }

    @Test public void matchRestoreRetainsValidFeetAndRepairsBuriedOrAirbornePositions() {
        Vec3 previous = hub.spawn.add(2.24, 0, -4.3);
        assertEquals(previous, hub.find(previous));
        assertEquals(previous, hub.find(previous.add(0, -7, 0)));
        assertEquals(previous, hub.find(previous.add(0, .7, 0)));
        assertEquals(hub.spawn, hub.find(previous.add(0, 11, 0)));
        assertEquals(hub.spawn, hub.find(new Vec3(.5, -60, .5)));
    }

    @Test public void everyGateAndSpringboardReturnsToNearbyOpenPavement() {
        for (String key : List.of("battle", "training", "parkour", "social", "shop")) {
            Vec3 gate = HubTerrain.gate(key), found = hub.find(gate);
            assertFalse(HubGates.atGate(found));
            assertTrue(key, found.distanceToSqr(gate) <= 16);
        }
        for (var pad : HubLaunchPads.PADS) {
            Vec3 found = hub.find(pad.base());
            assertFalse(pad.covers(found, .3));
            assertTrue(pad.destination(), found.distanceToSqr(pad.base()) <= 16);
        }
    }

    @Test public void rescueCatchesOldBlindSpotAndKeepsFountainsAndCreativeFlight() {
        for (int dy = -9; dy < 0; dy++) assertTrue(hub.stuck(hub.spawn.add(0, dy, 0), false));
        assertTrue(hub.stuck(hub.spawn.add(0, -.05, 0), false));
        assertFalse(hub.stuck(hub.spawn, false));
        assertFalse(hub.stuck(hub.spawn.add(3, -1, 14), false)); // submerged feet in the fountain
        assertFalse(hub.stuck(hub.spawn.add(3, -6, 3), true));
        assertTrue(hub.stuck(hub.spawn.add(3, -10, 3), true));
        assertFalse(hub.stuck(hub.spawn.add(0, 1.5, 0), false));
    }

    @Test public void nativeCollisionDetectsBurialEvenWhenFeetAreAboveTheMainFloor() {
        assertTrue(hub.stuck(HubTerrain.gate("battle").add(0, -.5, 0), false));
        assertFalse(hub.stuck(HubTerrain.gate("battle"), false));
        hub.replace(1, Blocks.GLASS);
        assertTrue(hub.stuck(hub.spawn, true));
    }
}
