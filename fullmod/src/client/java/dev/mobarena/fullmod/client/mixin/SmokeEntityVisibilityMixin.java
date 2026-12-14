package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.MatchFog;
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
        if (client.player == null || client.level == null || entity == client.player) return;
        if (entity instanceof LivingEntity living) {
            // Match vision remains binding after the hero kit is cleared on death.
            if ((SkeletonClient.active() || MatchFog.active()) && !CombatVisibility.feedback(client, living))
                ci.setReturnValue(false);
        } else if (MatchFog.active() && !CombatVisibility.region(client, entity.position())) {
            ci.setReturnValue(false);
        }
    }
}
