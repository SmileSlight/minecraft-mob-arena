package dev.mobarena.fullmod.client.mixin;

import it.unimi.dsi.fastutil.floats.FloatUnaryOperator;
import net.minecraft.client.DeltaTracker;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Upgrades {@link DeltaTracker.Timer} from 1ms integer {@link Util#getMillis()} steps to
 * sub-microsecond {@link Util#getNanos()} precision.
 *
 * <p>At 60Hz ({@code 16.6667 ms/tick}), 1ms integer truncation introduces a 6% staircase error in
 * {@code partialTick} ({@code deltaTickResidual}) every frame, causing visible micro-jitter in
 * first-person hand sway, view bobbing, and movement interpolation during high-FPS camera turns.</p>
 */
@Mixin(DeltaTracker.Timer.class)
public abstract class DeltaTrackerTimer60HzMixin {
    @Shadow private float deltaTicks;
    @Shadow private float deltaTickResidual;
    @Shadow private float realtimeDeltaTicks;
    @Shadow private long lastMs;
    @Shadow private long lastUiMs;
    @Shadow @Final private float msPerTick;
    @Shadow @Final private FloatUnaryOperator targetMsptProvider;

    @Unique private long mobarena$lastGameNanos = Long.MIN_VALUE;
    @Unique private long mobarena$lastRealNanos = Long.MIN_VALUE;

    @Inject(method = "advanceGameTime(J)I", at = @At("HEAD"), cancellable = true)
    private void mobarena$nanosecondAdvanceGameTime(long timeMillis, CallbackInfoReturnable<Integer> cir) {
        long nowNanos = Util.getNanos();
        // Fall through to vanilla if driven by a synthetic test clock rather than live Util.getMillis().
        if (Math.abs(timeMillis - (nowNanos / 1_000_000L)) > 10L) {
            mobarena$lastGameNanos = Long.MIN_VALUE;
            return;
        }
        float elapsedMs = mobarena$lastGameNanos == Long.MIN_VALUE
                ? Math.max(0.0F, (float) (timeMillis - this.lastMs))
                : Math.max(0.0F, (float) ((nowNanos - mobarena$lastGameNanos) * 1.0e-6));
        mobarena$lastGameNanos = nowNanos;
        this.lastMs = timeMillis;
        float targetMspt = Math.max(1.0e-3F, this.targetMsptProvider.apply(this.msPerTick));
        this.deltaTicks = elapsedMs / targetMspt;
        this.deltaTickResidual += this.deltaTicks;
        int ticks = (int) this.deltaTickResidual;
        this.deltaTickResidual -= (float) ticks;
        cir.setReturnValue(ticks);
    }

    @Inject(method = "advanceRealTime(J)V", at = @At("HEAD"), cancellable = true)
    private void mobarena$nanosecondAdvanceRealTime(long timeMillis, CallbackInfo ci) {
        long nowNanos = Util.getNanos();
        if (Math.abs(timeMillis - (nowNanos / 1_000_000L)) > 10L) {
            mobarena$lastRealNanos = Long.MIN_VALUE;
            return;
        }
        float elapsedMs = mobarena$lastRealNanos == Long.MIN_VALUE
                ? Math.max(0.0F, (float) (timeMillis - this.lastUiMs))
                : Math.max(0.0F, (float) ((nowNanos - mobarena$lastRealNanos) * 1.0e-6));
        mobarena$lastRealNanos = nowNanos;
        this.lastUiMs = timeMillis;
        this.realtimeDeltaTicks = elapsedMs / this.msPerTick;
        ci.cancel();
    }
}
