package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRoster;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Bounded render-camera impulses do not rotate the player's authoritative aim. */
public final class CameraImpact {
    private static long shakeStart;
    private static long shakeEnd;
    private static double shake;
    private static double seed;
    private static long fovStart;
    private static long fovEnd;
    private static double fov;

    private CameraImpact() {}

    static void cue(Wire.Cue cue, JsonObject skill) {
        Minecraft client = Minecraft.getInstance();
        if (!enabled(client)) return;
        boolean own = cue.actor() == client.player.getId();
        Vec3 origin = new Vec3(cue.x(), cue.y(), cue.z());
        double distance = origin.distanceTo(client.player.position());
        if (cue.phase() == Wire.CUE_IMPACT && (own || distance < 3.0)) {
            long now = System.nanoTime();
            shakeStart = now;
            shakeEnd = now + 180_000_000L;
            shake = (own ? 0.035 : 0.025) * (1.0 - Math.min(distance, 3.0) / 6.0);
            seed = cue.serial() * 0.79 + cue.actor() * 0.41;
            CombatVisualClock.hitStop((int)(((cue.flags() & Wire.CUE_CRITICAL) != 0 ? 55 : 35) * client.options.screenEffectScale().get()));
        }
        if (!own || cue.phase() != Wire.CUE_CAST) return;
        JsonObject fx = ClientRoster.object(skill, "clientFx");
        boolean ultimate = (int)ClientRoster.number(skill, "slot", 0) == 4;
        double amount;
        try { amount = finite(ClientRoster.number(fx, "fov", ultimate ? 7 : 0), 0, 12); }
        catch (NumberFormatException | UnsupportedOperationException invalidPresentation) { amount = ultimate ? 7 : 0; }
        if (amount > 0) {
            fovStart = System.nanoTime();
            fovEnd = fovStart + 850_000_000L;
            fov = amount;
        }
    }

    public static Vec3 offset() {
        Minecraft client = Minecraft.getInstance();
        if (!enabled(client)) return Vec3.ZERO;
        long now = System.nanoTime();
        if (now >= shakeEnd) return Vec3.ZERO;
        double t = (now - shakeStart) / 1_000_000_000.0;
        double left = (double)(shakeEnd - now) / Math.max(1L, shakeEnd - shakeStart);
        double strength = shake * left * left * client.options.damageTiltStrength().get();
        return new Vec3(Math.sin(t * 71 + seed) * strength,
                Math.sin(t * 93 + seed * 1.7) * strength * 0.55,
                Math.sin(t * 53 + seed * 0.4) * strength * 0.35);
    }

    public static float fovOffset() {
        Minecraft client = Minecraft.getInstance();
        if (!enabled(client)) return 0;
        long now = System.nanoTime();
        if (now >= fovEnd) return 0;
        double progress = Math.clamp((double)(now - fovStart) / Math.max(1L, fovEnd - fovStart), 0, 1);
        return (float)(Math.sin(progress * Math.PI) * fov * client.options.fovEffectScale().get());
    }

    private static boolean enabled(Minecraft client) {
        return client.level != null && client.player != null && client.player.isAlive() && !client.player.isSpectator()
                && client.screen == null && client.getOverlay() == null && !client.isPaused()
                && client.isWindowActive() && client.getCameraEntity() == client.player;
    }

    private static double finite(double value, double min, double max) {
        return Double.isFinite(value) ? Math.clamp(value, min, max) : min;
    }

    public static void clear() {
        shakeStart = shakeEnd = fovStart = fovEnd = 0;
        shake = fov = 0;
    }
}
