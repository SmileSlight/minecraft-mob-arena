package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.HubItemActions;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Use the game's mapped buttons, including empty-air attacks and clicks on interactive blocks. */
@Mixin(Minecraft.class)
abstract class HubMouseMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void mobarena$hubAttack(CallbackInfoReturnable<Boolean> ci) {
        if (HubItemActions.click(true)) ci.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void mobarena$hubHold(boolean attacking, CallbackInfo ci) {
        if (attacking && HubItemActions.holding()) ci.cancel();
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void mobarena$hubUse(CallbackInfo ci) {
        if (HubItemActions.click(false)) ci.cancel();
    }
}
