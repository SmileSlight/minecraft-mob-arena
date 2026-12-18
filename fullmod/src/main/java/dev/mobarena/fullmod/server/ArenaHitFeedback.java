package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.FeedbackPackets;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Bounded server facts only: no HP, motion, control or cooldown is applied from this bus. */
public final class ArenaHitFeedback {
    public record MotionOrigin(LivingEntity actor, String skill, int serial, String hero, long revision) {}
    private static final UUID NONE = new UUID(0, 0);
    private static final int MAX_QUEUED = 2048, MAX_PER_VIEWER = 64, MAX_CASTS = 4096;
    private static final Set<String> CONTROLS = Set.of("slow", "root", "tether", "grounded", "stun", "silence", "disarm",
            "suppression", "airborne", "grab", "charm", "fear", "taunt", "sleep", "blind", "attack_slow");
    private record CastKey(UUID actor, String skill) {}
    private record Deadline(MatchRoom room, long until) {
        boolean expired(long raw) {
            return room == null ? raw >= until : !room.active() || room.localTime(raw) >= until;
        }
    }
    private record Cast(int serial, Deadline expires, String hero, ServerLevel world) {}
    private record CueKey(UUID actor, int serial, String kind) {}
    private record AttackKey(UUID actor, int serial) {}
    private record ControlKey(UUID target, String mechanic) {}
    private record ControlWatch(ServerPlayer source, LivingEntity target, ServerLevel world, String mechanic, String skill, long until) {}
    private record Key(UUID viewer, UUID actor, UUID target, UUID beneficiary, long tick, int serial, String kind,
                       String damageKind, String shield, String detail) {}
    private record Pending(ServerPlayer viewer, LivingEntity actor, LivingEntity target, LivingEntity beneficiary,
                           ServerLevel world, FeedbackPackets.Event event) {}
    private static final class Landing {
        final ServerPlayer source;
        final LivingEntity target;
        final String skill, hero;
        final ServerLevel world;
        final long until;
        boolean airborne;
        Landing(ServerPlayer source, LivingEntity target, String skill, long until) {
            this.source = source; this.target = target; this.skill = skill; this.hero = ArenaServer.heroId(source);
            this.world = source.level(); this.until = until; airborne = !target.onGround();
        }
    }
    public static final class Scope implements AutoCloseable {
        private final LivingEntity actor;
        private final String skill;
        private final int serial;
        private final LivingEntity origin;
        private boolean closed;
        private Scope(LivingEntity actor, String skill, int serial, LivingEntity origin) {
            this.actor = actor; this.skill = safe(skill); this.serial = serial; this.origin = origin;
        }
        @Override public void close() {
            if (closed) return;
            closed = true;
            if (SCOPES.peek() != this) throw new IllegalStateException("Feedback cast scope order violated");
            SCOPES.pop();
        }
    }
    private static final ArrayDeque<Scope> SCOPES = new ArrayDeque<>();
    private static final Map<CastKey, Cast> CASTS = new LinkedHashMap<>();
    private static final Map<CueKey, Deadline> CUES = new LinkedHashMap<>();
    private static final Map<AttackKey, Deadline> EMPOWERED = new LinkedHashMap<>();
    private static final Map<UUID, Landing> LANDINGS = new LinkedHashMap<>();
    private static final Map<ControlKey, ControlWatch> CONTROLS_LIVE = new LinkedHashMap<>();
    private static final Map<Key, Pending> QUEUE = new LinkedHashMap<>();
    private static final Map<UUID, Integer> VIEWER_QUEUED = new HashMap<>();
    private static long sequence, queueTick = Long.MIN_VALUE;
    private ArenaHitFeedback() {}

    public static Scope scope(LivingEntity actor, String skill, int serial) {
        Scope scope = new Scope(actor, skill, serial, null); SCOPES.push(scope); return scope;
    }
    public static Scope impact(LivingEntity actor, LivingEntity target, String skill) {
        Scope scope = new Scope(actor, skill, serial(actor, skill), target); SCOPES.push(scope); return scope;
    }

