package dev.mobarena.fullmod.server;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.TimeUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Airspace lease shared by the three permanent hub landmarks. Read-only survey first, then
 * complete missing columns. The loading ticket is temporary, protection lasts until close().
 */
final class HubBuilder implements AutoCloseable {
    @FunctionalInterface interface Painter {
        void paint(int dx, int dz, Column col);
    }

    static final class Column {
        private final BlockState[] blocks;
        private final int minDy;
        private int bottom, top;

        Column(int minDy, int maxDy) {
            this.minDy = minDy;
            blocks = new BlockState[maxDy - minDy + 1];
            reset();
        }

        void reset() {
            Arrays.fill(blocks, null);
            bottom = minDy + blocks.length;
            top = minDy - 1;
        }

        BlockState at(int dy) { return blocks[dy - minDy]; }
        void set(int dy, Block block) { set(dy, block.defaultBlockState()); }
        void set(int dy, BlockState state) {
            blocks[dy - minDy] = state == null || state.isAir() ? null : state;
            bottom = Math.min(dy, bottom);
            top = Math.max(dy, top);
        }

        void clear(int from, int to) { if (from <= to) Arrays.fill(blocks, from - minDy, to - minDy + 1, null); }
        void fill(int from, int to, Block block) { fill(from, to, block.defaultBlockState()); }
        void fill(int from, int to, BlockState state) {
            if (from > to) return;
            Arrays.fill(blocks, from - minDy, to - minDy + 1, state.isAir() ? null : state);
            bottom = Math.min(from, bottom);
            top = Math.max(to, top);
        }
    }

    private static final List<HubBuilder> ACTIVE = new ArrayList<>();
    private static final TicketType LOAD = new TicketType(TicketType.NO_TIMEOUT,
            TicketType.FLAG_LOADING | TicketType.FLAG_KEEP_DIMENSION_ACTIVE);
    private static final int PLACE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final long LOAD_LIMIT = TimeUnit.MINUTES.toNanos(5);
    private static final long BUDGET = TimeUnit.MILLISECONDS.toNanos(3);
    private final ServerLevel level;
    private final String name;
    private final int cx, y, cz, half, width, count, minDy, maxDy, radius;
    private final ChunkPos origin;
    private final Column plan;
    private final Painter painter;
    private final Painter legacyPainter;
    private final Column legacy;
    private final BitSet missing;
    private final ArrayDeque<BlockPos> water = new ArrayDeque<>();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final long started = System.nanoTime();
    private int scanned, painted, loading;
    private boolean leased, ticket;
    private String error = "";

    HubBuilder(ServerLevel level, String name, int cx, int y, int cz, int half,
               int minDy, int maxDy, Painter painter) {
        this(level, name, cx, y, cz, half, minDy, maxDy, painter, null);
    }

    /** An optional previous blueprint authorizes replacement only at exact old coordinates. */
    HubBuilder(ServerLevel level, String name, int cx, int y, int cz, int half,
               int minDy, int maxDy, Painter painter, Painter legacyPainter) {
        this.level = level;
        this.name = name;
        this.cx = cx;
        this.y = y;
        this.cz = cz;
        this.half = half;
        this.minDy = minDy;
        this.maxDy = maxDy;
        this.painter = painter;
        this.legacyPainter = legacyPainter;
        legacy = legacyPainter == null ? null : new Column(minDy, maxDy);
        width = 2 * half + 1;
        count = width * width;
        origin = new ChunkPos(cx >> 4, cz >> 4);
        radius = (half + 15) / 16 + 1;
        plan = new Column(minDy, maxDy);
        missing = new BitSet(count);
        if (y + minDy < level.getMinY() || y + maxDy > level.getMaxY()
                || !level.getWorldBorder().isWithinBounds(new BlockPos(cx - half, y, cz - half))
                || !level.getWorldBorder().isWithinBounds(new BlockPos(cx + half, y, cz + half))) {
            fail("超出世界可建范围，请检查边界与建筑高度");
            return;
        }
        level.getChunkSource().addTicketWithRadius(LOAD, origin, radius);
        leased = ticket = true;
        ACTIVE.add(this);
    }

    static boolean protectedAt(ServerLevel level, BlockPos pos) {
        for (var site : ACTIVE) {
            if (site.level == level && pos.getY() >= site.y + site.minDy && site.covers(pos)) return true;
        }
        return false;
    }

