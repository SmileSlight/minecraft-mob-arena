package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Incremental server-thread builder. A room owns a non-persistent simulation ticket so unattended
 * lanes keep ticking. Completed terrain stays in the save for the next room using this slot.
 */
public final class MatchTerrain implements AutoCloseable {
    private static final int HALF = MatchMap.HALF;
    private static final int WIDTH = HALF * 2 + 1;
    private static final int COLUMNS = WIDTH * WIDTH;
    // At ticket radius R the outer two rings are full/block-ticking, the rest entity-ticking.
    private static final int RADIUS = (HALF + 15) / 16 + 2;
    private static final TicketType ARENA = new TicketType(TicketType.NO_TIMEOUT,
            TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE);
    private static final int PLACE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final long LOAD_LIMIT = TimeUnit.MINUTES.toNanos(3);
    private static final long WORK_BUDGET = TimeUnit.MILLISECONDS.toNanos(2);
    private static final int MAX_COLUMNS = 1024;
    private static final List<MatchTerrain> LEASES = new ArrayList<>();

    private final ServerLevel level;
    private final MatchMap map;
    private final ColumnPlan plan;
    private final ChunkPos anchor;
    private final BitSet missing = new BitSet(COLUMNS);
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final long started = System.nanoTime();
    private int scanned;
    private int painted;
    private int loading;
    private boolean leased;
    private boolean reusing;
    private String error = "";

