package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.PillagerClient;
import dev.mobarena.fullmod.visual.MatchDistantUnits;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A connection-private presentation override; the entity's actual invisibility metadata is never changed. */
@Mixin(LivingEntityRenderer.class)
abstract class OmenRevealRenderMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void mobarena$revealOwnedOmen(LivingEntity entity, LivingEntityRenderState state, float partial, CallbackInfo ci) {
        MatchDistantUnits.tag(state, entity.getId());
        if (PillagerClient.revealed(Minecraft.getInstance(), entity)) {
            state.isInvisible = false;
            state.isInvisibleToPlayer = false;
        }
    }
}
