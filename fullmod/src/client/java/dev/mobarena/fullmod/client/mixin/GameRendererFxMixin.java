package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.visual.CameraImpact;
import dev.mobarena.fullmod.visual.GpuSkillFx;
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
        if (offset != 0 && useSettings && camera.entity() == Minecraft.getInstance().player)
            cir.setReturnValue(Math.clamp(cir.getReturnValue() + offset, 1, 170));
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void mobarena$closeEffects(CallbackInfo ci) {
        GpuSkillFx.close();
    }
}
