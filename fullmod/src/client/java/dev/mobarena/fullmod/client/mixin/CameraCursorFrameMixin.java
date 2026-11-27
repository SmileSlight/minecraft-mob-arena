package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.CameraOcclusion;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A roof mask can be used only by the render scope whose camera created it. */
@Mixin(GameRenderer.class)
abstract class CameraCursorFrameMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void mobarena$roofFrame(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        CameraOcclusion.beginFrame();
    }
}
