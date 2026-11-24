package dev.mobarena.fullmod.client.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MultiPlayerGameMode.class)
public interface SelectedSlotSync {
    /** Flushes a pending vanilla hotbar change ahead of the custom action packet. */
    @Invoker("ensureHasSentCarriedItem")
    void mobarena$syncSlot();
}
