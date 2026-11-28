package dev.mobarena.fullmod.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mobarena.fullmod.client.CombatChat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ChatComponent.class)
abstract class CombatChatMixin {
    // Both native drawing and clickable-text extraction use this same baseline parameter.
    @ModifyVariable(method = "render(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IIZ)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1)
    private int mobarena$chatHeight(int height) { return height - CombatChat.lift(height); }

    @ModifyReturnValue(method = "getHeight", at = @At("RETURN"), require = 1)
    private int mobarena$availableHeight(int original) {
        int height = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int lift = CombatChat.lift(height);
        return lift == 0 ? original : Math.min(original, Math.max(16, height - lift - 48));
    }
}
