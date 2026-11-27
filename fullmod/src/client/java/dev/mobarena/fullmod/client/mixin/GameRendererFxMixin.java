package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.visual.CameraImpact;
import dev.mobarena.fullmod.visual.GpuSkillFx;
import dev.mobarena.fullmod.client.MobaCamera;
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
