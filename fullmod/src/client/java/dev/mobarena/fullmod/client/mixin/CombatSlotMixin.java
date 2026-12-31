package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.CombatLayoutToken;
import dev.mobarena.fullmod.HubToken;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ControlItemActions;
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
abstract class CombatSlotMixin {
    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    private void mobarena$inventoryControl(Slot slot, int slotId, int button, ClickType type, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (client.player == null || slot == null) return;
        Slot actual = slot instanceof CreativeInventorySlotAccess wrapped ? wrapped.mobarena$target() : slot;
        if (actual.container != client.player.getInventory()) return;
        boolean hubToken = HubToken.of(actual.getItem()) != null;
        if ((hubToken || SkeletonClient.model(actual.getItem()).equals("match_ticket"))
                && (client.screen instanceof InventoryScreen
                || client.screen instanceof CreativeModeInventoryScreen creative && creative.isInventoryOpen())
                && type == ClickType.PICKUP && (button == 0 || button == 1)
                && client.player.inventoryMenu.getCarried().isEmpty()
                && ControlItemActions.activate(actual.getItem())) {
            ci.cancel();
            return;
        }
        if (hubToken || type == ClickType.SWAP && button >= 0 && button < 9
                && HubToken.of(client.player.getInventory().getItem(button)) != null) {
            ci.cancel();
            return;
        }
        if (!SkeletonClient.active()) return;
        boolean layout = actual.getContainerSlot() == CombatLayoutToken.SLOT && CombatLayoutToken.matches(actual.getItem());
        String model = SkeletonClient.model(actual.getItem());
        boolean admin = actual.getContainerSlot() == 7 && model.equals("upgrade")
                || actual.getContainerSlot() == 8 && model.equals("exit");
        if (!layout && !admin) return;
        boolean creativeHotbar = client.screen instanceof CreativeModeInventoryScreen
                && actual.getContainerSlot() >= 0 && actual.getContainerSlot() < 9;
        boolean personal = client.screen instanceof InventoryScreen
                || client.screen instanceof CreativeModeInventoryScreen creative && (creative.isInventoryOpen() || creativeHotbar);
        if (personal && (type == ClickType.PICKUP || type == ClickType.QUICK_MOVE) && (button == 0 || button == 1)
                && client.screen instanceof AbstractContainerScreen<?> screen && screen.getMenu().getCarried().isEmpty()) {
            if (admin) ControlItemActions.activate(actual.getItem());
            else SkeletonClient.send(Wire.TOGGLE_LAYOUT, CombatLayoutToken.SLOT);
        }
        ci.cancel();
    }
}
