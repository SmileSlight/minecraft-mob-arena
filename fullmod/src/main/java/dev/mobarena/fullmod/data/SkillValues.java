package dev.mobarena.fullmod.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import static dev.mobarena.fullmod.data.DataJson.*;

/** Base values shared by combat resolution and the player's spellbook. */
public final class SkillValues {
    public static final int MAX_LEARNED_RANK = 5;

    private SkillValues() {}

    public static double movementScale(JsonObject skill) {
        return num(skill, "movementRangeScale", 1);
    }

    public static double passiveValue(JsonObject hero, String key, int rank, double fallback) {
        var values = obj(hero, "passiveValues"); if (!values.has(key)) return fallback;
        var list = values.getAsJsonArray(key); return list.size() >= rank ? list.get(rank - 1).getAsDouble() : fallback;
    }
    public static double baseMagnitude(JsonObject hero, String heroId, String id, JsonObject effect, int rank) {
        double amount = num(effect, "amount", 0) + (rank - 1) * num(effect, "perRank", 0);
        if (id.equals(str(hero, "passiveId", str(hero, "passive", "")))) {
            String type = str(effect, "type", ""), key = str(effect, "key", "");
            if (type.equals("resource")) {
                String resource = switch (str(obj(hero, "resource"), "type", "energy")) { case "rage" -> "rage"; case "mana" -> "mana"; default -> heroId.equals("piglin") ? "gold_nuggets" : "energy"; };
                amount = passiveValue(hero, resource, rank, amount);
            } else if (type.equals("heal") || heroId.equals("slime") && (type.equals("function") || type.equals("object") && key.equals("blob"))) amount = passiveValue(hero, "heal", rank, amount);
            else if (type.equals("shield")) amount = passiveValue(hero, "shield", rank, amount);
            else if (type.equals("damage")) amount = passiveValue(hero, "retaliation_damage", rank, amount);
            else if (type.equals("break_shield")) amount = passiveValue(hero, "shield_break", rank, amount);
            else if (type.equals("buff") && key.equals("poison")) amount = passiveValue(hero, "damage_per_stack", rank, amount);
            else if (type.equals("buff") && key.equals("wither")) amount = passiveValue(hero, "damage_per_tick", rank, amount);
            else if (type.equals("buff") && key.equals("attack_haste")) amount = passiveValue(hero, "attack_speed_percent", rank, amount * 100) / 100;
            else if (type.equals("buff") && key.equals("skeleton_stride_040")) amount = passiveValue(hero, "move_percent", rank, 15) / 100;
        }
        return amount;
    }

    private static JsonObject impact(String scope, String key, double strength, int duration) {
        var row = new JsonObject(); row.addProperty("scope", scope); row.addProperty("key", key); row.addProperty("strength", strength); row.addProperty("duration", duration); return row;
    }
    public static List<JsonObject> objectStatuses(String kind, JsonObject options) {
        if (options.has("statuses"))
            return array(options, "statuses").asList().stream().map(JsonElement::getAsJsonObject).toList();
        return switch (kind) {
            case "bank" -> List.of(impact("direct", "slow", .35, 24), impact("bank", "root", 0, 20));
            case "feint" -> List.of(impact("direct", "slow", .2, 20), impact("fooled", "blind", 0, 24), impact("fooled", "slow", .35, 24));
            case "tear", "salvo" -> {
                var ignite = impact("hit", "ignite", 20, 40);
                ignite.addProperty("apRatio", .08);
                yield List.of(ignite, impact("return", "stun", 0, 16));
            }
            default -> List.of();
        };
    }
}
