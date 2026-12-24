package dev.mobarena.fullmod.data;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.data.DataJson.*;

/** Shared classification for the optional, one-release cursor target intent. */
public final class TargetCastRules {
    private TargetCastRules() {}
    public static final double BLINK_RANGE = 4;

    /** A held charge is a gameplay action. Stored uses ("charges") are a separate mechanic. */
    public static boolean heldCharge(JsonObject skill) {
        return skill != null && skill.has("charge") && !obj(skill, "charge").isEmpty();
    }

    /** The server's slot cooldown already accounts for recasts, available stock and training mode. */
    public static boolean canBeginPreview(JsonObject skill, int slotCooldown) {
        return slotCooldown <= 0 || !heldCharge(skill);
    }

    /** A rejected or already completed hold cannot become a minimum-power cast on key-up. */
    public static boolean canReleasePreview(JsonObject skill, boolean matchingPress) {
        return matchingPress || !heldCharge(skill);
    }

    /** Unit locks, ground areas and drags own distinct intents. Other directional casts use a floor ray. */
    public static boolean directionalCursor(JsonObject skill) {
        if (skill == null || skill.has("drag") || groundPoint(skill) || cursorLanding(skill)
                || pointTarget(skill) || instantSelf(skill) || previewSelf(skill)) return false;
        var area = obj(skill, "area");
        String shape = str(area, "shape", ""), anchor = str(area, "anchor", "fixed");
        // A stationary self-centred cast remains usable with the cursor directly on the hero.
        if ((shape.equals("sphere") || shape.equals("ring")) && (anchor.equals("fixed") || anchor.equals("follow")))
            return directionOnlyMove(skill) || area.has("advance") || area.has("forwardOffset");
        return true;
    }

    /** Directions are measured from the hero's feet, never from the camera or a movement packet. */
    public static Vec3 cursorHeading(Vec3 feet, Vec3 request) {
        if (!finitePoint(feet) || !finitePoint(request)) return null;
        Vec3 flat = request.subtract(feet).multiply(1, 0, 1);
        return flat.horizontalDistanceSqr() > .0025 ? flat.normalize() : null;
    }

    /** Open-ground blink keeps a short pick. Only the authoritative wall resolver may extend it. */
    public static Vec3 blinkPoint(Vec3 feet, Vec3 request) {
        if (cursorHeading(feet, request) == null) return null;
        return clampGroundPoint(feet, new Vec3(request.x, feet.y, request.z), BLINK_RANGE);
    }

    public static boolean groundPoint(JsonObject skill) {
        return skill != null && str(obj(skill, "area"), "anchor", "").equals("ground");
    }

    /** Only caster movement gets a terrain-only cursor. Never extend this to locks or ordinary areas. */
    public static boolean groundVault(JsonObject skill) {
        if (!groundPoint(skill)) return false;
        var special = obj(skill, "v9");
        return bool(obj(skill, "travel"), "targetGround", false)
                || special.has("jumpChain") || special.has("splitSlam")
                || array(skill, "effects").asList().stream().anyMatch(row -> switch (str(row.getAsJsonObject(), "type", "")) {
                    case "dragon_form_shift", "creeper_crowstorm_ambush",
                            "stormbringer_leap", "mutant_unstoppable_rush" -> true;
                    default -> false;
                });
    }

    public static boolean directionOnlyMove(JsonObject skill) {
        if (skill == null || skill.has("drag") || pointTarget(skill)) return false;
        if (skill.has("travel")) return !groundPoint(skill) && !cursorLanding(skill);
        for (var e : array(skill, "effects")) {
            JsonObject effect = e.getAsJsonObject();
            if (!str(effect, "target", "self").equals("self")) continue;
            switch (str(effect, "type", "")) {
                case "dash", "recoil", "dragon_form_shift" -> { return true; }
                case "blink" -> { if (!str(effect, "key", "").equals("return")) return true; }
            }
        }
        return false;
    }

    /** Show the radius on hold without making self-centred buffs depend on a cursor pick. */
    public static boolean previewSelf(JsonObject skill) {
        if (skill == null || skill.has("area") || skill.has("travel") || skill.has("drag")) return false;
        for (var row : array(skill, "effects")) {
            switch (str(row.getAsJsonObject(), "type", "")) {
                case "caravan_mount", "bodyguard_bond", "consume_summon_blast", "burrow_tunnel", "swap_decoy",
                        "dragon_perch_cataclysm", "toxic_expunge_v20",
                        "phantom_rend_rip", "gunpowder_siphon_drain",
                        "shulker_levitate_field", "shulker_singularity", "blaze_ember_siphon",
                        "wither_soul_eclipse", "husk_sandstorm_domain", "golem_anti_dash_dome",
                        "villager_warning_bell", "rider_whirl_halberd", "rider_lightning_ring" -> { return true; }
            }
        }
        return false;
    }

