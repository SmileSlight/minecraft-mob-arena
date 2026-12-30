package dev.mobarena.fullmod.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.concurrent.locks.LockSupport;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces vanilla's {@code GLFW.glfwWaitEventsTimeout} frame limiter with a phase-locked
 * nanosecond hybrid pacer ({@link LockSupport#parkNanos(long)} + {@link Thread#onSpinWait()}).
 *
 * <p>On Windows, {@code glfwWaitEventsTimeout} delegates to {@code MsgWaitForMultipleObjects(..., QS_ALLINPUT)}
 * with coarse integer-millisecond timeouts and wakes early to poll {@code WM_INPUT} mid-sleep on high-Hz mice,
 * causing uneven per-frame mouse delta batching and visible judder during rapid first-person camera turns.</p>
 */
@Mixin(RenderSystem.class)
public abstract class FramePacingMixin {
    @Shadow private static double lastDrawTime;

    @Inject(method = "limitDisplayFPS(I)V", at = @At("HEAD"), cancellable = true)
    private static void mobarena$precisionFrameLimiter(int fpsLimit, CallbackInfo ci) {
        if (fpsLimit <= 0) {
            ci.cancel();
            return;
        }
        double frameInterval = 1.0 / (double) fpsLimit;
        double targetTime = lastDrawTime + frameInterval;
        double now = GLFW.glfwGetTime();
        if (targetTime < now - 0.1 || targetTime > now + 1.0) {
            lastDrawTime = now;
            ci.cancel();
            return;
        }
        while (now < targetTime) {
            double remaining = targetTime - now;
            if (remaining > 0.0022) {
                long parkNs = Math.min(2_000_000L, (long) ((remaining - 0.0018) * 1_000_000_000.0));
                if (parkNs > 50_000L) {
                    LockSupport.parkNanos(parkNs);
                }
            } else {
                Thread.onSpinWait();
            }
            now = GLFW.glfwGetTime();
        }
        lastDrawTime = Math.max(targetTime, now - frameInterval);
        ci.cancel();
    }
}
