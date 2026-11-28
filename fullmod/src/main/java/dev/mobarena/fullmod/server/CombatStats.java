package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import java.util.LinkedHashSet;

/** Read-only UI projection of the authoritative actor, including currently effective status modifiers. */
public final class CombatStats {
    private static final String[] KEYS = {"health", "attack_damage", "ability_power", "armor", "magic_resist",
            "attack_speed", "crit_chance", "crit_multiplier", "health_regen", "mana", "mana_regen", "ability_haste",
            "armor_penetration", "life_steal", "spell_vamp", "tenacity", "heal_shield_power", "attack_range", "move_speed"};
    private CombatStats() {}

    public static String snapshot(net.minecraft.server.level.ServerPlayer player) {
        var out = new JsonObject();
        var actor = ArenaServer.combat(player);
        boolean active = actor != null && ArenaServer.active(player);
        out.addProperty("active", active);
        if (!active) return out.toString();
        var definition = ArenaServer.definition(player);
        var profile = HeroProfile.get(player);
        out.addProperty("hero", actor.heroId);
        out.addProperty("name", ArenaJson.str(definition, "name", actor.heroId));
        out.addProperty("level", profile.level()); out.addProperty("maxLevel", profile.maxLevel());
        out.addProperty("xp", profile.xp()); out.addProperty("xpNeeded", profile.need());
        out.addProperty("skillPoints", profile.points());
        out.addProperty("hp", player.getHealth()); out.addProperty("maxHp", player.getMaxHealth());
        out.addProperty("shield", ArenaStatuses.shieldAmount(player));
        out.addProperty("resource", actor.resource()); out.addProperty("maxResource", actor.maximumResource());
        var resource = ArenaJson.obj(definition, "resource");
        String type = ArenaJson.str(resource, "type", "none");
        out.addProperty("resourceType", type);
        out.addProperty("healthRegenPer5", finite(Math.max(0, actor.stat("health_regen")) * ArenaStatuses.recovery(player) * 5));
        long now = ArenaServer.now();
        double regeneration = actor.resourceRegeneration(now);
        out.addProperty("resourceRegenPer5", finite(regeneration * 5));
        var keys = new LinkedHashSet<String>(java.util.List.of(KEYS));
        keys.addAll(ArenaJson.obj(definition, "stats").keySet());
        keys.addAll(ArenaJson.obj(definition, "growth").keySet());
        var stats = new JsonObject();
        for (String key : keys) stats.addProperty(key, finite(actor.stat(key)));
        out.add("stats", stats);
        var skillStates = new JsonObject();
        var skills = actor.skills();
        JsonObject progress = skills.progressSnapshot(now);
        if (progress == null && actor.pillager() != null) progress = actor.pillager().progressSnapshot(now);
        out.add("castProgress", progress);
        out.addProperty("trainingFreeResource", OpTraining.freeResource(player));
        for (int index = 0; index < 4; index++) {
            String id = skills.activeSkill(index);
            if (id == null) continue;
            var skill = ArenaJson.obj(ArenaJson.obj(definition, "skills"), id);
            if (!skill.has("charges")) continue;
            int maximum = Math.clamp(ArenaJson.integer(ArenaJson.obj(skill, "charges"), "max", 1), 1, 8);
            var state = new JsonObject();
            state.addProperty("charges", Math.clamp(skills.chargeCount(index, now), 0, maximum));
            state.addProperty("maxCharges", maximum);
            skillStates.add(id, state);
        }
        out.add("skillStates", skillStates);
        BattleLoadout.write(out, player);
        HeroResourceView.write(out, player);
        return out.toString();
    }
    private static double finite(double value) { return Double.isFinite(value) ? value : 0; }
}
