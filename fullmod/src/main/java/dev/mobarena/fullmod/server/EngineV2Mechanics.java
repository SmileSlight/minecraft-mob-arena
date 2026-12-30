package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Unified Engine V2 dispatcher for the 0.23.0 A+ 52-hero refactor. */
public final class EngineV2Mechanics {
    public static final Set<String> EFFECT_TYPES = Set.of(
            // Module 1: Spatial Anchors, Prisms, Orbits & Turrets
            "shulker_shell_command", "shulker_levitate_field", "shulker_teleport_box", "shulker_singularity",
            "guardian_laser_tether", "guardian_prism_node", "guardian_prism_slice", "guardian_fusion_beam",
            "blaze_orbit_salvo", "blaze_fire_tripwire", "blaze_ember_siphon", "blaze_inferno_line",
            "creaking_heart_plant", "creaking_gaze_strike",
            "wither_blue_skull", "wither_soul_eclipse",
            // Module 2: Artillery, Wall-Phase, Burrow & Darkness Planes
            "ghast_pingpong_fireball", "ghast_resonance_bell", "ghast_mist_recoil", "ghast_artillery_ritual",
            "silverfish_burrow_toggle", "silverfish_mana_void",
            "vex_spin_slash", "vex_wall_phase", "vex_blade_perch", "vex_shadow_infest",
            "phantom_dusk_glide", "phantom_sleep_mist", "phantom_nightfall_raid", "warden_darkness_sonic",
            // Module 3: Squads, Biomes, Grey Health, Berserk & Alchemy
            "evoker_command_charge", "evoker_summon_soldier", "evoker_jaw_intersect",
            "zombie_grave_raise", "zombie_grave_cage", "zombie_flesh_abomination",
            "cave_twin_fang", "cave_toxic_mire", "cave_wall_tripwire", "cave_petrify_cone",
            "drowned_harpoon_pull", "drowned_tidal_swim", "drowned_phantom_dash", "drowned_x_execute",
            "husk_quicksand_vortex", "husk_sand_pool", "husk_sandstorm_domain",
            "bee_binding_sting", "bee_ripening_hive", "bee_pollen_shield", "bee_berserk_cloud",
            "witch_alch_puddle", "witch_cauldron_brew",
            // Module 4: Physics, Mount Split-HP, Anti-Dash, Bullet Time & Bailout
            "jockey_web_swing", "jockey_wall_perch", "jockey_pounce_net", "jockey_hunt_field",
            "giant_rock_ridge", "giant_rock_door", "giant_titan_clap", "giant_mountain_quake",
            "breeze_rocket_charge", "breeze_wind_wall", "breeze_air_dive", "breeze_gale_corridor",
            "elder_bullet_time", "golem_anti_dash_dome", "golem_shoulder_charge", "golem_hero_drop",
            "villager_golden_apple", "villager_tether_chain", "villager_warning_bell",
            "horse_soul_hook", "horse_phantom_saddle", "horse_bridle_charge", "horse_cavalry_highway",
            "mutant_live_throw", "mutant_unstoppable_rush",
            "zoglin_bone_pounce", "zoglin_blood_frenzy", "zoglin_clear_roar", "zoglin_undying_rage",
            "rabbit_vital_leap", "rabbit_vital_spin",
            "vindicator_apprehend", "vindicator_guillotine",
            "rider_whirl_halberd", "rider_lightning_ring", "rider_devastating_charge",
            "nautilus_anchor_hook", "nautilus_shell_roll", "nautilus_riptide_rings", "nautilus_depth_charge",
            "brute_shield_shatter", "brute_ragnarok",
            "wither_fiora_parry", "magma_slingshot", "magma_caldera_bounce",
            "slime_billiard_slam", "hoglin_ram_push", "hoglin_double_charge", "camel_dune_leap"
    );

