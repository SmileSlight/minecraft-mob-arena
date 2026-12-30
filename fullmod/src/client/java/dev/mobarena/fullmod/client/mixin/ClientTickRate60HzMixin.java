package dev.mobarena.fullmod.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.world.TickRateManager;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Uncaps the client {@code DeltaTracker.Timer} above vanilla's 20Hz (50ms) floor
 * whenever the server's {@link TickRateManager} requests a higher tick rate (e.g. 60Hz),
 * while keeping 20Hz client world-shell maintenance (animated 2048x2048x4 block atlas GPU
 * mipmap uploads and random ambient block scans) at their authored 20Hz cadence.
 */
@Mixin(Minecraft.class)
public abstract class ClientTickRate60HzMixin {
    @Shadow @Nullable public ClientLevel level;
    @Shadow private long clientTickCount;
    @Unique private long mobarena$lastTextureShellStep = Long.MIN_VALUE;

    @Inject(method = "getTickTargetMillis(F)F", at = @At("HEAD"), cancellable = true)
    private void mobarena$uncapClientTickTarget(float defaultMspt, CallbackInfoReturnable<Float> cir) {
        if (this.level == null) return;
        TickRateManager manager = this.level.tickRateManager();
        if (manager.runsNormally() && manager.tickrate() > 20.5F) {
            cir.setReturnValue(Math.max(4.0F, manager.millisecondsPerTick()));
        }
    }

    @WrapWithCondition(
            method = "runTick(Z)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureManager;tick()V")
    )
    private boolean mobarena$worldShellAnimatedTextures(TextureManager textureManager) {
        if (this.level == null || !EngineClock.is60Hz(this.level)) return true;
        int scale = Math.max(1, EngineClock.scale(this.level));
        long shellStep = Math.floorDiv(this.clientTickCount, scale);
        if (shellStep == mobarena$lastTextureShellStep) return false;
        mobarena$lastTextureShellStep = shellStep;
        return true;
    }

    @WrapWithCondition(
            method = "tick()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;animateTick(III)V")
    )
    private boolean mobarena$worldShellAnimateTick(ClientLevel clientLevel, int x, int y, int z) {
        return EngineClock.isWorldShellTick(clientLevel);
    }
}
