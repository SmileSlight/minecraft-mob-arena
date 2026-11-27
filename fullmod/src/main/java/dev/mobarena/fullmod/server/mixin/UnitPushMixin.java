package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.ArenaUnitPush;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class UnitPushMixin {
    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void mobarena$useArenaPush(Entity other, CallbackInfo callback) {
        if (ArenaUnitPush.overrides((Entity)(Object)this, other)) callback.cancel();
    }
}