    public static final Set<String> MOBILITY_EFFECTS = Set.of(
            "ghast_mist_recoil", "phantom_dusk_glide",
            "vex_spin_slash", "vex_blade_perch", "vex_shadow_infest", "phantom_nightfall_raid",
            "drowned_phantom_dash", "husk_sand_pool", "bee_pollen_shield",
            "jockey_web_swing", "jockey_wall_perch", "jockey_pounce_net",
            "breeze_air_dive", "golem_shoulder_charge", "golem_hero_drop",
            "horse_bridle_charge", "horse_cavalry_highway",
            "mutant_unstoppable_rush", "zoglin_bone_pounce", "zoglin_undying_rage",
            "rabbit_vital_leap", "rabbit_vital_spin", "vindicator_guillotine",
            "nautilus_shell_roll", "magma_slingshot", "hoglin_ram_push", "hoglin_double_charge", "camel_dune_leap"
    );

    /** Returns true when an Engine V2 effect drives its own ServerMotion dash/flight, so legacy JSON travel must not double-dash. */
    public static boolean ownsMotion(JsonObject skill) {
        if (skill == null || !skill.has("effects")) return false;
        for (var elem : skill.getAsJsonArray("effects")) {
            if (!elem.isJsonObject()) continue;
            var obj = elem.getAsJsonObject();
            if (obj.has("type") && MOBILITY_EFFECTS.contains(obj.get("type").getAsString())) return true;
        }
        return false;
    }

    /** Returns true when every effect of the skill is implemented directly by Engine V2 (no legacy Zone or Page1-4 VFX). */
    public static boolean ownsCast(JsonObject skill) {
        if (skill == null || !skill.has("effects")) return false;
        var arr = skill.getAsJsonArray("effects");
        if (arr.isEmpty()) return false;
        for (var elem : arr) {
            if (!elem.isJsonObject()) return false;
            var obj = elem.getAsJsonObject();
            if (!obj.has("type") || !EFFECT_TYPES.contains(obj.get("type").getAsString())) return false;
        }
        return true;
    }

    // Shared Engine V2 Status Keys
    public static final String STATUS_PRISM_BRAND = "guardian_prism_brand_v23";
    public static final String STATUS_BLAZE_OVERHEAT = "blaze_overheat_v23";
    public static final String STATUS_GHAST_ARTILLERY = "ghast_artillery_v23";
    public static final String STATUS_SILVERFISH_BURROW = "silverfish_burrowed_v23";
    public static final String STATUS_VEX_WALL_PHASE = "vex_wall_phase_v23";
    public static final String STATUS_PHANTOM_MARK = "phantom_blood_mark_v23";
    public static final String STATUS_NEARSIGHT = "nightfall_nearsight_v23";
    public static final String STATUS_HUSK_GRIEVOUS = "husk_drain_grievous_v23";
    public static final String STATUS_BEE_BERSERK = "bee_berserk_v23";
    public static final String STATUS_JOCKEY_DISMOUNT = "jockey_dismounted_v23";
    public static final String STATUS_ELDER_FATIGUE = "elder_mining_fatigue_v23";
    public static final String STATUS_BAILOUT = "villager_bailout_v23";
    public static final String STATUS_BAILOUT_BURN = "villager_bailout_burn_v23";
    public static final String STATUS_ZOGLIN_FRENZY = "zoglin_frenzy_v23";
    public static final String STATUS_ZOGLIN_UNDYING = "zoglin_undying_v23";
    public static final String STATUS_VIND_BLEED = "vindicator_bleed_v23";
    public static final String STATUS_VIND_FURY = "vindicator_blood_fury_v23";
    public static final String STATUS_MUTANT_REVENGE = "mutant_revenge_v23";
    public static final String STATUS_MASTERWORK = "villager_masterwork_v23";

    private static int hitDepth;
    private static int healDepth;
    private static Vec3 activeCastHeading;
    private static double activeCastScale = 1.0;

    static void beginCast(Vec3 heading, double scale) {
        activeCastHeading = heading;
        activeCastScale = Double.isFinite(scale) ? Math.clamp(scale, 0.05, 8.0) : 1.0;
    }

    static void endCast() {
        activeCastHeading = null;
        activeCastScale = 1.0;
    }

    static double castScale() {
        return activeCastScale;
    }

