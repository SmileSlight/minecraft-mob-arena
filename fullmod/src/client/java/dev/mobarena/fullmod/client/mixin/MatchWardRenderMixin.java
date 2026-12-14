package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.MatchFog;
import dev.mobarena.fullmod.visual.MatchStructureArt;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Wards and buildings keep a targetable anchor while a custom mesh takes its place visually. */
@Mixin(EntityRenderDispatcher.class)
abstract class MatchWardRenderMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void mobarena$wardAnchor(Entity entity, Frustum frustum, double x, double y, double z,
                                      CallbackInfoReturnable<Boolean> result) {
        if (MatchFog.wardBody(entity) || MatchStructureArt.anchor(entity)) result.setReturnValue(false);
    }
}
