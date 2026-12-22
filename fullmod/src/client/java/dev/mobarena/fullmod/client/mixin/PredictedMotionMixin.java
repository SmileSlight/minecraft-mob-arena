package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.ClientControl;
import dev.mobarena.fullmod.client.ClientMotion;
import dev.mobarena.fullmod.client.MatchClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public abstract class PredictedMotionMixin {
    @Shadow protected int sprintTriggerTime;
    @Shadow private int autoJumpTime;

    @Inject(method = "aiStep", at = @At("HEAD"), cancellable = true)
    private void mobarena$advanceMotion(CallbackInfo ci) {
        var player = (LocalPlayer)(Object)this;
        if (ClientControl.heroMovement()) {
            // Entering training or a match can carry a held sprint or a queued auto-jump.
            sprintTriggerTime = autoJumpTime = 0;
            if (player.isSprinting()) player.setSprinting(false);
        }
        // Skip gravity and momentum too. Network ticks and the rest of the world keep running.
        if (MatchClient.paused()) { ci.cancel(); return; }
        ClientMotion.advance(player);
    }

    @Inject(method = "canStartSprinting", at = @At("HEAD"), cancellable = true)
    private void mobarena$disableVanillaSprint(CallbackInfoReturnable<Boolean> ci) {
        // Double-tapping forward bypasses the sprint key in KeyboardInput.
        if (ClientControl.heroMovement()) ci.setReturnValue(false);
    }

    @Inject(method = "modifyInput", at = @At("HEAD"), cancellable = true)
    private void mobarena$heroImpulse(Vec2 direction, CallbackInfoReturnable<Vec2> ci) {
        if (ClientControl.heroMovement()) ci.setReturnValue(ClientControl.heroImpulse(direction));
    }

    @Inject(method = "sendPosition", at = @At("HEAD"), cancellable = true)
    private void mobarena$holdPredictedPosition(CallbackInfo ci) {
        if (MatchClient.paused() || ClientMotion.sendRotationOnly((LocalPlayer)(Object)this)) ci.cancel();
    }

    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void mobarena$motionOwnsPhysics(MoverType type, Vec3 movement, CallbackInfo ci) {
        if (MatchClient.paused() || ClientMotion.driving() && type == MoverType.SELF) ci.cancel();
    }

    @ModifyVariable(method = "move", at = @At("HEAD"), argsOnly = true)
    private Vec3 mobarena$rootHorizontal(Vec3 movement) {
        return ClientControl.locksMove() && !ClientMotion.driving() ? new Vec3(0, movement.y, 0) : movement;
    }
}