    static boolean protectsSurface(ServerLevel level, BlockPos pos) {
        for (var site : ACTIVE) {
            if (site.level == level && site.covers(pos)) {
                return level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) > site.y + site.minDy;
            }
        }
        return false;
    }

    private boolean covers(BlockPos pos) {
        return Math.abs(pos.getX() - cx) <= half && Math.abs(pos.getZ() - cz) <= half;
    }

    boolean ready() { return leased && painted == count && water.isEmpty(); }
    String error() { return error; }
    int progress() { return ready() ? 100 : loading + 25 * scanned / count + 54 * painted / count; }

    /** Called from the 20 Hz server loop. getChunkNow only polls asynchronous generation. */
    void tick() {
        if (!leased || ready()) return;
        if (loading < 20) {
            if (System.nanoTime() - started > LOAD_LIMIT) {
                fail("区块加载超时");
                return;
            }
            int loaded = 0, total = 0;
            for (int x = (cx - half) >> 4; x <= (cx + half) >> 4; x++) {
                for (int z = (cz - half) >> 4; z <= (cz + half) >> 4; z++) {
                    if (level.getChunkSource().getChunkNow(x, z) != null) loaded++;
                    total++;
                }
            }
            loading = 20 * loaded / total;
            if (loaded != total) return;
        }
        int workers = 0;
        for (HubBuilder site : ACTIVE) if (!site.ready() && site.loading == 20) workers++;
        long deadline = System.nanoTime() + BUDGET / Math.max(1, workers);
        for (int n = 0; n < 768 && System.nanoTime() < deadline; n++) {
            // Finish the basin walls first, even if a nearby player keeps fluid ticks running.
            if (painted == count) {
                BlockPos pos = water.removeFirst();
                BlockState current = level.getBlockState(pos);
                if (current != Blocks.WATER.defaultBlockState() && ((!current.isAir() && !current.is(Blocks.WATER))
                        || !level.setBlock(pos, Blocks.WATER.defaultBlockState(), PLACE))) {
                    fail("水池有其他方块，未覆盖 " + pos.toShortString());
                    return;
                }
                if (!water.isEmpty()) continue;
                releaseTicket();
                return;
            }
            boolean writing = scanned == count;
            int index = writing ? painted : scanned;
            int dx = index % width - half, dz = index / width - half;
            int x = cx + dx, z = cz + dz;
            if (level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) {
                loading = 0;
                return;
            }
            int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            if (surface > y + maxDy + 1) {
                fail("上空已有建筑或地形，停止布置 " + x + ", " + z);
                return;
            }
            plan.reset();
            painter.paint(dx, dz, plan);
            if (legacy != null) {
                legacy.reset();
                legacyPainter.paint(dx, dz, legacy);
            }
            if (surface > y + minDy && !inspect(x, z, surface, index)) return;
            if (writing) {
                if (!write(x, z)) return;
            } else {
                if (surface <= y + plan.top && plan.top >= plan.bottom) missing.set(index);
                if (++scanned < count) continue;
            }
            int next = missing.nextSetBit(writing ? index + 1 : 0);
            if (next < 0) {
                painted = count;
                if (water.isEmpty()) releaseTicket();
                return;
            }
            painted = next;
        }
    }

    private boolean inspect(int x, int z, int surface, int index) {
        for (int dy = minDy; dy < surface - y; dy++) {
            BlockState current = level.getBlockState(cursor.set(x, y + dy, z));
            BlockState expected = plan.at(dy);
            if (current == expected) continue;
            if (current.isAir()) {
                if (expected != null) missing.set(index);
            } else if (matchesLegacy(current, legacy, dy)) {
                // Restart-safe. Both previously migrated columns and unmodified old blocks
                // are accepted in the read-only pass and inspected again before writing.
                missing.set(index);
            } else if (!sameFoliage(current, expected)) {
                fail("预留区已有其他方块，未覆盖 " + cursor.toShortString());
                return false;
            }
        }
        return true;
    }

    static boolean matchesLegacy(BlockState current, Column legacy, int dy) {
        return legacy != null && current == legacy.at(dy) && !current.hasBlockEntity();
    }

    private static boolean sameFoliage(BlockState current, BlockState expected) {
        // A persistent leaf can update its distance to a nearby trunk on a neighbour change.
        return expected != null && current.is(expected.getBlock()) && current.hasProperty(BlockStateProperties.DISTANCE)
                && expected.setValue(BlockStateProperties.DISTANCE, current.getValue(BlockStateProperties.DISTANCE)) == current;
    }

    private boolean write(int x, int z) {
        int bottom = legacy == null ? plan.bottom : Math.min(plan.bottom, legacy.bottom);
        int top = legacy == null ? plan.top : Math.max(plan.top, legacy.top);
        for (int dy = bottom; dy <= top; dy++) {
            BlockState expected = plan.at(dy);
            if (expected == null && (legacy == null || legacy.at(dy) == null)) continue;
            var current = level.getBlockState(cursor.set(x, y + dy, z));
            if (current == expected) continue;
            if (!current.isAir()) {
                if (sameFoliage(current, expected)) continue;
                if (!matchesLegacy(current, legacy, dy)) {
                    fail("预留区方块已变动，未覆盖 " + cursor.toShortString());
                    return false;
                }
                if (expected == null) expected = Blocks.AIR.defaultBlockState();
            }
            if (expected == null) continue;
            if (expected.is(Blocks.WATER)) {
                water.addLast(cursor.immutable());
                continue;
            }
            if (!level.setBlock(cursor.immutable(), expected, PLACE)) {
                fail("放置失败 " + cursor.toShortString());
                return false;
            }
        }
        return true;
    }

    private void fail(String detail) {
        error = name + " · " + detail;
        close();
    }

    private void releaseTicket() {
        if (!ticket) return;
        level.getChunkSource().removeTicketWithRadius(LOAD, origin, radius);
        ticket = false;
    }

    @Override public void close() {
        ACTIVE.remove(this);
        leased = false;
        releaseTicket();
    }
}
