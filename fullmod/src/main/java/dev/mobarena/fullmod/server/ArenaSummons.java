package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.PropertyMap;
import com.mojang.datafixers.util.Pair;
import dev.mobarena.fullmod.CorpsePackets;
import dev.mobarena.fullmod.DecoyPackets;
import dev.mobarena.fullmod.MobArena;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.HeroHover;
import dev.mobarena.fullmod.data.SummonTypes;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Bounded, damageable summons with server-owned targeting; vanilla destructive AI is disabled. */
public final class ArenaSummons implements AutoCloseable {
    public static final Set<String> TYPES = SummonTypes.TYPES;
    private static final String MARKER = "mobarena_temporary_summon";
    private static final Map<UUID, Unit> ACTIVE = new HashMap<>();
    private static boolean registered;
    private record DecoyLeap(Vec3 from, Vec3 to, Vec3 dir, long startTick, int ticks, float arc,
                             int serial, int rank, Set<UUID> alreadyHit, Set<UUID> blockedSpells) {}
    private static final class Unit {
        final ServerPlayer owner;
        final Mob entity;
        final String hero, skill, behavior, damageType, targetPriorityBuff;
        final long until;
        final Vec3 origin;
        final double damage, range, attackRange, rushSpeed;
        final double slow, deathRadius, hitResourceDrain;
        final int interval;
        Vec3 rushDirection;
        long rushEnd;
        final SummonMotion motion;
        final boolean fireImmune;
        final DecoyPackets.Add appearance;
        final Set<UUID> appearanceAudience = new HashSet<>();
        long nextAttack;
        int pounceWindupSerial;
        DecoyLeap leap;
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
            this.interval = EngineClock.legacyTicksToEngine(Math.clamp(integer(options, "intervalTicks", 20), 5, 200));
            this.slow = num(options, "hitSlow", 0);
            this.deathRadius = num(options, "deathSlowRadius", 0);
            this.hitResourceDrain = Math.clamp(num(options, "hitResourceDrain", 0), 0, 1_000_000);
            this.fireImmune = bool(options, "fireImmune", false);
            Vec3 look = owner.getLookAngle().multiply(1, 0, 1);
            if (look.lengthSqr() < 1e-6) look = Vec3.directionFromRotation(0, owner.getYRot());
            this.rushDirection = look.normalize();
            this.rushEnd = now + EngineClock.legacyTicksToEngine(integer(options, "rushTicks", 0));
            this.rushSpeed = EngineClock.perLegacyTickToEngine(TargetCastRules.rushSpeed(hero));
            int lifetime = Math.clamp(duration, 1, DecoyPackets.MAX_LEGACY_TICKS);
            this.until = now + EngineClock.legacyTicksToEngine(lifetime);
            // The lease excludes its expiry tick. A scout in uninterrupted contact gets six bites in six seconds.
            this.nextAttack = now + interval - (hero.equals("silverfish") ? 1 : 0);
            this.appearance = behavior.equals("decoy") && str(options, "appearance", "").equals("owner_costume")
                    ? costumeSnapshot(owner, entity, lifetime, now) : null;
        }
        boolean currentOwner() {
            return owner.isAlive() && !owner.isRemoved() && !owner.hasDisconnected()
                    && MatchRooms.actor(owner.level().getServer(), owner.getUUID()) == owner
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
            if (entity.getTags().contains(MARKER) && (unit == null || unit.entity != entity || !unit.valid(ArenaServer.now(unit.owner)))) entity.discard();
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
    /** Native fire damage is rejected by the central ALLOW_DAMAGE hook, not by giving an immunity buff. */
    public static boolean fireImmune(LivingEntity target) {
        Unit unit = ACTIVE.get(target.getUUID());
        return unit != null && unit.entity == target && unit.fireImmune && unit.valid(ArenaServer.now(unit.owner));
    }
    static void replay(LivingEntity target, ServerPlayer viewer) {
        var unit = ACTIVE.get(target.getUUID());
        if (unit == null || unit.entity != target) return;
        long now = ArenaServer.now(unit.owner);
        if (!unit.valid(now)) return;
        if (unit.appearance != null) { sendAppearance(unit, viewer, now); return; }
        if (!ServerPlayNetworking.canSend(viewer, Wire.Fx.TYPE)) return;
        Vec3 at = target.position();
        ServerPlayNetworking.send(viewer, new Wire.Fx("summon:" + unit.hero, target.getId(), at.x, at.y, at.z,
                0, 0, 0, (int)(unit.until - now)));
    }

    private static <T> SynchedEntityData.DataValue<T> copyMetadata(SynchedEntityData.DataValue<T> value) {
        return new SynchedEntityData.DataValue<>(value.id(), value.serializer(), value.serializer().copy(value.value()));
    }

    /** A complete detached native player recipe, captured before E applies blink/concealment. */
    private static DecoyPackets.Add costumeSnapshot(ServerPlayer owner, Mob target, int legacyTicks, long now) {
        String hero = ArenaServer.heroId(owner);
        if (hero.isEmpty()) return null;
        var metadata = new ArrayList<SynchedEntityData.DataValue<?>>();
        var values = owner.getEntityData().getNonDefaultValues();
        if (values != null) for (var value : values) metadata.add(copyMetadata(value));
        var equipment = new ArrayList<Pair<EquipmentSlot, net.minecraft.world.item.ItemStack>>();
        for (var slot : EquipmentSlot.VALUES) equipment.add(Pair.of(slot, owner.getItemBySlot(slot).copy()));
        var original = owner.getGameProfile();
        var profile = new GameProfile(original.id(), original.name(), new PropertyMap(ImmutableMultimap.copyOf(original.properties())));
        HeroHover hover = HeroHover.read(ArenaCatalog.snapshot().hero(hero));
        boolean hoverActive = hover.enabled()
                && (hover.requiredBuff().isEmpty() || ArenaStatuses.stacks(owner, hover.requiredBuff()) > 0)
                && (hover.disabledBuff().isEmpty() || ArenaStatuses.stacks(owner, hover.disabledBuff()) == 0);
        var snapshot = new CorpsePackets.Add(ArenaServer.nextCueSerial(), ArenaCatalog.snapshot().revision(), owner.getUUID(), owner.getId(),
                BuiltInRegistries.ENTITY_TYPE.getKey(owner.getType()), owner.level().dimension().identifier(),
                profile.name(), true, hero, hoverActive, ArenaStatuses.stacks(owner, "horse_dismounted_v6") > 0,
                // A viewer can see the double while its owner is hidden in a different brush.
                target.getX(), target.getY(), target.getZ(), target.getY(), owner.getYRot(), owner.getXRot(), owner.yBodyRot, owner.yHeadRot,
                // The nested corpse recipe has a 1,200-tick cap independent of engine TPS.
                now, Math.max(0, owner.tickCount), legacyTicks, 1, 0,
                new ClientboundSetEntityDataPacket(owner.getId(), List.copyOf(metadata)),
                new ClientboundSetEquipmentPacket(owner.getId(), List.copyOf(equipment)), profile);
        // The existing bounded snapshot codec checks native metadata/equipment/profile sizes.
        return CorpsePackets.fits(snapshot, owner.level().registryAccess())
                ? new DecoyPackets.Add(target.getUUID(), target.getId(), EngineClock.legacyTicksToEngine(legacyTicks), snapshot) : null;
    }

    private static void sendAppearance(Unit unit, ServerPlayer viewer, long now) {
        if (unit.appearance == null || !unit.valid(now) || viewer.level() != unit.entity.level() || viewer.hasDisconnected()
                || !MatchVision.allowTracking(viewer, unit.entity)
                || !ServerPlayNetworking.canSend(viewer, DecoyPackets.Add.TYPE)
                || !ServerPlayNetworking.canSend(viewer, DecoyPackets.Remove.TYPE)) return;
        ServerPlayNetworking.send(viewer, unit.appearance.withRemainingTicks((int)Math.clamp(unit.until - now, 1, DecoyPackets.MAX_ENGINE_TICKS)));
        unit.appearanceAudience.add(viewer.getUUID());
    }
    int count(String type, double radius, long now) {
        var id = Identifier.parse(type);
        int count = 0;
        for (Unit unit : units) if (unit.valid(now) && BuiltInRegistries.ENTITY_TYPE.getKey(unit.entity.getType()).equals(id)
                && owner.distanceToSqr(unit.entity) <= radius * radius) count++;
        return count;
    }

    int totalCount(long now) {
        if (closed) return 0;
        int count = 0;
        for (Unit unit : units) if (unit.valid(now)) count++;
        return count;
    }

    List<Mob> liveEntities(String skillFilter, boolean decoyOnly, long now) {
        if (closed) return List.of();
        List<Mob> out = new ArrayList<>();
        for (Unit unit : units) {
            if (!unit.valid(now)) continue;
            if (decoyOnly && !unit.behavior.equals("decoy")) continue;
            if (skillFilter != null && !skillFilter.isEmpty() && !unit.skill.equals(skillFilter)) continue;
            out.add(unit.entity);
        }
        return out;
    }

    List<Vec3> consumeUnits(String skillFilter, int maxCount, long now) {
        if (closed || maxCount <= 0) return List.of();
        List<Vec3> positions = new ArrayList<>();
        for (Unit unit : List.copyOf(units)) {
            if (positions.size() >= maxCount) break;
            if (!unit.valid(now)) continue;
            if (skillFilter != null && !skillFilter.isEmpty() && !unit.skill.equals(skillFilter)) continue;
            positions.add(unit.entity.position());
            remove(unit);
        }
        return positions;
    }

    // Free-cooldown training can leave several decoys alive. Only the one made by
    // this first press belongs to its swap. A killed decoy never exposes an older one.
    private Unit swapLink;

    boolean createSwapDecoy(String skill, JsonObject options, Vec3 origin, int duration, long now) {
        swapLink = null;
        if (!create("minecraft:zombie", skill, options, origin, 0, 1, duration, now)) return false;
        swapLink = units.getLast();
        return true;
    }

    Mob swapDecoy(String skill, long now) {
        return !closed && swapLink != null && swapLink.skill.equals(skill) && swapLink.valid(now)
                ? swapLink.entity : null;
    }

    void relocateMob(Mob mob, Vec3 to, long now) {
        if (closed || mob == null || to == null) return;
        Unit unit = ACTIVE.get(mob.getUUID());
        if (unit == null || unit.owner != owner || !unit.valid(now)) return;
        if (unit == swapLink) {
            swapLink = null;
            unit.leap = null;
            unit.rushEnd = now;
            mob.setDeltaMovement(Vec3.ZERO);
        }
        mob.setPos(to.x, to.y, to.z);
        mob.fallDistance = 0;
        mob.hurtMarked = true;
        syncTeleport(mob, true);
    }
    List<Mob> spiderDecoys(long now) {
        if (closed) return List.of();
        List<Mob> out = new ArrayList<>();
        for (Unit unit : units) {
            if (unit.valid(now) && unit.behavior.equals("decoy") && unit.hero.equals("spider")) out.add(unit.entity);
        }
        return out;
    }

    void windupDecoyPounce(Vec3 targetSpot, int windupTicks, long now) {
        if (closed || targetSpot == null) return;
        for (Unit unit : List.copyOf(units)) {
            if (!unit.valid(now) || !unit.behavior.equals("decoy") || !unit.hero.equals("spider")) continue;
            Mob mob = unit.entity;
            Vec3 delta = targetSpot.subtract(mob.position()).multiply(1, 0, 1);
            Vec3 dir = delta.lengthSqr() > 1e-6 ? delta.normalize() : unit.rushDirection;
            float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
            mob.setYRot(yaw); mob.setYHeadRot(yaw); mob.yBodyRot = yaw;
            int serial = ArenaServer.nextCueSerial();
            unit.pounceWindupSerial = serial;
            ArenaServer.cueAs(mob, owner, "pounce", Wire.CUE_WINDUP, serial, mob.position(), dir, windupTicks, 0);
        }
    }

    void cancelDecoyPounce(long now) {
        if (closed) return;
        for (Unit unit : List.copyOf(units)) {
            if (!unit.valid(now) || !unit.behavior.equals("decoy") || !unit.hero.equals("spider")) continue;
            if (unit.pounceWindupSerial > 0) {
                ArenaServer.cueAs(unit.entity, owner, "pounce", Wire.CUE_CANCEL, unit.pounceWindupSerial,
                        unit.entity.position(), Vec3.ZERO, 0, 0);
                unit.pounceWindupSerial = 0;
            }
        }
    }

    void startDecoyPounce(Vec3 targetSpot, int ticks, int rank, Set<UUID> castHits, Set<UUID> blockedSpells, long now) {
        if (closed || targetSpot == null) return;
        for (Unit unit : List.copyOf(units)) {
            if (!unit.valid(now) || !unit.behavior.equals("decoy") || !unit.hero.equals("spider")) continue;
            if (!ArenaStatuses.canMove(unit.entity)) continue;
            Mob mob = unit.entity;
            unit.rushEnd = now;
            Vec3 from = mob.position();
            Vec3 flat = targetSpot.subtract(from).multiply(1, 0, 1);
            Vec3 dir = flat.lengthSqr() > 1e-6 ? flat.normalize() : unit.rushDirection;
            Vec3 to = findLeapLanding(mob, from, targetSpot, dir);
            double dist = from.distanceTo(to);
            float arc = (float) (0.30 + 0.06 * Math.min(5.0, dist));
            int serial = unit.pounceWindupSerial > 0 ? unit.pounceWindupSerial : ArenaServer.nextCueSerial();
            unit.pounceWindupSerial = 0;
            unit.leap = new DecoyLeap(from, to, dir, now, Math.max(2, EngineClock.legacyTicksToEngine(ticks)), arc,
                    serial, rank, castHits, blockedSpells);
            float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
            mob.setYRot(yaw); mob.setYHeadRot(yaw); mob.yBodyRot = yaw;
            ArenaServer.cueAs(mob, owner, "pounce", Wire.CUE_CAST, serial, to, dir, EngineClock.legacyTicksToEngine(12), rank & 7);
        }
    }

    private Vec3 findLeapLanding(Mob mob, Vec3 from, Vec3 targetSpot, Vec3 dir) {
        Vec3 flat = targetSpot.subtract(from).multiply(1, 0, 1);
        double maxDist = Math.min(9.0, flat.length());
        for (double reach = maxDist; reach >= 0.5; reach -= 0.5) {
            Vec3 guess = from.add(dir.scale(reach));
            if (!mob.level().hasChunkAt(BlockPos.containing(guess))) continue;
            var wall = ArenaFields.clip(owner, from.add(0, 0.5, 0), guess.add(0, 0.5, 0));
            if (wall.getType() != HitResult.Type.MISS) continue;
            var ground = ArenaFields.clip(owner, guess.add(0, 1.1, 0), guess.add(0, -1.6, 0));
            if (ground.getType() == HitResult.Type.MISS || ground.getDirection() != Direction.UP) continue;
            Vec3 dest = new Vec3(guess.x, ground.getLocation().y + 0.02, guess.z);
            if (mob.level().noCollision(mob, mob.getBoundingBox().move(dest.subtract(mob.position())))) return dest;
        }
        return from;
    }

    private void syncTeleport(Mob mob, boolean onGround) {
        var packet = ClientboundTeleportEntityPacket.teleport(mob.getId(), PositionMoveRotation.of(mob), Set.of(), onGround);
        for (ServerPlayer viewer : PlayerLookup.tracking(mob)) viewer.connection.send(packet);
        if (owner.level() == mob.level() && owner.distanceToSqr(mob) <= 96 * 96) owner.connection.send(packet);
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
        // Near a wall the initial triangle may have blocked vertices. Try intermediate
        // angles before accepting a partial split, without raising either summon cap.
        int requested = Math.clamp(count, 1, 6), created = 0;
        boolean split = "passive_split".equals(skill) && "minecraft:magma_cube".equals(key);
        int attempts = split ? 4 * requested : requested;
        for (int i = 0; i < attempts && created < requested && units.size() < 8 && ACTIVE.size() < 128; i++) {
            double angle = (i % requested) * Math.PI * 2 / requested + (i / requested) * Math.PI * 2 / attempts;
            boolean singleDecoy = count == 1 && str(options, "behavior", "attack").equals("decoy");
            Vec3 guess = singleDecoy ? center.add(0, .2, 0) : center.add(Math.sin(angle) * 1.2, .2, Math.cos(angle) * 1.2);
            if (!owner.level().hasChunkAt(BlockPos.containing(guess)) || !owner.level().getWorldBorder().isWithinBounds(BlockPos.containing(guess))) continue;
            var floor = ArenaFields.clip(owner, guess.add(0, 1, 0), guess.add(0, -3, 0));
            if (floor.getType() == net.minecraft.world.phys.HitResult.Type.MISS) continue;
            var entity = type.create(owner.level(), EntitySpawnReason.TRIGGERED);
            if (!(entity instanceof Mob mob)) continue;
            if (split && mob instanceof net.minecraft.world.entity.monster.Slime core) core.setSize(1, true);
            Vec3 at = new Vec3(guess.x, floor.getLocation().y + .02, guess.z);
            mob.setPos(at.x, at.y, at.z);
            // An effigy can be placed on a unit's feet. Overlapping the victim must not reject
            // a successful Reap, but walls and the world border still reject invalid placements.
            boolean occupiedCast = singleDecoy && "effigy_decoy".equals(skill);
            boolean clear = occupiedCast
                    ? owner.level().getWorldBorder().isWithinBounds(mob.getBoundingBox())
                    && owner.level().noBlockCollision(mob, mob.getBoundingBox())
                    : owner.level().noCollision(mob, mob.getBoundingBox());
            if (!clear) { mob.discard(); continue; }
            mob.setNoAi(true); mob.setSilent(true); mob.setPersistenceRequired(); mob.addTag(MARKER);
            var health = mob.getAttribute(Attributes.MAX_HEALTH);
            if (health != null) health.setBaseValue(Math.clamp(num(options, "health", 100), 1, 1_000_000));
            mob.setHealth(mob.getMaxHealth());
            var attack = mob.getAttribute(Attributes.ATTACK_DAMAGE);
            if (attack != null) attack.setBaseValue(0);
            var unit = new Unit(owner, mob, skill, options, at,
                    Math.max(0, num(options, "damage", damage)), duration, now);
            if (str(options, "appearance", "").equals("owner_costume") && unit.appearance == null) { mob.discard(); continue; }
            mob.setAttached(MobArena.SUMMON_OWNER, owner.getScoreboardName());
            ACTIVE.put(mob.getUUID(), unit); units.add(unit);
            if (!owner.level().addFreshEntity(mob)) { ACTIVE.remove(mob.getUUID()); units.remove(unit); mob.discard(); continue; }
            if (unit.fireImmune) mob.clearFire();
            if (unit.appearance != null) {
                float yaw = unit.rushDirection.horizontalDistanceSqr() > 1e-6
                        ? (float) Math.toDegrees(Math.atan2(-unit.rushDirection.x, unit.rushDirection.z)) : owner.getYRot();
                mob.setYRot(yaw); mob.setXRot(owner.getXRot());
                mob.yBodyRot = mob.yBodyRotO = yaw;
                mob.yHeadRot = mob.yHeadRotO = yaw;
                for (ServerPlayer viewer : PlayerLookup.tracking(mob)) sendAppearance(unit, viewer, now);
                if (owner.level() == mob.level() && owner.distanceToSqr(mob) <= 96 * 96) sendAppearance(unit, owner, now);
            } else ArenaServer.fxOn(owner, mob, "summon:" + unit.hero, at, Vec3.ZERO, (int)(unit.until - now));
            created++;
            made = true;
        }
        return made;
    }
    public void tick(long now) {
        if (units.isEmpty() || MatchRooms.paused(owner)) return;
        for (Unit unit : List.copyOf(units)) {
            if (!unit.valid(now)) {
                if (unit.entity.isDeadOrDying() && unit.deathRadius > 0 && unit.currentOwner()
                        && ACTIVE.get(unit.entity.getUUID()) == unit && now < unit.until) deathSlow(unit, now);
                remove(unit);
                continue;
            }
            Mob mob = unit.entity;
            if (unit.fireImmune) mob.clearFire();
            if (unit.behavior.equals("decoy")) {
                if (unit.leap != null) {
                    DecoyLeap leap = unit.leap;
                    long elapsed = now - leap.startTick();
                    if (elapsed > 0) {
                        double frac = Math.clamp((double) elapsed / leap.ticks(), 0.0, 1.0);
                        Vec3 nextPos = MotionCurve.sample(leap.from(), leap.to(), frac, leap.arc());
                        mob.setPos(nextPos.x, nextPos.y, nextPos.z);
                        float yaw = (float) Math.toDegrees(Math.atan2(-leap.dir().x, leap.dir().z));
                        mob.setYRot(yaw); mob.setYHeadRot(yaw); mob.yBodyRot = yaw;
                        mob.fallDistance = 0; mob.hurtMarked = true;
                        syncTeleport(mob, frac >= 1.0);
                        if (elapsed >= leap.ticks()) {
                            unit.leap = null;
                            mob.setOnGround(true);
                            var combat = ArenaServer.combat(owner);
                            if (combat != null) combat.skills().decoyPounceImpact(mob, leap.to(), leap.dir(),
                                    leap.rank(), leap.serial(), leap.alreadyHit(), leap.blockedSpells(), now);
                        }
                    }
                } else {
                    boolean rushing = now < unit.rushEnd;
                    double speed = rushing ? unit.rushSpeed : 0;
                    if (rushing && "spider".equals(unit.hero)) {
                        // Autonomous Spider E decoy AI: scurries forward on its own or chases the nearest enemy to feint an attack,
                        // completely independent of the real player's movement input!
                        int steerPeriod = EngineClock.legacyTicksToEngine(4);
                        if (now % steerPeriod == Math.floorMod(mob.getId(), steerPeriod) || !target(unit, unit.target, mob.position())) {
                            unit.target = owner.level().getEntitiesOfClass(LivingEntity.class,
                                    ArenaGeometry.searchBox(owner, mob.position(), mob.position(), Math.max(8.0, unit.range)),
                                    candidate -> target(unit, candidate, mob.position()))
                                    .stream()
                                    .min(Comparator.<LivingEntity, Boolean>comparing(candidate -> !(candidate instanceof ServerPlayer))
                                            .thenComparingDouble(candidate -> distance(unit, mob.position(), candidate.position()))
                                            .thenComparingInt(LivingEntity::getId))
                                    .orElse(null);
                        }
                        if (unit.target != null && unit.target.isAlive()) {
                            Vec3 toEnemy = unit.target.position().subtract(mob.position()).multiply(1, 0, 1);
                            double horizSq = toEnemy.lengthSqr();
                            if (horizSq > 1.45 * 1.45) {
                                unit.rushDirection = toEnemy.normalize();
                            } else {
                                if (horizSq > 1e-4) unit.rushDirection = toEnemy.normalize();
                                speed = 0; // Hold melee feint distance facing the target
                            }
                        }
                        if (unit.rushDirection.lengthSqr() > 1e-4) {
                            float yaw = (float) Math.toDegrees(Math.atan2(-unit.rushDirection.x, unit.rushDirection.z));
                            mob.setYRot(yaw);
                            mob.setYHeadRot(yaw);
                            mob.yBodyRot = yaw;
                        }
                    }
                    unit.motion.rush(unit.rushDirection, speed, ArenaStatuses.canMove(mob));
                    if (rushing && mob.horizontalCollision && !"spider".equals(unit.hero)) unit.rushEnd = now;
                }
                if (now % EngineClock.legacyTicksToEngine(10) == 0) for (Mob enemy : owner.level().getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(unit.range),
                        candidate -> candidate != mob && hostile(unit, candidate))) {
                    if (enemy.getTarget() == owner || enemy.getTarget() == null) enemy.setTarget(mob);
                }
                continue;
            }
            Vec3 anchor = unit.behavior.equals("guard") ? unit.origin : owner.position();
            int retargetPeriod = EngineClock.legacyTicksToEngine(5);
            if (now % retargetPeriod == Math.floorMod(mob.getId(), retargetPeriod) || !target(unit, unit.target, anchor)) {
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
                    EngineClock.perLegacyTickToEngine(.18) * Math.clamp(ArenaStatuses.multiplier(mob, "move_speed"), 0, 3), ArenaStatuses.canMove(mob), now);
            if (!unit.valid(now)) continue; // Native collision/fall callbacks may close the owner's scope.
            if (target(unit, unit.target, anchor) && ArenaStatuses.canAttack(mob) && now >= unit.nextAttack
                    && distance(unit, mob.position(), unit.target.position()) <= unit.attackRange * unit.attackRange) {
                unit.nextAttack = now + unit.interval;
                LivingEntity attacked = unit.target;
                mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                WardenEcho.released(mob, now);
                boolean hit = ArenaServer.damage(owner, attacked, unit.damage * ArenaStatuses.outgoing(mob), unit.damageType, false, unit.skill);
                if (!hit || !unit.valid(now) || attacked.level() != mob.level()) continue;
                if (unit.hitResourceDrain > 0 && unit.hero.equals("silverfish") && attacked instanceof ServerPlayer player) {
                    SilverfishEffects.drain(owner, player, unit.hitResourceDrain);
                } else if (unit.hitResourceDrain > 0 && attacked instanceof ServerPlayer player) {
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
        if (unit == swapLink) swapLink = null;
        units.remove(unit);
        ACTIVE.remove(unit.entity.getUUID(), unit);
        unit.motion.close();
        if (unit.appearance != null) {
            var server = unit.entity.level().getServer();
            for (UUID viewerId : unit.appearanceAudience) {
                ServerPlayer viewer = server.getPlayerList().getPlayer(viewerId);
                if (viewer != null && ServerPlayNetworking.canSend(viewer, DecoyPackets.Remove.TYPE))
                    ServerPlayNetworking.send(viewer, new DecoyPackets.Remove(unit.entity.getUUID(), unit.appearance.appearance().serial()));
            }
            unit.appearanceAudience.clear();
        } else if (owner.level() == unit.entity.level())
            ArenaServer.fxOn(owner, unit.entity, "summon_end:" + unit.hero, unit.entity.position(), Vec3.ZERO, 1);
        unit.entity.discard();
    }
    @Override public void close() { if (closed) return; closed = true; for (Unit unit : List.copyOf(units)) remove(unit); }
}
