package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Cast-local rules for the two mage fields that resolve on deployment. */
final class MageCastRules {
    private MageCastRules() {}

    /** Check heat once. Re-evaluating it on every victim would stop the ring after venting. */
    static JsonObject fireRing(JsonObject passive, double heat) {
        if (heat < num(obj(passive, "condition"), "value", 100)) return null;
        var ring = passive.deepCopy();
        ring.remove("condition");
        return ring;
    }

    static boolean immediateSalvo(String heroId, String id, JsonObject area) {
        return "ghast".equals(heroId) && "salvo".equals(id) && integer(area, "delay", -1) == 0;
    }

    /** The first shot shares the fear/knockback frame. The end of the channel is exclusive. */
    static void prepareSalvo(JsonObject area, int duration, int interval) {
        area.addProperty("duration", duration);
        area.addProperty("every", interval);
    }
}