    public static void cue(ServerPlayer source, String skill, int phase, int serial, Vec3 origin, Vec3 direction, int flags) {
        if (phase != Wire.CUE_BASIC && phase != Wire.CUE_CAST) return;
        if (phase == Wire.CUE_CAST && skill == null) return; // A basic's release cue is not a second skill cast.
        String kind = phase == Wire.CUE_BASIC ? "basic" : "cast", id = safe(skill);
        var key = new CueKey(source.getUUID(), serial, kind);
        if (CUES.containsKey(key)) return;
        MatchRoom room = MatchRooms.arena(source);
        long now = room == null ? ArenaServer.now() : room.localTime(ArenaServer.now());
        var expires = new Deadline(room, now + EngineClock.legacyTicksToEngine(1200));
        trim(CUES, MAX_CASTS); CUES.put(key, new Deadline(room, now + EngineClock.legacyTicksToEngine(12000)));
        if (phase == Wire.CUE_BASIC && (flags & Wire.CUE_EMPOWERED) != 0) {
            trim(EMPOWERED, MAX_CASTS); EMPOWERED.put(new AttackKey(source.getUUID(), serial), expires);
        }
        trim(CASTS, MAX_CASTS);
        CASTS.put(new CastKey(source.getUUID(), id), new Cast(serial, expires, ArenaServer.heroId(source), source.level()));
        emit(source, source, null, kind, (flags & Wire.CUE_EMPOWERED) != 0 ? "medium" : "light",
                "none", "", "", id, 0, phase == Wire.CUE_BASIC, false, serial);
    }

    public static void hit(ServerPlayer source, LivingEntity target, String skill, boolean basic, String damageKind,
                           double healthDealt, boolean critical, boolean execute, boolean periodic) {
        if (!(healthDealt > 0) || !Double.isFinite(healthDealt)) return;
        int serial = serial(source, skill);
        var expires = basic ? EMPOWERED.get(new AttackKey(source.getUUID(), serial)) : null;
        boolean empowered = expires != null && !expires.expired(ArenaServer.now());
        var weapon = basic ? dev.mobarena.fullmod.data.FrameProfile.of(ArenaJson.obj(ArenaServer.definition(source),"weapon")) : null;
        boolean heavyWeapon = weapon != null && (empowered || weapon.feedbackTier().equals("heavy"));
        emit(source, target, null, "hit", execute ? "execute" : critical || heavyWeapon ? "heavy" : basic && !empowered ? "light" : "medium",
                damageKind, "", periodic ? "periodic" : critical ? "critical" : empowered ? "empowered" : "", safe(skill), healthDealt, basic, false, serial);
    }

    public static void nativeHit(LivingEntity target, DamageSource damage, String kind, double healthDealt) {
        if (!(healthDealt > 0) || !Double.isFinite(healthDealt)) return;
        LivingEntity source = damage.getEntity() instanceof LivingEntity living ? living : null;
        boolean basic = damage.is(DamageTypes.PLAYER_ATTACK) || damage.is(DamageTypeTags.IS_PROJECTILE);
        emit(source, target, null, "hit", basic ? "light" : "medium", kind, "", "native", "", healthDealt, basic, false, 0);
    }

    static void shield(LivingEntity source, LivingEntity target, String type, double absorbed, boolean broken, boolean blocked) {
        if (source == null && !SCOPES.isEmpty()) source = SCOPES.peek().actor;
        if (blocked) emit(source, target, null, "block", "heavy", "none", type, "", currentSkill(source), absorbed, false, false, serial(source, currentSkill(source)));
        else if (absorbed > 0) emit(source, target, null, "shield_absorb", "light", "none", type, "", currentSkill(source), absorbed, false, false, serial(source, currentSkill(source)));
        if (broken && !blocked) emit(source, target, null, "shield_break", "heavy", "none", type, "", currentSkill(source), 0, false, false, serial(source, currentSkill(source)));
    }

    public static void heal(ServerPlayer source, LivingEntity target, double healthBefore) {
        double actual = Math.max(0, target.getHealth() - healthBefore);
        if (actual > 0) benefit(source, target, provenance(source), "heal", actual, "health");
    }

