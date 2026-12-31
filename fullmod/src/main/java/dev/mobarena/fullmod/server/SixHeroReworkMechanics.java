package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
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

/** Shared dispatch and collision rules for the six revised kits. State lives in each kit. */
public final class SixHeroReworkMechanics {
    public static final Set<String> EFFECT_TYPES = Set.of(
            "frost_overcharge_buff",
            "frost_tendril_spread",
            "ambush_stealth_steroid",
            "toxic_expunge_v20",
            "piercing_barrage_buff",
            "ricochet_slug_shot",
            "mirage_strut_boost",
            "solar_cone_barrage",
            "pierce_stack_transfer",
            "mirror_sentinel_patrol",
            "phantom_rend_rip",
            "magic_box_fate_call",
            "creeper_effigy_fear",
            "creeper_reap_core",
            "terrify_hiss_strike",
            "gunpowder_siphon_drain",
            "creeper_crowstorm_ambush",
            "thundering_smash_rush",
            "frenzied_thunder_maul",
            "sky_splitter_bolt",
            "stormbringer_leap"
    );

    // Status Keys
    public static final String STRAY_BLIGHT = "stray_blight_v20";
    public static final String STRAY_OVERCHARGE = "stray_overcharge_v20";
    public static final String STRAY_TEMPO = "stray_tempo_v20";
    public static final String BOGGED_VENOM = "bogged_venom_v20";
    public static final String BOGGED_BARRAGE = "bogged_barrage_v20";
    public static final String BOGGED_AMBUSH_AS = "bogged_ambush_as_v20";
    public static final String PARCHED_STRUT = "parched_strut_v20";
    public static final String ILLUSION_SPEAR = "illusion_spear_v20";
    public static final String CREEPER_LURK = "creeper_lurk_v20";
    public static final String VOLI_STORM = "volicreeper_storm_v20";
    public static final String VOLI_RUSH = "volicreeper_rush_v20";
    public static final String VOLI_WOUND = "volicreeper_wound_v20";
    public static final String VOLI_GIANT = "volicreeper_stormform_v20";

    private SixHeroReworkMechanics() {}

    static boolean executeEffect(ArenaSkills skills, ServerPlayer owner, ArenaSummons summons, String id,
                                 JsonObject effect, LivingEntity target, double amount, int rank,
                                 Vec3 center, boolean passive, long now, Vec3 origin) {
        return switch (ArenaServer.heroId(owner)) {
            case "stray", "bogged" -> FrostVenomRework.executeEffect(skills, owner, summons, id, effect, target,
                    amount, rank, center, passive, now, origin);
            case "parched", "illusioner" -> SunPrismRework.executeEffect(skills, owner, summons, id, effect, target,
                    amount, rank, center, passive, now, origin);
            case "creeper", "charged_creeper" -> TerrorStormRework.executeEffect(skills, owner, summons, id, effect, target,
                    amount, rank, center, passive, now, origin);
            default -> false;
        };
    }

    static void tickPlayer(ServerPlayer owner, ArenaSkills skills, long now) {
        switch (ArenaServer.heroId(owner)) {
            case "stray", "bogged" -> FrostVenomRework.tickPlayer(owner, skills, now);
            case "parched", "illusioner" -> SunPrismRework.tickPlayer(owner, skills, now);
            case "creeper", "charged_creeper" -> TerrorStormRework.tickPlayer(owner, skills, now);
        }
    }

    // Damage hooks can deal secondary damage synchronously. Keep the original hit as the only proc source.
    private static boolean handlingHit;
    static void onDamageDealt(ServerPlayer source, LivingEntity target, double dealt, String kind,
                              boolean basic, String skill) {
        if (handlingHit || dealt <= 0) return;
        handlingHit = true;
        try {
            FrostVenomRework.onDamageDealt(source, target, dealt, kind, basic, skill);
            SunPrismRework.onDamageDealt(source, target, dealt, kind, basic, skill);
            TerrorStormRework.onDamageDealt(source, target, dealt, kind, basic, skill);
        } finally {
            handlingHit = false;
        }
    }

    static void onEntityDeath(LivingEntity dead, DamageSource source) {
        FrostVenomRework.onEntityDeath(dead, source);
        SunPrismRework.onEntityDeath(dead, source);
        TerrorStormRework.onEntityDeath(dead, source);
    }

    static void clearPlayer(ServerPlayer owner) {
        FrostVenomRework.clearPlayer(owner);
        SunPrismRework.clearPlayer(owner);
        TerrorStormRework.clearPlayer(owner);
    }

