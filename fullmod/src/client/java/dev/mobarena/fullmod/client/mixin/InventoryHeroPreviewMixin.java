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
        // World costumes are not submitted into the inventory's separate picture-in-picture scene.
        HeroAppearance.inventoryPreview(cir.getReturnValue());
    }
}