    /** Origin is the actual triggering entity; beneficiary is always the real resource/HP/CD recipient. */
    public static void benefit(ServerPlayer source, LivingEntity beneficiary, LivingEntity origin, String kind, double actual, String detail) {
        if (!Set.of("heal", "resource", "cooldown").contains(kind) || !Double.isFinite(actual) || actual == 0) return;
        if (origin == null) origin = provenance(source);
        emit(source, origin, beneficiary, kind, "light", "none", "", safe(detail), currentSkill(source), actual, false, true, serial(source, currentSkill(source)));
    }

    public static void control(ServerPlayer source, LivingEntity target, String mechanic, int duration, String skill) {
        if (!CONTROLS.contains(mechanic) || duration <= 0) return;
        if (skill == null) skill = currentSkill(source);
        emit(source, target, null, "control", Set.of("stun", "suppression", "airborne", "grab", "fear", "sleep").contains(mechanic) ? "heavy" : "medium",
                "none", "", mechanic, safe(skill), duration, false, false, serial(source, skill));
        long now = ArenaServer.now(target);
        if (CONTROLS_LIVE.size() < 2048)
            CONTROLS_LIVE.put(new ControlKey(target.getUUID(), mechanic), new ControlWatch(source, target, source.level(), mechanic, safe(skill), now + duration + EngineClock.legacyTicksToEngine(2)));
        if (mechanic.equals("airborne") && LANDINGS.size() < 1024)
            LANDINGS.put(target.getUUID(), new Landing(source, target, safe(skill), now + Math.clamp(duration + EngineClock.legacyTicksToEngine(60), EngineClock.legacyTicksToEngine(20), EngineClock.legacyTicksToEngine(400))));
    }

    public static void landing(ServerPlayer source, LivingEntity target, String skill) {
        emit(source, target, null, "landing", "heavy", "none", "", "airborne", safe(skill), 0, false, false, serial(source, skill));
    }

    static MotionOrigin motionOrigin(ServerPlayer mover) {
        LivingEntity actor = SCOPES.isEmpty() ? mover : SCOPES.peek().actor;
        String skill = currentSkill(actor);
        return new MotionOrigin(actor, skill, serial(actor, skill), actor instanceof ServerPlayer player ? ArenaServer.heroId(player) : "",
                ArenaCatalog.snapshot().revision());
    }

    static void wallSlam(MotionOrigin origin, LivingEntity target) {
        if (origin == null || origin.revision != ArenaCatalog.snapshot().revision() || origin.actor == null
                || origin.actor.isRemoved() || origin.actor.level() != target.level()
                || origin.actor instanceof ServerPlayer player && !origin.hero.equals(ArenaServer.heroId(player))) return;
        emit(origin.actor, target, null, "wall_slam", "heavy", "none", "", "collision", origin.skill, 0, false, false, origin.serial);
    }