    /** A skill without an area can still need the cursor, e.g. a dash, a projectile or an ice wall. */
    public static boolean instantSelf(JsonObject skill) {
        if (skill == null || skill.has("charge") || skill.has("area") || skill.has("drag")
                || skill.has("travel") || pointTarget(skill) || previewSelf(skill)) return false;
        for (var row : array(skill, "effects")) {
            JsonObject effect = row.getAsJsonObject();
            switch (str(effect, "type", "")) {
                case "dash", "recoil", "object", "terrain", "break_wall",
                        "coin_toss", "alchemical_splash", "damage_store_release",
                        "dragon_fireball_pool", "dragon_form_shift", "magic_box_fate_call",
                        "shulker_shell_command", "shulker_teleport_box", "guardian_laser_tether",
                        "guardian_prism_node", "guardian_prism_slice", "guardian_fusion_beam",
                        "blaze_orbit_salvo", "blaze_fire_tripwire", "blaze_inferno_line",
                        "creaking_gaze_strike", "wither_blue_skull",
                        "ghast_pingpong_fireball", "ghast_resonance_bell", "ghast_artillery_ritual",
                        "silverfish_burrow_toggle", "silverfish_mana_void",
                        "vex_blade_perch", "vex_shadow_infest", "phantom_nightfall_raid", "warden_darkness_sonic",
                        "evoker_command_charge", "evoker_summon_soldier", "evoker_jaw_intersect",
                        "zombie_flesh_abomination", "cave_twin_fang", "cave_wall_tripwire", "cave_petrify_cone",
                        "drowned_harpoon_pull", "drowned_phantom_dash", "drowned_x_execute",
                        "husk_quicksand_vortex", "husk_sand_pool", "bee_binding_sting", "bee_ripening_hive",
                        "bee_pollen_shield", "bee_berserk_cloud", "witch_alch_puddle", "witch_cauldron_brew",
                        "jockey_web_swing", "jockey_pounce_net", "jockey_hunt_field",
                        "giant_rock_ridge", "giant_rock_door", "giant_titan_clap",
                        "breeze_rocket_charge", "breeze_wind_wall", "breeze_air_dive", "breeze_gale_corridor",
                        "elder_bullet_time", "golem_hero_drop", "villager_golden_apple", "villager_tether_chain",
                        "horse_phantom_saddle", "horse_cavalry_highway", "mutant_live_throw", "mutant_unstoppable_rush",
                        "zoglin_blood_frenzy", "zoglin_clear_roar", "zoglin_undying_rage",
                        "rabbit_vital_leap", "rabbit_vital_spin", "vindicator_guillotine",
                        "nautilus_anchor_hook", "nautilus_shell_roll", "nautilus_depth_charge",
                        "brute_shield_shatter", "slime_billiard_slam", "hoglin_ram_push",
                        "hoglin_double_charge", "camel_dune_leap" -> { return false; }
                case "blink" -> { if (!str(effect, "key", "").equals("return")) return false; }
                case "summon" -> { if (rushTicks(effect) > 0) return false; }
            }
        }
        return true;
    }

    public static double rushSpeed(String hero) {
        return "spider".equals(hero) ? .20 : .25;
    }

    /** Travel of a straight-running decoy in open terrain, in legacy 20 Hz units. */
    public static double rushDistance(String hero, JsonObject effect) {
        return rushSpeed(hero) * rushTicks(effect);
    }

    private static int rushTicks(JsonObject effect) {
        var summon = obj(effect, "summon");
        if (!"decoy".equals(str(summon, "behavior", ""))) return 0;
        return Math.max(0, Math.min(integer(summon, "rushTicks", 0), integer(effect, "duration", 0)));
    }

    /** A kick or web left at takeoff hits independently of the chosen escape heading. */
    public static boolean freeTakeoff(JsonObject skill) {
        return str(obj(skill, "travel"), "impact", "").equals("field")
                && str(obj(skill, "area"), "anchor", "fixed").equals("fixed");
    }

    public static double landingDistance(JsonObject skill) {
        var travel = obj(skill, "travel");
        return str(travel, "impact", "").equals("landing") && !bool(travel, "targetGround", false)
                ? num(travel, "distance", 5) * SkillValues.movementScale(skill) : 0;
    }

