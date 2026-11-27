package dev.mobarena.fullmod.server.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mobarena.fullmod.server.ArenaServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Player resolves native HP independently of LivingEntity's actuallyHurt implementation. */
@Mixin(Player.class)
abstract class PlayerNativeDamageMixin {
    @WrapMethod(method = "actuallyHurt")
    private void mobarena$confirmedHealth(ServerLevel level, DamageSource source, float amount, Operation<Void> original) {
        Player target = (Player)(Object)this;
        float before = target.getHealth();
        original.call(level, source, amount);
        ArenaServer.nativeHealthDelta(target, source, Math.max(0, before - target.getHealth()));
    }
    @ModifyVariable(method = "actuallyHurt", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float mobarena$incoming(float amount, ServerLevel level, DamageSource source, float original) {
        return ArenaServer.nativeDamage((Player)(Object)this, source, amount);
    }
    @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;getAbsorptionAmount()F"))
    private float mobarena$executeAbsorption(Player target, Operation<Float> original) {
        return ArenaServer.ignoreNativeAbsorption(target) ? 0 : original.call(target);
    }
    @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;setAbsorptionAmount(F)V"))
    private void mobarena$preserveAbsorption(Player target, float amount, Operation<Void> original) {
        if (!ArenaServer.ignoreNativeAbsorption(target)) original.call(target, amount);
    }
}