    static void register() {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) ->
                !(level instanceof ServerLevel server) || !protectedAt(server, pos));
        // Empty buckets raycast from the use-item packet rather than a use-on-block interaction.
        UseItemCallback.EVENT.register((player, level, hand) ->
                level instanceof ServerLevel server && player.getItemInHand(hand).getItem() instanceof BucketItem
                        && protectedAt(server, player.blockPosition())
                        ? InteractionResult.FAIL : InteractionResult.PASS);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level instanceof ServerLevel server) {
                var item = player.getItemInHand(hand).getItem();
                if ((item instanceof AxeItem || item instanceof HoeItem || item instanceof ShovelItem)
                        && protectedAt(server, hit.getBlockPos())) return InteractionResult.FAIL;
                if (!(item instanceof BlockItem || item instanceof BucketItem || item instanceof SpawnEggItem
                        || item == Items.FLINT_AND_STEEL || item == Items.FIRE_CHARGE || item == Items.BONE_MEAL
                        || item == Items.END_CRYSTAL || item == Items.ARMOR_STAND)) return InteractionResult.PASS;
                BlockPos pos = hit.getBlockPos();
                if (protectedAt(server, pos) || protectedAt(server, pos.relative(hit.getDirection()))) {
                    return InteractionResult.FAIL;
                }
            }
            return InteractionResult.PASS;
        });
    }

    /** Only the reserved airspace is protected. The world below the elevated lane keeps simulating. */
    public static boolean protectedAt(ServerLevel world, BlockPos pos) {
        if (HubBuilder.protectedAt(world, pos)) return true;
        for (var terrain : LEASES) {
            if (terrain.level == world && pos.getY() >= terrain.map.groundY() + terrain.plan.min
                    && terrain.columnOwned(pos)) return true;
        }
        return false;
    }

    /** The position passed to tickPrecipitation has a random Y; only the heightmap knows its surface. */
    public static boolean protectsSurface(ServerLevel world, BlockPos pos) {
        if (HubBuilder.protectsSurface(world, pos)) return true;
        for (var terrain : LEASES) {
            if (terrain.level == world && terrain.columnOwned(pos)) {
                return world.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ())
                        > terrain.map.groundY() + terrain.plan.min;
            }
        }
        return false;
    }

    private boolean columnOwned(BlockPos pos) {
        return (reusing || scanned == COLUMNS) && Math.abs(pos.getX() - map.centerX()) <= HALF
                && Math.abs(pos.getZ() - map.centerZ()) <= HALF;
    }

    public MatchTerrain(ServerLevel level, MatchMap map) {
        this.level = level;
        this.map = map;
        plan = new ColumnPlan(map);
        anchor = new ChunkPos(map.centerX() >> 4, map.centerZ() >> 4);
        if (map.groundY() + BasinPalette.MAX > level.getMaxY()
                || map.groundY() + plan.min < level.getMinY()
                || !withinBorder(-HALF) || !withinBorder(HALF)) {
            error = "地图超出世界可建范围，请检查世界边界和建筑高度";
            return;
        }
        level.getChunkSource().addTicketWithRadius(ARENA, anchor, RADIUS);
        leased = true;
        LEASES.add(this);
    }

    private boolean withinBorder(int delta) {
        return level.getWorldBorder().isWithinBounds(
                new BlockPos(map.centerX() + delta, map.groundY(), map.centerZ() + delta));
    }

    public boolean ready() { return leased && painted == COLUMNS; }
    public String error() { return error; }
    public int progress() { return loading + 30 * scanned / COLUMNS + 50 * painted / COLUMNS; }

    public void tick() {
        if (!leased || ready()) return;
        if (loading < 20) {
            if (System.nanoTime() - started > LOAD_LIMIT) {
                fail("地图区块加载超时，请稍后重新创建房间");
                return;
            }
            if (!loaded()) return;
            // The first two corner columns are also present on every interrupted, resumable build.
            // Recognize them before scanning so weather cannot deposit snow on a returning room.
            reusing = builtCorner(0) && builtCorner(1);
        }
        // The 20 Hz room coordinator can tick multiple builds in the same 60 Hz server frame.
        int builders = 0;
        for (var terrain : LEASES) if (terrain.loading == 20 && !terrain.ready()) builders++;
        long deadline = System.nanoTime() + WORK_BUDGET / Math.max(1, builders);
        for (int i = 0; i < MAX_COLUMNS && System.nanoTime() < deadline && !ready(); i++) {
            boolean writing = scanned == COLUMNS;
            int column = writing ? painted : scanned;
            int x = map.centerX() + column % WIDTH - HALF;
            int z = map.centerZ() + column / WIDTH - HALF;
            if (!level.hasChunk(x >> 4, z >> 4)) {
                loading = 0;
                return;
            }
            // Validate all columns before placing even the first one. A high bridge or roof must not
            // turn into a ceiling over the arena just because it is above the planned blocks.
            int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            if (surface > map.groundY() + BasinPalette.MAX + 2) {
                fail("地图上方已有建筑或地形，已停止布图 " + x + ", " + z);
                return;
            }
            if (!writing && surface <= map.groundY() + plan.min) {
                // A blank bridge column needs no paint pass or artificial support.
                if (!map.singleLane() || plan.needsBlocks(x, z)) missing.set(column);
            } else if (!inspectColumn(x, z, column, surface, writing)) {
                return;
            }
            if (!writing) {
                scanned++;
                if (scanned < COLUMNS) continue;
            }
            int next = missing.nextSetBit(writing ? column + 1 : 0);
            painted = next < 0 ? COLUMNS : next;
        }
    }

    private boolean builtCorner(int offset) {
        int x = map.centerX() - HALF + offset, z = map.centerZ() - HALF;
        readColumn(x, z, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z));
        return plan.isMarker(x, z);
    }

    private void readColumn(int x, int z, int surface) {
        // WORLD_SURFACE is one above the highest non-air block. Reuse the buffer without
        // querying every air cell between a low cliff ledge and the top of the map.
        int stop = Math.clamp(surface - map.groundY(), plan.min, BasinPalette.MAX + 1);
        for (int dy = plan.min; dy < stop; dy++) {
            plan.observed[dy - BasinPalette.MIN] = level.getBlockState(cursor.set(x, map.groundY() + dy, z));
        }
        Arrays.fill(plan.observed, stop - BasinPalette.MIN, plan.observed.length, Blocks.AIR.defaultBlockState());
        plan.above = surface > map.groundY() + BasinPalette.MAX + 1
                ? level.getBlockState(cursor.set(x, map.groundY() + BasinPalette.MAX + 1, z)) : null;
    }

    private boolean inspectColumn(int x, int z, int column, int surface, boolean writing) {
        readColumn(x, z, surface);
        switch (plan.inspect(x, z, reusing)) {
            case CLEAN -> { return true; }
            case CONFLICT -> {
                fail("地图预留区已有其他方块，已停止布图 "
                        + cursor.set(x, map.groundY() + plan.conflictHeight, z).toShortString());
                return false;
            }
            case PAINT -> { }
        }
        if (!writing) {
            missing.set(column);
            return true;
        }
        for (int dy = plan.min; dy <= BasinPalette.MAX + (plan.above == null ? 0 : 1); dy++) {
            cursor.set(x, map.groundY() + dy, z);
            BlockState current = dy > BasinPalette.MAX ? plan.above : plan.observed[dy - BasinPalette.MIN];
            BlockState planned = dy > BasinPalette.MAX ? null : plan.target.at(dy);
            if (current == planned || planned == null && current.isAir()) continue;
            if (!level.setBlock(cursor.immutable(), planned == null ? Blocks.AIR.defaultBlockState() : planned, PLACE)) {
                fail("地图地形无法放置 " + cursor.toShortString());
                return false;
            }
        }
        return true;
    }

    /**
     * Rooms can be interrupted between columns. Accept a whole column from a previous
     * layout after checking both markers, never a mixture of blocks from different layouts.
     * Read the world again on the paint pass. All painters reuse their own scratch space.
     */
    static final class ColumnPlan {
        enum Action { CLEAN, PAINT, CONFLICT }
        final BlockState[] observed = new BlockState[BasinPalette.MAX - BasinPalette.MIN + 1];
        final BasinPalette target;
        private final List<BasinPalette> previous;
        final int min;
        BlockState above;
        int conflictHeight;

        ColumnPlan(MatchMap map) {
            target = new BasinPalette(map);
            // The older square arenas only reserved two blocks below the walking plane.
            // Extending that reservation to the bridge depth could overwrite a player's roof.
            min = BasinPalette.min(map);
            previous = switch (map.layoutVersion()) {
                case 7 -> List.of(BasinPalette.heightField(map));
                case 8 -> List.of(BasinPalette.heightField(map), new BasinPalette(map.basinLayout()),
                        new BasinPalette(map.alpha4Layout()), new BasinPalette(map.alpha3Layout()));
                case 5 -> List.of(new BasinPalette(map.alpha4Layout()), new BasinPalette(map.alpha3Layout()));
                default -> List.of(); // The bridge has its own slots and never claims old basins.
            };
        }

        boolean needsBlocks(int x, int z) {
            target.prepare(x, z);
            for (int dy = min; dy <= BasinPalette.MAX; dy++) if (target.at(dy) != null) return true;
            return false;
        }

        // Both corner columns are explicit patterns, including on the bridge where neighbouring
        // columns may be entirely empty. Air alone must never grant ownership of a map slot.
        boolean isMarker(int x, int z) {
            return needsBlocks(x, z) && matches(target, x, z);
        }

        Action inspect(int x, int z, boolean marked) {
            target.prepare(x, z);
            if (above != null && !(marked && snowOnPeak(target))) {
                conflictHeight = BasinPalette.MAX + 1;
                return Action.CONFLICT;
            }
            boolean changed = above != null;
            int occupied = Integer.MIN_VALUE;
            for (int dy = min; dy <= BasinPalette.MAX; dy++) {
                BlockState current = observed[dy - BasinPalette.MIN];
                BlockState planned = target.at(dy);
                if (!marked && !current.isAir()) occupied = dy;
                if (current == planned || planned == null && current.isAir()) continue;
                changed = true;
                if (current.isAir() || marked && weathered(target, current, dy)) continue;
                if (marked) {
                    for (var source : previous) if (matches(source, x, z)) return Action.PAINT;
                }
                conflictHeight = dy;
                return Action.CONFLICT;
            }
            // A matching block in an otherwise unfinished, unmarked column may be part of
            // a player's structure. Only a known map can be repaired around existing blocks.
            if (changed && occupied != Integer.MIN_VALUE) {
                conflictHeight = occupied;
                return Action.CONFLICT;
            }
            return changed ? Action.PAINT : Action.CLEAN;
        }

        private boolean matches(BasinPalette source, int x, int z) {
            source.prepare(x, z);
            if (above != null && !snowOnPeak(source)) return false;
            for (int dy = min; dy <= BasinPalette.MAX; dy++) {
                BlockState current = observed[dy - BasinPalette.MIN];
                BlockState expected = source.at(dy);
                if (current == expected || expected == null && current.isAir()) continue;
                if (!weathered(source, current, dy)) return false;
            }
            return true;
        }

        private boolean snowOnPeak(BasinPalette source) {
            return above.is(Blocks.SNOW) && source.at(BasinPalette.MAX) != null
                    && observed[observed.length - 1] == source.at(BasinPalette.MAX);
        }

        // Accept only naturally mutable properties. A snow layer can't replace a planned wall.
        private static boolean weathered(BasinPalette source, BlockState current, int dy) {
            BlockState planned = source.at(dy);
            if (planned == null)
                return dy > BasinPalette.MIN && current.is(Blocks.SNOW) && source.at(dy - 1) != null;
            if (dy == -1 && planned.is(Blocks.GRASS_BLOCK) && current.is(Blocks.DIRT)) return true;
            if (planned.getBlock() != current.getBlock()) return false;
            if (planned.hasProperty(BlockStateProperties.SNOWY))
                return current.setValue(BlockStateProperties.SNOWY, false) == planned;
            return planned.hasProperty(BlockStateProperties.DISTANCE)
                    && current.setValue(BlockStateProperties.DISTANCE, planned.getValue(BlockStateProperties.DISTANCE)) == planned;
        }
    }

    /** Poll only. A synchronous getChunk here would block the game thread on new world generation. */
    private boolean loaded() {
        int minX = (map.centerX() - HALF) >> 4, maxX = (map.centerX() + HALF) >> 4;
        int minZ = (map.centerZ() - HALF) >> 4, maxZ = (map.centerZ() + HALF) >> 4;
        int total = (maxX - minX + 1) * (maxZ - minZ + 1);
        int count = 0;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (level.getChunkSource().getChunkNow(x, z) != null) count++;
            }
        }
        loading = 20 * count / total;
        return count == total;
    }

    private void fail(String message) {
        error = message;
        close();
    }

    @Override public void close() {
        if (leased) {
            LEASES.remove(this);
            level.getChunkSource().removeTicketWithRadius(ARENA, anchor, RADIUS);
            leased = false;
        }
    }
}