    static boolean heroTarget(LivingEntity entity) {
        return entity instanceof ServerPlayer || entity instanceof TrainingDummy;
    }

    /** Works inside both match arenas and the training court / hub (where MatchRooms.arena is null). */
    static boolean dash(ServerPlayer owner, Vec3 dir, double range, int ticks, float arc) {
        return dash(owner, dir, range, ticks, arc, null);
    }

    static boolean dash(ServerPlayer owner, Vec3 dir, double range, int ticks, float arc, ServerMotion.DashStep step) {
        if (owner == null || dir == null || !ArenaStatuses.canDash(owner)) return false;
        Vec3 flat = dir.multiply(1, 0, 1);
        if (flat.lengthSqr() < 1e-4) return false;
        Vec3 heading = flat.normalize();
        if (MatchRooms.arena(owner) != null) {
            return ServerMotion.arenaDash(owner, heading, range, ticks, arc, step);
        }
        return ServerMotion.travel(owner, heading, range, ticks, arc, step) != null;
    }

    static Vec3 castHeading() {
        return activeCastHeading;
    }

    private EngineV2Mechanics() {}

    /** Pre-cast validation before windup/cooldown/animation begins (Iron Golem R ally check, Evoker 0-soldier gate, etc.). */
    public static boolean canCast(ServerPlayer owner, String id, JsonObject skill, LivingEntity target, Vec3 center, long now) {
        if (owner == null || !owner.isAlive() || skill == null || !skill.has("effects")) return true;
        if (!EngineV2PhysicsBailout.canCast(owner, id, skill, target, center, now)) return false;
        return EngineV2SquadsBiomes.canCast(owner, id, skill, target, center, now);
    }

    /** Owner-private recast / artillery / beam channel progress bars. */
    static JsonObject ownerProgressSnapshot(ServerPlayer owner, long now) {
        if (owner == null || !owner.isAlive()) return null;
        JsonObject dragon = DragonRework.ownerProgressSnapshot(owner, now);
        if (dragon != null) return dragon;
        JsonObject spatial = EngineV2SpatialAnchors.ownerProgressSnapshot(owner, now);
        if (spatial != null) return spatial;
        return EngineV2ArtilleryPlanes.ownerProgressSnapshot(owner, now);
    }

    public static boolean executeEffect(ArenaSkills skills, ServerPlayer owner, ArenaSummons summons, String id,
                                        JsonObject effect, LivingEntity target, double amount, int rank,
                                        Vec3 center, boolean passive, long now, Vec3 origin) {
        if (owner == null || !owner.isAlive() || MatchRooms.paused(owner)) return false;
        return switch (ArenaServer.heroId(owner)) {
            case "shulker", "guardian", "blaze", "creaking", "wither", "skeleton", "piglin" ->
                    EngineV2SpatialAnchors.executeEffect(skills, owner, summons, id, effect, target, amount, rank, center, passive, now, origin);
            case "ghast", "silverfish", "vex", "phantom", "warden" ->
                    EngineV2ArtilleryPlanes.executeEffect(skills, owner, summons, id, effect, target, amount, rank, center, passive, now, origin);
            case "evoker", "zombie", "cave_spider", "drowned", "husk", "bee", "witch" ->
                    EngineV2SquadsBiomes.executeEffect(skills, owner, summons, id, effect, target, amount, rank, center, passive, now, origin);
            case "spider_jockey", "giant", "breeze", "elder_guardian", "iron_golem",
                    "zombie_villager", "zombie_horse", "mutant_zombie", "zoglin", "killer_rabbit",
                    "vindicator", "skeleton_horse_rider", "zombie_nautilus", "piglin_brute",
                    "zombified_piglin", "wither_skeleton", "magma_cube", "slime", "hoglin", "camel_husk" ->
                    EngineV2PhysicsBailout.executeEffect(skills, owner, summons, id, effect, target, amount, rank, center, passive, now, origin);
            default -> false;
        };
    }

