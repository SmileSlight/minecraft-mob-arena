package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.FeedbackPackets;
import dev.mobarena.fullmod.data.FeedbackProfile;
import dev.mobarena.fullmod.client.ClientRoster;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Bounded render-camera impulses do not rotate the player's authoritative aim. */
public final class CameraImpact {
    private static long shakeStart;
    private static long shakeEnd;
    private static double shake;
    private static double decay = 18;
    private static double frequency = 48;
    private static Vec3 direction = new Vec3(1, 0, 0);
    private static long fovStart;
    private static long fovEnd;
    private static double fov;

    private CameraImpact() {}

    static void cue(Wire.Cue cue, JsonObject skill) {
        Minecraft client = Minecraft.getInstance();
        if (!enabled(client)) return;
        boolean own = cue.actor() == client.player.getId();
        // Hit feedback belongs exclusively to confirmed FeedbackPackets, never a broad skill cue.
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

    public static void confirmed(FeedbackPackets.Event event, FeedbackProfile profile) {
        Minecraft client = Minecraft.getInstance();
        if (!enabled(client) || event.basic() && event.tier().equals("light")) return;
        boolean source = event.actor() == client.player.getId(), victim = event.target() == client.player.getId();
        if (!source && !victim) return;
        if (!(event.kind().equals("hit") || event.kind().equals("shield_break") || event.kind().equals("block")
                || event.kind().equals("landing") || event.kind().equals("wall_slam"))) return;
        var settings = profile.cameraShake();
        if (settings.durationMs() <= 0 || settings.amplitude() <= 0) return;
        double distance = new Vec3(event.x(), event.y(), event.z()).distanceTo(client.player.position());
        double falloff = Math.max(0, 1 - distance / settings.falloffBlocks());
        double amount = settings.amplitude() * falloff * (victim ? .52 : 1);
        if (amount <= 0) return;
        long now = System.nanoTime();
        // Replace one bounded impulse rather than accumulate unbounded repeated multi-hit shakes.
        if (now < shakeEnd && amount < shake * .55) return;
        shakeStart = now;
        shakeEnd = now + settings.durationMs() * 1_000_000L;
        shake = amount;
        decay = settings.decay(); frequency = settings.frequency();
        Vec3 incoming = new Vec3(event.dx(), 0, event.dz());
        direction = incoming.lengthSqr() > .00001 ? incoming.normalize() : new Vec3(1, 0, 0);
    }

    public static Vec3 offset() {
        Minecraft client = Minecraft.getInstance();
        if (!enabled(client)) return Vec3.ZERO;
        long now = System.nanoTime();
        if (now >= shakeEnd) return Vec3.ZERO;
        double t = (now - shakeStart) / 1_000_000_000.0;
        double strength = shake * Math.exp(-decay * t) * client.options.damageTiltStrength().get()
                * client.options.screenEffectScale().get();
        double wave = Math.sin(t * frequency);
        Vec3 side = new Vec3(-direction.z, 0, direction.x);
        return direction.scale(wave * strength).add(side.scale(Math.sin(t * frequency * 1.31) * strength * .24))
                .add(0, Math.sin(t * frequency * 1.73) * strength * .27, 0);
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
