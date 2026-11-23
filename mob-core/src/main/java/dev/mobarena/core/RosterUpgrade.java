package dev.mobarena.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;

/** Merge stock content without replacing an administrator's existing kit or recreating a deleted hero. */
final class RosterUpgrade {
    private static final List<String> METADATA = List.of("name", "description", "skins", "hidden");

    static JsonObject healthScale(JsonObject live, JsonObject previous, JsonObject stock) {
        JsonObject merged = merge(live, previous, stock, new JsonObject());
        // The new Wither kit uses a separate higher-AP buff. An administrator who edited the
        // old shared buff has also customized Wither, even if the profession itself is stock.
        JsonObject buffs = live.getAsJsonObject("buffs");
        JsonObject heroes = live.getAsJsonObject("professions");
        if (heroes.has("wither") && buffs != null && buffs.has("wither_eclipse")
                && !buffs.get("wither_eclipse").equals(previous.getAsJsonObject("buffs").get("wither_eclipse"))) {
            merged.getAsJsonObject("professions").add("wither", heroes.get("wither").deepCopy());
        }
        return merged;
    }

    static JsonObject merge(JsonObject live, JsonObject legacy, JsonObject stock, JsonObject previousTooltips) {
        JsonObject next = live.deepCopy();
        JsonObject heroes = next.getAsJsonObject("professions");
        JsonObject oldHeroes = legacy.getAsJsonObject("professions");
        for (var row : stock.getAsJsonObject("professions").entrySet()) {
            String id = row.getKey();
            if (!heroes.has(id)) {
                if (!oldHeroes.has(id)) heroes.add(id, row.getValue().deepCopy());
                continue;
            }
            if (!oldHeroes.has(id)) continue;
            JsonObject current = heroes.getAsJsonObject(id);
            JsonObject prior = oldHeroes.getAsJsonObject(id);
            if (!matchesStockKit(current, prior, previousTooltips.getAsJsonObject(id))) continue;
            JsonObject replacement = row.getValue().getAsJsonObject().deepCopy();
            for (String field : METADATA) {
                if (current.has(field) && !current.get(field).equals(prior.get(field))) {
                    replacement.add(field, current.get(field).deepCopy());
                }
            }
            heroes.add(id, replacement);
        }
        for (String group : List.of("buffs", "visuals", "models")) {
            JsonObject assets = next.has(group) ? next.getAsJsonObject(group) : new JsonObject();
            JsonObject old = legacy.has(group) ? legacy.getAsJsonObject(group) : new JsonObject();
            for (var row : stock.getAsJsonObject(group).entrySet()) {
                JsonElement existing = assets.get(row.getKey());
                if (existing == null || existing.equals(old.get(row.getKey()))) assets.add(row.getKey(), row.getValue().deepCopy());
            }
            next.add(group, assets);
        }
        return next;
    }

    private static boolean matchesStockKit(JsonObject live, JsonObject old, JsonObject previousTooltips) {
        JsonObject a = live.deepCopy(), b = old.deepCopy();
        for (String key : METADATA) { a.remove(key); b.remove(key); }
        if (a.equals(b)) return true;
        if (!a.has("skills") || !b.has("skills")) return false;
        // Older editors materialize the optional always condition when a skill form is opened.
        var always = new JsonObject();
        always.addProperty("type", "always");
        for (var row : a.getAsJsonObject("skills").entrySet()) {
            var origin = b.getAsJsonObject("skills").getAsJsonObject(row.getKey());
            var skill = row.getValue().getAsJsonObject();
            if (origin != null && !origin.has("condition") && always.equals(skill.get("condition"))) {
                skill.remove("condition");
            }
        }
        if (previousTooltips == null) return a.equals(b);
        // The 0.2.1 content patch filled empty tooltips without changing the combat rules.
        // Recognize exactly those stock descriptions, including partially patched older catalogs.
        JsonObject skills = a.getAsJsonObject("skills");
        for (var row : previousTooltips.entrySet()) {
            JsonObject entry = skills.getAsJsonObject(row.getKey());
            JsonObject origin = b.getAsJsonObject("skills").getAsJsonObject(row.getKey());
            if (entry != null && origin != null && row.getValue().equals(entry.get("description"))) {
                if (origin.has("description")) entry.add("description", origin.get("description"));
                else entry.remove("description");
            }
        }
        return a.equals(b);
    }

    private RosterUpgrade() {}
}