    static void reset() {
        FrostVenomRework.reset();
        SunPrismRework.reset();
        TerrorStormRework.reset();
    }

    static boolean sameLayer(ServerPlayer owner, LivingEntity target) {
        return MatchRooms.arena(owner) == MatchRooms.arena(target)
                && (!ArenaGeometry.usePlanar(owner) || ArenaCombatLayers.same(owner, target));
    }

    /** A rejected hit or a match death (the body survives at 1 HP) cannot carry a follow-up debuff. */
    static boolean hitSurvivor(ServerPlayer owner, LivingEntity target, double damage, String type, String skill) {
        return ArenaServer.damage(owner, target, damage, type, false, skill)
                && ArenaFields.recipient(owner, target, "enemy");
    }

    static double distanceSqr(ServerPlayer owner, Vec3 a, Vec3 b) {
        return ArenaGeometry.usePlanar(owner) ? a.subtract(b).horizontalDistanceSqr() : a.distanceToSqr(b);
    }

    static Vec3 aimDir(ServerPlayer owner, Vec3 center) {
        Vec3 forward = owner.getLookAngle().multiply(1, 0, 1);
        if (center != null && center.distanceToSqr(owner.position()) > 0.16) {
            forward = center.subtract(owner.position()).multiply(1, 0, 1);
        }
        return forward.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : forward.normalize();
    }

    static List<LivingEntity> enemiesInRadius(ServerPlayer owner, Vec3 center, double radius) {
        double r2 = radius * radius;
        AABB box = ArenaGeometry.searchBox(owner, center, center, radius);
        return owner.level().getEntitiesOfClass(LivingEntity.class, box,
                c -> ArenaFields.recipient(owner, c, "enemy") && sameLayer(owner, c)
                        && distanceSqr(owner, c.position(), center) <= r2);
    }

    static LivingEntity nearestEnemy(ServerPlayer owner, Vec3 center, double radius) {
        return enemiesInRadius(owner, center, radius).stream()
                .min(Comparator.<LivingEntity, Boolean>comparing(e -> !(e instanceof ServerPlayer))
                        .thenComparingDouble(e -> distanceSqr(owner, e.position(), center)))
                .orElse(null);
    }

    static List<LivingEntity> allEnemiesOnLine(ServerPlayer owner, Vec3 start, Vec3 dir, double length, double width) {
        Vec3 end = start.add(dir.scale(length));
        var hits = new ArrayList<>(owner.level().getEntitiesOfClass(LivingEntity.class,
                ArenaGeometry.searchBox(owner, start, end, width),
                c -> ArenaFields.recipient(owner, c, "enemy") && sameLayer(owner, c)
                        && Double.isFinite(ArenaGeometry.contactFraction(owner, c, start, end, width, false))));
        hits.sort(Comparator.comparingDouble(e -> ArenaGeometry.contactFraction(owner, e, start, end, width, false)));
        return hits;
    }

    static LivingEntity firstEnemyOnLine(ServerPlayer owner, Vec3 start, Vec3 dir, double length, double width) {
        List<LivingEntity> all = allEnemiesOnLine(owner, start, dir, length, width);
        return all.isEmpty() ? null : all.get(0);
    }

    static ServerPlayer lowestHealthAllyHero(ServerPlayer owner, double radius, boolean includeSelf) {
        return owner.level().getEntitiesOfClass(ServerPlayer.class,
                        ArenaGeometry.searchBox(owner, owner.position(), owner.position(), radius),
                        p -> (p == owner ? includeSelf : ArenaFields.recipient(owner, p, "ally"))
                                && sameLayer(owner, p) && ArenaGeometry.centerInRange(owner, p, radius, false))
                .stream()
                .min(Comparator.comparingDouble(p -> p.getHealth() / Math.max(1.0f, p.getMaxHealth())))
                .orElse(null);
    }

    static Vec3 findFloorSpot(ServerPlayer owner, Vec3 guess, Vec3 fallback) {
        if (!MotionCurve.finite(guess) || !owner.level().hasChunkAt(BlockPos.containing(guess))) return fallback;
        var floor = ArenaFields.clip(owner, guess.add(0, 1.4, 0), guess.add(0, -2.6, 0));
        if (floor.getType() != HitResult.Type.MISS && floor.getDirection() == Direction.UP) {
            Vec3 candidate = new Vec3(guess.x, floor.getLocation().y + 0.02, guess.z);
            if (owner.level().noCollision(owner, owner.getBoundingBox().move(candidate.subtract(owner.position())))) {
                return candidate;
            }
        }
        return fallback;
    }
}
