package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

/** Share non-combat item actions between right-click use and personal inventory clicks. */
public final class ControlItemActions {
    private ControlItemActions() {}

    public static boolean activate(ItemStack stack) {
        if (HubItemActions.activate(stack, false)) return true;
        var client = Minecraft.getInstance();
        if (client.player == null || !ClientPlayNetworking.canSend(Wire.Input.TYPE)) return false;
        if (SkeletonClient.model(stack).equals("match_ticket")) {
            MatchClient.send("open", "");
            return true;
        }
        switch (ClientRoster.role(SkeletonClient.model(stack))) {
            case "select" -> client.setScreen(new SkeletonScreen(false));
            case "upgrade" -> client.setScreen(new SkeletonScreen(true));
            case "exit" -> {
                SkeletonClient.send(Wire.LEAVE, 9);
                if (client.screen instanceof AbstractContainerScreen<?>) client.setScreen(null);
            }
            default -> { return false; }
        }
        return true;
    }
}
