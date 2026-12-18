package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.ClientControl;
import dev.mobarena.fullmod.client.ClientMotion;
import dev.mobarena.fullmod.client.MatchClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class PredictedMotionMixin {
    @Inject(method = "aiStep", at = @At("HEAD"), cancellable = true)
    private void mobarena$advanceMotion(CallbackInfo ci) {
        // Skip gravity and momentum too. Network ticks and the rest of the world keep running.
        if (MatchClient.paused()) { ci.cancel(); return; }
        ClientMotion.advance((LocalPlayer)(Object)this);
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
