package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Heat is sampled before the cast adds heat, never when a delayed projectile or wire hits. */
final class BlazeRules {
    private BlazeRules() {}

    static double heatedDamage(JsonObject hero, double heat, double amount) {
        var boost = obj(hero, "resourceSpellBoost");
        return heat >= num(boost, "minimum", 50) && heat < num(boost, "maximum", 100)
                ? amount * num(boost, "multiplier", 1) : amount;
    }

    static JsonObject passive(JsonObject hero) {
        return obj(obj(hero, "skills"), "cage");
    }

    static double orbitInterval(JsonObject passive, boolean overheat) {
        var orbit = obj(passive, "orbitDamage");
        return overheat ? num(orbit, "overheatIntervalSeconds", .8) : num(orbit, "intervalSeconds", 1.2);
    }

    static double orbitDamage(JsonObject passive, int level, double ap, boolean overheat) {
        var orbit = obj(passive, "orbitDamage");
        return scaled(orbit, level, ap) * (overheat ? num(orbit, "overheatMultiplier", 1) : 1);
    }

    static double attackBonus(JsonObject passive, int level, double ap) {
        return scaled(obj(passive, "overheatAttack"), level, ap);
    }

    private static double scaled(JsonObject effect, int level, double ap) {
        return num(effect, "amount", 0) + num(effect, "perLevel", 0) * level + num(effect, "apRatio", 0) * ap;
    }
}
