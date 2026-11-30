package dev.mobarena.fullmod.server.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.engine.EnginePhysics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Common (server + client prediction) 60Hz dimensional rescaling for {@link LivingEntity} physics.
 *
 * <p>Preserves exact vanilla ground walk/sprint/ice/air speeds, 1.25-block jump apex,
 * jump-hold repeat rate, levitation speed, and velocity deadzone identically on both sides.</p>
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityPhysics60HzMixin {
    @ModifyReturnValue(method = "getEffectiveGravity()D", at = @At("RETURN"))
    private double mobarena$scaleGravity60Hz(double original) {
        LivingEntity self = (LivingEntity) (Object) this;
        return EnginePhysics.scaleGravity(self.level(), original);
    }

    @ModifyReturnValue(method = "getJumpPower(F)F", at = @At("RETURN"))
    private float mobarena$scaleJumpPower60Hz(float original) {
        LivingEntity self = (LivingEntity) (Object) this;
        return EnginePhysics.scaleJumpPower(self.level(), original);
    }

    @WrapOperation(
            method = "jumpFromGround()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;addDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V")
    )
    private void mobarena$scaleSprintJumpBoost60Hz(LivingEntity instance, Vec3 impulse, Operation<Void> original) {
        if (EngineClock.is60Hz(instance.level())) {
            double inv = 1.0 / EngineClock.scale(instance.level());
            original.call(instance, impulse.scale(inv));
        } else {
            original.call(instance, impulse);
        }
    }

    @ModifyReturnValue(method = "getFrictionInfluencedSpeed(F)F", at = @At("RETURN"))
    private float mobarena$scaleMovementAccel60Hz(float original, float friction) {
        LivingEntity self = (LivingEntity) (Object) this;
        return EnginePhysics.scaleEntityAcceleration(self, self.level(), original, friction);
    }

    @ModifyVariable(
            method = "travelInAir(Lnet/minecraft/world/phys/Vec3;)V",
            at = @At(value = "STORE", ordinal = 0),
            ordinal = 1
    )
    private float mobarena$scaleHorizontalDrag60Hz(float drag20Hz) {
        LivingEntity self = (LivingEntity) (Object) this;
        return EnginePhysics.scaleEntityHorizontalDrag(self, drag20Hz);
    }

    @ModifyConstant(
            method = "travelInAir(Lnet/minecraft/world/phys/Vec3;)V",
            constant = @Constant(floatValue = 0.98F)
    )
    private float mobarena$scaleVerticalDrag60Hz(float drag20Hz) {
        LivingEntity self = (LivingEntity) (Object) this;
        return EnginePhysics.scaleDrag(self.level(), drag20Hz);
    }

    @ModifyConstant(
            method = "travelInAir(Lnet/minecraft/world/phys/Vec3;)V",
            constant = @Constant(doubleValue = 0.05D)
    )
    private double mobarena$scaleLevitationTarget60Hz(double target20Hz) {
        LivingEntity self = (LivingEntity) (Object) this;
        return EngineClock.perLegacyTickToEngine(target20Hz, self.level());
    }

    @ModifyConstant(
            method = "travelInAir(Lnet/minecraft/world/phys/Vec3;)V",
            constant = @Constant(doubleValue = 0.2D)
    )
    private double mobarena$scaleLevitationBlend60Hz(double rate20Hz) {
        LivingEntity self = (LivingEntity) (Object) this;
        return EnginePhysics.scaleBlendRate(self.level(), rate20Hz);
    }

    @ModifyConstant(
            method = "aiStep()V",
            constant = @Constant(doubleValue = 0.003D)
    )
    private double mobarena$scaleVelocityDeadzone60Hz(double deadzone20Hz) {
        LivingEntity self = (LivingEntity) (Object) this;
        return EngineClock.perLegacyTickToEngine(deadzone20Hz, self.level());
    }

    @WrapOperation(
            method = "aiStep()V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;noJumpDelay:I", opcode = Opcodes.PUTFIELD)
    )
    private void mobarena$scaleJumpDelay60Hz(LivingEntity instance, int value, Operation<Void> original) {
        if (value == 10 && EngineClock.is60Hz(instance.level())) {
            original.call(instance, value * EngineClock.scale(instance.level()));
        } else {
            original.call(instance, value);
        }
    }

    @WrapOperation(
            method = "baseTick()V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;invulnerableTime:I", opcode = Opcodes.PUTFIELD)
    )
    private void mobarena$worldShellInvulnerableTick(LivingEntity instance, int nextValue, Operation<Void> original) {
        if (EngineClock.is60Hz(instance.level()) && !EngineClock.isWorldShellTick(instance.level())
                && nextValue == instance.invulnerableTime - 1) {
            return;
        }
        original.call(instance, nextValue);
    }

    /**
     * Rescales {@code WalkAnimationState.update} at 60Hz so per-tick horizontal displacement
     * ({@code 1/3} of 20Hz) still produces full {@code [0..1]} limb swing amplitude while
     * {@code positionScale / 3} preserves exact stride-phase-per-meter!
     */
    @WrapOperation(
            method = "updateWalkAnimation(F)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/WalkAnimationState;update(FFF)V")
    )
    private void mobarena$scaleWalkAnimation60Hz(net.minecraft.world.entity.WalkAnimationState walkAnim,
                                                 float targetSpeed20Hz, float blend20Hz, float posScale20Hz,
                                                 Operation<Void> original, float rawTickDistance) {
        LivingEntity self = (LivingEntity) (Object) this;
        int scale = EngineClock.scale(self.level());
        if (scale > 1) {
            float fullTargetSpeed = Math.min(rawTickDistance * 4.0F * scale, 1.0F);
            float scaledBlend = (float) EnginePhysics.scaleBlendRate(self.level(), blend20Hz);
            float scaledPosScale = posScale20Hz / (float) scale;
            original.call(walkAnim, fullTargetSpeed, scaledBlend, scaledPosScale);
        } else {
            original.call(walkAnim, targetSpeed20Hz, blend20Hz, posScale20Hz);
        }
    }
}
