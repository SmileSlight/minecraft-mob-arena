package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.SkeletonClient;
import dev.mobarena.fullmod.client.MobaCamera;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseMixin {
    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void mobarena$fixedHeading(double time, CallbackInfo ci) {
        if (MobaCamera.active()) ci.cancel();
    }

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void mobarena$mouse(long window, MouseButtonInfo button, int action, CallbackInfo ci) {
        if (SkeletonClient.mouse(window, button, action)) ci.cancel();
    }
}
