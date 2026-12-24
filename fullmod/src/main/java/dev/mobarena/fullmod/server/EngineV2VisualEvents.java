package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Server-to-client Engine V2 visual events. Durations are authored at 20 Hz logical ticks. */
final class EngineV2VisualEvents {
    private EngineV2VisualEvents() {}

    static void beam(ServerPlayer owner, String key, Vec3 start, Vec3 end, int legacyTicks) {
        send(owner, key, start, end.subtract(start), legacyTicks);
    }

    static void area(ServerPlayer owner, String key, Vec3 at, double radius, int legacyTicks) {
        send(owner, key, at, legacyTicks > 0 ? new Vec3(radius, 0, 0) : Vec3.ZERO, legacyTicks);
    }

    static void areaDir(ServerPlayer owner, String key, Vec3 at, Vec3 dir, int legacyTicks) {
        send(owner, key, at, dir, legacyTicks);
    }

    static void on(ServerPlayer owner, LivingEntity actor, String key, Vec3 at, Vec3 data, int legacyTicks) {
        if (owner == null || actor == null || !Double.isFinite(at.lengthSqr()) || !Double.isFinite(data.lengthSqr())) return;
        ArenaServer.fxOn(owner, actor, "visual:v23_" + key, at, data,
                legacyTicks <= 0 ? 0 : EngineClock.legacyTicksToEngine(legacyTicks));
    }

    static void end(ServerPlayer owner, String key, Vec3 at) {
        send(owner, key, at, Vec3.ZERO, 0);
    }

    private static void send(ServerPlayer owner, String key, Vec3 at, Vec3 data, int legacyTicks) {
        if (owner == null || !Double.isFinite(at.lengthSqr()) || !Double.isFinite(data.lengthSqr())) return;
        ArenaServer.fx(owner, "visual:v23_" + key, at, data,
                legacyTicks <= 0 ? 0 : EngineClock.legacyTicksToEngine(legacyTicks));
    }
}
