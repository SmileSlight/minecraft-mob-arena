package dev.mobarena.fullmod.server.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mobarena.fullmod.server.ArenaServer;
import dev.mobarena.fullmod.server.ArenaSummons;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ordinary native hit recoil is cosmetic. Authored pull/dash/airborne use ServerMotion, not this method. */
@Mixin(LivingEntity.class)
abstract class CombatKnockbackMixin {
    @Inject(method="knockback(DDD)V",at=@At("HEAD"),cancellable=true)
    private void mobarena$plantedHero(double strength,double x,double z,CallbackInfo ci) {
        if ((Object)this instanceof ServerPlayer player && ArenaServer.active(player)) ci.cancel();
    }

    @WrapOperation(method="hurtServer",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/LivingEntity;knockback(DDD)V"))
    private void mobarena$confirmedImpact(LivingEntity target,double strength,double x,double z,Operation<Void> original,
                                          ServerLevel level,DamageSource source,float amount) {
        boolean owned = source.getEntity() instanceof ServerPlayer player && ArenaServer.active(player)
                || source.getEntity() instanceof LivingEntity living && ArenaSummons.owner(living)!=null;
        if (!owned) original.call(target,strength,x,z);
    }
}
