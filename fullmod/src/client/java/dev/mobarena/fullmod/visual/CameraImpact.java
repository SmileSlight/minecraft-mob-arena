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
        // MOBA camera stability: normal casts and ultimates never bounce or zoom the viewport.
    }

    public static void confirmed(FeedbackPackets.Event event, FeedbackProfile profile) {
        // MOBA camera stability: taking or dealing combat hits/blocks/slams never shakes the screen;
        // only special vision-altering buffs/debuffs (e.g. smokescreen / blind) affect player vision.
    }

    public static Vec3 offset() {
        return Vec3.ZERO;
    }

    public static float fovOffset() {
        return 0.0F;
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
