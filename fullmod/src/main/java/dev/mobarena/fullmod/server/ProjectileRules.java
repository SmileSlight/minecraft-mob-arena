package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Collision and damage eligibility are separate: friendly bodies can stop a hostile missile. */
record ProjectileRules(boolean blockByActors, boolean blockByWalls, boolean hitPlayers, boolean hitMobs,
                       boolean passThroughExcluded, int penetration, double falloff) {
    static ProjectileRules of(JsonObject container, boolean defaultActorBlock) {
        var rule = obj(container, "projectile");
        return new ProjectileRules(bool(rule, "blockByActors", defaultActorBlock),
                bool(rule, "blockByWalls", !str(container, "obstacle", "stop").equals("ignore")),
                bool(rule, "hitPlayers", true), bool(rule, "hitMobs", true),
                bool(rule, "passThroughExcluded", false),
                Math.clamp(integer(rule, "penetration", 0), 0, 16), Math.clamp(num(rule, "falloff", 1), 0, 1));
    }
    boolean canDamage(ServerPlayer owner, LivingEntity target) {
        return (target instanceof Player ? hitPlayers : hitMobs) && ArenaFields.recipient(owner, target, "enemy");
    }
    boolean blocksBody(ServerPlayer owner, LivingEntity target) {
        boolean included = target instanceof Player ? hitPlayers : hitMobs;
        return (included || !passThroughExcluded) && (blockByActors || canDamage(owner, target));
    }
    boolean stopsAfter(int priorHits) { return blockByActors && priorHits >= penetration; }
    List<LivingEntity> sweep(ServerPlayer owner, Vec3 from, Vec3 to, double radius) {
        return sweep(owner, from, to, radius, ArenaCombatLayers.surface(owner), false);
    }
    private record Contact(LivingEntity entity, double fraction) {}

    List<LivingEntity> sweep(ServerPlayer owner, Vec3 from, Vec3 to, double radius, double surface, boolean crossLayers) {
        boolean planar = ArenaGeometry.usePlanar(owner);
        return owner.level().getEntitiesOfClass(LivingEntity.class, ArenaGeometry.searchBox(owner, from, to, radius),
                entity -> entity != owner && entity.isAlive() && !entity.isRemoved() && !entity.isSpectator()
                        && !(entity instanceof ArmorStand) && blocksBody(owner, entity)
                        && (!planar || crossLayers || ArenaCombatLayers.same(surface, entity)))
                .stream().map(entity -> new Contact(entity, ArenaGeometry.contactFraction(owner, entity, from, to, radius, false)))
                .filter(hit -> Double.isFinite(hit.fraction) && (!planar || !blockByWalls()
                        || ArenaFields.sight(owner, from.lerp(to, hit.fraction), ArenaGeometry.actorCenter(owner, hit.entity))))
                .sorted(Comparator.comparingDouble(Contact::fraction).thenComparingInt(hit -> hit.entity.getId()))
                .limit(64).map(Contact::entity).toList();
    }
}