    private static void emit(LivingEntity actor, LivingEntity target, LivingEntity beneficiary, String kind, String tier,
                             String damageKind, String shield, String detail, String skill, double amount, boolean basic,
                             boolean privateGain, int serial) {
        if (target == null || target.isRemoved() || !(target.level() instanceof ServerLevel world)
                || actor != null && actor.level() != world || beneficiary != null && beneficiary.level() != world
                || !Double.isFinite(amount)) return;
        beginTick();
        if (QUEUE.size() >= MAX_QUEUED) return;
        Set<ServerPlayer> viewers = new LinkedHashSet<>();
        if (!privateGain) viewers.addAll(PlayerLookup.tracking(target));
        if (actor instanceof ServerPlayer source) viewers.add(source);
        if ((privateGain ? beneficiary : target) instanceof ServerPlayer player) viewers.add(player);
        Vec3 floor = floor(target), direction = actor == null ? Vec3.ZERO : target.position().subtract(actor.position()).multiply(1, 0, 1).normalize();
        String hero = actor instanceof ServerPlayer player ? ArenaServer.heroId(player) : "";
        long eventTick = ArenaServer.now(target);
        for (ServerPlayer viewer : viewers) {
            if (QUEUE.size() >= MAX_QUEUED || viewer.level() != world || !visible(viewer, target) || !CombatVision.region(viewer, floor)
                    || beneficiary != null && !visible(viewer, beneficiary) || !ServerPlayNetworking.canSend(viewer, FeedbackPackets.Event.TYPE)) continue;
            boolean seeActor = actor == null || visible(viewer, actor);
            var key = new Key(viewer.getUUID(), seeActor ? uuid(actor) : NONE, target.getUUID(), uuid(beneficiary), ArenaServer.now(), serial, kind, damageKind, shield, detail);
            Pending previous = QUEUE.get(key);
            if (previous == null && VIEWER_QUEUED.getOrDefault(viewer.getUUID(), 0) >= MAX_PER_VIEWER) continue;
            if (previous == null) VIEWER_QUEUED.merge(viewer.getUUID(), 1, Integer::sum);
            double prior = previous == null ? 0 : previous.event.amount();
            float actual = (float)Math.clamp(kind.equals("control") ? amount == 0 ? 0 : Math.max(amount, prior) : amount + prior, -1_000_000, 1_000_000);
            String actualTier = kind.equals("control") && amount == 0 ? "light"
                    : previous != null && tierRank(previous.event.tier()) > tierRank(tier) ? previous.event.tier() : tier;
            var event = new FeedbackPackets.Event(previous == null ? ++sequence : previous.event.id(), eventTick, ArenaCatalog.snapshot().revision(),
                    seeActor && actor != null ? actor.getId() : -1, target.getId(), beneficiary == null ? -1 : beneficiary.getId(), serial,
                    seeActor ? uuid(actor) : NONE, target.getUUID(), uuid(beneficiary), world.dimension().identifier().toString(),
                    kind, actualTier, damageKind, shield, detail, seeActor ? hero : "", seeActor ? skill : "", actual,
                    floor.x, floor.y, floor.z, (float)direction.x, (float)direction.z, basic);
            QUEUE.put(key, new Pending(viewer, seeActor ? actor : null, target, beneficiary, world, event));
        }
    }

    private static boolean visible(ServerPlayer viewer, LivingEntity target) {
        return target == viewer || viewer.level() == target.level() && !target.isRemoved()
                && viewer.level().hasChunkAt(target.blockPosition()) && !target.isInvisibleTo(viewer)
                && CombatVision.entity(viewer, target) && CombatVision.region(viewer, target.position());
    }

