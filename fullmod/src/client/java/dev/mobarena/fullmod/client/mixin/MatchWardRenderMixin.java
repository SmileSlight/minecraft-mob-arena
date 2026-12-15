package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.MatchFog;
import dev.mobarena.fullmod.visual.MatchDistantUnits;
import dev.mobarena.fullmod.visual.MatchStructureArt;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keep the authoritative targets and their hit boxes, replacing only the stock models. */
@Mixin(EntityRenderDispatcher.class)
abstract class MatchWardRenderMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void mobarena$wardAnchor(Entity entity, Frustum frustum, double x, double y, double z,
                                      CallbackInfoReturnable<Boolean> result) {
        if (MatchFog.wardBody(entity) || MatchStructureArt.anchor(entity) || MatchDistantUnits.anchor(entity))
            result.setReturnValue(false);
    }
}
