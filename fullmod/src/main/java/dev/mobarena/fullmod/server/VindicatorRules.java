package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.DataJson;

import static dev.mobarena.fullmod.server.ArenaJson.*;

final class VindicatorRules {
    static final int MAX_BLEED = 5;

    private VindicatorRules() {}

    static boolean appliesBleed(boolean basic, String skill, JsonObject q, double distanceSqr) {
        if (basic || "w".equals(skill) || "r".equals(skill)) return true;
        if (!"q".equals(skill)) return false;
        // Use the outer damage effect's own boundary, including exact contact at the edge.
        for (var item : arr(q, "effects")) {
            var effect = item.getAsJsonObject();
            if (!"damage".equals(str(effect, "type", ""))) continue;
            var condition = obj(effect, "condition");
            if (!"distance_at_least".equals(str(condition, "type", ""))) continue;
            double edge = num(condition, "value", Double.POSITIVE_INFINITY);
            return distanceSqr >= edge * edge;
        }
        return false;
    }

    static int furyAttackDamage(int level) {
        return 16 + (Math.clamp(level, 1, 18) - 1) * 3;
    }

    static double guillotineDamage(JsonObject effect, int rank, double bonusAd, int stacks) {
        double damage = DataJson.ranked(effect, Math.clamp(rank, 1, 3), bonusAd, 0);
        return damage * (1 + Math.clamp(stacks, 0, MAX_BLEED) * 0.15);
    }
}
