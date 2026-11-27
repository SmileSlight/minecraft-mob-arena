package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.ArenaStealth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class StealthMobTargetMixin {
    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void mobarena$dropHiddenEnemy(LivingEntity target, CallbackInfo callback) {
        Mob self = (Mob)(Object)this;
        if (!self.level().isClientSide() && ArenaStealth.hiddenFrom(self, target)) {
            if (self.getTarget() == target) { self.setTarget(null); self.getNavigation().stop(); }
            callback.cancel();
        }
    }
}
