package dev.mobarena.fullmod.movement;

import dev.mobarena.fullmod.match.MatchMap;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Only ground coordinates enter this planner. It never looks up an actor under the cursor. */
public final class ArenaLanding {
    public static final double MAX_EXTENSION = 5;
    // The highest part of a tower is 6.74 blocks. Only a vault can clear a live tower.
    public static final int TOWER_RISE = 7;
    private static final double STEP = .2, LIFT = .001;
    private ArenaLanding() {}

    /** The room's walkable layer is authoritative even if the cursor ray hit a canopy. */
    public static Vec3 resolve(Player player, MatchMap map, Vec3 from, Vec3 requested, double range,
                               Predicate<Vec3> towerClear) {
        if (!player.isAlive() || player.isSpectator() || player.isPassenger()) return null;
        double radius = Math.max(0, player.getBbWidth() * .5 - 1e-6);
        return find(map, from, requested, range, radius,
                p -> player.level().hasChunkAt(BlockPos.containing(p))
                        && player.level().getWorldBorder().isWithinBounds(BlockPos.containing(p)),
                p -> towerClear.test(p) && supported(player, p));
    }

    /** A tower obstructs an entire swept ground segment, even if its endpoints are clear. */
    public static boolean reaches(Vec3 clipped, Vec3 requested) {
        double dx = clipped.x - requested.x, dz = clipped.z - requested.z;
        return dx * dx + dz * dz < 1e-12;
    }

    private static boolean supported(Player player, Vec3 at) {
        var level = player.level();
        var box = player.getBoundingBox().move(at.subtract(player.position()));
        if (box.minY < level.getMinY() || box.maxY >= level.getMaxY() || !level.getWorldBorder().isWithinBounds(box)) return false;
        for (int x = ((int)Math.floor(box.minX)) >> 4; x <= ((int)Math.floor(box.maxX)) >> 4; x++)
            for (int z = ((int)Math.floor(box.minZ)) >> 4; z <= ((int)Math.floor(box.maxZ)) >> 4; z++)
                if (!level.hasChunk(x, z)) return false;
        if (!level.noCollision(player, box)) return false;
        var floor = level.clip(new ClipContext(at.add(0, .12, 0), at.add(0, -.12, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return floor.getType() == HitResult.Type.BLOCK && floor.getDirection() == Direction.UP && !floor.isInside();
    }

    /** Backstabs require an already visible target and a clear route, even when it hugs a cliff. */
    public static Vec3 behind(Player player, MatchMap map, Vec3 target, Vec3 facing, Predicate<Vec3> clearPath) {
        return rearPoint(map, target, facing, player.getBbWidth() * .5,
                at -> supported(player, at) && clearPath.test(at));
    }

    static Vec3 rearPoint(MatchMap map, Vec3 target, Vec3 facing, double radius, Predicate<Vec3> possible) {
        Vec3 rear = facing.multiply(-1, 0, -1).normalize();
        if (!MotionCurve.finite(rear) || rear.lengthSqr() < .001 || !map.inside(target)) return null;
        Vec3 base = new Vec3(target.x, map.groundY() + LIFT, target.z);
        for (int angle : new int[] {0, 45, -45, 90, -90}) {
            Vec3 bearing = rear.yRot((float)Math.toRadians(angle));
            for (double reach = 1.5; reach >= .75; reach -= .25) {
                Vec3 at = base.add(bearing.scale(reach));
                if (clear(map, at, radius) && possible.test(at)) return at;
            }
        }
        return null;
    }

    /** A wall may be crossed; a missing chunk, the bridge edge or the outer rim may never be crossed. */
    static Vec3 find(MatchMap map, Vec3 from, Vec3 requested, double range, double radius,
                     Predicate<Vec3> loaded, Predicate<Vec3> supported) {
        if (from == null || requested == null || !MotionCurve.finite(from) || !MotionCurve.finite(requested)
                || !Double.isFinite(range) || range <= 0 || range > 32 || !map.inside(from)) return null;
        Vec3 offset = requested.subtract(from).multiply(1, 0, 1);
        double length = offset.length();
        if (!Double.isFinite(length)) return null;
        double aim = Math.min(range, length);
        Vec3 base = new Vec3(from.x, map.groundY() + LIFT, from.z);
        Vec3 dir = length > 0 ? offset.scale(1 / length) : Vec3.ZERO;
        double end = aim;
        for (double d = STEP; d < aim + STEP; d += STEP) {
            Vec3 point = base.add(dir.scale(Math.min(d, aim)));
            if (!map.inside(point) || !loaded.test(point)) {
                end = Math.max(0, d - STEP);
                break;
            }
            if (d >= aim) break;
        }
        if (end < aim && end < .5) return null;
        Vec3 target = base.add(dir.scale(end));
        if (clear(map, target, radius) && loaded.test(target) && supported.test(target)) return target;
        // Search equally far on each side of a blocked destination. A closer exit means the
        // requested reach made it past the midpoint. Open ground never extends the cast range.
        boolean forward = end == aim;
        double limit = Math.min(32, aim + MAX_EXTENSION);
        for (double delta = STEP; delta <= end + 1e-8; delta += STEP) {
            if (forward && end + delta <= limit + 1e-8) {
                Vec3 beyond = base.add(dir.scale(end + delta));
                if (!map.inside(beyond) || !loaded.test(beyond)) forward = false;
                else if (clear(map, beyond, radius) && supported.test(beyond)) return beyond;
            }
            if (end - delta < .5) continue;
            Vec3 back = base.add(dir.scale(end - delta));
            if (clear(map, back, radius) && loaded.test(back) && supported.test(back)) return back;
        }
        return null;
    }

    static boolean clear(MatchMap map, Vec3 point, double radius) {
        for (int dx = -1; dx <= 1; dx += 2) for (int dz = -1; dz <= 1; dz += 2) {
            Vec3 corner = point.add(dx * radius, 0, dz * radius);
            if (!map.inside(corner) || map.wall(corner)) return false;
        }
        return true;
    }
}
