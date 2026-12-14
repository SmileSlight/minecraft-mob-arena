package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.ArenaServer;
import dev.mobarena.fullmod.server.ArenaSummons;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
abstract class NativeDamageMixin {
    @Shadow protected float lastHurt;

    @WrapMethod(method = "actuallyHurt")
    private void mobarena$confirmedHealth(ServerLevel level, DamageSource source, float amount, Operation<Void> original) {
        LivingEntity target = (LivingEntity)(Object)this;
        float before = target.getHealth();
        original.call(level, source, amount);
        ArenaServer.nativeHealthDelta(target, source, Math.max(0, before - target.getHealth()));
    }

    @WrapMethod(method = "hurtServer")
    private boolean mobarena$hitWindow(ServerLevel level, DamageSource source, float amount, Operation<Boolean> original) {
        if (ArenaSummons.nativeDamageSource(source)) return false;
        LivingEntity target = (LivingEntity)(Object)this;
        try (var call = ArenaServer.beginNativeDamage(target, source)) {
            var velBefore = target.getDeltaMovement();
            boolean hurtMarkedBefore = target.hurtMarked;
            boolean windowAllows = call.bypassWindow() || target.invulnerableTime <= 10 || amount > lastHurt;
            boolean accepted;
            if (!call.bypassWindow()) {
                accepted = call.finish(original.call(level, source, amount), windowAllows);
            } else {
                int previous = target.invulnerableTime;
                float previousLastHurt = lastHurt;
                target.invulnerableTime = 0;
                try { accepted = call.finish(original.call(level, source, amount), true); }
                finally {
                    target.invulnerableTime = previous;
                    lastHurt = previousLastHurt;
                }
            }
            if (call.fullyBlocked()) {
                target.hurtTime = 0;
                target.hurtDuration = 0;
                target.setDeltaMovement(velBefore);
                target.hurtMarked = hurtMarkedBefore;
            }
            return accepted;
        }
    }

    // Vanilla has already selected the legal invulnerability-window delta at this boundary.
    @ModifyVariable(method = "actuallyHurt", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float mobarena$incoming(float amount, ServerLevel level, DamageSource source, float original) {
        return ArenaServer.nativeDamage((LivingEntity) (Object) this, source, amount);
    }
    @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getAbsorptionAmount()F"))
    private float mobarena$executeAbsorption(LivingEntity target, Operation<Float> original) {
        return ArenaServer.ignoreNativeAbsorption(target) ? 0 : original.call(target);
    }
    @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;setAbsorptionAmount(F)V"))
    private void mobarena$preserveAbsorption(LivingEntity target, float amount, Operation<Void> original) {
        if (!ArenaServer.ignoreNativeAbsorption(target)) original.call(target, amount);
    }
}
