package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Ordering between ready, affordable actions. Visibility, legal targets and actual casts stay in MatchBotCombat. */
final class MatchBotCombos {
    private static final Set<String> HEROES = Set.of("bogged", "breeze", "camel_husk", "creaking", "endermite",
            "evoker", "giant", "hoglin", "husk", "illusioner", "parched", "shulker", "vex", "vindicator",
            "witch", "zoglin", "zombie_horse", "zombie_nautilus", "zombie_villager");
    static final int OPENER = 78;
    private static final int FINISH = 120, COMBO = 98, PEEL = 93, SETUP = 85;

    private MatchBotCombos() {}

    static boolean supports(String hero) {
        return HEROES.contains(hero);
    }

    static boolean quickFollow(String hero, int slot) {
        return switch (hero) {
            case "vex" -> slot == 0 || slot == 1;
            case "creaking", "hoglin", "zoglin", "giant" -> slot == 1;
            case "parched", "bogged" -> slot == 1 || slot == 3;
            case "illusioner" -> slot != 0;
            case "creeper", "charged_creeper", "ender_dragon", "stray" -> true;
            case "endermite", "witch" -> slot == 2;
            case "shulker", "camel_husk", "zombie_villager" -> slot == 0;
            case "zombie_horse" -> slot == 1 || slot == 2;
            default -> false;
        };
    }

    /** A melee basic checks edge distance; a self-centered field must actually cover the enemy's feet. */
    static double contactRadius(String hero, JsonObject skills) {
        String slot = switch (hero) {
            case "creaking", "hoglin", "giant", "zoglin" -> "w";
            case "husk", "vindicator" -> "e";
            case "zombie_horse" -> "r";
            default -> null;
        };
        if (slot == null) return Double.POSITIVE_INFINITY;
        double radius = num(obj(obj(skills, slot), "area"), "radius", 0);
        return radius < 1 ? Double.POSITIVE_INFINITY : radius;
    }

    // An opening basic can prime a skill at no resource cost. Avoid waiting for multiple attacks to proc.
    static boolean primesWithBasic(String hero) {
        return switch (hero) {
            case "breeze", "evoker", "husk", "vindicator", "zombie_nautilus" -> true;
            default -> false;
        };
    }

    /** Only pre-cast facts can improve the priority. Return legs and elapsed-time gates are not yet active. */
    static boolean primed(JsonObject skill, ArenaSkills skills, ServerPlayer player, LivingEntity enemy, long now) {
        for (var row : arr(skill, "effects")) {
            var condition = obj(row.getAsJsonObject(), "condition");
            String type = str(condition, "type", "");
            if ("consumed_buff".equals(type)) {
                // The engine consumes phasing after we choose the slash.
                if (ArenaStatuses.stacks(player, str(condition, "key", "")) > 0) return true;
            } else if (observable(condition) && skills.matches(condition, enemy, now)) return true;
        }
        return false;
    }

    static boolean observable(JsonObject condition) {
        return switch (str(condition, "type", "")) {
            case "buff", "owned_buff", "health_below", "distance_at_most", "distance_at_least",
                    "looking_at", "solid_wall_nearby", "own_area" -> true;
            case "all", "any", "not" -> {
                var children = arr(condition, "children");
                yield !children.isEmpty() && children.asList().stream().allMatch(c -> observable(c.getAsJsonObject()));
            }
            default -> false;
        };
    }

    static int expungePriority(int poison, double targetHp, double distance) {
        if (poison < 1 || distance > 8.5) return 0;
        if (poison >= 4 || targetHp < .24) return FINISH;
        // A fleeing target is about to leave the detonation radius. Otherwise wait for the root.
        return distance >= 7.5 ? COMBO : 0;
    }

