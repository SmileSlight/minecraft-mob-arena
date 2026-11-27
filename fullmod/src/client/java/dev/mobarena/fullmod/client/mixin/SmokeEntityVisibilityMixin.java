package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.SkeletonClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Suppress complete world entities, including armor, held items, labels and costume layers. */
@Mixin(EntityRenderDispatcher.class)
abstract class SmokeEntityVisibilityMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void mobarena$hideOutsideSmoke(Entity entity, Frustum frustum, double x, double y, double z,
                                         CallbackInfoReturnable<Boolean> ci) {
        var client = Minecraft.getInstance();
        if (client.player != null && client.level != null && SkeletonClient.active()
                && entity instanceof LivingEntity living && living != client.player
                && !CombatVisibility.feedback(client, living)) ci.setReturnValue(false);
    }
}