    /** Circular jumps are ground picks with a swept arc. Cone bites, charge lengths,
     * takeoff effects and projectiles intentionally keep their own targeting rules. */
    public static boolean cursorLanding(JsonObject skill) {
        if (skill == null || !skill.has("travel") || landingDistance(skill) <= 0) return false;
        var area = obj(skill, "area");
        return str(area, "anchor", "fixed").equals("fixed") && str(area, "shape", "").equals("sphere");
    }

    /** Ignore client height. Only the local world's supporting blocks determine landing Y. */
    public static Vec3 landingPoint(JsonObject skill, Vec3 feet, Vec3 request) {
        if (!cursorLanding(skill) || !finitePoint(request) || !finitePoint(feet)) return null;
        return clampGroundPoint(feet, new Vec3(request.x, feet.y, request.z), landingDistance(skill));
    }

    /** The crosshair projects to the foot plane. A level or raised view uses full reach. */
    public static Vec3 landingRay(JsonObject skill, Vec3 feet, Vec3 eye, Vec3 look) {
        if (!finitePoint(feet) || !finitePoint(eye) || !validDirection(look)) return null;
        double maximum = landingDistance(skill);
        Vec3 flat = look.multiply(1, 0, 1);
        double range = look.y < -1e-6 ? Math.max(0, (eye.y - feet.y) / -look.y) * flat.length() : maximum;
        return landingPoint(skill, feet, feet.add(flat.normalize().scale(Math.min(maximum, range))));
    }

    /** A filled circle can be centered directly on its target, even if encoded as a zero-hole ring. */
    public static double groundAimOffset(JsonObject area) {
        if (!str(area, "shape", "").equals("ring") || num(area, "centerRadius", 0) > 0) return 0;
        double radius = num(area, "radius", 2.5), inner = num(area, "innerRadius", radius / 2);
        return inner > 0 ? (radius + inner) / 2 : 0;
    }

    /** Object projectiles have their own flight range, independent of the caster's pulse radius. */
    public static double missileRange(JsonObject effect) {
        if (!str(effect, "type", "").equals("object")) return 0;
        double fallback = switch (str(effect, "key", "")) {
            case "bank" -> 12;
            case "feint" -> 18;
            case "tear", "salvo" -> 24;
            default -> 0;
        };
        return fallback == 0 ? 0 : num(obj(effect, "object"), "range", fallback);
    }

    /** Clamp the picked location to the caster's ground circle, retaining nearby cursor coordinates. */
    public static Vec3 clampGroundPoint(Vec3 casterFeet, Vec3 requested, double range) {
        if (!finitePoint(casterFeet) || !finitePoint(requested) || !Double.isFinite(range) || range <= 0) return null;
        double distance = requested.subtract(casterFeet).horizontalDistance();
        return distance > range ? casterFeet.lerp(requested, range / distance) : requested;
    }

    /** A remote ledge's height must not move a same-layer probe away from the floor at the range edge. */
    public static Vec3 groundProbe(Vec3 origin, Vec3 requested, double range, double support, boolean crossLayers) {
        Vec3 point = clampGroundPoint(origin, requested, range);
        if (point == null || !Double.isFinite(support)) return null;
        return crossLayers || point.equals(requested) ? point : new Vec3(point.x, support, point.z);
    }

    private static boolean finitePoint(Vec3 point) {
        return point != null && Double.isFinite(point.lengthSqr())
                && Math.abs(point.x) <= 30_000_000 && Math.abs(point.z) <= 30_000_000;
    }

    public static boolean pointTarget(JsonObject skill) {
        if (skill == null || skill.has("drag")) return false;
        if (obj(skill, "v9").has("targetRetreat")) return true;
        if (skill.has("area")) return str(obj(skill, "area"), "anchor", "fixed").equals("lock");
        return array(skill, "effects").asList().stream().anyMatch(row -> {
            JsonObject effect = row.getAsJsonObject();
            String target = str(effect, "target", "self");
            return !str(effect, "type", "").equals("visual") && target.equals("enemy");
        });
    }

    public static boolean releasePhase(int phase) {
        return phase == Wire.CAST || phase == Wire.CAST_RELEASE || phase == Wire.CAST_RELEASE_MANUAL;
    }

    public static boolean validDirection(Vec3 direction) {
        if (direction == null || !Double.isFinite(direction.x) || !Double.isFinite(direction.y) || !Double.isFinite(direction.z)) return false;
        double length = direction.lengthSqr();
        return length >= .25 && length <= 4;
    }
}