    /** Zero reserves the spell for ally aid, withdrawal or a later engagement. */
    static int priority(String key, double distance, boolean inBasicRange, boolean duel, double hp, double targetHp,
                        boolean primed) {
        return switch (key) {
            // Reserve missing-health strikes until the target is wounded. Never blink past a point-blank target.
            case "endermite/r", "vindicator/r" -> targetHp <= .38 ? FINISH : 0;
            case "endermite/e" -> SETUP;
            case "endermite/w" -> duel ? 81 : 58;
            case "endermite/q" -> 75;
            // R now refreshes Q on contact. Start with Q when possible and hold R for the gap or a kill.
            case "vex/q" -> duel || distance >= 3 ? 87 : 44;
            case "vex/w" -> duel && distance <= 4 ? SETUP : 0;
            case "vex/e" -> primed ? COMBO : 66;
            case "vex/r" -> !duel ? 0 : targetHp <= .38 ? FINISH : distance > 4 ? 83 : 73;

            // Prime the poison field before planting a mushroom. Expunge needs actual stacks.
            case "bogged/w" -> duel ? 80 : 47;
            case "bogged/q" -> 84;
            case "bogged/r" -> duel ? 89 : 0;
            case "bogged/e", "illusioner/e", "illusioner/w" -> 0;
            // Create the mirror army before the volley. Save the forward blink for peeling.
            case "illusioner/q" -> 76;
            case "illusioner/r" -> duel ? 91 : 0;
            case "parched/e" -> duel && distance <= 2.3 ? PEEL : 0;
            case "parched/w" -> SETUP;
            case "parched/q" -> distance >= 8.5 ? 87 : 68;
            case "parched/r" -> !duel ? 0 : targetHp < .4 ? FINISH : distance > 8.5 ? 82 : 65;

            // Control and healing. The defensive selection pass already considered endangered allies.
            case "shulker/q" -> 82;
            case "shulker/w" -> duel ? 84 : 66;
            case "shulker/r" -> SETUP;
            case "shulker/e", "witch/w" -> 0;
            case "witch/q", "zombie_villager/q" -> SETUP;
            case "witch/e" -> 0; // Brew choice is made before the normal damage pass.
            case "witch/r" -> 72;
            // The healing flask also spends the caster's health. Save it for allies unless finishing safely.
            case "zombie_villager/w" -> duel && targetHp < .25 && hp > .65 ? 52 : 0;
            case "zombie_villager/r" -> primed ? COMBO : 68;
            case "zombie_villager/e" -> duel && distance < 4 ? PEEL : 0;
            case "zombie_nautilus/q" -> duel ? 90 : 63;
            case "breeze/q", "evoker/q" -> 68;
            case "zombie_nautilus/w" -> 57;
            case "zombie_nautilus/e", "breeze/w", "evoker/e" -> duel ? PEEL : 35;
            case "zombie_nautilus/r", "evoker/r" -> 74;
            case "evoker/w" -> 65;
            case "breeze/e" -> hp > .55 && distance >= 3.5 ? 65 : 0;
            case "breeze/r" -> 61;

            // Close first, then prefer strikes with a live positional bonus.
            case "creaking/e", "hoglin/e", "camel_husk/q" -> distance >= 3.5 ? 88 : 0;
            case "creaking/w", "hoglin/w", "zoglin/w", "giant/w" -> SETUP;
            case "creaking/q", "camel_husk/e" -> primed ? COMBO : 57;
            case "zoglin/q" -> hp < .5 ? COMBO : 70;
            case "hoglin/q", "giant/q" -> 70;
            case "creaking/r", "hoglin/r", "giant/r", "camel_husk/r" -> 75;
            case "camel_husk/w" -> 0; // Do not carry away a healthy lane partner for a personal shield.
            case "zoglin/e" -> distance >= 3.5 ? 88 : 43;
            case "zoglin/r" -> hp < .65 ? 89 : 78;
            case "giant/e" -> 80;
            case "vindicator/q" -> primed ? COMBO : 60;
            case "vindicator/w" -> 84;
            case "vindicator/e" -> duel && hp < .7 ? PEEL : 62;
            case "husk/w" -> primed ? COMBO : 74;
            case "husk/e" -> duel ? 69 : 41;
            case "husk/q" -> primed ? COMBO : 61;
            case "husk/r" -> duel ? 76 : 0;
            case "zombie_horse/e" -> duel && distance < 7 ? 91 : 0;
            case "zombie_horse/w" -> distance >= 2.6 ? 86 : 0;
            case "zombie_horse/q" -> 66;
            case "zombie_horse/r" -> SETUP;
            default -> 0;
        };
    }
}
