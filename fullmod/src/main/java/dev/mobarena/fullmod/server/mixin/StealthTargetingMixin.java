package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.ArenaStealth;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TargetingConditions.class)
abstract class StealthTargetingMixin {
    @Inject(method = "test", at = @At("HEAD"), cancellable = true)
    private void mobarena$cannotReacquireHiddenEnemy(ServerLevel level, LivingEntity viewer, LivingEntity target,
                                                     CallbackInfoReturnable<Boolean> result) {
        if (ArenaStealth.hiddenFrom(viewer, target)) result.setReturnValue(false);
    }
}
