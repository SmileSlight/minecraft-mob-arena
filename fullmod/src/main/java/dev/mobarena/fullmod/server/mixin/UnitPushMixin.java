package dev.mobarena.fullmod.server.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mobarena.fullmod.server.ArenaUnitPush;
import dev.mobarena.fullmod.server.ServerControl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class UnitPushMixin {
    // The final step has already been shortened by terrain, webs and native movement rules.
    @ModifyReturnValue(method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", at = @At("RETURN"))
    private Vec3 mobarena$liveTowerPlinths(Vec3 movement) {
        if ((movement.x == 0 && movement.z == 0) || !((Object)this instanceof LivingEntity actor)
                || actor.level().isClientSide()) return movement;
        return ServerControl.towerMovement(actor, movement);
    }

    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void mobarena$useArenaPush(Entity other, CallbackInfo callback) {
        if (ArenaUnitPush.overrides((Entity)(Object)this, other)) callback.cancel();
    }
}
