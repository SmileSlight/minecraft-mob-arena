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
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.damagesource.DamageSource;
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
        final double damage, range, attackRange;
        final double slow, deathRadius, hitResourceDrain;
        final int interval;
        final Vec3 rushDirection;
        final long rushEnd;
        final SummonMotion motion;
        long nextAttack;
        LivingEntity target;
        Unit(ServerPlayer owner, Mob entity, String skill, JsonObject options, Vec3 origin, double damage, int duration, long now) {
            this.owner = owner; this.entity = entity; this.hero = ArenaServer.heroId(owner); this.skill = skill;
            this.behavior = str(options, "behavior", "attack"); this.damageType = str(options, "damageType", "physical");
            this.targetPriorityBuff = str(options, "targetPriorityBuff", "");
            this.origin = origin; this.damage = damage; this.range = Math.clamp(num(options, "range", 12), 1, 32);
            // Current attack/guard recipes all use the existing 2.5-block contact strike.
            // "range" is acquisition/leash distance, not permission to deal damage through that whole circle.
            this.attackRange = Math.min(range, 2.5);
            this.motion = new SummonMotion(entity, BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
            this.interval = Math.clamp(integer(options, "intervalTicks", 20), 5, 200);
            this.slow = num(options, "hitSlow", 0);
            this.deathRadius = num(options, "deathSlowRadius", 0);
            this.hitResourceDrain = Math.clamp(num(options, "hitResourceDrain", 0), 0, 1_000_000);
            this.rushDirection = owner.getLookAngle().multiply(1, 0, 1).normalize();
            this.rushEnd = now + integer(options, "rushTicks", 0);
            this.until = now + Math.clamp(duration, 1, 1200); this.nextAttack = now + interval;
        }
        boolean currentOwner() {
            return owner.isAlive() && !owner.isRemoved() && !owner.hasDisconnected()
                    && owner.level().getServer().getPlayerList().getPlayer(owner.getUUID()) == owner
                    && owner.level() == entity.level() && hero.equals(ArenaServer.heroId(owner));
        }
        boolean valid(long now) {
            return entity.isAlive() && !entity.isRemoved() && currentOwner() && entity.level().hasChunkAt(entity.blockPosition())
                    && until > now && ACTIVE.get(entity.getUUID()) == this;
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
            Unit unit = ACTIVE.get(entity.getUUID());
            if (entity.getTags().contains(MARKER) && (unit == null || unit.entity != entity || !unit.valid(ArenaServer.now()))) entity.discard();
        });
    }
    public static boolean allied(ServerPlayer source, LivingEntity target) {
        Unit unit = ACTIVE.get(target.getUUID());
        return unit != null && unit.entity == target && (unit.owner == source || source.isAlliedTo(unit.owner));
    }
    public static ServerPlayer owner(LivingEntity target) {
        Unit unit = ACTIVE.get(target.getUUID()); return unit == null || unit.entity != target ? null : unit.owner;
    }
    private static boolean controlled(net.minecraft.world.entity.Entity entity) {
        Unit unit = entity == null ? null : ACTIVE.get(entity.getUUID());
        return unit != null && unit.entity == entity;
    }
    /** World safety survives registry cleanup that runs before a dead mob's native removal. */
    public static boolean temporary(net.minecraft.world.entity.Entity entity) {
        return entity != null && entity.getTags().contains(MARKER);
    }
    /** Native retaliation/contact/projectiles may not bypass the single owner-attributed attack path. */
    public static boolean nativeDamageSource(DamageSource source) {
        return controlled(source.getEntity()) || controlled(source.getDirectEntity())
                || source.getDirectEntity() instanceof Projectile projectile && controlled(projectile.getOwner());
    }
    public static boolean decoy(LivingEntity target) {
        Unit unit = ACTIVE.get(target.getUUID()); return unit != null && unit.entity == target && unit.behavior.equals("decoy");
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
    /** Apply a timed owner-authored status to every live unit in this summon scope. */
    public boolean buffAll(String key, double amount, int duration, int stacks, long now) {
        if (closed) return false;
        boolean applied = false;
        for (Unit unit : List.copyOf(units)) {
            if (!unit.valid(now)) continue;
            applied |= ArenaStatuses.apply(owner, unit.entity, key, amount, duration, stacks,
                    "", 1, false, now);
        }
        return applied;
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
                if (unit.entity.isDeadOrDying() && unit.deathRadius > 0 && unit.currentOwner()
                        && ACTIVE.get(unit.entity.getUUID()) == unit && now < unit.until) deathSlow(unit, now);
                remove(unit);
                continue;
            }
            Mob mob = unit.entity;
            if (unit.behavior.equals("decoy")) {
                unit.motion.rush(unit.rushDirection, now < unit.rushEnd ? .25 : 0, ArenaStatuses.canMove(mob));
                if (now % 10 == 0) for (Mob enemy : owner.level().getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(unit.range),
                        candidate -> candidate != mob && hostile(unit, candidate))) {
                    if (enemy.getTarget() == owner || enemy.getTarget() == null) enemy.setTarget(mob);
                }
                continue;
            }
            Vec3 anchor = unit.behavior.equals("guard") ? unit.origin : owner.position();
            if (now % 5 == Math.floorMod(mob.getId(), 5) || !target(unit, unit.target, anchor)) {
                unit.target = owner.level().getEntitiesOfClass(LivingEntity.class,
                        ArenaGeometry.searchBox(owner, mob.position(), mob.position(), unit.range), candidate -> target(unit, candidate, anchor))
                        .stream().min(Comparator.<LivingEntity, Boolean>comparing(candidate -> !(candidate instanceof ServerPlayer))
                                .thenComparing(candidate -> unit.targetPriorityBuff.isEmpty()
                                        || !ArenaStatuses.hasFrom(candidate, unit.targetPriorityBuff, owner))
                                .thenComparingDouble(candidate -> distance(unit, mob.position(), candidate.position()))
                                .thenComparingInt(LivingEntity::getId)).orElse(null);
            }
            Vec3 goal = goal(unit, anchor);
            unit.motion.tick(goal, unit.target == null ? 1.5 : Math.max(.5, unit.attackRange - .3),
                    .18 * Math.clamp(ArenaStatuses.multiplier(mob, "move_speed"), 0, 3), ArenaStatuses.canMove(mob), now);
            if (!unit.valid(now)) continue; // Native collision/fall callbacks may close the owner's scope.
            if (target(unit, unit.target, anchor) && ArenaStatuses.canAttack(mob) && now >= unit.nextAttack
                    && distance(unit, mob.position(), unit.target.position()) <= unit.attackRange * unit.attackRange) {
                unit.nextAttack = now + unit.interval;
                LivingEntity attacked = unit.target;
                mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                boolean hit = ArenaServer.damage(owner, attacked, unit.damage * ArenaStatuses.outgoing(mob), unit.damageType, false, unit.skill);
                if (!hit || !unit.valid(now) || attacked.level() != mob.level()) continue;
                if (unit.hitResourceDrain > 0 && attacked instanceof ServerPlayer player) {
                    var combat = ArenaServer.combat(player);
                    if (combat != null && combat.maximumResource() > 0) combat.resource(-unit.hitResourceDrain);
                }
                if (unit.slow > 0 && attacked.isAlive() && hostile(unit, attacked))
                    ArenaStatuses.apply(owner, attacked, "slow", unit.slow, 16, 1, "", 1, false, now);
            }
        }
    }

    private static double distance(Unit unit, Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        return ArenaGeometry.usePlanar(unit.owner) ? delta.horizontalDistanceSqr() : delta.lengthSqr();
    }

    private static boolean hostile(Unit unit, LivingEntity candidate) {
        return candidate != null && candidate != unit.entity && !candidate.isRemoved()
                && ServerAutoTarget.hostile(unit.owner, candidate);
    }

    private static boolean target(Unit unit, LivingEntity candidate, Vec3 anchor) {
        return hostile(unit, candidate) && unit.entity.level() == candidate.level()
                && candidate.level().hasChunkAt(candidate.blockPosition())
                && distance(unit, unit.entity.position(), candidate.position()) <= unit.range * unit.range
                && distance(unit, anchor, candidate.position()) <= unit.range * unit.range
                && (!ArenaGeometry.usePlanar(unit.owner) || ArenaCombatLayers.same(unit.entity, candidate))
                && CombatVision.entity(unit.owner, candidate)
                && ArenaFields.sight(unit.owner, unit.entity.getEyePosition(), candidate.getEyePosition());
    }

    private static Vec3 goal(Unit unit, Vec3 anchor) {
        if (unit.target == null) {
            double y = unit.behavior.equals("guard") ? unit.origin.y : ArenaCombatLayers.surface(unit.owner);
            if (unit.motion.flying()) y += 1.2;
            return new Vec3(anchor.x, y, anchor.z);
        }
        Vec3 point = unit.target.position();
        double y = ArenaCombatLayers.surface(unit.target) + (unit.motion.flying() ? 1.2 : 0);
        return new Vec3(point.x, y, point.z);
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
        ACTIVE.remove(unit.entity.getUUID(), unit);
        unit.motion.close();
        if (owner.level() == unit.entity.level())
            ArenaServer.fxOn(owner, unit.entity, "summon_end:" + unit.hero, unit.entity.position(), Vec3.ZERO, 1);
        unit.entity.discard();
    }
    @Override public void close() { if (closed) return; closed = true; for (Unit unit : List.copyOf(units)) remove(unit); }
}
