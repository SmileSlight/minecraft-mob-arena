package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.SkeletonClient;
import dev.mobarena.fullmod.client.CombatChat;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class KeyboardMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void mobarena$key(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (CombatChat.key(window, action, event) || SkeletonClient.key(window, action, event)) ci.cancel();
    }
}
