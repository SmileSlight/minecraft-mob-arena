package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.ArenaGeometryPackets;
import dev.mobarena.fullmod.data.ArenaCatalog;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Resolves a combat surface independently of the current rendered or airborne height. */
final class ArenaCombatLayers {
    private static final Map<LivingEntity, Sample> ACTORS = new WeakHashMap<>();
    private record Sample(ServerLevel level, long revision, long tick, Vec3 feet, double surface, boolean supported) {}
    private record Support(double surface, boolean found) {}

    private ArenaCombatLayers() {}

    static double surface(LivingEntity entity) {
        Vec3 feet = entity.position();
        if (!(entity.level() instanceof ServerLevel level)) return feet.y;
        if (!entity.isAlive() || entity.isRemoved()) {
            forget(entity);
            return feet.y;
        }
        long tick = ArenaServer.now(entity);
        long revision = ArenaCatalog.snapshot().revision();
        Sample previous = ACTORS.get(entity);
        boolean continuous = previous != null && previous.level == level && previous.revision == revision
                && tick >= previous.tick && tick - previous.tick <= 5
                && previous.feet.distanceToSqr(feet) <= 9;
        if (continuous && previous.tick == tick) return previous.surface;

        double surface = feet.y;
        boolean supported = entity.onGround();
        if (!entity.onGround()) {
            // Preserve genuine takeoff support through jumps and knockups. Once the feet
            // pass below that floor, an unbounded fall must not keep fighting on it.
            if (continuous && previous.supported && !entity.isInWater()
                    && feet.y >= previous.surface - ArenaGeometryPackets.LAYER_TOLERANCE) {
                surface = previous.surface;
                supported = true;
            } else {
                Support support = support(level, entity, feet, 4);
                surface = support.surface;
                supported = support.found;
            }
        }
        ACTORS.put(entity, new Sample(level, revision, tick, feet, surface, supported));
        return surface;
    }

    static double floor(ServerPlayer caster, Vec3 point) {
        return support(caster.level(), caster, point, 4).surface;
    }

    private static Support support(ServerLevel level, LivingEntity entity, Vec3 feet, double depth) {
        if (!level.hasChunkAt(BlockPos.containing(feet))) return new Support(feet.y, false);
        var hit = level.clip(new ClipContext(feet.add(0, .05, 0), feet.add(0, -depth, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        return hit.getType() == HitResult.Type.MISS ? new Support(feet.y, false) : new Support(hit.getLocation().y, true);
    }

    static boolean same(LivingEntity first, LivingEntity second) {
        return first.level() == second.level() && same(surface(first), surface(second));
    }

    static boolean same(double first, LivingEntity second) { return same(first, surface(second)); }

    static boolean same(double first, double second) {
        return Double.isFinite(first) && Double.isFinite(second)
                && Math.abs(first - second) <= ArenaGeometryPackets.LAYER_TOLERANCE;
    }

    static void forget(LivingEntity entity) { ACTORS.remove(entity); }
    static void clear() { ACTORS.clear(); }
}
