package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.CombatRadii;
import dev.mobarena.fullmod.data.DataJson;
import dev.mobarena.fullmod.match.TowerCollision;
import dev.mobarena.fullmod.match.UnitCollision;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 60Hz client-side predicted unit body-blocking matching {@code ArenaUnitCollision}.
 * Never collides with enemies hidden in Fog of War or stealth ({@link CombatVisibility#entity}).
 */
public final class ClientUnitCollision {
    private static final double DUMMY_RADIUS = 0.475;
    private static final double HOVER_GROUND_EXTEND = 0.95;
    private static final Set<String> GHOST_STATUSES = Set.of(
            "silverfish_burrowed_v23",
            "skeleton_horse_rider_slow_immunity_v8",
            "volicreeper_stormform_v20",
            "vex_wall_phase_v23",
            "ghast_ethereal_v8",
            "ethereal",
            "void_phase_v18"
    );

    private ClientUnitCollision() {}

    public static double radius(LivingEntity entity) {
        if (entity instanceof SnowGolem) return DUMMY_RADIUS;
        if (entity instanceof Player) {
            String heroId = HeroAppearance.all().get(entity.getId());
            if (heroId != null) {
                var hero = ArenaCatalog.clientSnapshot().hero(heroId);
                CombatRadii base = CombatRadii.of(hero);
                if (base != null) {
                    for (var entry : DataJson.obj(hero, "combatRadiusForms").entrySet()) {
                        if (SkeletonVisuals.hasStatus(entity.getId(), entry.getKey())) {
                            var values = entry.getValue().getAsJsonObject();
                            return DataJson.num(values, "push", base.push());
                        }
                    }
                    return base.push();
                }
            }
        }
        return Math.clamp(entity.getBbWidth() * 0.5, CombatRadii.MIN_RADIUS, CombatRadii.MAX_RADIUS);
    }

    public static double minY(LivingEntity entity) {
        double y = entity.getY();
        int id = entity.getId();
        if (!ClientBodyPhases.has(id, "airborne") && !ClientMotion.motionActive(id)) {
            if (entity instanceof Player) {
                String heroId = HeroAppearance.all().get(id);
                if (heroId != null) {
                    var hero = ArenaCatalog.clientSnapshot().hero(heroId);
                    double hover = hero != null ? DataJson.num(hero, "hover", 0.0) : 0.0;
                    if (hover > 0.0 && hover <= HOVER_GROUND_EXTEND) {
                        return y - hover;
                    }
                }
            }
        }
        return y;
    }

    public static double maxY(LivingEntity entity) {
        return entity.getBoundingBox().maxY;
    }

    private static boolean isClientWard(LivingEntity entity) {
        return entity instanceof Rabbit && entity.getMaxHealth() <= 5.0F;
    }

    private static boolean isTowerBody(LivingEntity entity, List<Vec3> towers) {
        if (!(entity instanceof Husk) || towers.isEmpty()) return false;
        for (int i = 0; i < towers.size(); i++) {
            Vec3 t = towers.get(i);
            double dx = entity.getX() - t.x, dz = entity.getZ() - t.z;
            if (dx * dx + dz * dz < TowerCollision.PLINTH * TowerCollision.PLINTH) return true;
        }
        return false;
    }

    public static boolean ignoresUnitCollision(LivingEntity unit) {
        if (unit == null || !unit.isAlive() || unit.isRemoved() || unit.isSpectator() || unit.noPhysics) return true;
        if (unit instanceof ArmorStand || isClientWard(unit)) return true;
        int id = unit.getId();
        if (unit instanceof LocalPlayer && ClientMotion.driving()) return true;
        if (ClientMotion.motionActive(id)) return true;
        if (dev.mobarena.fullmod.visual.NativeSkillScenes.hasActorFx(id, "visual:v23_wither_eclipse")) return true;
        if (ClientBodyPhases.has(id, "unit_phase")
                || ClientBodyPhases.has(id, "wall_phase")
                || ClientBodyPhases.has(id, "ethereal")
                || ClientBodyPhases.has(id, "invisible")
                || ClientBodyPhases.has(id, "camouflage")
                || ClientBodyPhases.has(id, "airborne")
                || ClientBodyPhases.has(id, "grab")
                || ClientBodyPhases.has(id, "invulnerable")) {
            return true;
        }
        for (String status : GHOST_STATUSES) {
            if (SkeletonVisuals.hasStatus(id, status)) return true;
        }
        return false;
    }

    public static Vec3 movement(LocalPlayer actor, Vec3 delta) {
        if ((delta.x == 0 && delta.z == 0) || MatchClient.paused()) return delta;
        String selfHero = HeroAppearance.all().get(actor.getId());
        if (selfHero == null || selfHero.isEmpty()) return delta;
        if (ignoresUnitCollision(actor)) return delta;

        Minecraft client = Minecraft.getInstance();
        double selfRadius = radius(actor);
        double reach = selfRadius + CombatRadii.MAX_RADIUS + Math.max(0.75, delta.horizontalDistance());
        AABB box = actor.getBoundingBox();
        double selfMinY = minY(actor);
        double selfMaxY = maxY(actor);
        AABB query = new AABB(box.minX - reach, Math.min(box.minY, selfMinY) - 1.0, box.minZ - reach,
                box.maxX + reach, selfMaxY + 1.5, box.maxZ + reach);
        List<Vec3> towers = ClientTowers.centers();
        List<LivingEntity> nearby = actor.level().getEntitiesOfClass(LivingEntity.class, query,
                other -> other != actor
                        && !other.isPassengerOfSameVehicle(actor)
                        && !ignoresUnitCollision(other)
                        && !isTowerBody(other, towers)
                        && !ClientDecoys.isAlliedDecoy(actor, other.getId())
                        && CombatVisibility.entity(client, other));
        if (nearby.isEmpty()) return delta;
        List<UnitCollision.Blocker> blockers = new ArrayList<>(nearby.size());
        for (LivingEntity other : nearby) {
            blockers.add(new UnitCollision.Blocker(other.getX(), other.getZ(),
                    minY(other), maxY(other), radius(other)));
        }
        return UnitCollision.nativeStep(blockers, actor, selfRadius, selfMinY, selfMaxY, delta);
    }
}
