package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.ArenaGeometryPackets;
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
    private record Sample(ServerLevel level, long tick, Vec3 feet, double surface) {}

    private ArenaCombatLayers() {}

    static double surface(LivingEntity entity) {
        Vec3 feet = entity.position();
        if (!(entity.level() instanceof ServerLevel level)) return feet.y;
        long tick = ArenaServer.now();
        Sample previous = ACTORS.get(entity);
        boolean continuous = previous != null && previous.level == level && tick - previous.tick <= 5
                && previous.feet.distanceToSqr(feet) <= 9;
        if (continuous && previous.tick == tick) return previous.surface;

        double surface = feet.y;
        if (!entity.onGround()) {
            if (continuous && !entity.isInWater()) surface = previous.surface;
            else surface = supportedY(level, entity, feet, 4);
        }
        ACTORS.put(entity, new Sample(level, tick, feet, surface));
        return surface;
    }

    static double floor(ServerPlayer caster, Vec3 point) {
        return supportedY(caster.level(), caster, point, 4);
    }

    private static double supportedY(ServerLevel level, LivingEntity entity, Vec3 feet, double depth) {
        if (!level.hasChunkAt(BlockPos.containing(feet))) return feet.y;
        var hit = level.clip(new ClipContext(feet.add(0, .05, 0), feet.add(0, -depth, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        return hit.getType() == HitResult.Type.MISS ? feet.y : hit.getLocation().y;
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
