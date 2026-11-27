package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.ArenaStealth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class FriendlyInvisibilityMixin {
    @Inject(method = "isInvisibleTo", at = @At("HEAD"), cancellable = true)
    private void mobarena$teamKnowsItsHiddenHero(Player viewer, CallbackInfoReturnable<Boolean> result) {
        Entity self = (Entity)(Object)this;
        if (!self.level().isClientSide() && self instanceof LivingEntity living && ArenaStealth.hidden(living))
            result.setReturnValue(!ArenaStealth.friendly(viewer, living));
    }
}
