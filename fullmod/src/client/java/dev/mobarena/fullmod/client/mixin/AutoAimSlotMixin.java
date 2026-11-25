package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.AutoAimToken;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.SkeletonClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Creative mode implements its own slot clicks and does not go through the survival handler. */
@Mixin({AbstractContainerScreen.class, CreativeModeInventoryScreen.class})
abstract class AutoAimSlotMixin {
    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    private void mobarena$aimControl(Slot slot, int slotId, int button, ClickType type, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (client.player == null || !SkeletonClient.active() || slot == null
                || slot.container != client.player.getInventory() || slot.getContainerSlot() != AutoAimToken.SLOT
                || !AutoAimToken.matches(slot.getItem())) return;
        boolean personal = client.screen instanceof InventoryScreen
                || client.screen instanceof CreativeModeInventoryScreen creative && creative.isInventoryOpen();
        if (personal && type == ClickType.PICKUP && (button == 0 || button == 1)
                && client.screen instanceof AbstractContainerScreen<?> screen && screen.getMenu().getCarried().isEmpty()) {
            SkeletonClient.send(Wire.TOGGLE_AUTO_AIM, AutoAimToken.SLOT);
        }
        ci.cancel();
    }
}
