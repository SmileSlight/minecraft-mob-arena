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
            case "creaking", "hoglin", "zoglin", "giant", "parched" -> slot == 1;
            case "illusioner", "endermite" -> slot == 2;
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
            case "bogged", "breeze", "evoker", "husk", "vindicator", "zombie_nautilus" -> true;
            default -> false;
        };
    }

    /** Read the spell's actual bonus conditions, including self vs. enemy and caster ownership. */
    static boolean primed(JsonObject skill, ServerPlayer player, LivingEntity enemy) {
        for (var row : arr(skill, "effects")) {
            var effect = row.getAsJsonObject();
            if (effect.has("condition") && activeBonus(obj(effect, "condition"), player, enemy)) return true;
        }
        return false;
    }

    private static boolean activeBonus(JsonObject condition, ServerPlayer player, LivingEntity enemy) {
        String key = str(condition, "key", "");
        var subject = "self".equals(str(condition, "subject", "target")) ? player : enemy;
        return switch (str(condition, "type", "")) {
            case "buff" -> ArenaStatuses.stacks(subject, key) >= integer(condition, "value", 1);
            case "owned_buff" -> ArenaStatuses.hasFrom(subject, key, player);
            // The choice precedes the cast. Payment is checked again by ArenaSkills at release.
            case "consumed_buff" -> ArenaStatuses.stacks(player, key) > 0;
            case "any" -> {
                for (var child : arr(condition, "children"))
                    if (activeBonus(child.getAsJsonObject(), player, enemy)) yield true;
                yield false;
            }
            default -> false;
        };
    }

    /** Zero reserves the spell for ally aid, withdrawal or a later engagement. */
    static int priority(String key, double distance, boolean inBasicRange, boolean duel, double hp, double targetHp,
                        boolean primed) {
        return switch (key) {
            // Reserve missing-health strikes until the target is wounded. Never blink past a point-blank target.
            case "endermite/r", "vindicator/r" -> targetHp <= .38 ? FINISH : 0;
            case "endermite/e" -> SETUP;
            case "endermite/w" -> distance > 3.2 && distance <= 7.4 ? 81 : 0;
            case "endermite/q" -> primed ? COMBO : 62;
            // The backstab refunds the dash only against our own armor break. Use W → E if Q misses.
            case "vex/q" -> duel || distance >= 3 ? 87 : 44;
            case "vex/w" -> duel && distance <= 4 ? SETUP : 0;
            case "vex/e" -> primed ? COMBO : 66;
            case "vex/r" -> primed ? COMBO : 0;

            // Marksmen keep their retreat tools for divers. The poison archer roots before shooting.
            case "bogged/w" -> primed ? COMBO : 57;
            case "bogged/q" -> primed ? 94 : 63;
            case "bogged/r" -> primed || targetHp < .4 ? 82 : 49;
            case "bogged/e", "illusioner/e" -> duel ? PEEL : 0;
            case "illusioner/q" -> primed ? COMBO : 69;
            case "illusioner/w" -> 0;
            case "illusioner/r" -> 82;
            case "parched/e" -> inBasicRange ? 86 : 0;
            case "parched/w" -> SETUP;
            case "parched/q" -> primed ? COMBO : 60;
            case "parched/r" -> primed ? PEEL : targetHp < .4 ? 82 : 46;

            // Control and healing. The defensive selection pass already considered endangered allies.
            case "shulker/q" -> 82;
            case "shulker/w" -> primed ? COMBO : 66;
            case "shulker/r" -> SETUP;
            case "shulker/e", "witch/w" -> 0;
            case "witch/q", "zombie_villager/q" -> SETUP;
            case "witch/e" -> primed || hp < .5 ? PEEL : 60;
            case "witch/r" -> 72;
            // The healing flask also spends the caster's health. Save it for allies unless finishing safely.
            case "zombie_villager/w" -> duel && targetHp < .25 && hp > .65 ? 52 : 0;
            case "zombie_villager/r" -> primed ? COMBO : 68;
            case "zombie_villager/e" -> duel && distance < 4 ? PEEL : 0;
            case "zombie_nautilus/q", "breeze/q", "evoker/q" -> primed ? COMBO : 63;
            case "zombie_nautilus/w" -> 67;
            case "zombie_nautilus/e", "breeze/w", "evoker/e" -> duel ? PEEL : 35;
            case "zombie_nautilus/r", "evoker/r" -> 74;
            case "evoker/w" -> 65;
            case "breeze/e" -> hp > .55 && distance >= 3.5 ? 68 : 0;
            case "breeze/r" -> 61;

            // Frontliners get into the short follow-up zone, then use their mark before displacing again.
            case "creaking/e", "hoglin/e", "camel_husk/q" -> distance >= 3.5 ? 88 : 0;
            case "creaking/w", "hoglin/w", "zoglin/w", "giant/w" -> SETUP;
            case "creaking/q", "hoglin/q", "zoglin/q", "giant/q", "camel_husk/e" -> primed ? COMBO : 57;
            case "creaking/r", "hoglin/r", "giant/r", "camel_husk/r" -> 75;
            case "camel_husk/w" -> duel && hp < .75 ? 72 : 0;
            case "zoglin/e" -> distance >= 3.5 ? 88 : 43;
            case "zoglin/r" -> hp < .65 ? 89 : 78;
            case "giant/e" -> 80;
            case "vindicator/q" -> primed ? COMBO : 60;
            case "vindicator/w" -> primed ? 95 : 67;
            case "vindicator/e" -> duel && hp < .7 ? PEEL : 62;
            case "husk/w" -> 74;
            case "husk/e" -> duel ? 69 : 41;
            case "husk/q" -> primed ? COMBO : 61;
            case "husk/r" -> primed ? 88 : 58;
            case "zombie_horse/e" -> duel && distance < 7 ? 91 : 0;
            case "zombie_horse/w" -> distance >= 2.6 ? 86 : 0;
            case "zombie_horse/q" -> primed ? COMBO : 66;
            case "zombie_horse/r" -> SETUP;
            default -> 0;
        };
    }
}