    public static void tickPlayer(ServerPlayer owner, ArenaSkills skills, long now) {
        if (owner == null || !owner.isAlive() || MatchRooms.paused(owner)) return;
        String hero = ArenaServer.heroId(owner);
        switch (hero) {
            case "shulker", "guardian", "blaze", "creaking", "wither", "skeleton", "piglin" ->
                    EngineV2SpatialAnchors.tickPlayer(owner, skills, now);
            case "ghast", "silverfish", "vex", "phantom", "warden" ->
                    EngineV2ArtilleryPlanes.tickPlayer(owner, skills, now);
            case "evoker", "zombie", "cave_spider", "drowned", "husk", "bee", "witch" ->
                    EngineV2SquadsBiomes.tickPlayer(owner, skills, now);
            case "spider_jockey", "giant", "breeze", "elder_guardian", "iron_golem",
                    "zombie_villager", "zombie_horse", "mutant_zombie", "zoglin", "killer_rabbit",
                    "vindicator", "skeleton_horse_rider", "zombie_nautilus", "piglin_brute",
                    "zombified_piglin", "wither_skeleton", "magma_cube", "slime", "hoglin", "camel_husk" ->
                    EngineV2PhysicsBailout.tickPlayer(owner, skills, now);
        }
        // Global cross-actor checks on any player (bailout burn decay, zombie horse saddle pull, bee hives/flowers, projectiles)
        EngineV2Projectile.tick(owner, now);
        EngineV2PhysicsBailout.tickGlobalPlayer(owner, now);
        EngineV2SquadsBiomes.tickGlobalPlayer(owner, now);
    }

    public static double modifyIncomingDamage(LivingEntity source, LivingEntity target, double amount,
                                              String kind, boolean projectile, boolean periodic, String skill) {
        if (amount <= 0 || !Double.isFinite(amount)) return amount;
        EngineV2ArtilleryPlanes.onIncomingDamage(target);
        amount = EngineV2PhysicsBailout.modifyIncomingDamage(source, target, amount, kind, projectile, periodic, skill);
        if (amount <= 0) return 0;
        amount = EngineV2SpatialAnchors.modifyIncomingDamage(source, target, amount, kind, projectile, periodic, skill);
        if (amount <= 0) return 0;
        return EngineV2SquadsBiomes.modifyIncomingDamage(source, target, amount, kind, projectile, periodic, skill);
    }

    public static boolean interceptProjectile(LivingEntity attacker, LivingEntity target, Vec3 incomingOrigin) {
        return EngineV2PhysicsBailout.interceptProjectile(attacker, target, incomingOrigin);
    }

    public static boolean interceptFatalDamage(DamageSource cause, LivingEntity target, double amount, boolean bypassAbsorption) {
        if (EngineV2PhysicsBailout.interceptFatalDamage(cause, target, amount, bypassAbsorption)) return true;
        return EngineV2SpatialAnchors.interceptFatalDamage(cause, target, amount, bypassAbsorption);
    }

    public static void onDamageDealt(ServerPlayer source, LivingEntity target, double dealt, double hpLoss,
                                     String kind, boolean basic, boolean critical, String skill) {
        if (hitDepth >= 3 || dealt <= 0) return;
        hitDepth++;
        try {
            EngineV2SpatialAnchors.onDamageDealt(source, target, dealt, hpLoss, kind, basic, critical, skill);
            EngineV2ArtilleryPlanes.onDamageDealt(source, target, dealt, hpLoss, kind, basic, critical, skill);
            EngineV2SquadsBiomes.onDamageDealt(source, target, dealt, hpLoss, kind, basic, critical, skill);
            EngineV2PhysicsBailout.onDamageDealt(source, target, dealt, hpLoss, kind, basic, critical, skill);
        } finally {
            hitDepth--;
        }
    }

    public static void onEntityDeath(LivingEntity dead, DamageSource source) {
        EngineV2SpatialAnchors.onEntityDeath(dead, source);
        EngineV2SquadsBiomes.onEntityDeath(dead, source);
        EngineV2PhysicsBailout.onEntityDeath(dead, source);
    }

