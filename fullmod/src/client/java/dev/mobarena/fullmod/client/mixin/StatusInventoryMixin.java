package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.StatusStrip;
import dev.mobarena.fullmod.client.ClientStatsPanel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class StatusInventoryMixin {
    @Inject(method = "renderWithTooltipAndSubtitles", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;renderDeferredElements()V"))
    private void showArenaStatus(GuiGraphics g, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        ClientStatsPanel.draw((Screen)(Object)this, g, mouseX, mouseY);
        StatusStrip.inventory((Screen)(Object)this, g, mouseX, mouseY);
    }
}
