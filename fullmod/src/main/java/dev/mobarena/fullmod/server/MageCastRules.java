package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Cast-local rules for mage fields. */
final class MageCastRules {
    private MageCastRules() {}

    /** Check heat once. Re-evaluating it on every victim would stop the ring after venting. */
    static JsonObject fireRing(JsonObject passive, double heat) {
        if (heat < num(obj(passive, "condition"), "value", 100)) return null;
        var ring = passive.deepCopy();
        ring.remove("condition");
        return ring;
    }

    static boolean timedSalvo(String heroId, String id, JsonObject area) {
        return "ghast".equals(heroId) && "salvo".equals(id) && integer(area, "delay", -1) >= 0;
    }

    /** Keep the authored opening delay (shorter than one shot interval) and exclude the channel end. */
    static void prepareSalvo(JsonObject area, int duration, int interval) {
        area.addProperty("duration", duration);
        area.addProperty("every", interval);
    }
}
