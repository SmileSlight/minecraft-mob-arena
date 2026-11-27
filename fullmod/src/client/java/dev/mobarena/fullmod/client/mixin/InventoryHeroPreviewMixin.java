package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.HeroAppearance;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(InventoryScreen.class)
abstract class InventoryHeroPreviewMixin {
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private static void mobarena$keepInventoryPlayer(LivingEntity entity, CallbackInfoReturnable<EntityRenderState> cir) {
        // Mark the separate preview scene: creature costumes use a fitted idle
        // frame there, without world hover, movement prediction or cast poses.
        HeroAppearance.inventoryPreview(cir.getReturnValue());
    }
}
