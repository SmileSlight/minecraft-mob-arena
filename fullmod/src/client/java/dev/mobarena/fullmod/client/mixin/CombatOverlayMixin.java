package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.CombatFeedback;
import dev.mobarena.fullmod.client.CombatPreferences;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class CombatOverlayMixin {
    @Shadow private Component overlayMessageString;

    @Inject(method = "renderOverlayMessage", at = @At("HEAD"), cancellable = true)
    private void mobarena$hideCombatMessage(GuiGraphics graphics, DeltaTracker tick, CallbackInfo ci) {
        if (!CombatPreferences.details() || overlayMessageString == null) return;
        // A message accepted in compact mode can still be cached when the detailed HUD is enabled.
        if (CombatFeedback.NOTICE.matches(overlayMessageString)
                || CombatFeedback.RESOURCE_SHORTAGE.matches(overlayMessageString)
                || CombatFeedback.UNLEARNED_SKILL.matches(overlayMessageString)) ci.cancel();
    }
}
