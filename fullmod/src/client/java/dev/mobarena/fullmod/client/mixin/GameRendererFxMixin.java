package dev.mobarena.fullmod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.visual.CameraImpact;
import dev.mobarena.fullmod.visual.GpuSkillFx;
import dev.mobarena.fullmod.client.MobaCamera;
import dev.mobarena.fullmod.client.SkeletonClient;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererFxMixin {
    // The overhead lens and mouse ray must follow the interpolated camera, not the player's gait.
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void mobarena$steadyOverhead(PoseStack poseStack, float partialTick, CallbackInfo ci) {
        if (MobaCamera.active()) ci.cancel();
    }

    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void mobarena$noHurtScreenTilt(PoseStack poseStack, float partialTick, CallbackInfo ci) {
        if (SkeletonClient.active() || MobaCamera.active()) {
            ci.cancel();
        }
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void mobarena$ultimateFov(Camera camera, float partialTick, boolean useSettings,
                                      CallbackInfoReturnable<Float> cir) {
        float offset = CameraImpact.fovOffset();
        if (useSettings && camera.entity() == Minecraft.getInstance().player) {
            float base = MobaCamera.active() ? MobaCamera.fov() : cir.getReturnValue();
            if (MobaCamera.active() || offset != 0) cir.setReturnValue(Math.clamp(base + offset, 1, 170));
        }
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void mobarena$closeEffects(CallbackInfo ci) {
        GpuSkillFx.close();
    }
}
