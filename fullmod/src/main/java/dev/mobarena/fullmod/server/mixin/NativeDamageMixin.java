package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.ArenaServer;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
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

    @WrapMethod(method = "hurtServer")
    private boolean mobarena$hitWindow(ServerLevel level, DamageSource source, float amount, Operation<Boolean> original) {
        LivingEntity target = (LivingEntity)(Object)this;
        try (var call = ArenaServer.beginNativeDamage(target, source)) {
            if (!call.bypassWindow()) return original.call(level, source, amount);
            int previous = target.invulnerableTime;
            float previousLastHurt = lastHurt;
            target.invulnerableTime = 0;
            try { return original.call(level, source, amount); }
            finally {
                target.invulnerableTime = previous;
                lastHurt = previousLastHurt;
            }
        }
    }

    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float mobarena$incoming(float amount, ServerLevel level, DamageSource source, float original) {
        return ArenaServer.nativeDamage((LivingEntity) (Object) this, source, amount);
    }
}
