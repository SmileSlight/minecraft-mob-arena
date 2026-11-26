package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.ArenaSummons;
import net.minecraft.world.entity.monster.EnderMan;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EnderMan.class)
abstract class SummonEndermanMixin {
    @Inject(method = "teleport(DDD)Z", at = @At("HEAD"), cancellable = true)
    private void mobarena$keepDecoyAtAnchor(double x, double y, double z, CallbackInfoReturnable<Boolean> result) {
        if (ArenaSummons.decoy((EnderMan)(Object)this)) result.setReturnValue(false);
    }
}
