package dev.mobarena.fullmod.data;

import com.google.gson.JsonObject;
import static dev.mobarena.fullmod.data.DataJson.*;

/** Nominal bounds for a directly aimed skill. Collision and recipient checks still run at release. */
public final class SkillAimProfile {
    private SkillAimProfile() {}

    public static final double LIGHTNING_RADIUS = .9;

    public static boolean lightningContact(double reach, double targetRadius, double centerDistanceSqr) {
        double edge = reach + LIGHTNING_RADIUS + targetRadius;
        return centerDistanceSqr <= edge * edge + 1e-9;
    }

    /** The projectile's first range is distinct from its subsequent 4.6-block chain radius. */
    public static double signatureReach(JsonObject effect) {
        return switch (str(effect, "type", "")) {
            case "ball_lightning_arc" -> num(effect, "length", 8.2);
            case "pressurized_shell", "mega_creeper_detonate", "magnetic_ion_field",
                    "living_thunderstorm", "dragon_perch_cataclysm", "venom_expunge" -> num(effect, "radius", 0);
            default -> 0;
        };
    }

    public static double blastRadius(JsonObject effect, double powder) {
        double radius = num(effect, "radius", 0);
        if (powder < 50) return radius;
        return radius + switch (str(effect, "type", "")) {
            case "mega_creeper_detonate" -> .5;
            case "sticky_tnt_toss" -> .45;
            default -> 0;
        };
    }

    public static boolean offensiveField(JsonObject effect) {
        return switch (str(effect, "type", "")) {
            case "mirror_volley", "spore_mushroom_trap", "miasma_bog_domain",
                    "solar_lens_beacon", "sticky_tnt_toss", "dragon_fireball_pool" -> true;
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
