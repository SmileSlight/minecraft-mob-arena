package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.MatchFog;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A ward has one pickable anchor and one custom mesh. */
@Mixin(EntityRenderDispatcher.class)
abstract class MatchWardRenderMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void mobarena$wardAnchor(Entity entity, Frustum frustum, double x, double y, double z,
                                      CallbackInfoReturnable<Boolean> result) {
        if (MatchFog.wardBody(entity)) result.setReturnValue(false);
    }
}
