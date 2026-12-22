package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Secondary visuals carry the resolved segment or radius. Durations here are authored at 20 Hz. */
final class SixHeroVisualEvents {
    private SixHeroVisualEvents() {}

    static void beam(ServerPlayer owner, String key, Vec3 start, Vec3 end, int ticks) {
        send(owner, key, start, end.subtract(start), ticks);
    }

    static void area(ServerPlayer owner, String key, Vec3 at, double radius, int ticks) {
        send(owner, key, at, ticks > 0 ? new Vec3(radius, 0, 0) : Vec3.ZERO, ticks);
    }

    private static void send(ServerPlayer owner, String key, Vec3 at, Vec3 data, int ticks) {
        if (owner == null || !Double.isFinite(at.lengthSqr()) || !Double.isFinite(data.lengthSqr())) return;
        ArenaServer.fx(owner, "visual:v20_" + key, at, data, ticks <= 0 ? 0 : EngineClock.legacyTicksToEngine(ticks));
    }
}
