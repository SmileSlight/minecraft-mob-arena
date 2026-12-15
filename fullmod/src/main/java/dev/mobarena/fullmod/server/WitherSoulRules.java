package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.SkillValues;

import static dev.mobarena.fullmod.server.ArenaJson.*;

final class WitherSoulRules {
    private WitherSoulRules() {}

    /** Direct applications and every bouncing skull use the passive's rank, independent of the spell rank. */
    static double damagePerTick(JsonObject hero, JsonObject decay, int passiveRank, double power) {
        return SkillValues.baseMagnitude(hero, "wither", "armor", decay, passiveRank)
                + num(decay, "apRatio", 0) * power;
    }

    /** Only edit this cast's direct hit. The closing shock lands after the chorus AP bonus expires. */
    static void snapshotStorm(JsonObject cast, double power) {
        for (var item : arr(cast, "effects")) {
            JsonObject effect = item.getAsJsonObject();
            if (!str(effect, "type", "").equals("damage")) continue;
            effect.addProperty("amount", num(effect, "amount", 0) + num(effect, "apRatio", 0) * power);
            effect.remove("apRatio");
        }
    }
}
