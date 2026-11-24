package dev.mobarena.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

/** Merge stock content without replacing an administrator's existing kit or recreating a deleted hero. */
final class RosterUpgrade {
    private static final List<String> METADATA = List.of("name", "description", "skins", "hidden");

    static JsonObject statusRevision(JsonObject live, JsonObject previous, JsonObject stock) {
        JsonObject next = merge(live, previous, stock, new JsonObject());
        JsonObject oldBuffs = previous.getAsJsonObject("buffs");
        JsonObject localBuffs = live.getAsJsonObject("buffs");
        if (localBuffs == null) return next;
        // A changed shared buff is a kit customization even when its hero JSON stayed stock.
        for (var hero : live.getAsJsonObject("professions").entrySet()) {
            var prior = previous.getAsJsonObject("professions").getAsJsonObject(hero.getKey());
            if (prior == null) continue;
            Set<String> refs = new HashSet<>();
            buffReferences(prior.get("skills"), refs);
            if (refs.stream().anyMatch(key -> oldBuffs.has(key) && localBuffs.has(key)
                    && !oldBuffs.get(key).equals(localBuffs.get(key))))
                next.getAsJsonObject("professions").add(hero.getKey(), hero.getValue().deepCopy());
        }
        return next;
    }

    private static void buffReferences(JsonElement value, Set<String> ids) {
        if (value == null || value.isJsonNull()) return;
        if (value.isJsonArray()) {
            value.getAsJsonArray().forEach(child -> buffReferences(child, ids));
        } else if (value.isJsonObject()) {
            var object = value.getAsJsonObject();
            if (object.has("activationBuff")) ids.add(object.get("activationBuff").getAsString());
            if (object.has("type") && object.has("key")
                    && Set.of("buff", "toggle_buff", "remove_buff").contains(object.get("type").getAsString()))
                ids.add(object.get("key").getAsString());
            object.entrySet().forEach(row -> buffReferences(row.getValue(), ids));
        }
    }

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

    static JsonObject attackRanges(JsonObject source, JsonObject legacyRanges, JsonObject stock) {
        var next = source.deepCopy();
        var heroes = next.getAsJsonObject("professions");
        var bundled = stock.getAsJsonObject("professions");
        for (var previous : legacyRanges.entrySet()) {
            String id = previous.getKey();
            if (!heroes.has(id) || !bundled.has(id)) continue;
            var stats = heroes.getAsJsonObject(id).getAsJsonObject("stats");
            if (stats == null) continue;
            var live = stats.get("attack_range");
            // v0.6 piglin inherited three blocks. Editors may have written that default explicitly.
            var old = previous.getValue();
            boolean matches = old.isJsonNull() ? stockInteger(stats, "attack_range", 3) : old.equals(live);
            if (matches) {
                var reach = bundled.getAsJsonObject(id).getAsJsonObject("stats").get("attack_range");
                stats.add("attack_range", reach.deepCopy());
            }
        }
        return next;
    }

    static JsonObject experienceCurve(JsonObject source, JsonObject stock) {
        var next = source.deepCopy();
        var bundled = stock.getAsJsonObject("professions");
        for (var row : next.getAsJsonObject("professions").entrySet()) {
            if (!bundled.has(row.getKey())) continue;
            var kit = row.getValue().getAsJsonObject();
            if (!kit.has("progression")) continue;
            var rules = kit.getAsJsonObject("progression");
            if (rules.has("xpToNext") || !stockInteger(rules, "maxLevel", 20)
                    || !stockInteger(rules, "xpBase", 60) || !stockInteger(rules, "xpStep", 20)) continue;
            var defaults = bundled.getAsJsonObject(row.getKey()).getAsJsonObject("progression");
            int cap = defaults.get("maxLevel").getAsInt();
            if (kit.has("skills") && kit.getAsJsonObject("skills").entrySet().stream()
                    .map(e -> e.getValue().getAsJsonObject())
                    .anyMatch(skill -> skill.has("requiredLevel") && skill.get("requiredLevel").getAsInt() > cap))
                continue;
            rules.remove("xpBase");
            rules.remove("xpStep");
            rules.addProperty("maxLevel", cap);
            rules.add("xpToNext", defaults.get("xpToNext").deepCopy());
        }
        return next;
    }

    static JsonObject returningBlade(JsonObject source, JsonObject old, JsonObject stock) {
        var next = source.deepCopy();
        JsonObject kit = next.getAsJsonObject("professions").getAsJsonObject("skeleton");
        if (kit == null || !kit.has("skills")) return next;
        JsonObject skill = kit.getAsJsonObject("skills").getAsJsonObject("shaft");
        if (skill == null || !old.get("area").equals(skill.get("area"))) return next;
        JsonObject bundled = stock.getAsJsonObject("professions").getAsJsonObject("skeleton")
                .getAsJsonObject("skills").getAsJsonObject("shaft");
        skill.getAsJsonObject("area").add("obstacle", bundled.getAsJsonObject("area").get("obstacle"));
        if (old.get("description").equals(skill.get("description")))
            skill.add("description", bundled.get("description"));
        return next;
    }

