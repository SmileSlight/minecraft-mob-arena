package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.ClientControl;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class NativeAttackLockMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void mobarena$preventNativeAttack(CallbackInfoReturnable<Boolean> ci) {
        if (!ClientControl.allowsAttack()) ci.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void mobarena$stopHeldNativeAttack(boolean attacking, CallbackInfo ci) {
        if (!ClientControl.allowsAttack()) {
            var mode = Minecraft.getInstance().gameMode;
            if (mode != null) mode.stopDestroyBlock();
            ci.cancel();
        }
    }
}
