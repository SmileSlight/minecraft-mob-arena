package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.num;

/** Shared contact predicates for cast resolution and target filtering. */
final class SkillContactRules {
    private SkillContactRules() {}

    static boolean lookingAt(ServerPlayer owner, LivingEntity observer, LivingEntity seen, JsonObject condition) {
        if (observer == null || seen == null || observer == seen) return false;
        Vec3 eye = observer.getEyePosition(), point = seen.getEyePosition();
        return facing(condition, observer.getLookAngle(), point.subtract(eye), ArenaGeometry.usePlanar(owner))
                && ArenaFields.sight(owner, eye, point);
    }

    static boolean facing(JsonObject condition, Vec3 look, Vec3 delta, boolean planar) {
        // A MOBA camera's pitch must not narrow the player's field of view.
        if (planar) {
            look = look.multiply(1, 0, 1);
            delta = delta.multiply(1, 0, 1);
        }
        if (delta.lengthSqr() < 1e-10 || look.lengthSqr() < 1e-10) return false;
        double degrees = Math.clamp(num(condition, "angle", num(condition, "value", 1)), 0, 180);
        return look.normalize().dot(delta.normalize()) + 1e-9 >= Math.cos(Math.toRadians(degrees));
    }

    static boolean timeReached(long started, long released, long now, double legacyTicks) {
        // Travel, delayed hit checks and recovery do not grant additional charge time.
        return EngineClock.engineTicksToLegacy(Math.min(released, now) - started) >= legacyTicks;
    }

    static boolean wallWithin(AABB body, AABB obstacle, double radius) {
        double dx = Math.max(0, Math.max(body.minX - obstacle.maxX, obstacle.minX - body.maxX));
        double dz = Math.max(0, Math.max(body.minZ - obstacle.maxZ, obstacle.minZ - body.maxZ));
        return obstacle.maxY > body.minY + .1 && obstacle.minY < body.minY + 1
                && dx * dx + dz * dz <= radius * radius + 1e-9;
    }
}
