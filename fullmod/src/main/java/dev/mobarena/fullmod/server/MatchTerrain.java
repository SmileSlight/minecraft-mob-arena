package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import java.util.ArrayList;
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
 * lanes keep ticking. A completed basin stays in the save for the next room using this slot.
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
    private static final int MAX_COLUMNS = 512;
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
            if (terrain.level == world && pos.getY() >= terrain.map.groundY() + BasinPalette.MIN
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
                        >= terrain.map.groundY();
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
                || map.groundY() + BasinPalette.MIN < level.getMinY()
                || !withinBorder(-HALF) || !withinBorder(HALF)) {
            error = "峡谷超出世界可建范围，请检查世界边界和建筑高度";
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
                fail("峡谷区块加载超时，请稍后重新创建房间");
                return;
            }
            if (!loaded()) return;
            // The first two corner columns are also present on every interrupted, resumable build.
            // Recognize them before scanning so weather cannot deposit snow on a returning room.
            reusing = builtCorner(0) && builtCorner(1);
        }
        // The 20 Hz room coordinator can tick multiple builds in the same 60 Hz server frame.
        int builders = 0;
        for (var terrain : LEASES) if (!terrain.ready()) builders++;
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
            if (surface > map.groundY() + BasinPalette.MAX + 1) {
                fail("峡谷上方已有建筑或地形，已停止布图 " + x + ", " + z);
                return;
            }
            if (!writing && surface <= map.groundY() + BasinPalette.MIN) {
                missing.set(column);
            } else if (!inspectColumn(x, z, column, writing)) {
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
        plan.target.prepare(x, z);
        for (int dy = -1; dy <= 2; dy++) {
            if (level.getBlockState(cursor.set(x, map.groundY() + dy, z)) != plan.target.at(dy)) return false;
        }
        return true;
    }

    private boolean inspectColumn(int x, int z, int column, boolean writing) {
        for (int dy = BasinPalette.MIN; dy <= BasinPalette.MAX; dy++) {
            plan.observed[dy - BasinPalette.MIN] = level.getBlockState(cursor.set(x, map.groundY() + dy, z));
        }
        switch (plan.inspect(x, z, reusing)) {
            case CLEAN -> { return true; }
            case CONFLICT -> {
                fail("峡谷预留区已有其他方块，已停止布图 "
                        + cursor.set(x, map.groundY() + plan.conflictHeight, z).toShortString());
                return false;
            }
            case PAINT -> { }
        }
        if (!writing) {
            missing.set(column);
            return true;
        }
        for (int dy = BasinPalette.MIN; dy <= BasinPalette.MAX; dy++) {
            cursor.set(x, map.groundY() + dy, z);
            BlockState current = plan.observed[dy - BasinPalette.MIN];
            BlockState planned = plan.target.at(dy);
            if (current == planned || planned == null && current.isAir()) continue;
            if (!level.setBlock(cursor.immutable(), planned == null ? Blocks.AIR.defaultBlockState() : planned, PLACE)) {
                fail("峡谷地形无法放置 " + cursor.toShortString());
                return false;
            }
        }
        return true;
    }

    /**
     * Rooms can be interrupted between columns. Accept a whole column from either previous
     * layout after checking both markers, never a mixture of blocks from different layouts.
     * Read the world again on the paint pass. All three painters reuse their own scratch space.
     */
    static final class ColumnPlan {
        enum Action { CLEAN, PAINT, CONFLICT }
        final BlockState[] observed = new BlockState[BasinPalette.MAX - BasinPalette.MIN + 1];
        final BasinPalette target;
        private final BasinPalette alpha4, alpha3;
        int conflictHeight;

        ColumnPlan(MatchMap map) {
            target = new BasinPalette(map);
            alpha4 = new BasinPalette(map.alpha4Layout());
            alpha3 = new BasinPalette(map.alpha3Layout());
        }

        Action inspect(int x, int z, boolean marked) {
            target.prepare(x, z);
            boolean changed = false;
            for (int dy = BasinPalette.MIN; dy <= BasinPalette.MAX; dy++) {
                BlockState current = observed[dy - BasinPalette.MIN];
                BlockState planned = target.at(dy);
                if (current == planned || planned == null && current.isAir()) continue;
                changed = true;
                if (current.isAir() || marked && weathered(target, current, dy)) continue;
                if (marked && (matches(alpha4, x, z) || matches(alpha3, x, z))) return Action.PAINT;
                conflictHeight = dy;
                return Action.CONFLICT;
            }
            return changed ? Action.PAINT : Action.CLEAN;
        }

        private boolean matches(BasinPalette source, int x, int z) {
            source.prepare(x, z);
            for (int dy = BasinPalette.MIN; dy <= BasinPalette.MAX; dy++) {
                BlockState current = observed[dy - BasinPalette.MIN];
                BlockState expected = source.at(dy);
                if (current == expected || expected == null && current.isAir()) continue;
                if (!weathered(source, current, dy)) return false;
            }
            return true;
        }

        // Accept only naturally mutable properties. A snow layer can't replace a planned wall.
        private static boolean weathered(BasinPalette source, BlockState current, int dy) {
            BlockState planned = source.at(dy);
            if (planned == null)
                return dy >= 0 && current.is(Blocks.SNOW) && source.at(dy - 1) != null;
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
