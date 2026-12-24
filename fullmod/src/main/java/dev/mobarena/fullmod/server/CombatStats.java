package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import net.minecraft.server.level.ServerPlayer;

/** Read-only UI projection of the authoritative actor, including currently effective status modifiers. */
public final class CombatStats {
    private static final String[] KEYS = {"health", "attack_damage", "ability_power", "armor", "magic_resist",
            "attack_speed", "crit_chance", "crit_multiplier", "health_regen", "mana", "mana_regen", "ability_haste",
            "armor_penetration", "life_steal", "spell_vamp", "tenacity", "heal_shield_power", "attack_range", "move_speed"};
    private CombatStats() {}

    /** Only these fields are shared with a viewer who currently has sight of the hero. */
    static JsonObject publicStats(ArenaCombat actor) {
        var out = new JsonObject();
        var player = actor.owner;
        var definition = actor.hero;
        out.addProperty("hero", actor.heroId);
        out.addProperty("name", ArenaJson.str(definition, "name", actor.heroId));
        out.addProperty("level", ArenaServer.level(player));
        out.addProperty("hp", player.getHealth()); out.addProperty("maxHp", player.getMaxHealth());
        out.addProperty("shield", ArenaStatuses.shieldAmount(player));
        out.addProperty("resource", actor.resource()); out.addProperty("maxResource", actor.maximumResource());
        var resource = ArenaJson.obj(definition, "resource");
        String type = ArenaJson.str(resource, "type", "none");
        out.addProperty("resourceType", type);
        out.addProperty("healthRegenPer5", finite(Math.max(0, actor.stat("health_regen")) * ArenaStatuses.recovery(player) * 5));
        out.addProperty("resourceRegenPer5", finite(actor.resourceRegeneration(ArenaServer.now(player)) * 5));
        var stats = new JsonObject();
        for (String key : KEYS) stats.addProperty(key, finite(actor.stat(key)));
        out.add("stats", stats);
        return out;
    }

    public static String snapshot(ServerPlayer player) {
        var actor = ArenaServer.combat(player);
        if (actor == null || !ArenaServer.active(player)) return "{\"active\":false}";
        var out = publicStats(actor);
        out.addProperty("active", true);
        var definition = actor.hero;
        var profile = HeroProfile.get(player);
        out.addProperty("maxLevel", profile.maxLevel());
        out.addProperty("xp", profile.xp()); out.addProperty("xpNeeded", profile.need());
        out.addProperty("skillPoints", profile.points());
        var stats = out.getAsJsonObject("stats");
        for (String group : java.util.List.of("stats", "growth"))
            for (String key : ArenaJson.obj(definition, group).keySet())
                if (!stats.has(key)) stats.addProperty(key, finite(actor.stat(key)));
        long now = ArenaServer.now(player);
        var skillStates = new JsonObject();
        var skills = actor.skills();
        JsonObject progress = skills.ownerProgressSnapshot(now);
        if (progress == null && actor.pillager() != null) progress = actor.pillager().progressSnapshot(now);
        out.add("castProgress", progress);
        out.addProperty("trainingFreeResource", OpTraining.freeResource(player));
        for (int index = 0; index < 4; index++) {
            String id = skills.activeSkill(index);
            var charges = skills.chargeState(id, now);
            if (charges != null) skillStates.add(id, chargeSnapshot(charges));
            var recast = skills.recastState(id, now);
            if (recast != null) {
                if (charges == null) skillStates.add(id, new JsonObject());
                writeRecast(skillStates.getAsJsonObject(id), recast);
                // Owner-only state. Other mirrors may join a volley, but cannot replace this swap anchor.
                var clone = skills.summons().swapDecoy(id, now);
                if (clone != null) skillStates.getAsJsonObject(id).addProperty("swapEntity", clone.getId());
            }
        }
        out.add("skillStates", skillStates);
        BattleLoadout.write(out, player);
        HeroResourceView.write(out, player);
        return out.toString();
    }
    static void writeRecast(JsonObject state, SkillLifecycle.Recast recast) {
        state.addProperty("recasts", recast.remaining());
        state.addProperty("recastUntil", recast.until());
    }
    static JsonObject chargeSnapshot(SkillLifecycle.ChargeState charges) {
        int maximum = Math.clamp(charges.maximum(), 1, 8);
        var state = new JsonObject();
        state.addProperty("charges", Math.clamp(charges.available(), 0, maximum));
        state.addProperty("maxCharges", maximum);
        // The room-local deadline is stable between refills so the HUD can tick without resending Stats.
        if (charges.available() < maximum && charges.nextAt() > 0) state.addProperty("nextChargeAt", charges.nextAt());
        return state;
    }
    private static double finite(double value) { return Double.isFinite(value) ? value : 0; }
}
