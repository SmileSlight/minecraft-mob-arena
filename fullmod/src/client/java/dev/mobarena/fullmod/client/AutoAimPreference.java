package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.AutoAimToken;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;

public final class AutoAimPreference {
    private AutoAimPreference() {}

    public static boolean enabled() {
        var player = Minecraft.getInstance().player;
        return player != null && SkeletonClient.active() && AutoAimToken.ON.equals(
                player.getInventory().getItem(AutoAimToken.SLOT).get(DataComponents.ITEM_MODEL));
    }
}
