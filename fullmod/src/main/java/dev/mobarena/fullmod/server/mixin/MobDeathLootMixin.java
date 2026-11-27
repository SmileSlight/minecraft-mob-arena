package dev.mobarena.fullmod.server.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Mob deaths keep native experience without producing item loot or changing terrain. */
@Mixin(LivingEntity.class)
abstract class MobDeathLootMixin {
    @Shadow protected abstract void dropExperience(ServerLevel level, Entity attacker);

    // Wrap the virtual call, including subclass loot emitted before a super call (for example Fox).
    @WrapOperation(method = "die(Lnet/minecraft/world/damagesource/DamageSource;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;dropAllDeathLoot(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;)V"),
            require = 1)
    private void mobarena$experienceWithoutItems(LivingEntity target, ServerLevel level, DamageSource source,
                                                Operation<Void> original) {
        if ((Object)this instanceof Mob) {
            // Vanilla dropAllDeathLoot passes the damage source entity to this independent XP path.
            dropExperience(level, source.getEntity());
        } else {
            original.call(target, level, source);
        }
    }

    // Wither roses are created outside dropAllDeathLoot, either as a block or as an item entity.
    @WrapOperation(method = "die(Lnet/minecraft/world/damagesource/DamageSource;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;createWitherRose(Lnet/minecraft/world/entity/LivingEntity;)V"),
            require = 1)
    private void mobarena$noMobDeathRose(LivingEntity target, LivingEntity killer, Operation<Void> original) {
        if (!((Object)this instanceof Mob)) original.call(target, killer);
    }
}
