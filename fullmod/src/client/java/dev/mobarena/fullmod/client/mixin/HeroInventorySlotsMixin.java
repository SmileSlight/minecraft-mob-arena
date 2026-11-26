package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.ClientStatsPanel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
abstract class HeroInventorySlotsMixin {
    @Shadow protected int leftPos;
    @Shadow protected int topPos;
    @Shadow protected int imageWidth;

    @Inject(method = "renderContents", at = @At("HEAD"))
    private void mobarena$inventoryPosition(GuiGraphics graphics, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        ClientStatsPanel.position((Screen)(Object)this, leftPos, topPos, imageWidth);
    }

    @Inject(method = "renderSlot", at = @At("HEAD"), cancellable = true)
    private void mobarena$hideArmor(GuiGraphics graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        if (ClientStatsPanel.armorSlot((Screen)(Object)this, slot)) ci.cancel();
    }

    @Inject(method = "isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z", at = @At("HEAD"), cancellable = true)
    private void mobarena$hiddenArmorHover(Slot slot, double x, double y, CallbackInfoReturnable<Boolean> cir) {
        if (ClientStatsPanel.armorSlot((Screen)(Object)this, slot)) cir.setReturnValue(false);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void mobarena$statsClick(MouseButtonEvent event, boolean twice, CallbackInfoReturnable<Boolean> cir) {
        if (ClientStatsPanel.consumesClick((Screen)(Object)this, event.x(), event.y())) cir.setReturnValue(true);
    }

    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    private void mobarena$hiddenArmorClick(Slot slot, int index, int button, ClickType type, CallbackInfo ci) {
        if (ClientStatsPanel.armorSlot((Screen)(Object)this, slot)) ci.cancel();
    }
}
