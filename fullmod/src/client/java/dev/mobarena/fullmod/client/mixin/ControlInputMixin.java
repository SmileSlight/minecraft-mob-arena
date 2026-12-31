package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.ClientControl;
import dev.mobarena.fullmod.client.ClientMotion;
import dev.mobarena.fullmod.client.CombatPreferences;
import dev.mobarena.fullmod.client.MatchWalk;
import dev.mobarena.fullmod.client.MobaCamera;
import dev.mobarena.fullmod.client.SkeletonClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
public abstract class ControlInputMixin extends ClientInput {
    @Inject(method = "tick", at = @At("TAIL"))
    private void mobarena$lockInput(CallbackInfo ci) {
        if (SkeletonClient.active() && CombatPreferences.classic()) {
            keyPresses = MatchWalk.withoutDirections(keyPresses);
            moveVector = Vec2.ZERO;
        }
        var order = MatchWalk.input(keyPresses);
        if (order != null) {
            moveVector = order;
            keyPresses = MatchWalk.directionKeys(order, keyPresses.shift());
        }
        keyPresses = ClientControl.clamp(keyPresses);
        if (ClientControl.locksMove() || ClientMotion.driving()) moveVector = Vec2.ZERO;
        if (MobaCamera.active() && Minecraft.getInstance().player != null) {
            var client = Minecraft.getInstance();
            SkeletonClient.movement(keyPresses);
            MobaCamera.movementFacing(client, moveVector);
            moveVector = MobaCamera.movement(moveVector, client.player.getYRot());
        }
    }
}
