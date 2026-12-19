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

/** Only hostile bodies obstruct shots. A rescue projectile can also intentionally hit an ally. */
record ProjectileRules(boolean blockByActors, boolean blockByWalls, boolean hitPlayers, boolean hitMobs,
                       boolean passThroughExcluded, boolean hitAllies, int penetration, double falloff) {
    static ProjectileRules of(JsonObject container, boolean defaultActorBlock) {
        var rule = obj(container, "projectile");
        return new ProjectileRules(bool(rule, "blockByActors", defaultActorBlock),
                bool(rule, "blockByWalls", !str(container, "obstacle", "stop").equals("ignore")),
                bool(rule, "hitPlayers", true), bool(rule, "hitMobs", true),
                bool(rule, "passThroughExcluded", false),
                bool(rule, "hitAllies", false),
                Math.clamp(integer(rule, "penetration", 0), 0, 16), Math.clamp(num(rule, "falloff", 1), 0, 1));
    }
    boolean canDamage(ServerPlayer owner, LivingEntity target) {
        if (MatchVision.isWard(target)) return hitMobs && MatchVision.hittableWard(owner, target);
        if (MatchUnits.building(target)) return hitMobs && ArenaCombat.target(owner, target);
        return (target instanceof Player ? hitPlayers : hitMobs) && ArenaFields.recipient(owner, target, "enemy");
    }
    enum BodyContact { PASS, BLOCK, HIT }

    BodyContact contact(boolean player, boolean enemy, boolean ally) {
        boolean included = player ? hitPlayers : hitMobs;
        if (!enemy) return hitAllies && ally && included ? BodyContact.HIT : BodyContact.PASS;
        if (included) return BodyContact.HIT;
        return blockByActors && !passThroughExcluded ? BodyContact.BLOCK : BodyContact.PASS;
    }
    BodyContact contact(ServerPlayer owner, LivingEntity target) {
        boolean enemy = ArenaFields.recipient(owner, target, "enemy");
        boolean ally = hitAllies && !enemy && ArenaFields.recipient(owner, target, "ally") && !ArenaSummons.decoy(target);
        return contact(target instanceof Player, enemy, ally);
    }
    boolean blocksBody(ServerPlayer owner, LivingEntity target) {
        // Filter before sorting or limiting the sweep, so an ally never uses up a hit or a penetration.
        return contact(owner, target) != BodyContact.PASS;
    }
    boolean stopsAfter(int priorHits) { return blockByActors && priorHits >= penetration; }
    /** Frame zero already scans the spawn point. The last sample is at (duration - 1) legacy ticks. */
    static int flightTicks(int duration, int scale) {
        return Math.max(0, duration - 1) * scale + 1;
    }
    /** Wall tests advance on every engine tick. Actor sweeps start at the last sampled endpoint. */
    static Vec3 sweepOrigin(Vec3 previous, Vec3 center, boolean released, long lastScan, long now) {
        return !released || lastScan == now - 1 ? center : previous;
    }
    static boolean endsSegment(boolean redirected, boolean vertex, long now, long until) {
        return redirected || vertex || now + 1 >= until;
    }
    List<LivingEntity> sweep(ServerPlayer owner, Vec3 from, Vec3 to, double radius) {
        return sweep(owner, from, to, radius, ArenaCombatLayers.surface(owner), false);
    }
    private record Contact(LivingEntity entity, double fraction) {}

    List<LivingEntity> sweep(ServerPlayer owner, Vec3 from, Vec3 to, double radius, double surface, boolean crossLayers) {
        return sweep(owner, from, to, radius, surface, crossLayers, false);
    }
    List<LivingEntity> sweep(ServerPlayer owner, Vec3 from, Vec3 to, double radius, double surface, boolean crossLayers, boolean basic) {
        boolean planar = ArenaGeometry.usePlanar(owner);
        return owner.level().getEntitiesOfClass(LivingEntity.class, ArenaGeometry.searchBox(owner, from, to, radius),
                entity -> entity != owner && entity.isAlive() && !entity.isRemoved() && !entity.isSpectator()
                        && !(entity instanceof ArmorStand)
                        && (MatchVision.isWard(entity) || MatchUnits.building(entity)
                            ? basic && canDamage(owner, entity) : blocksBody(owner, entity))
                        && (!planar || crossLayers || ArenaCombatLayers.same(surface, entity)))
                .stream().map(entity -> new Contact(entity, ArenaGeometry.contactFraction(owner, entity, from, to, radius, false)))
                .filter(hit -> {
                    if (!Double.isFinite(hit.fraction)) return false;
                    if (!planar || !blockByWalls()) return true;
                    Vec3 probe = from.lerp(to, hit.fraction);
                    double safeY = Math.max(probe.y, surface + .85);
                    if (safeY > probe.y) probe = new Vec3(probe.x, safeY, probe.z);
                    return ArenaFields.sight(owner, probe, ArenaGeometry.actorCenter(owner, hit.entity));
                })
                .sorted(Comparator.comparingDouble(Contact::fraction).thenComparingInt(hit -> hit.entity.getId()))
                .limit(64).map(Contact::entity).toList();
    }
}
