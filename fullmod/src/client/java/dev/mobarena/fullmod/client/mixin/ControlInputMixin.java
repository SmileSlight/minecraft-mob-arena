package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.ClientControl;
import dev.mobarena.fullmod.client.ClientMotion;
import dev.mobarena.fullmod.client.MobaCamera;
import dev.mobarena.fullmod.client.CombatPreferences;
import dev.mobarena.fullmod.client.ClientNavigation;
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
        keyPresses = ClientControl.clamp(keyPresses);
        if (ClientControl.locksMove() || ClientMotion.driving()) moveVector = Vec2.ZERO;
        else if (CombatPreferences.leagueControls()) {
            keyPresses = ClientNavigation.input(keyPresses);
            moveVector = ClientNavigation.movement();
        }
        else if (MobaCamera.active() && Minecraft.getInstance().player != null)
            moveVector = MobaCamera.movement(moveVector, Minecraft.getInstance().player.getYRot());
    }
}
