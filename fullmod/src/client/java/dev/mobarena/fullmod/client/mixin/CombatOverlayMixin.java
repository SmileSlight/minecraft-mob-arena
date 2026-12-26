package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.CombatFeedback;
import dev.mobarena.fullmod.client.CombatPreferences;
import dev.mobarena.fullmod.client.TrainingHeroPanel;
import net.minecraft.client.Minecraft;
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
    @Shadow private int overlayMessageTime;

    @Inject(method = "renderOverlayMessage", at = @At("HEAD"), cancellable = true)
    private void mobarena$hideCombatMessage(GuiGraphics graphics, DeltaTracker tick, CallbackInfo ci) {
        if (overlayMessageString == null) return;
        if (CombatFeedback.TRAINING_METER.matches(overlayMessageString)) {
            // Both combat HUDs occupy the vanilla action-bar position. Reserve a strip
            // above the training field and keep vanilla's expiry for the last hit.
            ci.cancel();
            if (overlayMessageTime <= 0) return;
            var font = Minecraft.getInstance().font;
            int width = font.width(overlayMessageString);
            int inset = TrainingHeroPanel.meterInset(graphics.guiWidth(), graphics.guiHeight());
            int rightInset = dev.mobarena.fullmod.client.TrainingCourtPanel.rightInset(graphics.guiWidth(), graphics.guiHeight());
            int avail = Math.max(40, graphics.guiWidth() - inset - rightInset - 8);
            float scale = Math.min(1f, avail / (width + 16f));
            int left = -width / 2;
            int alpha = Math.min(255, overlayMessageTime * 24);
            var pose = graphics.pose();
            pose.pushMatrix();
            float centerX = inset + avail / 2f;
            pose.translate(centerX, 10);
            pose.scale(scale, scale);
            graphics.fill(left - 8, -3, left + width + 8, font.lineHeight + 3, (alpha * 4 / 5 << 24) | 0x091D29);
            graphics.fill(left - 8, font.lineHeight + 2, left + width + 8, font.lineHeight + 3, (alpha << 24) | 0xAB8E52);
            graphics.drawString(font, overlayMessageString, left, 0, (alpha << 24) | 0xFFFFFF, false);
            pose.popMatrix();
            return;
        }
        if (!CombatPreferences.details()) return;
        // A message accepted in compact mode can still be cached when the detailed HUD is enabled.
        if (CombatFeedback.NOTICE.matches(overlayMessageString)
                || CombatFeedback.RESOURCE_SHORTAGE.matches(overlayMessageString)
                || CombatFeedback.UNLEARNED_SKILL.matches(overlayMessageString)) ci.cancel();
    }
}