    public static double modifyHeal(ServerPlayer source, LivingEntity target, double rawAfterRecovery, double preventedByGrievous) {
        if (healDepth >= 2) return rawAfterRecovery;
        healDepth++;
        try {
            double adjusted = EngineV2PhysicsBailout.modifyHeal(target, rawAfterRecovery);
            EngineV2SquadsBiomes.onPreventedHeal(target, preventedByGrievous);
            return adjusted;
        } finally {
            healDepth--;
        }
    }

    public static boolean interceptDash(ServerPlayer dasher, Vec3 from, Vec3 to, boolean voluntary) {
        return EngineV2PhysicsBailout.interceptDash(dasher, from, to, voluntary);
    }

    public static double projectileSpeedMultiplier(ServerPlayer shooter, Vec3 pos) {
        return EngineV2PhysicsBailout.projectileSpeedMultiplier(shooter, pos);
    }

    public static double statBonus(ServerPlayer owner, String key) {
        double b = EngineV2PhysicsBailout.statBonus(owner, key);
        b += EngineV2SpatialAnchors.statBonus(owner, key);
        b += EngineV2SquadsBiomes.statBonus(owner, key);
        return b;
    }

    public static double statMultiplier(ServerPlayer owner, String key) {
        return EngineV2SpatialAnchors.statMultiplier(owner, key)
                * EngineV2PhysicsBailout.statMultiplier(owner, key);
    }

    public static boolean mobileBasicWindup(ServerPlayer owner) {
        return EngineV2PhysicsBailout.mobileBasicWindup(owner);
    }

    public static double windupScale(ServerPlayer owner) {
        return ArenaStatuses.has(owner, "mining_fatigue") ? 1.35 : 1.0;
    }

    public static boolean immobile(LivingEntity target) {
        return target instanceof ServerPlayer p && EngineV2ArtilleryPlanes.artilleryRooted(p);
    }

    public static boolean wallPhasing(net.minecraft.world.entity.Entity entity) {
        return entity instanceof ServerPlayer p && ArenaStatuses.has(p, "wall_phase");
    }

    public static boolean canSee(ServerPlayer viewer, LivingEntity target) {
        if (!EngineV2ArtilleryPlanes.canSee(viewer, target)) return false;
        return EngineV2SquadsBiomes.canSee(viewer, target);
    }

    public static boolean canExplore(ServerPlayer viewer, Vec3 point) {
        return EngineV2ArtilleryPlanes.canExplore(viewer, point);
    }

    public static boolean grantsExtraVision(int side, MatchRoom room, Vec3 point) {
        return EngineV2SpatialAnchors.grantsVision(side, room, point)
                || EngineV2PhysicsBailout.grantsVision(side, room, point);
    }

    public static boolean recastAvailable(ServerPlayer owner, String skillId, JsonObject skill, long now) {
        String hero = ArenaServer.heroId(owner);
        return switch (hero) {
            case "ghast", "vex", "phantom" -> EngineV2ArtilleryPlanes.recastAvailable(owner, skillId, now);
            case "shulker", "guardian", "wither" -> EngineV2SpatialAnchors.recastAvailable(owner, skillId, now);
            case "zombie", "drowned" -> EngineV2SquadsBiomes.recastAvailable(owner, skillId, now);
            case "giant", "breeze", "zoglin", "hoglin", "camel_husk", "vindicator", "spider_jockey" ->
                    EngineV2PhysicsBailout.recastAvailable(owner, skillId, now);
            default -> true;
        };
    }

    public static void writeHudResources(JsonArray resources, ServerPlayer player, ArenaCombat actor, long now) {
        EngineV2SpatialAnchors.writeHud(resources, player, actor, now);
        EngineV2ArtilleryPlanes.writeHud(resources, player, actor, now);
        EngineV2SquadsBiomes.writeHud(resources, player, actor, now);
        EngineV2PhysicsBailout.writeHud(resources, player, actor, now);
    }

    public static void clearPlayer(ServerPlayer owner) {
        if (owner == null) return;
        EngineV2Projectile.clearPlayer(owner);
        EngineV2SpatialAnchors.clearPlayer(owner);
        EngineV2ArtilleryPlanes.clearPlayer(owner);
        EngineV2SquadsBiomes.clearPlayer(owner);
        EngineV2PhysicsBailout.clearPlayer(owner);
    }

