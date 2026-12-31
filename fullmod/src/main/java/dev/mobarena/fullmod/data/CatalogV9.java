package dev.mobarena.fullmod.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import static dev.mobarena.fullmod.data.DataJson.*;

/** Early v9 clients validate the entire presentation catalog, including server-only combat rules. */
final class CatalogV9 {
    private static final String MECHANIC = "v9Mechanic";
    private static final String REQUIRE_HIT = "v9RequireHit";

    private CatalogV9() {}

    static JsonObject presentation(JsonObject canonical) {
        JsonObject copy = canonical.deepCopy();
        translate(copy, true);
        return copy;
    }

    /** Only called on the freshly parsed client payload, before full catalog validation. */
    static void restore(JsonObject payload) {
        translate(payload, false);
    }

    private static void translate(JsonObject root, boolean encoding) {
        for (var entry : obj(root, "buffs").entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            var buff = entry.getValue().getAsJsonObject();
            if (buff.has(MECHANIC)) {
                if (encoding || !new JsonPrimitive("none").equals(buff.get("mechanic"))
                        || !new JsonPrimitive("bleed").equals(buff.get(MECHANIC)))
                    throw new IllegalArgumentException("Invalid v9 mechanic alias for " + entry.getKey());
                buff.add("mechanic", buff.remove(MECHANIC));
            } else if (encoding && "bleed".equals(str(buff, "mechanic", ""))) {
                // Keep name, icon, stack counts and description intact for the old HUD.
                buff.add(MECHANIC, buff.get("mechanic"));
                buff.addProperty("mechanic", "none");
            }
        }
        for (var hero : obj(root, "professions").entrySet()) {
            if (!hero.getValue().isJsonObject()) continue;
            for (var skill : obj(hero.getValue().getAsJsonObject(), "skills").entrySet()) {
                if (!skill.getValue().isJsonObject()) continue;
                for (var effect : array(skill.getValue().getAsJsonObject(), "effects")) {
                    if (effect.isJsonObject()) hitGate(effect.getAsJsonObject(), encoding);
                }
            }
        }
    }

    private static void hitGate(JsonObject effect, boolean encoding) {
        if (!effect.has(REQUIRE_HIT) && !(encoding && effect.has("requireHit"))) return;
        var type = effect.get("type");
        boolean extended = new JsonPrimitive("pull").equals(type) || new JsonPrimitive("creeper_reap_core").equals(type);
        if (effect.has(REQUIRE_HIT)) {
            var flag = effect.get(REQUIRE_HIT);
            if (encoding || !extended || effect.has("requireHit")
                    || !flag.isJsonPrimitive() || !flag.getAsJsonPrimitive().isBoolean())
                throw new IllegalArgumentException("Invalid v9 requireHit alias");
            effect.add("requireHit", effect.remove(REQUIRE_HIT));
        } else if (encoding && extended) {
            effect.add(REQUIRE_HIT, effect.remove("requireHit"));
        }
    }
}
