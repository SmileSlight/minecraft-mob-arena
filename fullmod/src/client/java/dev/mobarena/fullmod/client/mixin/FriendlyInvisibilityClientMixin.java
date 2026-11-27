package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.FriendlyConcealment;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class FriendlyInvisibilityClientMixin {
    @Inject(method = "isInvisibleTo", at = @At("HEAD"), cancellable = true)
    private void mobarena$teamKnowsItsHiddenHero(Player viewer, CallbackInfoReturnable<Boolean> result) {
        Entity self = (Entity)(Object)this;
        if (self.level().isClientSide() && viewer == Minecraft.getInstance().player && FriendlyConcealment.concealed(self))
            result.setReturnValue(!FriendlyConcealment.friendly(self));
    }
}
