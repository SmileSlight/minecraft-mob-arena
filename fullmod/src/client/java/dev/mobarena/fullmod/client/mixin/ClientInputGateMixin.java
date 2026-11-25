package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.ClientControl;
import dev.mobarena.fullmod.client.ClientMotion;
import net.minecraft.client.player.ClientInput;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientInput.class)
public abstract class ClientInputGateMixin {
    @Inject(method = "getMoveVector", at = @At("HEAD"), cancellable = true)
    private void mobarena$movementGate(CallbackInfoReturnable<Vec2> ci) {
        if (ClientControl.locksMove() || ClientMotion.driving()) ci.setReturnValue(Vec2.ZERO);
    }

    @Inject(method = "makeJump", at = @At("HEAD"), cancellable = true)
    private void mobarena$jumpGate(CallbackInfo ci) {
        if (ClientControl.locksJump() || ClientMotion.driving()) ci.cancel();
    }
}
