package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.TrainingTokens;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.SkeletonClient;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Handle training buttons before vanilla predicts moving or cloning the clicked stack. */
@Mixin(AbstractContainerScreen.class)
abstract class TrainingTokenClickMixin {
    @Shadow private Slot getHoveredSlot(double x, double y) { throw new AssertionError(); }
    @Unique private int mobarena$pressedTokenButton = -1;

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void mobarena$press(MouseButtonEvent event, boolean twice, CallbackInfoReturnable<Boolean> ci) {
        var screen = (AbstractContainerScreen<?>)(Object)this;
        if (!(screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen)) return;
        if (!SkeletonClient.active() || !screen.getMenu().getCarried().isEmpty()) return;
        if (event.button() != 0 && event.button() != 1) return;
        var slot = getHoveredSlot(event.x(), event.y());
        if (slot == null || !ClientPlayNetworking.canSend(Wire.Input.TYPE)) return;
        var token = TrainingTokens.of(slot.getItem());
        if (token == null) return;
        ClientPlayNetworking.send(new Wire.Input(token.action, token.index));
        mobarena$pressedTokenButton = event.button();
        ci.setReturnValue(true);
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void mobarena$release(MouseButtonEvent event, CallbackInfoReturnable<Boolean> ci) {
        if (mobarena$pressedTokenButton != event.button()) return;
        mobarena$pressedTokenButton = -1;
        ci.setReturnValue(true);
    }
}
