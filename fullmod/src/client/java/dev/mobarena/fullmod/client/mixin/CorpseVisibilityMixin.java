package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.ClientCorpses;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
abstract class CorpseVisibilityMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void mobarena$replaceDeadBody(Entity entity, Frustum frustum, double x, double y, double z,
                                         CallbackInfoReturnable<Boolean> cir) {
        if (ClientCorpses.hideNative(entity) || dev.mobarena.fullmod.client.ClientDecoys.hideNative(entity)) cir.setReturnValue(false);
    }
    @Inject(method = "onResourceManagerReload", at = @At("HEAD"))
    private void mobarena$invalidateCorpseModels(ResourceManager resources, CallbackInfo ci) {
        ClientCorpses.resourceReload(); dev.mobarena.fullmod.client.ClientDecoys.resourceReload();
    }
}