    static JsonObject weapons(JsonObject source, JsonObject previous, JsonObject stock) {
        var next = attackRanges(source, previous.getAsJsonObject("ranges"), stock);
        var kit = next.getAsJsonObject("professions").getAsJsonObject("skeleton");
        if (kit == null || !kit.has("skills")) return next;
        var shove = kit.getAsJsonObject("skills").getAsJsonObject("shove");
        if (shove == null || !shove.has("effects")) return next;
        var defaults = stock.getAsJsonObject("professions").getAsJsonObject("skeleton")
                .getAsJsonObject("skills").getAsJsonObject("shove");
        for (var effect : shove.getAsJsonArray("effects")) {
            if (!effect.equals(previous.get("recoil"))) continue;
            var updated = defaults.getAsJsonArray("effects").get(0).getAsJsonObject();
            effect.getAsJsonObject().add("amount", updated.get("amount"));
            effect.getAsJsonObject().add("perRank", updated.get("perRank"));
            if (previous.get("shoveDescription").equals(shove.get("description")))
                shove.add("description", defaults.get("description"));
            break;
        }
        return next;
    }

    static JsonObject basicWeapons(JsonObject live, JsonObject previous, JsonObject stock) {
        JsonObject next = live.deepCopy();
        JsonObject heroes = next.getAsJsonObject("professions");
        JsonObject defaults = stock.getAsJsonObject("professions");
        for (var row : previous.getAsJsonObject("professions").entrySet()) {
            String id = row.getKey();
            if (!heroes.has(id) || !defaults.has(id)) continue;
            JsonObject hero = heroes.getAsJsonObject(id);
            JsonObject old = row.getValue().getAsJsonObject();
            JsonElement current = hero.get("weapon");
            JsonElement prior = old.get("weapon");
            boolean absent = current == null || current.isJsonNull();
            boolean editable = absent && prior.isJsonNull();
            JsonObject priorWeapon = prior.isJsonNull() ? old.getAsJsonObject("fallback") : prior.getAsJsonObject();
            if (!absent && current.isJsonObject() && priorWeapon != null) {
                JsonObject localRules = current.getAsJsonObject().deepCopy();
                JsonObject oldRules = priorWeapon.deepCopy();
                localRules.remove("name");
                oldRules.remove("name");
                editable = localRules.equals(oldRules);
            }
            if (!editable) continue;
            JsonObject replacement = defaults.getAsJsonObject(id).getAsJsonObject("weapon").deepCopy();
            if (!absent && current.getAsJsonObject().has("name") && priorWeapon != null
                    && !current.getAsJsonObject().get("name").equals(priorWeapon.get("name")))
                replacement.add("name", current.getAsJsonObject().get("name").deepCopy());
            hero.add("weapon", replacement);
            JsonObject stats = hero.getAsJsonObject("stats");
            if (stats != null && old.get("attackRange").equals(stats.get("attack_range")))
                stats.add("attack_range", defaults.getAsJsonObject(id).getAsJsonObject("stats")
                        .get("attack_range").deepCopy());
        }
        return next;
    }

    static JsonObject palisadeCore(JsonObject source, JsonObject old, JsonObject stock) {
        var kit = source.getAsJsonObject("professions").getAsJsonObject("skeleton");
        if (kit == null || !kit.has("skills")) return source;
        var local = kit.getAsJsonObject("skills").getAsJsonObject("palisade");
        if (local == null || !local.has("area")) return source;
        var model = stock.getAsJsonObject("professions").getAsJsonObject("skeleton").getAsJsonObject("skills").getAsJsonObject("palisade");
        if (old.get("area").equals(local.get("area"))) {
            local.getAsJsonObject("area").add("centerRadius", model.getAsJsonObject("area").get("centerRadius"));
            if (old.get("description").equals(local.get("description")))
                local.add("description", model.get("description"));
        }
        return source;
    }

    static JsonObject castHeights(JsonObject source, JsonObject stock) {
        var next = source.deepCopy();
        var live = next.getAsJsonObject("professions");
        for (var hero : stock.getAsJsonObject("professions").entrySet()) {
            var kit = live.getAsJsonObject(hero.getKey());
            if (kit == null || !kit.has("skills")) continue;
            for (var row : hero.getValue().getAsJsonObject().getAsJsonObject("skills").entrySet()) {
                var area = row.getValue().getAsJsonObject().getAsJsonObject("area");
                if (area == null || !area.has("originHeight")) continue;
                var skill = kit.getAsJsonObject("skills").getAsJsonObject(row.getKey());
                if (skill == null) continue;
                var previous = area.deepCopy();
                var height = previous.remove("originHeight");
                if (previous.equals(skill.get("area")))
                    skill.getAsJsonObject("area").add("originHeight", height);
            }
        }
        return next;
    }

    private static boolean stockInteger(JsonObject rules, String key, int value) {
        return !rules.has(key) || rules.get(key).equals(new com.google.gson.JsonPrimitive(value));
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
