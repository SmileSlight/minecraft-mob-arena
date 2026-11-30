package dev.mobarena.fullmod.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.TickRateManager;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Uncaps the client {@code DeltaTracker.Timer} above vanilla's 20Hz (50ms) floor
 * whenever the server's {@link TickRateManager} requests a higher tick rate (e.g. 60Hz).
 */
@Mixin(Minecraft.class)
public abstract class ClientTickRate60HzMixin {
    @Shadow @Nullable public ClientLevel level;

    @Inject(method = "getTickTargetMillis(F)F", at = @At("HEAD"), cancellable = true)
    private void mobarena$uncapClientTickTarget(float defaultMspt, CallbackInfoReturnable<Float> cir) {
        if (this.level == null) return;
        TickRateManager manager = this.level.tickRateManager();
        if (manager.runsNormally() && manager.tickrate() > 20.5F) {
            cir.setReturnValue(Math.max(4.0F, manager.millisecondsPerTick()));
        }
    }
}
