package dev.mobarena.fullmod.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mobarena.fullmod.client.CombatChat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatScreen.class)
abstract class CombatChatScreenMixin {
    @Shadow protected EditBox input;
    @Shadow CommandSuggestions commandSuggestions;

    @Unique private void mobarena$positionInput() {
        var screen = (ChatScreen)(Object)this;
        int top = screen.height - 12 - CombatChat.lift(screen.height);
        if (input != null && input.getY() != top) {
            input.setY(top);
            if (commandSuggestions != null) commandSuggestions.updateCommandInfo();
        }
    }

    @Inject(method = "init", at = @At("RETURN"), require = 1)
    private void mobarena$chatInput(CallbackInfo ci) { mobarena$positionInput(); }

    @Inject(method = "render", at = @At("HEAD"), require = 1)
    private void mobarena$chatInput(GuiGraphics graphics, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        mobarena$positionInput();
        if (CombatChat.lift(((ChatScreen)(Object)this).height) > 0) graphics.nextStratum();
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"), require = 1)
    private void mobarena$chatBackground(GuiGraphics graphics, int left, int top, int right, int bottom, int color, Operation<Void> original) {
        int lift = CombatChat.lift(((ChatScreen)(Object)this).height);
        original.call(graphics, left, top - lift, right, bottom - lift, color);
    }
}