    public static void reset() {
        EngineV2Projectile.reset();
        EngineV2SpatialAnchors.reset();
        EngineV2ArtilleryPlanes.reset();
        EngineV2SquadsBiomes.reset();
        EngineV2PhysicsBailout.reset();
        hitDepth = 0;
        healDepth = 0;
    }

    // ---- Shared Spatial Helpers ----
    static boolean available(ServerPlayer player) {
        return player != null && player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && !player.hasDisconnected() && !MatchParticipant.waiting(player) && ArenaServer.active(player);
    }

    static boolean alliedHero(ServerPlayer owner, ServerPlayer partner) {
        if (owner == null || partner == null || owner.level() != partner.level()
                || !available(owner) || !available(partner)) return false;
        if (owner == partner) return true;
        var room = MatchRooms.room(owner);
        if (room != MatchRooms.room(partner)) return false;
        return room != null ? room.active() && room.side(owner) >= 0 && room.side(owner) == room.side(partner)
                : owner.isAlliedTo(partner);
    }

    static boolean sameLayer(ServerPlayer owner, LivingEntity target) {
        return MatchRooms.arena(owner) == MatchRooms.arena(target)
                && (!ArenaGeometry.usePlanar(owner) || ArenaCombatLayers.same(owner, target));
    }

    static double distSqr(ServerPlayer owner, Vec3 a, Vec3 b) {
        return ArenaGeometry.usePlanar(owner) ? a.subtract(b).horizontalDistanceSqr() : a.distanceToSqr(b);
    }

    static Vec3 aimDir(ServerPlayer owner, Vec3 center) {
        if (center != null && center.subtract(owner.position()).horizontalDistanceSqr() > 0.16) {
            return center.subtract(owner.position()).multiply(1, 0, 1).normalize();
        }
        if (activeCastHeading != null && activeCastHeading.horizontalDistanceSqr() > 1e-4) {
            return activeCastHeading.multiply(1, 0, 1).normalize();
        }
        Vec3 forward = owner.getLookAngle().multiply(1, 0, 1);
        return forward.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : forward.normalize();
    }

    static List<LivingEntity> enemiesInRadius(ServerPlayer owner, Vec3 center, double radius) {
        double r2 = radius * radius;
        AABB box = ArenaGeometry.searchBox(owner, center, center, radius);
        return owner.level().getEntitiesOfClass(LivingEntity.class, box,
                c -> ArenaFields.recipient(owner, c, "enemy") && sameLayer(owner, c)
                        && distSqr(owner, c.position(), center) <= r2);
    }

    static List<ServerPlayer> alliesInRadius(ServerPlayer owner, Vec3 center, double radius, boolean includeSelf) {
        double r2 = radius * radius;
        AABB box = ArenaGeometry.searchBox(owner, center, center, radius);
        return owner.level().getEntitiesOfClass(ServerPlayer.class, box,
                p -> (includeSelf || p != owner) && alliedHero(owner, p) && sameLayer(owner, p)
                        && distSqr(owner, p.position(), center) <= r2);
    }

    static List<LivingEntity> enemiesOnLine(ServerPlayer owner, Vec3 start, Vec3 end, double width) {
        var hits = new ArrayList<>(owner.level().getEntitiesOfClass(LivingEntity.class,
                ArenaGeometry.searchBox(owner, start, end, width),
                c -> ArenaFields.recipient(owner, c, "enemy") && sameLayer(owner, c)
                        && Double.isFinite(ArenaGeometry.contactFraction(owner, c, start, end, width, false))));
        hits.sort(Comparator.comparingDouble(e -> ArenaGeometry.contactFraction(owner, e, start, end, width, false)));
        return hits;
    }

