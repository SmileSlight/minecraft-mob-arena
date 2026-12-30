package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.SkeletonClient;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.client.MobaCamera;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseMixin {
    @Inject(method = "onMove", at = @At("TAIL"))
    private void mobarena$pointer(long window, double x, double y, CallbackInfo ci) {
        SkeletonClient.pointerMoved();
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void mobarena$zoomLockedCamera(long window, double horizontal, double vertical, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (MatchClient.paused() && client.screen == null && client.getOverlay() == null
                || MobaCamera.scrollZoom(window, vertical)) ci.cancel();
    }

    @Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
    private void mobarena$unlockedCursor(CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (MobaCamera.active() && client.screen == null && client.getOverlay() == null) ci.cancel();
    }

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void mobarena$fixedHeading(double time, CallbackInfo ci) {
        if (MobaCamera.active() || MatchClient.paused()) ci.cancel();
    }

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void mobarena$mouse(long window, MouseButtonInfo button, int action, CallbackInfo ci) {
        if (SkeletonClient.mouse(window, button, action)) ci.cancel();
    }
}
