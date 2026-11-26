package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.SummonTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Bounded, damageable summons with server-owned targeting; vanilla destructive AI is disabled. */
public final class ArenaSummons implements AutoCloseable {
    public static final Set<String> TYPES = SummonTypes.TYPES;
    private static final String MARKER = "mobarena_temporary_summon";
    private static final Map<UUID, Unit> ACTIVE = new HashMap<>();
    private static boolean registered;
    private static final class Unit {
        final ServerPlayer owner;
        final Mob entity;
        final String hero, skill, behavior, damageType, targetPriorityBuff;
        final long until;
        final Vec3 origin;
        final double damage, range;
        final double slow, deathRadius;
        final int interval;
        final Vec3 rushDirection;
        final long rushEnd;
        long nextAttack;
        LivingEntity target;
        Unit(ServerPlayer owner, Mob entity, String skill, JsonObject options, Vec3 origin, double damage, int duration, long now) {
            this.owner = owner; this.entity = entity; this.hero = ArenaServer.heroId(owner); this.skill = skill;
            this.behavior = str(options, "behavior", "attack"); this.damageType = str(options, "damageType", "physical");
            this.targetPriorityBuff = str(options, "targetPriorityBuff", "");
            this.origin = origin; this.damage = damage; this.range = Math.clamp(num(options, "range", 12), 1, 32);
            this.interval = Math.clamp(integer(options, "intervalTicks", 20), 5, 200);
            this.slow = num(options, "hitSlow", 0);
            this.deathRadius = num(options, "deathSlowRadius", 0);
            this.rushDirection = owner.getLookAngle().multiply(1, 0, 1).normalize();
            this.rushEnd = now + integer(options, "rushTicks", 0);
            this.until = now + Math.clamp(duration, 1, 1200); this.nextAttack = now + interval;
        }
        boolean valid(long now) {
            return entity.isAlive() && !entity.isRemoved() && owner.isAlive() && !owner.isRemoved()
                    && owner.level() == entity.level() && hero.equals(ArenaServer.heroId(owner)) && until > now;
        }
    }
    private final ServerPlayer owner;
    private final List<Unit> units = new ArrayList<>();
    private boolean closed;
    public ArenaSummons(ServerPlayer owner) { this.owner = owner; }
    public static void register() {
        if (registered) return;
        registered = true;
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity.getTags().contains(MARKER) && !ACTIVE.containsKey(entity.getUUID())) entity.discard();
        });
    }
    public static boolean allied(ServerPlayer source, LivingEntity target) {
        Unit unit = ACTIVE.get(target.getUUID());
        return unit != null && (unit.owner == source || source.isAlliedTo(unit.owner));
    }
    public static ServerPlayer owner(LivingEntity target) {
        Unit unit = ACTIVE.get(target.getUUID()); return unit == null ? null : unit.owner;
    }
    public static boolean decoy(LivingEntity target) {
        Unit unit = ACTIVE.get(target.getUUID()); return unit != null && unit.behavior.equals("decoy");
    }
    static void replay(LivingEntity target, ServerPlayer viewer) {
        if (!ServerPlayNetworking.canSend(viewer, Wire.Fx.TYPE)) return;
        var unit = ACTIVE.get(target.getUUID());
        long now = ArenaServer.now();
        if (unit == null || !unit.valid(now)) return;
        Vec3 at = target.position();
        ServerPlayNetworking.send(viewer, new Wire.Fx("summon:" + unit.hero, target.getId(), at.x, at.y, at.z,
                0, 0, 0, (int)(unit.until - now)));
    }
    int count(String type, double radius, long now) {
        var id = Identifier.parse(type);
        int count = 0;
        for (Unit unit : units) if (unit.valid(now) && BuiltInRegistries.ENTITY_TYPE.getKey(unit.entity.getType()).equals(id)
                && owner.distanceToSqr(unit.entity) <= radius * radius) count++;
        return count;
    }
    public boolean create(String key, String skill, JsonObject options, Vec3 center, double damage, int count, int duration, long now) {
        if (closed || !TYPES.contains(key) || !owner.isAlive() || units.size() >= 8 || ACTIVE.size() >= 128) return false;
        boolean made = false;
        var type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(key));
        Vec3 forward = owner.getLookAngle().multiply(1, 0, 1).normalize();
        center = center.add(forward.scale(num(options, "spawnAhead", 0)));
        for (int i = 0; i < Math.clamp(count, 1, 6) && units.size() < 8 && ACTIVE.size() < 128; i++) {
            double angle = i * Math.PI * 2 / Math.max(1, count);
            Vec3 guess = center.add(Math.sin(angle) * 1.2, .2, Math.cos(angle) * 1.2);
            if (!owner.level().hasChunkAt(BlockPos.containing(guess)) || !owner.level().getWorldBorder().isWithinBounds(BlockPos.containing(guess))) continue;
            var floor = ArenaFields.clip(owner, guess.add(0, 1, 0), guess.add(0, -3, 0));
            if (floor.getType() == net.minecraft.world.phys.HitResult.Type.MISS) continue;
            var entity = type.create(owner.level(), EntitySpawnReason.TRIGGERED);
            if (!(entity instanceof Mob mob)) continue;
            Vec3 at = new Vec3(guess.x, floor.getLocation().y + .02, guess.z);
            mob.setPos(at.x, at.y, at.z);
            if (!owner.level().noCollision(mob, mob.getBoundingBox())) { mob.discard(); continue; }
            mob.setNoAi(true); mob.setSilent(true); mob.setPersistenceRequired(); mob.addTag(MARKER);
            var health = mob.getAttribute(Attributes.MAX_HEALTH);
            if (health != null) health.setBaseValue(Math.clamp(num(options, "health", 100), 1, 1_000_000));
            mob.setHealth(mob.getMaxHealth());
            var attack = mob.getAttribute(Attributes.ATTACK_DAMAGE);
            if (attack != null) attack.setBaseValue(0);
            var unit = new Unit(owner, mob, skill, options, at,
                    Math.max(0, num(options, "damage", damage)), duration, now);
            ACTIVE.put(mob.getUUID(), unit); units.add(unit);
            if (!owner.level().addFreshEntity(mob)) { ACTIVE.remove(mob.getUUID()); units.remove(unit); mob.discard(); continue; }
            ArenaServer.fxOn(owner, mob, "summon:" + unit.hero, at, Vec3.ZERO, (int)(unit.until - now));
            made = true;
        }
        return made;
    }
    public void tick(long now) {
        for (Unit unit : List.copyOf(units)) {
            if (!unit.valid(now)) {
                if (unit.entity.isDeadOrDying() && unit.deathRadius > 0 && owner.isAlive() && owner.level() == unit.entity.level()
                        && unit.hero.equals(ArenaServer.heroId(owner)) && now <= unit.until) deathSlow(unit, now);
                remove(unit);
                continue;
            }
            Mob mob = unit.entity;
            if (unit.behavior.equals("decoy")) {
                if (now < unit.rushEnd && unit.rushDirection.lengthSqr() > .0001) {
                    Vec3 step = unit.rushDirection.scale(.25);
                    if (mob.level().noCollision(mob, mob.getBoundingBox().move(step))) {
                        mob.setDeltaMovement(step.x, mob.getDeltaMovement().y, step.z);
                        mob.hurtMarked = true;
                        mob.setYRot((float) Math.toDegrees(Math.atan2(-step.x, step.z)));
                        mob.setYHeadRot(mob.getYRot());
                    }
                }
                if (now % 10 == 0) for (Mob enemy : owner.level().getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(unit.range),
                        candidate -> candidate != mob && ArenaFields.recipient(owner, candidate, "enemy"))) {
                    if (enemy.getTarget() == owner || enemy.getTarget() == null) enemy.setTarget(mob);
                }
                continue;
            }
            Vec3 anchor = unit.behavior.equals("guard") ? unit.origin : owner.position();
            if (now % 5 == 0 || unit.target == null || !ArenaFields.recipient(owner, unit.target, "enemy")) {
                unit.target = owner.level().getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(unit.range),
                        target -> ArenaFields.recipient(owner, target, "enemy") && target.position().distanceToSqr(anchor) <= unit.range * unit.range
                                && ArenaFields.sight(owner, mob.getEyePosition(), target.getEyePosition()))
                        .stream().min(Comparator.<LivingEntity, Boolean>comparing(target -> unit.targetPriorityBuff.isEmpty()
                                        || !ArenaStatuses.hasFrom(target, unit.targetPriorityBuff, owner))
                                .thenComparing(target -> !(target instanceof ServerPlayer))
                                .thenComparingDouble(mob::distanceToSqr)).orElse(null);
            }
            Vec3 goal = unit.target == null ? anchor : unit.target.position();
            Vec3 delta = goal.subtract(mob.position()).multiply(1, 0, 1);
            if (delta.lengthSqr() > 2.25) {
                Vec3 move = delta.normalize().scale(.18);
                if (ArenaFields.sight(owner, mob.position().add(0, .4, 0), mob.position().add(move).add(0, .4, 0))) {
                    mob.setDeltaMovement(move.x, mob.getDeltaMovement().y, move.z); mob.hurtMarked = true;
                    mob.setYRot((float)Math.toDegrees(Math.atan2(-move.x, move.z)));
                    mob.setYHeadRot(mob.getYRot());
                }
            }
            if (unit.target != null && now >= unit.nextAttack && mob.distanceToSqr(unit.target) <= 6.25
                    && ArenaFields.sight(owner, mob.getEyePosition(), unit.target.getEyePosition())) {
                unit.nextAttack = now + unit.interval;
                if (ArenaServer.damage(owner, unit.target, unit.damage, unit.damageType, false, unit.skill) && unit.slow > 0)
                    ArenaStatuses.apply(owner, unit.target, "slow", unit.slow, 16, 1, "", 1, false, now);
            }
        }
    }
    private void deathSlow(Unit unit, long now) {
        Vec3 at = unit.entity.position();
        for (var target : owner.level().getEntitiesOfClass(LivingEntity.class, unit.entity.getBoundingBox().inflate(unit.deathRadius),
                candidate -> ArenaFields.recipient(owner, candidate, "enemy")
                        && candidate.distanceToSqr(at) <= unit.deathRadius * unit.deathRadius
                        && ArenaFields.sight(owner, at.add(0, .6, 0), candidate.getBoundingBox().getCenter())))
            ArenaStatuses.apply(owner, target, "slow", .30, 20, 1, "", 1, false, now);
    }
    private void remove(Unit unit) {
        units.remove(unit);
        ACTIVE.remove(unit.entity.getUUID());
        if (owner.level() == unit.entity.level())
            ArenaServer.fxOn(owner, unit.entity, "summon_end:" + unit.hero, unit.entity.position(), Vec3.ZERO, 1);
        unit.entity.discard();
    }
    @Override public void close() { if (closed) return; closed = true; for (Unit unit : List.copyOf(units)) remove(unit); }
}
