package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.SceneStatusPackets;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.data.DataJson.num;

/** Noncolliding silk leased to connected, loaded floor tiles along one accepted cast. */
final class GroundWeb {
    private record Tile(BlockPos floor, double height, BlockState support, BlockState above) {}
    private static final int MAX_TILES = 384;
    private static final String EMPTY = "{\"cells\":[]}";
    private final ServerPlayer owner;
    private final ServerLevel level;
    private final long serial, born, until;
    private final Vec3 origin, direction;
    private final double radius;
    private final Map<Long, Tile> tiles = new LinkedHashMap<>();
    private final Set<ServerPlayer> viewers = new HashSet<>();
    private Vec3 center;
    private String snapshot;

    GroundWeb(ServerPlayer owner, int castSerial, JsonObject area, Vec3 origin, Vec3 direction, long born, long until) {
        this.owner = owner;
        level = owner.level();
        // Terrain walls have their own sequence. Webs occupy a separate serial namespace.
        serial = (1L << 48) | Integer.toUnsignedLong(castSerial);
        this.born = born;
        this.until = until;
        this.origin = origin;
        this.direction = direction.multiply(1, 0, 1).normalize();
        this.radius = num(area, "radius", 5);
        center = origin;
        Vec3 end = SkillShapeGeometry.advanceCenter(area, origin, direction, EngineClock.engineTicksToLegacy(until - born));
        var queue = new ArrayDeque<BlockPos>();
        var visited = new HashSet<Long>();
        queue.add(BlockPos.containing(origin.x, 0, origin.z));
        while (!queue.isEmpty() && tiles.size() < MAX_TILES && visited.size() < MAX_TILES * 4) {
            BlockPos column = queue.removeFirst();
            if (!visited.add(column.asLong())) continue;
            double x = column.getX() + .5, z = column.getZ() + .5;
            double distance = Math.clamp((x - origin.x) * this.direction.x + (z - origin.z) * this.direction.z,
                    0, end.subtract(origin).horizontalDistance());
            Vec3 nearest = origin.add(this.direction.scale(distance));
            if (horizontalSquared(nearest, x, z) > radius * radius) continue;
            Tile floor = sample(x, z);
            if (floor == null) continue;
            tiles.put(column.asLong(), floor);
            for (Direction side : Direction.Plane.HORIZONTAL) queue.add(column.relative(side));
        }
        snapshot = encode();
        audience(born, false);
    }

    private Tile sample(double x, double z) {
        Vec3 high = new Vec3(x, origin.y + .72, z);
        BlockPos probe = BlockPos.containing(high);
        if (!level.hasChunkAt(probe) || !level.getWorldBorder().isWithinBounds(probe)) return null;
        var hit = ArenaFields.clip(owner, high, high.add(0, -1.44, 0));
        if (hit.getType() == HitResult.Type.MISS || hit.getDirection() != Direction.UP || hit.isInside()) return null;
        double y = hit.getLocation().y;
        // Ground-hugging silk cannot pass through an occupied column or bridge a drop.
        var clearance = new AABB(x - .18, y + .002, z - .18, x + .18, y + .28, z + .18);
        if (level.getBlockCollisions(owner, clearance).iterator().hasNext()) return null;
        var floor = hit.getBlockPos();
        return new Tile(floor, y, level.getBlockState(floor), level.getBlockState(floor.above()));
    }

    private static double horizontalSquared(Vec3 point, double x, double z) {
        double dx = point.x - x, dz = point.z - z;
        return dx * dx + dz * dz;
    }

    private boolean changed(Tile tile) {
        return !level.hasChunkAt(tile.floor) || level.getBlockState(tile.floor) != tile.support
                || level.getBlockState(tile.floor.above()) != tile.above;
    }

    void update(Vec3 current, long now) {
        center = current;
        boolean removed = false;
        var it = tiles.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            Tile old = entry.getValue();
            if (!changed(old)) continue;
            Tile fresh = sample(old.floor.getX() + .5, old.floor.getZ() + .5);
            if (fresh == null || Math.abs(fresh.height - old.height) > .001) {
                it.remove();
                removed = true;
            } else entry.setValue(fresh);
        }
        if (removed) snapshot = encode();
        if (removed || (now - born) % EngineClock.legacyTicksToEngine(10) == 0) audience(now, removed);
    }

    boolean contains(LivingEntity target) {
        if (target.level() != level || !target.isAlive() || tiles.isEmpty()) return false;
        Tile tile = tiles.get(BlockPos.asLong(target.getBlockX(), 0, target.getBlockZ()));
        return tile != null && !changed(tile) && ArenaCombatLayers.same(tile.height, target)
                && horizontalSquared(center, tile.floor.getX() + .5, tile.floor.getZ() + .5) <= radius * radius
                && horizontalSquared(center, target.getX(), target.getZ()) <= radius * radius;
    }

    void replay(ServerPlayer viewer, long now) {
        if (now >= until || tiles.isEmpty() || !visibleTo(viewer)) return;
        viewers.add(viewer);
        send(viewer, now, snapshot);
    }

    private boolean visibleTo(ServerPlayer viewer) {
        return viewer.level() == level && !viewer.isRemoved() && !viewer.hasDisconnected()
                && viewer.distanceToSqr(center) < 96 * 96 && CombatVision.region(viewer, center)
                && ServerPlayNetworking.canSend(viewer, SceneStatusPackets.Terrain.TYPE);
    }

    private void audience(long now, boolean changed) {
        viewers.removeIf(viewer -> {
            if (!tiles.isEmpty() && visibleTo(viewer)) return false;
            send(viewer, now, EMPTY);
            return true;
        });
        if (!tiles.isEmpty()) for (ServerPlayer viewer : level.players()) {
            if (visibleTo(viewer) && (viewers.add(viewer) || changed)) send(viewer, now, snapshot);
        }
    }

    void close(long now) {
        for (ServerPlayer viewer : viewers) send(viewer, now, EMPTY);
        viewers.clear();
        tiles.clear();
    }

    private void send(ServerPlayer viewer, long now, String payload) {
        if (!viewer.hasDisconnected() && !viewer.isRemoved() && viewer.level() == level
                && ServerPlayNetworking.canSend(viewer, SceneStatusPackets.Terrain.TYPE))
            ServerPlayNetworking.send(viewer, new SceneStatusPackets.Terrain(owner.getId(), serial, now, payload));
    }

    private String encode() {
        if (tiles.isEmpty()) return EMPTY;
        var data = new JsonObject();
        data.addProperty("hero", "cave_spider");
        data.addProperty("skill", "mine");
        data.addProperty("material", "cave_web");
        data.addProperty("born", born);
        data.addProperty("until", until);
        data.addProperty("radius", radius);
        data.add("origin", vector(origin.x, origin.y, origin.z));
        data.add("direction", vector(direction.x, 0, direction.z));
        var positions = new JsonArray();
        for (Tile tile : tiles.values()) positions.add(vector(tile.floor.getX(), tile.height, tile.floor.getZ()));
        data.add("cells", positions);
        return data.toString();
    }

    private static JsonArray vector(double x, double y, double z) {
        var out = new JsonArray();
        out.add(x);
        out.add(y);
        out.add(z);
        return out;
    }
}
