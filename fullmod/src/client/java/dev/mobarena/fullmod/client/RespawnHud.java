package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.ControlTokens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** The observer is still looking at their own build. This display state never enters live input. */
record RespawnHud(Wire.State wire, ClientStats.Snapshot stats) {
    private static RespawnHud current;

    static void update(JsonObject match) {
        if (ClientRoster.number(match, "respawn", 0) <= 0 || !match.has("respawnHud")) {
            current = null;
            if (!MatchClient.playing()) RespawnIcons.clear();
            return;
        }
        try {
            current = decode(match.getAsJsonObject("respawnHud"));
            SkillBadges.observeState(current.wire());
        } catch (RuntimeException malformed) {
            clear();
        }
    }

    static RespawnHud decode(JsonObject panel) {
        var stats = ClientStats.decode(panel);
        var ranks = panel.getAsJsonArray("ranks");
        var cd = panel.getAsJsonArray("cooldowns");
        var wire = new Wire.State(false, stats.level(), (int)stats.xp(), (int)stats.xpNeeded(), stats.skillPoints(),
                0, (float)stats.maxHp(), 0, (float)stats.maxResource(), 0,
                ranks.get(0).getAsInt(), ranks.get(1).getAsInt(), ranks.get(2).getAsInt(), ranks.get(3).getAsInt(),
                cd.get(0).getAsInt(), cd.get(1).getAsInt(), cd.get(2).getAsInt(), cd.get(3).getAsInt(), 0, 0, 0);
        return new RespawnHud(wire, stats);
    }

    // A reconnect during the countdown can precede the first live HeroState packet.
    static String heroOrDefault() {
        return current == null ? "skeleton" : current.stats.hero();
    }

    private static boolean visible(Minecraft mc) {
        return current != null && MobaCamera.observing() && !mc.options.hideGui
                && !(mc.screen instanceof MatchShopScreen) && !(mc.screen instanceof MatchDecision);
    }

    static boolean details() {
        return visible(Minecraft.getInstance()) && CombatPreferences.configured(ControlTokens.DETAILS);
    }

    static void draw(GuiGraphics graphics) {
        var mc = Minecraft.getInstance();
        if (!visible(mc)) return;
        HeroResourceBars.resetHudBounds();
        CombatPanels.hidden();
        CombatHud.drawPanel(graphics, mc, current.wire, current.stats);
    }

    static void clear() {
        current = null;
        RespawnIcons.clear();
    }
}
