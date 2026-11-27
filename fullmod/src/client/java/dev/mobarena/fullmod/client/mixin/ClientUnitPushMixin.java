package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.ClientArenaGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class ClientUnitPushMixin {
    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void mobarena$useServerPush(Entity other, CallbackInfo callback) {
        Entity self = (Entity) (Object) this;
        if (!self.level().isClientSide()) return;
        var player = Minecraft.getInstance().player;
        if (player == null || (self != player && other != player) || ClientArenaGeometry.actor(player) == null) return;
        Entity counterpart = self == player ? other : self;
        if (counterpart instanceof LivingEntity && !(counterpart instanceof ArmorStand)
                && !player.noPhysics && !counterpart.noPhysics && !player.isPassengerOfSameVehicle(counterpart)
                && counterpart.isPushable() && EntitySelector.pushableBy(counterpart).test(player)) {
            callback.cancel();
        }
    }
}
