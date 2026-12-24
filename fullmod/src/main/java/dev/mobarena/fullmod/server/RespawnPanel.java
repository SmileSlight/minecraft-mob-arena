package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.server.level.ServerPlayer;

/** Private, read-only HUD while the live combat actor is absent. Never mirror the spectated ally. */
final class RespawnPanel {
    private final JsonObject baseline;

    RespawnPanel(ArenaCombat actor) {
        baseline = CombatStats.publicStats(actor);
        baseline.addProperty("hp", 0);
        baseline.addProperty("shield", 0);
        baseline.addProperty("resource", 0);
        baseline.addProperty("healthRegenPer5", 0);
        baseline.addProperty("resourceRegenPer5", 0);
    }

    JsonObject view(ServerPlayer player) {
        var out = baseline.deepCopy();
        var profile = HeroProfile.get(player);
        out.addProperty("level", profile.level());
        out.addProperty("maxLevel", profile.maxLevel());
        out.addProperty("xp", profile.xp());
        out.addProperty("xpNeeded", profile.need());
        out.addProperty("skillPoints", profile.points());
        var ranks = new JsonArray();
        var cooldowns = new JsonArray();
        var ends = profile.entry().cooldowns();
        long now = ArenaServer.now(player);
        for (int i = 0; i < 4; i++) {
            ranks.add(profile.rank(i));
            cooldowns.add(Math.clamp(ends.get(i) - now, 0, Integer.MAX_VALUE));
        }
        out.add("ranks", ranks);
        out.add("cooldowns", cooldowns);
        // The player can keep shopping while waiting.
        BattleLoadout.write(out, player);
        return out;
    }
}
