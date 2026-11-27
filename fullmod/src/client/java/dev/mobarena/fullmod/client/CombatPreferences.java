package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.ControlTokens;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;

/** The inventory snapshot, not a locally editable flag, is authoritative for combat preferences. */
public final class CombatPreferences {
    private CombatPreferences() {}

    private static boolean enabled(ControlTokens token) {
        var player = Minecraft.getInstance().player;
        return player != null && SkeletonClient.active() && token.on.equals(
                player.getInventory().getItem(token.slot).get(DataComponents.ITEM_MODEL));
    }

    public static boolean leagueControls() { return enabled(ControlTokens.LEAGUE); }
    public static boolean cameraUnlocked() { return leagueControls() && enabled(ControlTokens.CAMERA_UNLOCK); }
    public static boolean rightSideCamera() { return enabled(ControlTokens.CAMERA_SIDE); }
    public static boolean details() { return enabled(ControlTokens.DETAILS); }
}