    static List<LivingEntity> enemiesInCone(ServerPlayer owner, Vec3 origin, Vec3 dir, double length, double halfAngleDeg) {
        double cosMin = Math.cos(Math.toRadians(halfAngleDeg));
        Vec3 flatDir = dir.multiply(1, 0, 1);
        if (flatDir.lengthSqr() < 1e-4) flatDir = new Vec3(0, 0, 1);
        else flatDir = flatDir.normalize();
        Vec3 heading = flatDir;
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : enemiesInRadius(owner, origin, length)) {
            Vec3 to = e.position().subtract(origin).multiply(1, 0, 1);
            double d2 = to.lengthSqr();
            if (d2 <= 0.85 * 0.85 || to.normalize().dot(heading) >= cosMin) out.add(e);
        }
        return out;
    }

    static LivingEntity nearestEnemy(ServerPlayer owner, Vec3 center, double radius) {
        return enemiesInRadius(owner, center, radius).stream()
                .min(Comparator.<LivingEntity, Boolean>comparing(e -> !(e instanceof ServerPlayer))
                        .thenComparingDouble(e -> distSqr(owner, e.position(), center)))
                .orElse(null);
    }

    static Vec3 findFloorSpot(ServerPlayer owner, Vec3 guess, Vec3 fallback) {
        if (!MotionCurve.finite(guess) || !owner.level().hasChunkAt(BlockPos.containing(guess))) return fallback;
        var floor = ArenaFields.clip(owner, guess.add(0, 1.8, 0), guess.add(0, -2.8, 0));
        if (floor.getType() != HitResult.Type.MISS && floor.getDirection() == Direction.UP) {
            Vec3 candidate = new Vec3(guess.x, floor.getLocation().y + 0.02, guess.z);
            if (owner.level().noCollision(owner, owner.getBoundingBox().move(candidate.subtract(owner.position())))) {
                return candidate;
            }
        }
        return fallback;
    }

    static Vec3 clampReach(Vec3 origin, Vec3 target, double maxReach) {
        if (target == null) return origin;
        Vec3 delta = target.subtract(origin).multiply(1, 0, 1);
        double d = delta.length();
        return d <= maxReach || d < 1e-4 ? target : origin.add(delta.scale(maxReach / d));
    }

    static boolean isFacing(LivingEntity viewer, Vec3 point) {
        Vec3 look = viewer.getLookAngle().multiply(1, 0, 1);
        Vec3 to = point.subtract(viewer.position()).multiply(1, 0, 1);
        if (look.lengthSqr() < 1e-4 || to.lengthSqr() < 1e-4) return true;
        return look.normalize().dot(to.normalize()) > 0.25;
    }

    static double ap(ServerPlayer owner) { return ArenaServer.stat(owner, "ability_power"); }
    static double ad(ServerPlayer owner) { return ArenaServer.stat(owner, "attack_damage"); }
    static double bonusAd(ServerPlayer owner) {
        var c = ArenaServer.combat(owner);
        if (c == null) return 0;
        return Math.max(0, ArenaServer.stat(owner, "attack_damage") - c.base("attack_damage"));
    }
    static int lv(ServerPlayer owner) { return Math.max(1, ArenaServer.level(owner)); }
    static int toEngine(int legacyTicks) { return EngineClock.legacyTicksToEngine(legacyTicks); }
    static int sec(double seconds) { return (int) Math.max(1, Math.round(seconds * EngineClock.targetTps())); }

    static JsonObject hudItem(String id, String name, String kind, double value, double max,
                              boolean ready, String color, String source, String summary, String detail) {
        var row = new JsonObject();
        row.addProperty("id", id);
        row.addProperty("name", name);
        row.addProperty("kind", kind);
        row.addProperty("value", Double.isFinite(value) ? value : 0);
        row.addProperty("max", Double.isFinite(max) ? max : 1);
        row.addProperty("ready", ready);
        row.addProperty("color", color);
        row.addProperty("source", source);
        row.addProperty("primary", false);
        row.addProperty("regenPer5", 0);
        row.addProperty("decayPer5", 0);
        row.addProperty("remainingTicks", 0);
        row.addProperty("summary", summary);
        row.addProperty("detail", detail);
        return row;
    }
}
