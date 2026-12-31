package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.BattleKeys;
import dev.mobarena.fullmod.MobArena;
import net.minecraft.client.Minecraft;

/** Both layouts use the same overhead view and detailed HUD. Only the player's inputs differ. */
public final class CombatPreferences {
    private CombatPreferences() {}

    public static boolean classic() {
        var player = Minecraft.getInstance().player;
        return player != null && player.getAttachedOrElse(MobArena.CLASSIC_CONTROLS, false);
    }

    static String skillLabel(int slot) { return BattleKeys.skillLabel(slot, classic()); }
    static String summonerLabel(int index) { return BattleKeys.summonerLabel(index, classic()); }
    static String equipmentLabel(int index) { return BattleKeys.equipmentLabel(index, classic()); }

    public static boolean leagueControls() { return SkeletonClient.active(); }
    public static boolean cameraUnlocked() { return false; }
    public static boolean details() { return SkeletonClient.active() || MobaCamera.observing(); }
}
