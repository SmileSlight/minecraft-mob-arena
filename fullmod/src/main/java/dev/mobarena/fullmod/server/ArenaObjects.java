package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.SlimeCue;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.engine.EnginePhysics;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import java.util.*;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Authoritative, bounded objects. Their visuals are sent to clients, never world entities. */
public final class ArenaObjects implements AutoCloseable {
    private enum Kind { TEAR, FEINT, SALVO, BANK, BLOB, HOP_BLOB, PAD;
        boolean missile() { return this == TEAR || this == FEINT || this == SALVO || this == BANK; }
    }
    private static final class ObjectState {
        final int id;
        final ServerPlayer caster;
        final ServerLevel world;
        final String casterHero;
        final String skill;
        ServerPlayer controller;
        String controllerHero;
        final Kind kind;
        final double power;
        final JsonObject options;
        final ProjectileRules projectile;
        final Set<UUID> hit = new HashSet<>();
        final List<JsonObject> statuses;
        final long born;
        final Vec3 origin;
        final double surface;
        final Map<UUID, Long> bounced = new HashMap<>();
        Vec3 position, direction;
        double remaining;
        double impactScale = 1, health;
        boolean redirected, fooled, hitCooldownAwarded, hitResourceAwarded;
        ObjectState(int id, ServerPlayer owner, Kind kind, double power, Vec3 at, long now, JsonObject options, String skill) {
            this.id = id; this.caster = this.controller = owner; this.kind = kind; this.power = power; this.position = this.origin = at;
            this.world = owner.level(); this.casterHero = this.controllerHero = ArenaServer.heroId(owner);
            this.skill = skill; this.projectile = ProjectileRules.of(options, true); this.health = num(options, "health", 0);
            surface = kind.missile() ? ArenaCombatLayers.surface(owner) : ArenaCombatLayers.floor(owner, at);
            this.direction = kind.missile() && ArenaGeometry.usePlanar(owner)
                    ? ArenaGeometry.basicHeading(owner, owner.getLookAngle()) : owner.getLookAngle().normalize();
            this.born = now; this.options = options;
            this.remaining = num(options, "range", kind == Kind.BANK ? 12 : kind == Kind.FEINT ? 18 : 24);
            this.statuses = impacts(owner, kind, options);
        }
    }
    private static final Map<Integer, ObjectState> ACTIVE = new LinkedHashMap<>();
    private static int sequence;
    private final ServerPlayer owner;
    private final Set<Integer> owned = new HashSet<>();
    ArenaObjects(ServerPlayer owner) { this.owner = owner; }
    boolean available(String key) { return owner.level().getServer().getFunctions().get(Identifier.parse(key)).isPresent(); }
    // The vanilla effect command always multiplies seconds by 20. A sneak edge invokes it only once.
    static int scaledClimbTicks(String key, Level level) {
        if (!key.equals("mobarena:skills/roster/spider/climb")) return 0;
        int ticks = EngineClock.secondsToTicks(1, level);
        return ticks == EngineClock.LEGACY_TPS ? 0 : ticks;
    }
    boolean function(LivingEntity target, String key, int rank, double amount, Vec3 center, long now) {
        if (!available(key)) return false;
        int climb = scaledClimbTicks(key, target.level());
        if (climb > 0) return ArenaFields.nearTaggedWall(target, "mobarena:roster/climb")
                && target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, climb, 1, false, false), target);
        var server = owner.level().getServer();
        var source = server.createCommandSourceStack().withEntity(target).withLevel(owner.level()).withPosition(center).withSuppressedOutput();
        String args = "{rank:" + rank + ",caster:\"" + owner.getUUID() + "\",target:\"" + target.getUUID() + "\",amount:" + amount + "d,x:" + center.x + "d,y:" + center.y + "d,z:" + center.z + "d,cast_id:\"" + ++sequence + "\"}";
        server.getCommands().performPrefixedCommand(source, "function " + key + " " + args);
        return true;
    }
    boolean create(String key, double amount, Vec3 center, JsonObject options, long now) {
        return create(key, amount, center, options, now, "");
    }
    boolean create(String key, double amount, Vec3 center, JsonObject options, long now, String skill) {
        Kind kind = Kind.valueOf(key.toUpperCase(Locale.ROOT));
        if (ACTIVE.size() >= 256 || owned.size() >= 12) return false;
        int serial = ArenaServer.nextCueSerial();
        double scatter = num(options, "scatter", 0);
        Vec3 at = kind.missile()
                ? (ArenaGeometry.usePlanar(owner)
                    ? new Vec3(owner.getX(), ArenaCombatLayers.surface(owner) + 1.0, owner.getZ())
                    : owner.getEyePosition())
                : scatter > 0 ? scatter(center, scatter, serial)
                : center.add(0, kind == Kind.PAD ? 0 : .19, 0);
        var object = new ObjectState(serial, owner, kind, amount, at, now, options, skill); ACTIVE.put(object.id, object); owned.add(object.id);
        if (kind == Kind.HOP_BLOB) ServerMotion.launch(owner, .39, 12);
        show(object, Wire.REGION_START); return true;
    }
    private Vec3 scatter(Vec3 center, double distance, int seed) {
        double initial = (seed & 1023) * 2.399963229728653;
        for (int i = 0; i < 8; i++) {
            double angle = initial + i * Math.PI / 4;
            Vec3 at = center.add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
            if (!owner.level().hasChunkAt(BlockPos.containing(at))) continue;
            var floor = ArenaFields.clip(owner, at.add(0, .4, 0), at.add(0, -1.6, 0));
            if (floor.getType() != HitResult.Type.MISS && floor.getDirection() == Direction.UP) {
                Vec3 above = floor.getLocation().add(0, .19, 0);
                if (ArenaFields.sight(owner, center.add(0, .2, 0), above)) return above;
            }
        }
        return center.add(0, .19, 0);
    }
    private static Wire.ObjectCue message(ObjectState object, int mode) {
        long now = ArenaServer.now(), age = Math.max(0, now - object.born);
        double speed = !object.kind.missile() ? 0 : object.redirected && object.kind != Kind.BANK
                ? num(object.options, "returnSpeed", 1.1) : num(object.options, "speed", object.kind == Kind.BANK ? .9 : .65);
        int delay = object.redirected || !object.kind.missile() ? 0
                : (int)Math.max(0, EngineClock.legacyTicksToEngine(integer(object.options, "windup", object.kind == Kind.BANK ? 1 : 6) + 1) - age);
        int lifetime = EngineClock.legacyTicksToEngine(integer(object.options, "duration", object.kind.missile() ? 100 : object.kind == Kind.PAD ? 100 : 140));
        Vec3 at = object.position, dir = object.direction;
        return new Wire.ObjectCue(object.controller.getId(), object.id, object.kind.ordinal(), mode, now,
                at.x, at.y, at.z, (float)dir.x, (float)dir.y, (float)dir.z, (float)speed,
                (float)Math.clamp(object.remaining, 0, 256), (int)Math.clamp(lifetime - age, 0, 12000 * EngineClock.scale()), delay, (int)age);
    }
    private static void show(ObjectState object, int mode) {
        Wire.ObjectCue cue = message(object, mode);
        for (ServerPlayer viewer : object.world.players()) if ((viewer.distanceToSqr(object.position) <= 96 * 96
                || viewer.distanceToSqr(object.controller) <= 96 * 96)
                && MatchVision.allowEffect(viewer, object.controller.getId(), object.position)
                && ServerPlayNetworking.canSend(viewer, Wire.ObjectCue.TYPE))
            ServerPlayNetworking.send(viewer, cue);
    }
    private void remove(ObjectState object) {
        if (ACTIVE.remove(object.id) == null) return; owned.remove(object.id);
        show(object, Wire.REGION_END);
    }
    private static boolean valid(ObjectState object) {
        return object.caster.isAlive() && !object.caster.isRemoved() && object.controller.isAlive() && !object.controller.isRemoved()
                && object.caster.level() == object.world && object.controller.level() == object.world
                && object.casterHero.equals(ArenaServer.heroId(object.caster)) && object.controllerHero.equals(ArenaServer.heroId(object.controller));
    }
    void tick(long now) {
        for (int id : List.copyOf(owned)) {
            var object = ACTIVE.get(id); if (object == null) { owned.remove(id); continue; }
            if (!valid(object)) { remove(object); continue; }
            long age = now - object.born;
            if (age >= EngineClock.legacyTicksToEngine(integer(object.options, "duration", object.kind.missile() ? 100 : object.kind == Kind.PAD ? 100 : 140))) { remove(object); continue; }
            if (object.kind.missile()) fly(object, age, now);
            else if (now % EngineClock.legacyTicksToEngine(2) == 0 && (object.kind == Kind.PAD || age >= EngineClock.legacyTicksToEngine(12))) contact(object, now);
        }
    }
    private void fly(ObjectState object, long age, long now) {
        if (!object.redirected && age <= EngineClock.legacyTicksToEngine(integer(object.options, "windup", object.kind == Kind.BANK ? 1 : 6))) return;
        var controller = object.controller;
        double speed = EngineClock.perLegacyTickToEngine(object.redirected && object.kind != Kind.BANK ? num(object.options, "returnSpeed", 1.1) : num(object.options, "speed", object.kind == Kind.BANK ? .9 : .65));
        double distance = Math.min(speed, object.remaining); if (distance <= .001) { remove(object); return; }
        Vec3 from = object.position, to = from.add(object.direction.scale(distance));
        if (!controller.level().hasChunkAt(net.minecraft.core.BlockPos.containing(to))) { remove(object); return; }
        var wall = ArenaFields.clip(controller, from, to); boolean blocked = object.projectile.blockByWalls() && wall.getType() != HitResult.Type.MISS;
        if (blocked) to = wall.getLocation();
        double radius = num(object.options, "collisionRadius", object.kind == Kind.BANK ? .28 : .5);
        boolean planar = ArenaGeometry.usePlanar(controller);
        Vec3 end = blocked && planar ? ArenaGeometry.beforeWall(from, to) : to;
        boolean crossLayers = bool(object.options, "crossLayers", false);
        List<LivingEntity> targets = blocked && planar && from.equals(end) ? List.of()
                : object.projectile.sweep(controller, from, end, radius, object.surface, crossLayers);
        for (LivingEntity target : targets) {
            if (object.hit.contains(target.getUUID())) continue;
            boolean damaging = object.projectile.canDamage(controller, target);
            object.position = ArenaGeometry.contact(controller, target, from, end, radius);
            if (!damaging && object.projectile.blockByActors()) { remove(object); return; }
            if (!damaging) continue;
            if (ArenaStatuses.interceptProjectile(controller, target, from)) { remove(object); return; }
            int prior = object.hit.size();
            impact(object, target, now); object.hit.add(target.getUUID());
            if (object.projectile.stopsAfter(prior)) { remove(object); return; }
            object.impactScale *= object.projectile.falloff();
        }
        if (blocked) {
            object.position = to;
            if (object.kind == Kind.BANK && !object.redirected) {
                var normal = switch (wall.getDirection()) { case UP -> new Vec3(0, 1, 0); case DOWN -> new Vec3(0, -1, 0); case EAST -> new Vec3(1, 0, 0); case WEST -> new Vec3(-1, 0, 0); case NORTH -> new Vec3(0, 0, -1); case SOUTH -> new Vec3(0, 0, 1); };
                object.direction = object.direction.subtract(normal.scale(2 * object.direction.dot(normal))).normalize();
                object.position = to.add(normal.scale(.06)); object.remaining = num(object.options, "bounceRange", 8); object.redirected = true; show(object, Wire.REGION_REDIRECT); return;
            }
            if (object.kind == Kind.FEINT)
                ArenaServer.fx(controller, "object_burst:feint", object.position, Vec3.ZERO, EngineClock.legacyTicksToEngine(8));
            else if (object.kind != Kind.BANK) burst(object, object.redirected ? num(object.options, "returnMultiplier", 1.55) : num(object.options, "directMultiplier", 1), now);
            remove(object); return;
        }
        object.position = to; object.remaining -= distance;
        // Detonate explosive missiles (Ghast Q tear & R salvo) when they reach their exact max range!
        if (object.remaining <= .001) {
            if (object.kind == Kind.TEAR || object.kind == Kind.SALVO) {
                burst(object, object.redirected ? num(object.options, "returnMultiplier", 1.55)
                        : num(object.options, "directMultiplier", 1), now);
            }
            remove(object);
        }
    }
    private void impact(ObjectState object, LivingEntity victim, long now) {
        if (object.kind == Kind.FEINT) {
            feintImpact(object, victim, num(object.options, "feintMultiplier", .4), now);
        } else if (object.kind == Kind.BANK) {
            if (ArenaStatuses.blockSpell(object.controller, victim)) return;
            if (ArenaServer.damage(object.controller, victim, object.power * object.impactScale * (object.redirected ? num(object.options, "bankMultiplier", 1.35) : num(object.options, "directMultiplier", 1)), damageType(object), false, object.skill, false, object.position.subtract(object.direction.scale(.1)))) {
                awardHit(object, victim, now);
                statusImpacts(object, victim, now);
            }
        } else burst(object, object.redirected ? num(object.options, "returnMultiplier", 1.55) : num(object.options, "directMultiplier", 1), now);
    }
    private void feintImpact(ObjectState object, LivingEntity victim, double multiplier, long now) {
        if (!valid(object) || victim.level() != object.world || !object.projectile.canDamage(object.controller, victim)
                || ArenaStatuses.blockSpell(object.controller, victim)) return;
        if (ArenaServer.damage(object.controller, victim, object.power * multiplier * object.impactScale,
                str(object.options, "damageType", "magic"), false, object.skill, false, object.position.subtract(object.direction.scale(.1)))) {
            awardHit(object, victim, now);
            statusImpacts(object, victim, now);
        }
        ArenaServer.fx(object.controller, "object_burst:feint", object.position, Vec3.ZERO, EngineClock.legacyTicksToEngine(8));
    }
    private void burst(ObjectState object, double multiplier, long now) {
        var controller = object.controller; double radius = num(object.options, "radius", object.kind == Kind.SALVO ? 2 : 2.6);
        Vec3 center = object.position, origin = center.subtract(object.direction.scale(.1));
        boolean planar = ArenaGeometry.usePlanar(controller), crossLayers = bool(object.options, "crossLayers", false);
        for (var victim : controller.level().getEntitiesOfClass(LivingEntity.class, ArenaGeometry.searchBox(controller, center, center, radius),
                t -> ArenaFields.recipient(controller, t, "enemy") && (!planar || crossLayers || ArenaCombatLayers.same(object.surface, t)))) {
            if (!valid(object)) break;
            double distance = planar ? victim.position().subtract(center).horizontalDistanceSqr() : victim.getBoundingBox().getCenter().distanceToSqr(center);
            Vec3 sightTarget = planar ? ArenaGeometry.actorCenter(controller, victim) : victim.getEyePosition();
            if (distance > radius * radius || !ArenaFields.sight(controller, origin, sightTarget)) continue;
            if (!object.projectile.canDamage(controller, victim) || ArenaStatuses.blockSpell(controller, victim)) continue;
            if (!ArenaServer.damage(controller, victim, object.power * multiplier * object.impactScale,
                    str(object.options, "damageType", "magic"), false, object.skill, false, origin)) continue;
            awardHit(object, victim, now);
            statusImpacts(object, victim, now);
        }
        ArenaServer.fx(controller, "object_burst:" + object.kind.name().toLowerCase(Locale.ROOT), object.position, Vec3.ZERO, EngineClock.legacyTicksToEngine(8));
        ArenaServer.cue(object.caster, object.skill, Wire.CUE_IMPACT, object.id, object.position, object.direction, EngineClock.legacyTicksToEngine(16), 0);
    }
    private static void awardHit(ObjectState object, LivingEntity victim, long now) {
        var options = object.options;
        if (object.redirected || object.fooled || !options.has("hitCooldownSkill") && !options.has("hitResource") || !valid(object)) return;
        String skill = str(options, "hitCooldownSkill", "");
        if (!object.hitCooldownAwarded && !skill.isEmpty()) {
            object.hitCooldownAwarded = true;
            var combat = ArenaServer.combat(object.caster);
            if (combat != null) combat.skills().reduceCooldown(skill, num(options, "hitCooldownSeconds", 0), 0, now);
        }
        double resource = num(options, "hitResource", 0), range = num(options, "hitResourceMinRange", 0);
        double distance = ArenaGeometry.usePlanar(object.controller)
                ? victim.position().subtract(object.origin).horizontalDistanceSqr()
                : victim.getBoundingBox().getCenter().distanceToSqr(object.origin);
        if (!object.hitResourceAwarded && resource > 0 && distance >= range * range
                && !ArenaStatuses.has(object.caster, "break_passive")) {
            object.hitResourceAwarded = true;
            var combat = ArenaServer.combat(object.caster);
            if (combat == null) return;
            double before = combat.resource();
            combat.resource(resource);
            double gained = combat.resource() - before;
            if (gained > 0) {
                String passive = str(combat.hero, "passiveId", object.skill);
                try (var feedback = ArenaHitFeedback.scope(object.caster, passive, object.id)) {
                    ArenaHitFeedback.benefit(object.caster, object.caster, victim, "resource", gained,
                            str(obj(combat.hero, "resource"), "type", "mana"));
                }
            }
        }
    }
    private static String damageType(ObjectState object) {
        return str(object.options, "damageType", "magic") + "_projectile";
    }
    private static void apply(ServerPlayer source, LivingEntity target, String key, double amount, int duration, long now) {
        ArenaStatuses.apply(source, target, key, amount, duration, 1, "", 1, false, now);
    }
    private static List<JsonObject> impacts(ServerPlayer source, Kind kind, JsonObject options) {
        var out = new ArrayList<JsonObject>();
        for (var definition : SkillValues.objectStatuses(kind.name().toLowerCase(Locale.ROOT), options)) {
            var row = definition.deepCopy();
            row.addProperty("strength", num(row, "strength", 0) + num(row, "apRatio", 0) * ArenaServer.stat(source, "ability_power")
                    + num(row, "adRatio", 0) * ArenaServer.stat(source, "attack_damage"));
            out.add(row);
        }
        return List.copyOf(out);
    }
    private static void statusImpacts(ObjectState object, LivingEntity target, long now) {
        for (var row : object.statuses) {
            boolean accepted = switch (str(row, "scope", "hit")) {
                case "hit" -> true; case "direct" -> !object.redirected && !object.fooled;
                case "bank" -> object.kind == Kind.BANK && object.redirected; case "fooled" -> object.fooled;
                case "return" -> object.redirected && target == object.caster; default -> false;
            };
            if (accepted) ArenaStatuses.apply(object.controller, target, str(row, "key", ""), num(row, "strength", 0), integer(row, "duration", 20), integer(row, "stacks", 1), "", 1, false, now);
        }
    }
    private void contact(ObjectState object, long now) {
        double radius = num(object.options, "radius", object.kind == Kind.PAD ? 1 : .85);
        var contacts = object.world.getEntitiesOfClass(LivingEntity.class, new AABB(object.position, object.position).inflate(radius, .9, radius),
                target -> target.isAlive() && !target.isSpectator() && !(target instanceof ArmorStand)
                        && ArenaFields.sight(object.caster, object.position.add(0, .22, 0), target.position().add(0, .3, 0)));
        if (object.kind == Kind.PAD) {
            int padCooldown = EngineClock.legacyTicksToEngine(30);
            for (var target : contacts) if (!target.isShiftKeyDown() && now - object.bounced.getOrDefault(target.getUUID(), -padCooldown - 10L) >= padCooldown) {
                boolean enemy = ArenaFields.recipient(object.caster, target, "enemy");
                if (!enemy && target != object.caster && !ArenaFields.recipient(object.caster, target, "ally")) continue;
                if (!padBounce(object, target, enemy)) continue;
                object.bounced.put(target.getUUID(), now);
                slimeContact(object, target, enemy, now);
            }
        } else {
            // One blob can be crushed only once. Resolve simultaneous contacts by distance, then entity id.
            var crusher = contacts.stream().filter(target -> target instanceof ServerPlayer
                            ? ArenaFields.recipient(object.caster, target, "enemy") : ServerAutoTarget.hostile(object.caster, target))
                    .min(Comparator.<LivingEntity>comparingDouble(target -> target.distanceToSqr(object.position))
                            .thenComparingInt(LivingEntity::getId)).orElse(null);
            if (crusher != null || contacts.contains(object.caster)) {
                if (crusher == null) {
                    ArenaServer.heal(object.caster, object.caster, object.power);
                    for (var entry : arr(object.options, "pickupStatuses")) {
                        var status = entry.getAsJsonObject();
                        ArenaStatuses.apply(object.caster, object.caster, str(status, "key", ""), num(status, "strength", 0),
                                integer(status, "duration", 20), integer(status, "stacks", 1), "", 1, false, now);
                    }
                }
                slimeContact(object, crusher == null ? object.caster : crusher, crusher != null, now);
                remove(object);
            }
        }
    }

    private static void slimeContact(ObjectState object, LivingEntity target, boolean enemy, long now) {
        if (!object.casterHero.equals("slime")) return;
        double slow = Math.clamp(num(object.options, "enemySlow", 0), 0, 1);
        if (enemy && slow > 0) {
            int duration = Math.clamp(integer(object.options, "enemySlowTicks", 20), 1, 1200);
            ArenaStatuses.apply(object.caster, target, "slow", slow, duration, 1, "", 1, false, now);
        }
        ArenaServer.cue(object.caster, object.skill, Wire.CUE_IMPACT, ArenaServer.nextCueSerial(), object.position,
                Vec3.ZERO, EngineClock.legacyTicksToEngine(10), enemy ? SlimeCue.ENEMY_CONTACT : SlimeCue.FRIENDLY_CONTACT);
    }

    static double padDistance(JsonObject options, boolean enemy) {
        double distance = Math.clamp(num(options, "bounceDistance", 4.2), 0, 32);
        return enemy ? distance * Math.clamp(num(options, "enemyBounceMultiplier", 1), 0, 1) : distance;
    }

    private static boolean padBounce(ObjectState object, LivingEntity target, boolean enemy) {
        if (target.isPassenger() || !ArenaStatuses.canDisplace(target)) return false;
        if (!str(object.options, "direction", "").equals("movement")) {
            // Older catalogs retain their vertical pad behavior.
            double power = num(object.options, "bouncePower", .85);
            if (target instanceof ServerPlayer player) return ServerMotion.launch(player, power, 24);
            var lane = MatchUnits.laneMotion(object.caster, target);
            if (lane != null) return lane.launch(Vec3.ZERO, power, Math.clamp((int)Math.round(power / .04), 4, 40));
            target.setDeltaMovement(target.getDeltaMovement().multiply(1, 0, 1).add(0, EnginePhysics.scaleJumpPower(target.level(), (float) power), 0));
            target.hurtMarked = true;
            return true;
        }
        // getKnownMovement is the native player movement sample, unlike their often-zero deltaMovement.
        // Capture it before the pad changes velocity or starts an authoritative movement plan.
        Vec3 direction = V9RoleBRuntime.movementDirection(target.getKnownMovement(), Vec3.directionFromRotation(0, target.getYRot()));
        double distance = padDistance(object.options, enemy);
        int ticks = Math.clamp(integer(object.options, "bounceTicks", 12), 1, 40);
        float arc = (float)Math.clamp(num(object.options, "bounceArc", .85), 0, 16);
        if (target instanceof ServerPlayer player)
            return ServerMotion.padBounce(player, direction, distance, ticks, arc) != null;
        Vec3 destination = padDestination(target, direction, distance, arc);
        if (destination == null) return false;
        var lane = MatchUnits.laneMotion(object.caster, target);
        if (lane != null) return lane.travel(destination.subtract(target.position()), ticks, arc);
        Vec3 horizontal = destination.subtract(target.position()).multiply(1, 0, 1).scale(1.0 / EngineClock.legacyTicksToEngine(ticks));
        // Native mobs keep native gravity/drag/AI and native block resolution. This is an impulse,
        // not a second entity-position scheduler; players use the exact server-owned curve above.
        double gravity = EnginePhysics.scaleGravity(target.level(), target.getGravity());
        if (!Double.isFinite(gravity)) return false;
        double upward = Math.sqrt(2 * Math.max(0, gravity) * arc);
        target.setDeltaMovement(horizontal.add(0, upward, 0));
        target.hurtMarked = true;
        return true;
    }
    private static Vec3 padDestination(LivingEntity target, Vec3 direction, double distance, float arc) {
        Vec3 from = target.position();
        for (double reach = distance; reach >= .5; reach -= .5) {
            Vec3 guess = from.add(direction.scale(reach));
            var level = target.level();
            if (!level.hasChunkAt(BlockPos.containing(guess))) continue;
            var ground = level.clip(new net.minecraft.world.level.ClipContext(guess.add(0, 1.1, 0), guess.add(0, -1.1, 0),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, target));
            if (ground.getType() == HitResult.Type.MISS || ground.getDirection() != Direction.UP) continue;
            Vec3 to = new Vec3(guess.x, ground.getLocation().y, guess.z);
            if (padPathFree(target, from, to, arc)) return to;
        }
        return padPathFree(target, from, from, arc) ? from : null;
    }
    private static boolean padPathFree(LivingEntity target, Vec3 from, Vec3 to, float arc) {
        int samples = Math.clamp((int)Math.ceil((from.distanceTo(to) + arc * 2) / .25), 1, 256);
        var level = target.level();
        for (int i = 1; i <= samples; i++) {
            Vec3 point = dev.mobarena.fullmod.movement.MotionCurve.sample(from, to, i / (double)samples, arc);
            var box = target.getBoundingBox().move(point.subtract(from));
            if (point.y < level.getMinY() || point.y + target.getBbHeight() >= level.getMaxY()
                    || !level.hasChunkAt(BlockPos.containing(point)) || !level.getWorldBorder().isWithinBounds(box)) return false;
            for (int x = ((int)Math.floor(box.minX)) >> 4; x <= ((int)Math.floor(box.maxX)) >> 4; x++)
                for (int z = ((int)Math.floor(box.minZ)) >> 4; z <= ((int)Math.floor(box.maxZ)) >> 4; z++)
                    if (!level.hasChunk(x, z)) return false;
            if (!level.noCollision(target, box)) return false;
        }
        return true;
    }
    boolean deflect(long now) {
        if (!ArenaStatuses.canAttack(owner)) return false;
        Vec3 from = owner.getEyePosition(), dir = ArenaGeometry.usePlanar(owner)
                ? ArenaGeometry.basicHeading(owner, owner.getLookAngle()) : owner.getLookAngle();
        ObjectState selected = null; double best = 3.75;
        for (var object : ACTIVE.values()) {
            if (!valid(object) || object.kind == Kind.BANK || !object.kind.missile() || object.redirected
                    || !bool(object.options, "deflectable", true)
                    || object.controller.level() != owner.level() || !ArenaFields.recipient(object.controller, owner, "enemy")
                    || ArenaGeometry.usePlanar(owner) && !ArenaCombatLayers.same(object.surface, owner)) continue;
            Vec3 delta = object.position.subtract(from); double along = delta.dot(dir);
            if (along < 0 || along >= best || delta.lengthSqr() - along * along > .64 || !ArenaFields.sight(owner, from, object.position)) continue;
            selected = object; best = along;
        }
        if (selected == null) return false;
        if (selected.kind == Kind.FEINT) {
            selected.fooled = true; selected.position = from;
            feintImpact(selected, owner, 1, now);
            ACTIVE.remove(selected.id); show(selected, Wire.REGION_END);
        }
        else { selected.controller = owner; selected.controllerHero = ArenaServer.heroId(owner); selected.direction = dir; selected.remaining = num(selected.options, "returnRange", 24); selected.redirected = true; show(selected, Wire.REGION_REDIRECT); }
        return true;
    }
    public static boolean strike(ServerPlayer source, Vec3 from, Vec3 to, double damage, double radius) {
        return strike(source, from, to, damage, radius, true);
    }
    static boolean strike(ServerPlayer source, Vec3 from, Vec3 to, double damage, double radius, boolean blockByWalls) {
        return strike(source, from, to, damage, radius, blockByWalls, ArenaCombatLayers.surface(source));
    }
    static boolean strike(ServerPlayer source, Vec3 from, Vec3 to, double damage, double radius, boolean blockByWalls, double surface) {
        ObjectState picked = null;
        double best = Double.POSITIVE_INFINITY;
        Vec3 ray = to.subtract(from);
        if (ray.lengthSqr() < .0001 || damage <= 0) return false;
        boolean planar = ArenaGeometry.usePlanar(source);
        for (ObjectState object : ACTIVE.values()) {
            if (!valid(object) || object.health <= 0 || object.world != source.level()
                    || object.controller == source || source.isAlliedTo(object.controller)
                    || planar && !ArenaCombatLayers.same(surface, object.surface)) continue;
            double contactRadius = num(object.options, "collisionRadius", .65) + radius;
            double along = planar ? PlanarGeometry.segmentContact(from.x, from.z, to.x, to.z, object.position.x, object.position.z, contactRadius)
                    : Math.clamp(object.position.subtract(from).dot(ray) / ray.lengthSqr(), 0, 1);
            if (along >= best) continue;
            Vec3 point = from.add(ray.scale(along));
            if (!planar && point.distanceToSqr(object.position) > contactRadius * contactRadius
                    || blockByWalls && (!ArenaFields.sight(source, from, point) || planar && !ArenaFields.sight(source, point, object.position))) continue;
            picked = object; best = along;
        }
        if (picked == null) return false;
        picked.health = Math.max(0, picked.health - damage);
        ArenaServer.fx(source, "object_hit:" + picked.kind.name().toLowerCase(Locale.ROOT), picked.position, Vec3.ZERO, EngineClock.legacyTicksToEngine(4));
        if (picked.health <= 0) { ACTIVE.remove(picked.id); show(picked, Wire.REGION_END); }
        return true;
    }
    void replay(ServerPlayer viewer) {
        if (!ServerPlayNetworking.canSend(viewer, Wire.ObjectCue.TYPE)) return;
        for (int id : owned) {
            ObjectState object = ACTIVE.get(id);
            if (object != null && valid(object) && MatchVision.allowEffect(viewer, object.controller.getId(), object.position))
                ServerPlayNetworking.send(viewer, message(object, Wire.REGION_START));
        }
    }
    @Override public void close() { for (int id : List.copyOf(owned)) { var object = ACTIVE.get(id); if (object != null) remove(object); } owned.clear(); }
}