    private static Vec3 floor(LivingEntity target) {
        Vec3 feet = target.position();
        // A short downward collider ray respects actual walls/cells and never snaps onto a roof above the unit.
        var hit = target.level().clip(new ClipContext(feet.add(0, .1, 0), feet.add(0, -16, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
        return hit.getType() == HitResult.Type.MISS ? feet : hit.getLocation().add(0, .015, 0);
    }

    private static int serial(LivingEntity actor, String skill) {
        if (actor == null) return 0;
        for (Scope scope : SCOPES) if (scope.actor == actor && scope.skill.equals(safe(skill))) return scope.serial;
        Cast cast = CASTS.get(new CastKey(actor.getUUID(), safe(skill)));
        return cast != null && !cast.expires.expired(ArenaServer.now()) && cast.world == actor.level()
                && (!(actor instanceof ServerPlayer player) || cast.hero.equals(ArenaServer.heroId(player))) ? cast.serial : 0;
    }
    private static String currentSkill(LivingEntity actor) {
        for (Scope scope : SCOPES) if (scope.actor == actor) return scope.skill;
        return "";
    }
    private static UUID uuid(LivingEntity entity) { return entity == null ? NONE : entity.getUUID(); }
    private static LivingEntity provenance(LivingEntity actor) {
        for (Scope scope : SCOPES) if (scope.actor == actor && scope.origin != null) return scope.origin;
        return actor;
    }
    private static int tierRank(String tier) { return switch (tier) { case "execute" -> 3; case "heavy" -> 2; case "medium" -> 1; default -> 0; }; }
    private static String safe(String value) { return value == null ? "" : value; }
    private static <K, V> void trim(Map<K, V> map, int maximum) { if (map.size() >= maximum) map.remove(map.keySet().iterator().next()); }
    private static void beginTick() {
        long now = ArenaServer.now();
        if (queueTick == now) return;
        // Queue age is global even when the event's display timestamp belongs to a paused room.
        QUEUE.keySet().removeIf(key -> key.tick < now - 2);
        VIEWER_QUEUED.clear();
        for (Pending pending : QUEUE.values()) VIEWER_QUEUED.merge(pending.viewer.getUUID(), 1, Integer::sum);
        queueTick = now;
    }

    public static void tick(long now) {
        beginTick();
        for (var entry : List.copyOf(CONTROLS_LIVE.entrySet())) {
            ControlWatch watch = entry.getValue();
            if (watch.target.isRemoved() || watch.target.level() != watch.world) { CONTROLS_LIVE.remove(entry.getKey()); continue; }
            if (MatchRooms.paused(watch.target)) continue;
            long local = MatchRooms.localTime(watch.target, now);
            if (!watch.target.isAlive() || !ArenaStatuses.has(watch.target, watch.mechanic)) {
                LivingEntity source = watch.source.level() == watch.world && !watch.source.isRemoved() ? watch.source : null;
                emit(source, watch.target, null, "control", "light", "none", "", watch.mechanic, watch.skill, 0, false, false, 0);
                CONTROLS_LIVE.remove(entry.getKey());
            } else if (watch.until <= local) {
                // A renewed lease is still authoritative; await its actual removal rather than invent an end.
                CONTROLS_LIVE.put(entry.getKey(), new ControlWatch(watch.source, watch.target, watch.world, watch.mechanic, watch.skill, local + EngineClock.targetTps()));
            }
        }
        for (var entry : List.copyOf(LANDINGS.entrySet())) {
            Landing watch = entry.getValue();
            if (watch.target.isRemoved() || !watch.target.isAlive() || !watch.source.isAlive()
                    || watch.until <= MatchRooms.localTime(watch.target, now)
                    || watch.source.level() != watch.world || watch.target.level() != watch.world || !watch.hero.equals(ArenaServer.heroId(watch.source))) {
                LANDINGS.remove(entry.getKey()); continue;
            }
            if (MatchRooms.paused(watch.target)) continue;
            if (!watch.target.onGround()) watch.airborne = true;
            else if (watch.airborne) { landing(watch.source, watch.target, watch.skill); LANDINGS.remove(entry.getKey()); }
        }
        for (Pending pending : new ArrayList<>(QUEUE.values())) {
            ServerPlayer viewer = pending.viewer;
            var event = pending.event;
            if (viewer.isRemoved() || viewer.level() != pending.world || event.revision() != ArenaCatalog.snapshot().revision()
                    || !visible(viewer, pending.target) || !CombatVision.region(viewer, new Vec3(event.x(), event.y(), event.z()))
                    || pending.beneficiary != null && !visible(viewer, pending.beneficiary)
                    || pending.actor != null && !visible(viewer, pending.actor)
                    || !ServerPlayNetworking.canSend(viewer, FeedbackPackets.Event.TYPE)) continue;
            ServerPlayNetworking.send(viewer, event);
        }
        QUEUE.clear(); VIEWER_QUEUED.clear();
        if (now % EngineClock.targetTps() == 0) {
            CASTS.values().removeIf(cast -> cast.expires.expired(now));
            CUES.values().removeIf(deadline -> deadline.expired(now));
            EMPOWERED.values().removeIf(deadline -> deadline.expired(now));
        }
    }

    public static void clear(LivingEntity entity) {
        UUID id = entity.getUUID();
        CASTS.keySet().removeIf(key -> key.actor.equals(id)); CUES.keySet().removeIf(key -> key.actor.equals(id));
        EMPOWERED.keySet().removeIf(key -> key.actor.equals(id));
        LANDINGS.values().removeIf(watch -> watch.target == entity || watch.source == entity);
        CONTROLS_LIVE.values().removeIf(watch -> watch.target == entity);
        QUEUE.values().removeIf(pending -> pending.actor == entity || pending.target == entity || pending.beneficiary == entity || pending.viewer == entity);
    }
    public static void reset() {
        CASTS.clear(); CUES.clear(); EMPOWERED.clear(); LANDINGS.clear(); CONTROLS_LIVE.clear(); QUEUE.clear(); VIEWER_QUEUED.clear(); queueTick = Long.MIN_VALUE;
    }
}
