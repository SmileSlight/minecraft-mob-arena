package dev.mobarena.fullmod.data;

import com.google.gson.JsonObject;
import static dev.mobarena.fullmod.data.DataJson.*;

/** Nominal bounds for a directly aimed skill. Collision and recipient checks still run at release. */
public final class SkillAimProfile {
    private SkillAimProfile() {}

    /** Effect-only casts have no area from which to infer the nominal reach. */
    public static double signatureReach(JsonObject effect) {
        return switch (str(effect, "type", "")) {
            case "dragon_perch_cataclysm", "toxic_expunge_v20",
                    "phantom_rend_rip", "gunpowder_siphon_drain",
                    "blaze_ember_siphon", "husk_sandstorm_domain", "villager_warning_bell",
                    "rider_whirl_halberd", "rider_lightning_ring" -> num(effect, "radius", 0);
            case "magic_box_fate_call" -> num(effect, "length", 6.5);
            default -> 0;
        };
    }

    public static boolean offensiveField(JsonObject effect) {
        return switch (str(effect, "type", "")) {
            case "dragon_fireball_pool",
                    "pierce_stack_transfer", "mirror_sentinel_patrol", "ricochet_slug_shot",
                    "solar_cone_barrage", "sky_splitter_bolt", "creeper_crowstorm_ambush",
                    "stormbringer_leap",
                    "shulker_shell_command", "shulker_levitate_field", "shulker_singularity",
                    "guardian_laser_tether", "guardian_prism_slice", "guardian_fusion_beam",
                    "blaze_orbit_salvo", "blaze_fire_tripwire", "blaze_inferno_line",
                    "creaking_gaze_strike", "wither_blue_skull", "wither_soul_eclipse",
                    "ghast_pingpong_fireball", "ghast_resonance_bell", "ghast_artillery_ritual",
                    "silverfish_mana_void", "vex_blade_perch", "phantom_nightfall_raid",
                    "warden_darkness_sonic", "evoker_command_charge", "evoker_jaw_intersect",
                    "cave_petrify_cone", "drowned_harpoon_pull", "drowned_x_execute",
                    "husk_quicksand_vortex", "bee_binding_sting", "bee_berserk_cloud",
                    "witch_alch_puddle", "witch_cauldron_brew",
                    "jockey_hunt_field", "giant_rock_ridge", "giant_titan_clap",
                    "breeze_rocket_charge", "breeze_gale_corridor", "nautilus_anchor_hook",
                    "nautilus_depth_charge", "brute_shield_shatter" -> true;
            default -> false;
        };
    }

    /** An effect-only cast can still have a directional footprint. Keep the authored bounds. */
    public static double punchReach(JsonObject effect) {
        return str(effect, "type", "").equals("damage_store_release")
                ? Math.clamp(num(effect, "length", 4.8), 2.5, 8.0) : 0;
    }

    public static double punchWidth(JsonObject effect) {
        return Math.clamp(num(effect, "width", 2.8), 1.4, 5.0);
    }

    /** Signed distance from the facing direction. Other stages of the same cast do not use the cursor. */
    public static double stageMovement(String hero, JsonObject skill, int recastTicks) {
        if (skill == null || !skill.has("recast")) return 0;
        for (var row : array(skill, "effects")) {
            var effect = row.getAsJsonObject();
            switch (str(effect, "type", "")) {
                case "parasite_attach" -> { if (recastTicks > 0) return 2.1; }
                case "swap_decoy" -> {
                    if (recastTicks <= 0 && "spider".equals(hero)) return -Math.clamp(num(effect, "retreatDistance", 3.2), 0, 8);
                }
            }
        }
        return 0;
    }

    public static JsonObject chargedArea(JsonObject skill, int heldTicks) {
        if (!skill.has("charge")) return obj(skill, "area").deepCopy();
        JsonObject charge = obj(skill, "charge");
        double low = num(charge, "minMultiplier", 1), high = num(charge, "maxMultiplier", low);
        double fraction = Math.clamp(heldTicks / Math.max(1, num(charge, "maxTicks", 1)), 0, 1);
        return SkillShapeGeometry.resolveArea(skill, Math.clamp(low + (high - low) * fraction, .1, 8));
    }

    /** Moving discs sweep a corridor. A stationary takeoff burst never does. */
    public static double sweepDistance(JsonObject skill, JsonObject area) {
        var travel = obj(skill, "travel");
        return str(area, "anchor", "").equals("follow") && str(area, "shape", "sphere").equals("sphere")
                && str(travel, "impact", "").equals("field")
                ? num(travel, "distance", 5) * SkillValues.movementScale(skill) : 0;
    }

    public static double fieldReach(JsonObject skill, JsonObject area) {
        if (area.has("advance")) return SkillShapeGeometry.advancePulseReach(area);
        if (area.has("forwardOffset")) return SkillShapeGeometry.forwardEllipseReach(area);
        double length = num(area, "length", 0);
        if (area.has("ricochet")) return Math.min(length, num(obj(area, "ricochet"), "totalLength", length));
        if (str(area, "shape", "").equals("line_fan")) length += num(area, "endLength", 4);
        return Math.max(num(area, "radius", 2.5), length)
                + TargetCastRules.landingDistance(skill) + sweepDistance(skill, area);
    }

    public static double pathReach(JsonObject area) {
        double travel = 0;
        for (var row : array(area, "path")) {
            var node = row.getAsJsonObject();
            travel = Math.max(travel, Math.hypot(num(node, "x", 0), num(node, "z", 0)));
        }
        return travel + Math.max(num(area, "radius", 0), num(area, "length", 0));
    }

    public static double rayHeight(JsonObject area, double fallback) {
        return num(obj(area, "ricochet"), "originHeight", num(area, "originHeight", fallback));
    }
}
