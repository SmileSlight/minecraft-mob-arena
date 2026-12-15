package dev.mobarena.fullmod.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mobarena.fullmod.HubToken;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Keep native creative controls in real time while the court is running at combat tick rates. */
@Mixin(LocalPlayer.class)
abstract class HubFlightMixin {
    @Unique
    private static boolean mobarena$creativeVisitor(LocalPlayer player) {
        return player.isCreative() && player.getAbilities().mayfly
                && HubToken.of(player.getInventory().getItem(HubToken.SOCIAL.slot)) == HubToken.SOCIAL;
    }

    // LocalPlayer.aiStep sets jumpTriggerTime to seven ticks when the first jump is pressed.
    @ModifyConstant(method = "aiStep()V", constant = @Constant(intValue = 7))
    private int mobarena$flightTapWindow(int ticks) {
        var player = (LocalPlayer) (Object) this;
        return mobarena$creativeVisitor(player) ? EngineClock.legacyTicksToEngine(ticks, player.level()) : ticks;
    }

    // Only the vertical input impulse. Horizontal acceleration is already scaled in LivingEntity.
    @ModifyExpressionValue(method = "aiStep()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Abilities;getFlyingSpeed()F"))
    private float mobarena$flightLift(float speed) {
        var player = (LocalPlayer) (Object) this;
        return mobarena$creativeVisitor(player)
                ? (float) EngineClock.perLegacyTickToEngine(speed, player.level()) : speed;
    }
}
