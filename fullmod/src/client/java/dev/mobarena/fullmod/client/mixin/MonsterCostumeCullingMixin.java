package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.DefaultCostumes;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
abstract class MonsterCostumeCullingMixin {
    @Inject(method = "getBoundingBoxForCulling", at = @At("RETURN"), cancellable = true)
    private void mobarena$creatureVisualBounds(Entity entity, CallbackInfoReturnable<AABB> result) {
        result.setReturnValue(DefaultCostumes.cullingBox(entity, result.getReturnValue()));
    }
}
