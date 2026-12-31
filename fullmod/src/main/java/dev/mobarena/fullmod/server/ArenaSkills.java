package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.data.FrameProfile;

import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.SlimeCue;
import dev.mobarena.fullmod.data.SurgeCue;
import dev.mobarena.fullmod.data.DrownedTideRules;

import com.google.gson.*;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.CatalogValidator;
import dev.mobarena.fullmod.data.AutoTargetRules;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.data.HeroHover;
import dev.mobarena.fullmod.data.WitherCastOrigins;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.engine.EnginePhysics;
import dev.mobarena.fullmod.movement.ArenaLanding;
import dev.mobarena.fullmod.movement.MotionCurve;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.phys.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Configured skill timelines; no hero-specific damage or range is hard-coded here. */
public final class ArenaSkills implements AutoCloseable {
    private static final Set<String> MANUAL = Set.of("cast", "variant");
    private static final Set<String> MOBILITY = Set.of("wall_climb", "blink", "blink_strike", "recoil", "dash",
            "parasite_attach", "swap_decoy", "creeper_crowstorm_ambush", "stormbringer_leap", "dragon_form_shift",
            "vex_blade_perch", "vex_shadow_infest", "phantom_nightfall_raid",
            "cave_twin_fang", "drowned_phantom_dash", "husk_sand_pool", "bee_pollen_shield",
            "jockey_web_swing", "jockey_wall_perch", "jockey_pounce_net",
            "breeze_air_dive", "golem_hero_drop", "horse_cavalry_highway",
            "mutant_unstoppable_rush", "zoglin_undying_rage",
            "rabbit_vital_leap", "rabbit_vital_spin", "vindicator_guillotine",
            "nautilus_shell_roll", "hoglin_ram_push", "hoglin_double_charge", "camel_dune_leap");
    private static int chainDepth, effectsInChain;
    private static final Set<String> FIRED = new HashSet<>();
    private static int liveZones;
    private final ServerPlayer owner;
    private final ServerLevel world;
    private final ArenaCatalog.Snapshot generation;
    private final String heroId;
    private final JsonObject hero, skills;
    private final boolean hasOffensiveReaction;
    private final boolean hasSupportReaction;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<String, Long> pulses = new HashMap<>();
    private final List<Zone> zones = new ArrayList<>();
    private final ArenaObjects objects;
    private final ArenaSummons summons;
    private final V8RoleERuntime roleE;
    private final V9RoleCRuntime roleC;
    private boolean chargeLockPresented;
    private final SkillLifecycle lifecycle = new SkillLifecycle();
    private record ChargeBegin(String id, long tick, int serial, int press) {}
    private final Map<Integer, ChargeBegin> charging = new HashMap<>();
    private ChargeBegin releasedCharge;
    record EffectTarget(int index, UUID target) {
        // A scan can visit the owner or an ally before the first damaged enemy.
        // Only hit-gated rewards may re-enter the owner pass on a later contact.
        static boolean eligible(JsonObject effect, boolean ownerPass, boolean damageHit) {
            if (!bool(effect, "requireHit", false)) return ownerPass;
            return damageHit && (ownerPass || bool(effect, "oncePerCast", false));
        }

        // Only pre-existing marks qualify. Post-hit tests (e.g. actually applying a slow)
        // must stay live and cannot be inferred from a slow already on the victim.
        static boolean impactMark(JsonObject effect) {
            if (markedExecute(effect)) return true;
            if (!bool(effect, "requireHit", false) || !str(effect, "target", "self").equals("self")) return false;
            JsonObject condition = obj(effect, "condition");
            if (mark(condition)) return true;
            if (!str(condition, "type", "").equals("all")) return false;
            boolean found = false;
            for (var item : arr(condition, "children")) {
                JsonObject part = item.getAsJsonObject();
                if (mark(part)) found = true;
                else if (!Set.of("cast_resource_at_least", "cast_strength_at_least",
                        "cast_time_at_least", "level_at_least").contains(str(part, "type", ""))) return false;
            }
            return found;
        }
        static boolean markedExecute(JsonObject effect) {
            return "execute".equals(str(effect, "type", "")) && mark(obj(effect, "condition"));
        }
        static boolean routeHit(String hero, String skill, boolean finishing, Set<UUID> hits, UUID victim) {
            return finishing && "skeleton_horse_rider".equals(hero) && "sentence".equals(skill)
                    && victim != null && hits.contains(victim);
        }
        private static boolean mark(JsonObject condition) {
            String type = str(condition, "type", "");
            return (type.equals("buff") || type.equals("owned_buff")) && str(condition, "subject", "").equals("target");
        }
        // Spending a mark gated by its owner must leave the same mark from other casters intact.
        static boolean spendsOwnMark(JsonObject effect) {
            JsonObject guard = obj(effect, "condition");
            return "enemy".equals(str(effect, "target", "self"))
                    && "owned_buff".equals(str(guard, "type", ""))
                    && "target".equals(str(guard, "subject", ""))
                    && str(effect, "key", "").equals(str(guard, "key", ""));
        }
        static EffectTarget once(JsonObject effect, int index, UUID owner, UUID recipient) {
            return new EffectTarget(index, bool(effect, "onceAcrossTargets", false) ? owner : recipient);
        }
    }
    private static final class CastLease {
        final int feedbackSerial;
        final Set<EffectTarget> completed = new HashSet<>();
        final Set<UUID> blockedSpells = new HashSet<>();
        // Shared by every primary victim within this one area cast, not subsequent casts.
        final Set<UUID> chained = new HashSet<>();
        final Set<UUID> roleHits = new HashSet<>();
        final Set<Integer> launchEffects = new HashSet<>();
        boolean abductRefunded, skewered;
        double resourceBeforeCost;
        String consumedBuff;
        final double strength;
        final long started;
        long chargeReleased = Long.MAX_VALUE;
        boolean offensiveReaction;
        boolean supportReaction;
        boolean passiveImpactSent;
        boolean framedActionSent;
        boolean framePaid;
        Vec3 landingPick;
        Vec3 landingEnd;
        Vec3 blinkEnd;
        boolean tideLaunch;
        boolean returning;
        private JsonArray rewardSource;
        private final BitSet markRewards = new BitSet(0);

        BitSet impactRewards(JsonArray effects) {
            if (rewardSource != effects) {
                rewardSource = effects;
                markRewards.clear();
                for (int i = 0; i < effects.size(); ++i)
                    if (EffectTarget.impactMark(effects.get(i).getAsJsonObject())) markRewards.set(i);
            }
            return markRewards;
        }

        CastLease(double resourceBeforeCost, String consumedBuff, double strength, long started) {
            this(resourceBeforeCost,consumedBuff,strength,started,0);
        }
        CastLease(double resourceBeforeCost, String consumedBuff, double strength, long started, int serial) {
            this.feedbackSerial = serial>0 ? serial : ArenaServer.nextCueSerial();
            this.resourceBeforeCost = resourceBeforeCost;
            this.consumedBuff = consumedBuff;
            this.strength = strength;
            this.started = started;
        }
    }
    private record Channel(String id, JsonObject skill, LivingEntity target, int rank, Vec3 origin,
                           Vec3 direction, long end, int interval, int serial, CastLease lease) {}
    private Channel channel;
    private record PendingCast(String id, JsonObject skill, LivingEntity target, int rank, Vec3 origin,
                               Vec3 direction, boolean fixedOrigin, long releaseAt, CastLease lease, int sequence) {}
    private PendingCast pending;
    private final BeeStingRecovery sting = new BeeStingRecovery();
    private record FrameWindup(String id, JsonObject skill, CastLease lease, FrameProfile profile, boolean recast) {}
    private FrameWindup frameWindup;
    private record QueuedCharge(int slot, int press) {}
    private QueuedCharge queuedCharge;
    boolean hasQueuedCharge(int slot) { return queuedCharge != null && queuedCharge.slot == slot; }
    private final CastRecovery recovery = new CastRecovery();
    private double presentedFrameSpeed = 1;
    private boolean stingControlSent;
    private long nextChannelPulse;
    private static final int CHANNEL_STARTUP_LOCK_TICKS = 10;
    private long channelStartTick = -1000;
    private boolean channelLockPresented;
    private Vec3 returnAnchor;
    private long returnUntil, clock;
    private Vec3 riderPosition;
    private Vec3 lastObservedPosition;
    private boolean walkedThisTick;
    private long lastAudibleStep = -1;
    private Vec3 walkedDirection = Vec3.ZERO;
    private double momentum;
    private long basicHits;
    private final boolean earlyOffensiveHit, hasShieldReaction;
    private boolean closed;

    private static final class Zone {
        final int serial;
        final String id;
        final JsonObject skill, area;
        int rank;
        final long born;
        long until;
        long lastScan = Long.MIN_VALUE;
        // A firstPulse may only establish a telegraph. Keep contact independent of the gameplay scan clock.
        long firstContact = Long.MIN_VALUE;
        final Vec3 origin, pathDirection;
        final boolean fixedFacing, moving;
        boolean flushSweep;
        Vec3 center, previous, direction, reflectionPoint, reflectionNormal;
        double surface;
        final LivingEntity lock;
        ElderTideWard tideWard;
        final Set<UUID> hit = new HashSet<>();
        Set<UUID> sharedHit;
        LivingEntity visualActor;
        int parentSerial;
        final List<LivingEntity> carried = new ArrayList<>();
        final CastLease effects;
        final ProjectileRules projectile;
        double impactScale = 1;
        final Map<String, LivingEntity> members = new HashMap<>();
        final Set<String> seenMembers = new HashSet<>();
        final String lease = "aura/" + UUID.randomUUID();
        boolean selfHit, returning, restartLeg, bounced, released, linkedResolved, starting, travelEnded;
        int pathSegment;
        double returnSpeed = .8;
        Vec3 travelEnd, travelPrevious, projectileEnd;
        GroundWeb web;
        PiglinPayout payout;
        SkillFieldAudio audio;
        JsonObject entryBuff;
        long travelUntil;
        boolean approachingLine, finishing, landedRecast;
        LivingEntity cueActor(ServerPlayer owner) { return visualActor != null ? visualActor : owner; }
        Zone(String id, JsonObject skill, int rank, long now, Vec3 origin, Vec3 direction, LivingEntity lock,
             CastLease effects, double surface) {
            this.id = id; this.skill = skill.deepCopy(); this.area = obj(this.skill, "area"); this.rank = rank; this.born = now;
            this.serial = effects.feedbackSerial;
            this.fixedFacing = MANUAL.contains(str(skill,"trigger","cast")) && FrameProfile.of(skill) != null
                    && !SkillPresentation.releaseAim(skill);
            this.projectile = ProjectileRules.of(area, false);
            String anchor = str(area, "anchor", "fixed");
            this.moving = anchor.equals("projectile") || anchor.equals("path");
            int duration = integer(area, "duration", 1);
            this.until = now + (moving ? ProjectileRules.flightTicks(duration, EngineClock.scale())
                    : Math.max(1, EngineClock.legacyTicksToEngine(duration)));
            this.origin = this.center = this.previous = origin;
            this.direction = this.pathDirection = direction;
            this.lock = anchor.equals("lock") ? lock : null;
            this.effects = effects;
            this.surface = surface;
        }
    }
    /** Owner-only projection of actual charge/channel leases, not their visual recovery. */
    public JsonObject progressSnapshot(long now) {
        if (!valid()) return null;
        for (var start : charging.values()) {
            JsonObject rule = obj(skills,start.id), config = obj(rule,"charge");
            if (!config.isEmpty()) return progress("charge",start.id,start.serial,start.tick,
                    start.tick + EngineClock.legacyTicksToEngine(Math.clamp(integer(config,"maxTicks",40),1,200)),now);
        }
        long drainStart = TerrorStormRework.channelStart(owner);
        if (drainStart >= 0) return progress("channel", "gunpowder_siphon", kitChannelSerial, drainStart,
                drainStart + EngineClock.legacyTicksToEngine(40), now);
        long solarStart = SunPrismRework.channelStart(owner);
        if (solarStart >= 0) return progress("channel", "solar_barrage", kitChannelSerial, solarStart,
                solarStart + SunPrismRework.channelDuration(), now);
        if (channel != null && channel.end >= now)
            return progress("channel",channel.id,channel.serial,
                    channel.end-EngineClock.legacyTicksToEngine(integer(obj(channel.skill,"channel"),"durationTicks",20)),channel.end,now);
        for (var zone : zones) if (zone.skill.has("channel") && zone.until > now)
            return progress("channel",zone.id,zone.serial,zone.born,Math.min(zone.until,
                    zone.born + EngineClock.legacyTicksToEngine(integer(obj(zone.skill,"channel"),"durationTicks",20))),now);
        return null;
    }
    /** UI-only additions cannot change when bots may move, attack or interrupt a cast. */
    JsonObject ownerProgressSnapshot(long now) {
        var active = progressSnapshot(now);
        if (active != null || !valid()) return active;
        if (frameWindup == null) {
            return EngineV2Mechanics.ownerProgressSnapshot(owner, now);
        }
        var cast = frameWindup;
        var lease = cast.lease;
        if (pending != null && pending.lease == lease)
            return preparationProgress(cast.skill, cast.id, lease.feedbackSerial, lease.started, pending.releaseAt, now);
        // Some preparation windows are owned by an unreleased area. Do not
        // follow travelling projectiles, aftershocks, repeated hits or recovery.
        for (var zone : zones) if (zone.effects == lease && !zone.released) {
            long release = zone.born + EngineClock.legacyTicksToEngine(integer(zone.area, "delay", 0));
            return preparationProgress(cast.skill, cast.id, lease.feedbackSerial, zone.born,
                    Math.min(zone.until, release), now);
        }
        return EngineV2Mechanics.ownerProgressSnapshot(owner, now);
    }

    static JsonObject preparationProgress(JsonObject skill, String id, int serial, long start, long release, long now) {
        if (serial <= 0 || now < start || now >= release) return null;
        String kind = str(obj(skill, "presentation"), "castProgress", "");
        return switch (kind) {
            case "channel", "windup" -> progress(kind, id, serial, start, release, now);
            default -> null;
        };
    }

    boolean chargeMovementLocked() {
        return charging.values().stream().anyMatch(start ->
                bool(obj(obj(skills,start.id),"charge"),"lockMovement",false));
    }
    private static JsonObject progress(String kind,String skill,int serial,long started,long end,long now) {
        var value = new JsonObject(); value.addProperty("kind",kind); value.addProperty("skill",skill);
        value.addProperty("serial",serial); value.addProperty("startedTick",started);
        value.addProperty("endTick",end); value.addProperty("serverTick",now); return value;
    }

    public ArenaSkills(ServerPlayer owner, String heroId, JsonObject hero) {
        this.owner = owner; this.world = owner.level(); this.generation = ArenaCatalog.snapshot();
        this.heroId = heroId; this.hero = hero; this.skills = obj(hero, "skills"); this.objects = new ArenaObjects(owner);
        this.summons = new ArenaSummons(owner);
        this.roleE = new V8RoleERuntime(owner,hero,this);
        this.roleC = new V9RoleCRuntime(owner,this);
        earlyOffensiveHit = bool(hero, "earlyOffensiveHit", false);
        hasShieldReaction = skills.entrySet().stream()
                .anyMatch(row -> "shield_absorbed".equals(str(row.getValue().getAsJsonObject(), "trigger", "")));
        hasOffensiveReaction = skills.entrySet().stream()
                .anyMatch(row -> "offensive_hit".equals(str(row.getValue().getAsJsonObject(), "trigger", "")));
        hasSupportReaction = skills.entrySet().stream()
                .anyMatch(row -> "support_hit".equals(str(row.getValue().getAsJsonObject(), "trigger", "")));
    }
    private boolean valid() {
        var combat = ArenaServer.combat(owner);
        return !closed && owner.isAlive() && !owner.isRemoved() && !owner.isSpectator() && owner.level() == world
                && generation == ArenaCatalog.snapshot() && combat != null && combat.skills() == this
                && heroId.equals(ArenaServer.heroId(owner));
    }
    public String activeSkill(int index) {
        String base = null;
        for (var row : skills.entrySet()) {
            var skill = row.getValue().getAsJsonObject(); if (integer(skill, "slot", 0) != index + 1) continue;
            String trigger = str(skill, "trigger", "cast");
            if (trigger.equals("variant") && ArenaStatuses.stacks(owner, str(skill, "activationBuff", "")) > 0) return row.getKey();
            if (trigger.equals("cast")) base = row.getKey();
        }
        return base;
    }
    private JsonObject baseSkill(int index) {
        for (var row : skills.entrySet()) {
            var skill = row.getValue().getAsJsonObject();
            if (str(skill, "trigger", "cast").equals("cast") && integer(skill, "slot", 0) == index + 1) return skill;
        }
        return new JsonObject();
    }
    public int maxRank(int index) { return SkillValues.learnedMaxRank(index, baseSkill(index)); }
    public int requiredLevel(int index, int nextRank) {
        return SkillValues.requiredLevel(index, nextRank, baseSkill(index));
    }
    public int cooldownTicks(int index, long now) {
        String id = activeSkill(index); if (id == null) return 0;
        if (framePenalties.getOrDefault(id,0L) > now) return (int)(framePenalties.get(id)-now);
        if (recastState(id, now) != null) return 0;
        if (v9BJump != null && id.equals(v9BJump.cast.id)) return 0;
        var charges = chargeState(id, now);
        if (charges != null) return charges.cooldownTicks(now);
        return (int)Math.clamp(cooldowns.getOrDefault(id, 0L) - now, 0L, Integer.MAX_VALUE);
    }
    SkillLifecycle.Recast recastState(String id, long now) {
        var state = id == null ? null : lifecycle.recastState(id, now);
        if (state != null && (!V19SignatureMechanics.recastAvailable(owner, summons, id, obj(skills, id), now)
                || !EngineV2Mechanics.recastAvailable(owner, id, obj(skills, id), now))) {
            // The bite itself can produce the second grave after the recast window opens.
            if (!heroId.equals("zombie") || !id.equals("lunge")) lifecycle.endRecast(id);
            return null;
        }
        return state;
    }
    boolean refundOneCharge(String id, long now) { return lifecycle.refillCharge(id, now); }
    SkillLifecycle.ChargeState chargeState(String id, long now) {
        if (id == null) return null;
        var skill = skills.getAsJsonObject(id);
        return skill == null || !skill.has("charges") ? null : lifecycle.chargeState(id, skill, rank(id, skill), now);
    }
    public int chargeCount(int index, long now) { return chargeCount(activeSkill(index), now); }
    public int chargeCount(String id, long now) {
        var state = chargeState(id, now);
        return state == null ? 0 : state.available();
    }
    public int maxChargeCount(String id) {
        if (id == null || !skills.has(id)) return 0;
        var skill = skills.getAsJsonObject(id);
        return !skill.has("charges") ? 0 : SkillLifecycle.maxCharges(skill, rank(id, skill));
    }
    public V8RoleERuntime roleE() { return roleE; }
    double riderMomentum() { return roleE.riderMomentum(); }
    long basicHitCount() { return basicHits; }
    int ownedSummonCount(String type, double radius, long now) { return summons.count(type, radius, now); }
    boolean movingForResource() {
        double minVelSq = .0004 / (EngineClock.scale() * EngineClock.scale());
        return walkedThisTick || owner.getDeltaMovement().horizontalDistanceSqr() > minVelSq;
    }
    boolean resourceSkillEnabled(String id) {
        JsonObject skill = skills.has(id) ? skills.getAsJsonObject(id) : null;
        return skill != null && rank(id, skill) > 0 && !ArenaStatuses.has(owner, "break_passive");
    }
    public JsonObject cooldownState() {
        var out = new JsonObject();
        cooldowns.forEach(out::addProperty);
        framePenalties.forEach((id,until) -> { if (until > ArenaServer.now(owner)) out.addProperty("@windup/"+id,until); });
        lifecycle.save(out);
        return out;
    }
    public List<Long> cooldownEnds() {
        var out = new ArrayList<Long>(); for (int i = 0; i < 4; i++) { String id = activeSkill(i); out.add(id == null ? 0 : cooldowns.getOrDefault(id, 0L)); } return List.copyOf(out);
    }
    public void restoreCooldowns(List<Long> ends) {
        for (int i = 0; i < Math.min(4, ends.size()); i++) {
            String id = activeSkill(i);
            if (id == null) continue;
            cooldowns.put(id, ends.get(i));
            if (heroId.equals("ender_dragon")) DragonRework.syncUltimate(cooldowns, id);
        }
    }
    public void restoreCooldowns(JsonObject saved) {
        saved.entrySet().stream().filter(row -> row.getKey().startsWith("@windup/") && skills.has(row.getKey().substring(8)))
                .forEach(row -> framePenalties.put(row.getKey().substring(8),row.getValue().getAsLong()));
        saved.entrySet().stream().filter(row -> !row.getKey().startsWith("@charge/") && skills.has(row.getKey()))
                .forEach(e -> cooldowns.put(e.getKey(), e.getValue().getAsLong()));
        lifecycle.restore(saved, skills);
        if (heroId.equals("ender_dragon")) DragonRework.restoreSharedUltimate(cooldowns);
    }
    private int rank(String id, JsonObject skill) {
        if (MANUAL.contains(str(skill, "trigger", "cast"))) return ArenaServer.rank(owner, integer(skill, "slot", 1) - 1);
        if (skill.has("learnedRankSlot")) return ArenaServer.rank(owner, integer(skill, "learnedRankSlot", 1) - 1);
        int level = ArenaServer.level(owner), required = integer(skill, "requiredLevel", 1);
        if (level < required) return 0;
        if (obj(hero, "passiveValues").size() != 0) return Math.min(4, 1 + (level - 1) / 5);
        return Math.min(integer(skill, "maxRank", 1), 1 + (level - required) / Math.max(1, integer(skill, "levelStep", 5)));
    }
    public boolean cast(int index, long now) {
        return cast(index, now, null);
    }
    private boolean cast(int index, long now, Vec3 ground) {
        cancelCharge(charging.remove(index)); releasedCharge = null;
        String id = activeSkill(index);
        double scale = id == null ? 1 : num(obj(skills.getAsJsonObject(id), "charge"), "minMultiplier", 1);
        return castRuntime(index, now, scale, ground, null);
    }

    boolean castGround(int index, long now, Vec3 requested, int phase) {
        String id = activeSkill(index);
        if (!valid() || id == null) return false;
        JsonObject skill = obj(skills, id), area = obj(skill, "area");
        boolean landing = TargetCastRules.cursorLanding(skill);
        if (!landing && !TargetCastRules.groundPoint(skill)) return false;
        boolean vault = TargetCastRules.groundVault(skill) && MatchRooms.arena(owner) != null;
        double maxRange = num(area, "range", 10) + Math.max(0, rank(id, skill) - 1) * num(area, "rangePerRank", 0);
        Vec3 foot = vault ? arenaGround(owner.position(), requested, maxRange)
                : landing
                ? TargetCastRules.landingPoint(skill, owner.position(), requested)
                : resolveGround(area, requested, maxRange);
        // A jump must follow a clear arc, not a straight sight ray to the ground.
        if (foot == null || !landing && !vault && !legalGround(area, foot)) {
            cancelCharge(charging.remove(index));
            return false;
        }
        // Re-aim an existing hop chain before the initial cast's cooldown gate.
        if (vault && v9BJump != null && v9BJump.cast.id.equals(id)) {
            cancelCharge(charging.remove(index));
            return ArenaStatuses.canDash(owner) && v9BRetarget(id, foot, now);
        }
        return withFacing(foot.subtract(owner.getEyePosition()), () -> phase == Wire.CAST
                ? cast(index, now, foot) : releaseRuntime(index, now, foot, null, null));
    }

    private Vec3 resolveGround(JsonObject area, Vec3 point, double range) {
        return ArenaFields.cursorGround(owner, point, range, ArenaCombatLayers.surface(owner), bool(area, "crossLayers", false));
    }

    private Vec3 arenaGround(Vec3 origin, Vec3 requested, double range) {
        var room = MatchRooms.arena(owner);
        if (room == null) return null;
        Vec3 end = ArenaLanding.resolve(owner, room.map(), origin, requested, range,
                at -> MatchUnits.towerClear(owner, at));
        return end != null && MatchVision.flybyPoint(owner, end) ? end : null;
    }

    private boolean legalGround(JsonObject area, Vec3 point) {
        return point != null && CombatVision.region(owner, point) && (bool(area, "crossLayers", false)
                || !ArenaGeometry.usePlanar(owner) || ArenaCombatLayers.same(point.y - ArenaFields.CURSOR_FLOOR_LIFT, owner));
    }
    public boolean beginCast(int index, long now, int press) {
        String id = activeSkill(index);
        if (id == null) return false;
        JsonObject skill = skills.getAsJsonObject(id);
        boolean accepted = beginCast(index, now, press, id, skill);
        // A stale client can still show a hold after the server has started cooldown.
        // Reject only the matching press, even if another gesture was already started.
        if (!accepted && TargetCastRules.heldCharge(skill)) endChargePreview(press);
        return accepted;
    }
    private boolean beginCast(int index, long now, int press, String id, JsonObject skill) {
        if (!valid() || kitChanneling() || pending != null || frameWindup != null || rank(id, skill) < 1) return false;
        JsonObject charge = obj(skill, "charge");
        if (!ArenaStatuses.canCast(owner) && !ArenaStatuses.canCleanseCast(owner,skill)) return false;
        boolean explicit = !charge.isEmpty();
        if (explicit && !sting.canFollow(now,index)) return false;
        // Check before queuing and again when the buffer runs. A press made while cooling
        // down cannot become a live charge merely because it was held until the last tick.
        if (explicit && !OpTraining.freeCooldown(owner)
                && !TargetCastRules.canBeginPreview(skill, cooldownTicks(index, now))) return false;
        if (explicit && recovery.serial() != 0 && recovery.skill() == null) finishFramedAction(now);
        if (explicit && recovery.serial() != 0 && !recovery.canFollow(now,dashSlot(index))) {
            boolean dash = dashSlot(index);
            if (!recovery.acceptsBuffer(now,dash)) return false;
            QueuedCharge queued = new QueuedCharge(index,press);
            recovery.intercept(now,index,dash,() -> {
                queuedCharge = null;
                if (valid() && beginCast(index,ArenaServer.now(owner),press)) ArenaServer.combat(owner).pauseForSkill();
            },() -> { queuedCharge = null; endChargePreview(press); });
            queuedCharge = queued;
            return true;
        }
        if (explicit && recastState(id, now) == null
                && (!OpTraining.freeResource(owner) && ArenaServer.resource(owner)<num(skill,"cost",0)
                || owner.getHealth()<=num(skill,"healthCost",0))) return false;
        if (charging.containsKey(index) && bool(charge, "cooldownOnCancel", false)) return false;
        cancelCharge(charging.remove(index));
        int serial = explicit ? ArenaServer.nextCueSerial() : 0;
        charging.put(index,new ChargeBegin(id,now,serial,press));
        if (explicit) {
            finishFramedAction(now);
            refreshFrameControl(now);
            Vec3 windupDir = owner.getLookAngle();
            if (bool(charge, "allowTurn", false)) {
                Vec3 intent = ServerAimIntent.direction(owner);
                if (intent != null && intent.lengthSqr() > 1e-6) windupDir = intent;
            }
            int chargeWindupTicks = Math.max(integer(charge, "maxTicks", 40), integer(charge, "holdTicks", 0));
            ArenaServer.cue(owner,id,Wire.CUE_WINDUP,serial,owner.position(),windupDir,
                    EngineClock.legacyTicksToEngine(Math.clamp(chargeWindupTicks,1,200)),rank(id,skill)&7);
            CombatSounds.skill(owner,skill,"charge");
        }
        return true;
    }
    public boolean releaseCast(int index, long now) { return releaseRuntime(index,now,null,null,null); }
    /** One explicit cursor release. The reference is validated and remains local to this invocation. */
    public boolean castTarget(int index, long now, LivingEntity target) {
        if (!valid() || target == null || !pointTargetSlot(index)) return false;
        cancelCharge(charging.remove(index)); releasedCharge = null;
        String id = activeSkill(index);
        double scale = id == null ? 1 : num(obj(skills.getAsJsonObject(id), "charge"), "minMultiplier", 1);
        return castRuntime(index, now, scale, null, null, target);
    }
    public boolean releaseTargetCast(int index, long now, LivingEntity target) {
        if (!valid() || target == null || !pointTargetSlot(index)) { cancelCast(index,now); return false; }
        return releaseRuntime(index,now,null,null,target);
    }
    private boolean pointTargetSlot(int index) {
        String id = index < 0 || index > 3 ? null : activeSkill(index);
        return id != null && TargetCastRules.pointTarget(skills.getAsJsonObject(id));
    }
    public void cancelCast(int index, long now) {
        interruptCharge(index, now);
        sting.cancelBuffered(index);
        recovery.cancelBuffered(index);
        if (pending != null && frameWindup == null && !stingWindup() && integer(pending.skill,"slot",0)==index+1) cancelPending();
    }

    private boolean beeSting(String id) { return heroId.equals("bee") && "sting".equals(id); }
    private final Map<String,Long> framePenalties = new HashMap<>();
    private final Map<String,Long> passiveCueUntil = new HashMap<>();
    private final PassiveVisuals passiveVisuals = new PassiveVisuals();
    private int shownResistanceSteps;

    /** Native handlers sometimes apply a status or perform a heal without passing through a skill cast. */
    static void confirmedPassive(ServerPlayer source, LivingEntity recipient, long now, boolean ownerOnly) {
        var combat = ArenaServer.combat(source);
        if (combat != null) combat.skills().confirmedPassive(recipient, now, ownerOnly);
    }
    private void confirmedPassive(LivingEntity recipient, long now, boolean ownerOnly) {
        if (owner instanceof TrainingBot) return;
        String id = str(hero, "passiveId", "");
        if (id.isEmpty() || !skills.has(id) || heroId.equals("wither_skeleton") || !valid()
                || ArenaStatuses.has(owner, "break_passive")) return;
        int rank = rank(id, obj(skills, id));
        if (rank > 0) passiveFx(id, recipient, rank & 7, now, ownerOnly);
    }
    String damagePresentation(String skill, LivingEntity recipient, long now) {
        String passive = str(hero, "passiveId", "");
        String id = PassiveVisuals.impactId(heroId, passive, skill, skills.has(skill));
        if (id.equals(passive) && PassiveVisuals.showDamageProc(heroId, passive, id, obj(skills, passive).has("area")))
            confirmedPassive(recipient, now, false);
        return id;
    }
    // Unlike damage impacts, a shield or mark may have no hostile target and no damage event.
    // Keep the same hero/skill dictionary, but suppress all hit feedback and animation for this cue.
    private void passiveFx(String id, LivingEntity recipient, int flags, long now, boolean ownerOnly) {
        int heroIndex = CueIds.hero(generation, heroId), skillIndex = CueIds.skill(generation, heroId, id);
        if (heroIndex < 0 || skillIndex < 0 || recipient.level() != world) return;
        if (!passiveVisuals.admit(id, recipient.getId(), now, EngineClock.legacyTicksToEngine(4))) return;
        Vec3 origin = recipient.position(), offset = origin.subtract(owner.position());
        Vec3 dir = offset.lengthSqr() < 1.0e-6 ? owner.getLookAngle() : offset.normalize();
        Wire.Cue proc = new Wire.Cue(generation.revision(), owner.getId(), heroIndex, skillIndex,
                Wire.CUE_IMPACT, ArenaServer.nextCueSerial(), now, origin.x, origin.y, origin.z,
                (float) dir.x, (float) dir.y, (float) dir.z, EngineClock.legacyTicksToEngine(8),
                flags | Wire.CUE_PASSIVE_FX);
        for (ServerPlayer viewer : world.players()) {
            if (viewer.distanceToSqr(origin) > 96 * 96 && viewer.distanceToSqr(owner) > 96 * 96) continue;
            // sendCue checks caster visibility. Also protect the exact location of an unseen recipient.
            if (viewer != owner && (ownerOnly || owner.isInvisibleTo(viewer) || !CombatVision.entity(viewer, owner))) continue;
            if (recipient != owner && recipient != viewer && (recipient.isInvisibleTo(viewer)
                    || !MatchVision.allowTracking(viewer, recipient) || !CombatVision.entity(viewer, recipient))) continue;
            ArenaServer.sendCue(viewer, proc);
        }
    }
    private boolean benefitPassive(String id) {
        return switch (heroId) {
            case "killer_rabbit", "panda" -> id.equals("belly");
            case "mutant_zombie" -> id.equals("frenzy");
            default -> false;
        };
    }
    private boolean freeCastRecovery(String skillId) {
        if (skillId == null) return false;
        if (heroId.equals("cave_spider") && "burrow".equals(skillId)) return true;
        if (heroId.equals("zombified_piglin") && ("warrant".equals(skillId) || "rally".equals(skillId))) return true;
        if (heroId.equals("piglin") && "payout".equals(skillId)) return true;
        if (heroId.equals("skeleton_horse_rider") && ("edge".equals(skillId) || "scabbard".equals(skillId) || "sidestep".equals(skillId))) return true;
        if (heroId.equals("drowned") && "riptide".equals(skillId)) return true;
        if (heroId.equals("stray") && "frost_overcharge".equals(skillId)) return true;
        if (heroId.equals("skeleton") && "draw".equals(skillId)) return true;
        if (heroId.equals("piglin_brute") && "fervor".equals(skillId)) return true;
        if (heroId.equals("wither_skeleton") && "edge".equals(skillId)) return true;
        if (heroId.equals("magma_cube") && "caldera".equals(skillId)) return true;
        if (heroId.equals("spider_jockey") && "shaft".equals(skillId)) return true;
        JsonObject sk = skills == null ? null : obj(skills, skillId);
        if (sk != null && !sk.isEmpty() && !sk.has("channel")) {
            String in = str(sk, "input", "");
            if ("instant_buff".equals(in)) return true;
        }
        return false;
    }
    private boolean basicRecovery(int serial, long now) {
        return recovery.skill() == null && recovery.serial() == serial && recovery.movementLocked(now);
    }
    boolean protectBasicRecovery(int serial, long now) { return basicRecovery(serial,now) && valid(); }
    void beginBasicRecovery(int serial, long now, long nextAttack, boolean empowered, JsonObject weapon) {
        recovery.beginBasic(serial, now, nextAttack, empowered, FrameProfile.of(weapon));
        refreshFrameControl(now);
    }
    private boolean dashSlot(int slot) {
        if (slot < 0 || slot > 3) return false;
        String id = activeSkill(slot);
        if (id == null) return false;
        JsonObject skill = obj(skills, id);
        return skill.has("travel") || obj(skill,"v9").has("targetRetreat") || arr(skill,"effects").asList().stream()
                .anyMatch(e -> MOBILITY.contains(str(e.getAsJsonObject(),"type","")));
    }
    boolean channelStartupLocked(long now) {
        long drainStart = TerrorStormRework.channelStart(owner);
        if (drainStart >= 0 && now - drainStart < EngineClock.legacyTicksToEngine(3)) return true;
        if (now - channelStartTick >= EngineClock.legacyTicksToEngine(CHANNEL_STARTUP_LOCK_TICKS)) return false;
        if (channel != null && channel.end >= now) return true;
        for (var zone : zones) if (zone.skill.has("channel") && zone.until > now) return true;
        return false;
    }
    double frameMoveSpeed(long now) {
        if (mayMoveWhileChanneling()) {
            String activeId = channel != null ? channel.id : (frameWindup != null ? frameWindup.id : recovery.skill());
            if (heroId.equals("mutant_zombie") && "ironhide".equals(activeId)) return 0.7;
            return 1;
        }
        if (channelStartupLocked(now)) return 0;
        if (recovery.movementLocked(now)) {
            String recSkill = recovery.skill();
            if (recSkill == null) {
                // Basic attack post-hit recovery gently slows stride (or full speed for mobile archers) instead of hard-rooting!
                return EngineV2Mechanics.mobileBasicWindup(owner) ? 1.0 : 0.55;
            }
            if (freeCastRecovery(recSkill)) return 1.0;
            JsonObject recObj = skills == null ? null : obj(skills, recSkill);
            if (recObj != null && recObj.has("channel") && !mayMoveWhileChanneling()) return 0;
            FrameProfile recFp = recObj == null || recObj.isEmpty() ? null : FrameProfile.of(recObj);
            double mult = recFp == null ? 0.55 : recFp.windupMoveSpeedMult();
            return mult <= 0 ? 0 : Math.max(0.45, mult);
        }
        double speed = frameWindup == null ? 1 : frameWindup.profile.windupMoveSpeedMult();
        for (ChargeBegin held : charging.values()) {
            JsonObject skill = obj(skills,held.id);
            if (!skill.has("charge")) continue;
            speed = Math.min(speed, chargeMoveSpeed(skill));
        }
        return speed;
    }
    static double chargeMoveSpeed(JsonObject skill) {
        if (bool(obj(skill,"charge"),"lockMovement",false)) return 0;
        FrameProfile profile = FrameProfile.of(skill);
        return profile == null ? 1 : profile.windupMoveSpeedMult();
    }
    private boolean mayMoveWhileChanneling() {
        String id = channel != null ? channel.id : (frameWindup != null ? frameWindup.id : recovery.skill());
        if (id == null) return false;
        String key = str(obj(obj(skills,id),"channel"),"moveWhileBuff","");
        return !key.isEmpty() && (ArenaStatuses.stacks(owner,key) > 0 || ArenaStatuses.has(owner,key));
    }
    private void refreshFrameControl(long now) {
        double speed = frameMoveSpeed(now);
        if (speed == presentedFrameSpeed) return;
        presentedFrameSpeed = speed;
        ArenaStatuses.refreshControl(owner);
    }
    private boolean controlled(FrameProfile profile) {
        return switch (profile.interruptibleBy()) {
            case "HARD_CC_ONLY" -> !ArenaStatuses.canChannel(owner,false);
            case "STANDARD" -> !ArenaStatuses.canCast(owner);
            default -> false;
        };
    }
    private void penalizeWindup(String id, FrameProfile profile, long now) {
        if (!OpTraining.freeCooldown(owner) && profile.interruptCooldownEngineTicks() > 0)
            framePenalties.merge(id,now + profile.interruptCooldownEngineTicks(),Math::max);
    }
    private void clearFrameWindup(CastLease lease, long now) {
        if (frameWindup == null || frameWindup.lease != lease) return;
        // Only an interrupted preparation fizzles. Cancelling the visual tail of a
        // completed strike by moving or starting another action stays silent.
        if (!closed && owner.isAlive()) CombatSounds.skill(owner, frameWindup.skill, "cancel");
        frameWindup = null;
        refreshFrameControl(now);
    }
    private void interruptFrameWindup(long now) {
        FrameWindup cast = frameWindup;
        if (cast == null || !controlled(cast.profile)) return;
        penalizeWindup(cast.id,cast.profile,now);
        clearFrameWindup(cast.lease,now);
        if (pending != null && pending.lease == cast.lease) cancelPending();
        if (channel != null && channel.lease == cast.lease) interruptChannels(now,false);
        for (Zone zone : List.copyOf(zones)) if (zone.effects == cast.lease || zone.parentSerial == cast.lease.feedbackSerial) stop(zone,0,now);
    }
    private void finishFramedAction(long now) {
        if (recovery.serial() == 0) return;
        String id = recovery.skill();
        int serial = recovery.serial();
        recovery.end();
        if (id != null) ArenaServer.cue(owner,id,Wire.CUE_CANCEL,serial,owner.position(),Vec3.ZERO,0,0);
        else {
            ArenaCombat combat = ArenaServer.combat(owner);
            if (combat != null) combat.finishBasicTail(serial);
        }
        refreshFrameControl(now);
    }
    private void tickFrames(long now) {
        interruptFrameWindup(now);
        refreshFrameControl(now);
        if (presentedFrameSpeed == 0 && now % EngineClock.legacyTicksToEngine(10) == 0) ArenaStatuses.refreshControl(owner);
        if (recovery.serial() == 0) return;
        recovery.tick(now);
        if (recovery.expired(now)) { recovery.end(); return; }
        if (recovery.serial() == 0 || recovery.movementLocked(now) || freeCastRecovery(recovery.skill())) return;
        // Holding a movement key through the skill's own dash must not cancel the travel pose.
        if (recovery.skill() != null && ServerMotion.active(owner)) {
            JsonObject skill = obj(skills, recovery.skill());
            if (skill.has("motionEffect") || skill.has("travel")) return;
        }
        var input = owner.getLastClientInput();
        if (input.forward() || input.backward() || input.left() || input.right() || input.jump()) finishFramedAction(now);
    }
    private boolean stingWindup() { return pending != null && beeSting(pending.id); }
    boolean stingMovementLocked(long now) { return sting.movementLocked(now); }
    void interruptWindupIfControlled() {
        if (stingWindup() && !ArenaStatuses.canChannel(owner, false)) cancelPending();
        interruptFrameWindup(ArenaServer.now(owner));
    }
    private int kitChannelSerial;
    private boolean kitChanneling() {
        return TerrorStormRework.channeling(owner) || SunPrismRework.channeling(owner);
    }
    boolean castBlocksBasic(long now) {
        return kitChanneling() || stingWindup() || sting.movementLocked(now) || frameWindup != null || recovery.movementLocked(now);
    }
    /** Automatic follow-up must never consume a charge, channel, jump-chain click or pending cast. */
    boolean holdsAttackOrder(long now) {
        if (kitChanneling() || queuedCharge != null || pending != null || v9BFlight != null || v9BJump != null
                || channel != null && channel.end >= now) return true;
        for (ChargeBegin begin : charging.values()) if (begin.serial > 0) return true;
        for (Zone zone : zones) if (zone.skill.has("channel") && zone.until > now) return true;
        return false;
    }
    boolean bufferCastInput(long now, int slot, Runnable perform, Runnable reject) {
        if (stingWindup() || frameWindup != null) { reject.run(); return true; }
        if (recovery.serial() != 0) {
            QueuedCharge charge = queuedCharge;
            if (charge != null && charge.slot == slot) {
                // A tap can release before a queued charge gets its first eligible tick.
                Runnable tap = () -> {
                    queuedCharge = null;
                    if (valid() && beginCast(slot,ArenaServer.now(owner),charge.press)) perform.run();
                    else reject.run();
                };
                if (recovery.canFollow(now,dashSlot(slot))) {
                    recovery.cancelBuffered(slot);
                    tap.run();
                    return true;
                }
                boolean dash = dashSlot(slot);
                boolean keep = recovery.acceptsBuffer(now,dash);
                boolean handled = recovery.intercept(now,slot,dash,tap,() -> { queuedCharge = null; reject.run(); });
                if (keep) queuedCharge = charge;
                return handled;
            }
            return recovery.intercept(now,slot,dashSlot(slot),perform,reject);
        }
        return sting.intercept(now, slot, perform, reject);
    }
    void cancelBufferedBasic(boolean holdOnly) {
        sting.cancelBuffered(-2);
        recovery.cancelBuffered(-2);
        if (!holdOnly) recovery.cancelBuffered(-1);
        if (!holdOnly) sting.cancelBuffered(-1);
    }
    void pauseInput(long now) {
        discardBufferedInput(sting, recovery);
        queuedCharge = null;
        // Apply normal charge-cancel penalties. Do not cancel an accepted windup, channel or zone.
        for (int slot = 0; slot < 4; slot++) interruptCharge(slot, now);
    }
    static void discardBufferedInput(BeeStingRecovery sting, CastRecovery recovery) {
        // -2 and -1 are held and single basic attacks, 0..3 are skill inputs.
        for (int slot = -2; slot < 4; slot++) {
            sting.cancelBuffered(slot);
            recovery.cancelBuffered(slot);
        }
    }
    void finishStingAction() {
        if (sting.serial() == 0) return;
        int serial = sting.serial();
        sting.end();
        ArenaServer.cue(owner,"sting",Wire.CUE_CANCEL,serial,owner.position(),Vec3.ZERO,0,0);
        refreshStingControl(ArenaServer.now(owner));
    }
    private void refreshStingControl(long now) {
        boolean locked = sting.movementLocked(now);
        if (locked == stingControlSent) return;
        stingControlSent = locked;
        ArenaStatuses.refreshControl(owner);
    }
    private void tickSting(long now) {
        if (sting.serial() == 0) return;
        refreshStingControl(now);
        if (sting.expired(now)) { sting.end(); return; }
        sting.tick(now);
        if (sting.serial() == 0 || sting.movementLocked(now)) return;
        var input = owner.getLastClientInput();
        if (input.forward() || input.backward() || input.left() || input.right() || input.jump()) finishStingAction();
    }

    boolean offensiveHit(LivingEntity target, long now) {
        return hasOffensiveReaction && trigger("offensive_hit", target, now);
    }
    void shieldAbsorbed(String shield, LivingEntity attacker, long now) {
        if (hasShieldReaction) trigger("shield_absorbed", attacker, now, shield);
    }
    private double chargeScale(int index, long now) {
        String id = activeSkill(index); if (id == null) return 1;
        var config = obj(skills.getAsJsonObject(id), "charge");
        double low = num(config, "minMultiplier", 1), high = num(config, "maxMultiplier", low);
        ChargeBegin start = charging.remove(index);
        releasedCharge = start;
        double fraction = start == null || !start.id.equals(id) ? 0
                : Math.clamp((double)(now - start.tick) / Math.max(1, EngineClock.legacyTicksToEngine(integer(config, "maxTicks", 1))), 0, 1);
        return low + (high - low) * fraction;
    }
    private void cancelCharge(ChargeBegin charge) {
        if (charge != null && charge.serial>0) {
            if (!closed && owner.isAlive()) CombatSounds.skillById(owner, charge.id, "cancel", owner.position());
            ArenaServer.cue(owner,charge.id,Wire.CUE_CANCEL,charge.serial,owner.position(),Vec3.ZERO,0,0);
        }
    }
    private void interruptCharge(int index, long now) {
        ChargeBegin begin = charging.remove(index);
        if (begin == null) return;
        JsonObject skill = obj(skills, begin.id);
        if (bool(obj(skill, "charge"), "cooldownOnCancel", false) && !OpTraining.freeCooldown(owner))
            cooldowns.merge(begin.id, now + cooldownLength(begin.id, skill), Math::max);
        else if (skill.has("charge")) {
            FrameProfile profile = FrameProfile.of(skill);
            if (profile != null && controlled(profile)) penalizeWindup(begin.id,profile,now);
        }
        cancelCharge(begin);
        if (begin.serial > 0) endChargePreview(begin.press);
        refreshFrameControl(now);
    }

    private void endChargePreview(int press) {
        if (press > 0 && net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(owner, Wire.ChargeEnd.TYPE))
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(owner, new Wire.ChargeEnd(press));
    }

    private long cooldownLength(String id, JsonObject skill) {
        int learned = skill.has("cooldownPerRank") ? rank(id, skill) : 1;
        int slot = integer(skill,"slot",0);
        double haste = ArenaServer.stat(owner, "ability_haste");
        if (slot>0) haste += ArenaServer.stat(owner, slot==4 ? "ultimate_haste" : "basic_haste");
        return SkillValues.cooldownTicks(skill, learned, haste, EngineClock.targetTps());
    }

    void interruptAttackCharges(long now) {
        if (charging.isEmpty()) return;
        for (int slot = 0; slot < 4; slot++) {
            var held = charging.get(slot);
            if (held != null && bool(obj(obj(skills, held.id), "charge"), "cooldownOnCancel", false))
                interruptCharge(slot, now);
        }
    }
    private void clearCharges() {
        charging.values().forEach(this::cancelCharge); charging.clear(); releasedCharge = null;
    }
    private void tickCharges(long now) {
        if (charging.isEmpty()) return;
        // Releasing a charge can mutate skills and other charges, so re-read each live slot.
        for (int slot = 0; slot < 4; slot++) {
            ChargeBegin held = charging.get(slot);
            if (held == null) continue;
            JsonObject skill = obj(skills, held.id), charge = obj(skill, "charge");
            long age = now - held.tick;
            FrameProfile profile = charge.isEmpty() ? null : FrameProfile.of(skill);
            boolean interrupted = profile != null ? controlled(profile) : !ArenaStatuses.canCast(owner) && !ArenaStatuses.canCleanseCast(owner,skill);
            if (!charge.isEmpty() && !OpTraining.freeCooldown(owner) && cooldownTicks(slot, now) > 0) {
                // Training settings or a new cooldown can invalidate an existing hold.
                // Keep that deadline instead of charging another full cancellation penalty.
                charging.remove(slot);
                cancelCharge(held);
                endChargePreview(held.press);
                refreshFrameControl(now);
            } else if (age > EngineClock.legacyTicksToEngine(400) || interrupted
                    || !held.id.equals(activeSkill(slot)) || owner.containerMenu != owner.inventoryMenu) {
                interruptCharge(slot, now);
            } else if (bool(charge, "autoRelease", false) && age >= EngineClock.legacyTicksToEngine(integer(charge, "maxTicks", 40))) {
                int releaseSlot = slot;
                Vec3 intent = bool(charge, "allowTurn", false) ? ServerAimIntent.direction(owner) : null;
                if (intent != null && intent.lengthSqr() > 1e-6) withFacing(intent, () -> releaseCast(releaseSlot, now));
                else releaseCast(releaseSlot, now);
                endChargePreview(held.press);
                ArenaServer.sync(owner);
            }
        }
    }
    private boolean releaseRuntime(int index,long now,Vec3 origin,Vec3 direction,LivingEntity target) {
        ChargeBegin begin = charging.get(index);
        String id = activeSkill(index);
        if (id != null && !TargetCastRules.canReleasePreview(obj(skills,id), begin != null && id.equals(begin.id)))
            return false;
        if (begin != null && !begin.id.equals(activeSkill(index))) cancelCharge(begin);
        boolean accepted = castRuntime(index,now,chargeScale(index,now),origin,direction,target);
        refreshFrameControl(now);
        if (!accepted) cancelCharge(begin);
        return accepted;
    }
    private boolean phantomFlight(String id, JsonObject skill) {
        return heroId.equals("phantom") && "flyby".equals(id) && bool(skill, "blinkOverWall", false);
    }

    private boolean flybyGroundAllowed(JsonObject area, Vec3 point) {
        return point != null && MatchVision.flybyPoint(owner, point) && (bool(area, "crossLayers", false)
                || !ArenaGeometry.usePlanar(owner) || ArenaCombatLayers.same(point.y - ArenaFields.CURSOR_FLOOR_LIFT, owner));
    }

    public Vec3 validateDragOrigin(int index, Vec3 point) {
        String id = activeSkill(index); if (id == null || point == null || !valid()) return null;
        JsonObject skill = obj(skills, id), area = obj(skill, "area"), drag = obj(skill, "drag");
        if (drag.isEmpty()) return null;
        if (phantomFlight(id, skill)) {
            if (MatchRooms.arena(owner) != null)
                return arenaGround(owner.position(), point, num(drag, "startRange", 9));
            Vec3 start = ArenaFields.flybyGround(owner, owner.position(), point, num(drag, "startRange", 9),
                    ArenaCombatLayers.surface(owner), bool(area, "crossLayers", false));
            return flybyGroundAllowed(area, start) ? start : null;
        }
        Vec3 floor = resolveGround(area, point, num(drag, "startRange", 10));
        return legalGround(area, floor) ? floor : null;
    }
    /** direction is an unnormalized world-space end-minus-start vector for a drag cast. */
    public boolean castAt(int index, long now, Vec3 origin, Vec3 direction) {
        String id = activeSkill(index); if (id == null) return false;
        if (!skills.getAsJsonObject(id).has("drag")) return releaseCast(index, now);
        Vec3 start = validateDragOrigin(index, origin);
        if (start == null || direction == null || !Double.isFinite(direction.lengthSqr())) return false;
        JsonObject skill = obj(skills, id), area = obj(skill, "area"), drag = obj(skill, "drag");
        boolean flight = phantomFlight(id, skill);
        Vec3 end = flight && MatchRooms.arena(owner) != null ? arenaGround(start, origin.add(direction), num(drag, "maxLength", 14))
                : flight ? ArenaFields.flybyGround(owner, start, origin.add(direction), num(drag, "maxLength", 14),
                start.y - ArenaFields.CURSOR_FLOOR_LIFT, bool(area, "crossLayers", false))
                : ArenaFields.dragEnd(owner, start, origin.add(direction), num(drag, "maxLength", 12), bool(area, "crossLayers", false));
        if (flight ? !flybyGroundAllowed(area, end) : !legalGround(area, end)) return false;
        Vec3 segment = end.subtract(start).multiply(1, 0, 1);
        return segment.lengthSqr() >= .01 && releaseRuntime(index,now,start,segment,null);
    }
    private boolean castRuntime(int index, long now, double scale, Vec3 dragOrigin, Vec3 dragDirection) {
        return castRuntime(index, now, scale, dragOrigin, dragDirection, null);
    }
    private boolean castRuntime(int index, long now, double scale, Vec3 dragOrigin, Vec3 dragDirection, LivingEntity selectedTarget) {
        ChargeBegin heldCharge = releasedCharge;
        releasedCharge = null;
        if (!valid() || kitChanneling() || index < 0 || index > 3) return false;
        var runtime = ArenaServer.combat(owner) == null ? null : ArenaServer.combat(owner).pillager();
        if (runtime != null && runtime.salvo()) {
            finishFramedAction(now);
            runtime.finishSalvo(now);
            if (index != 3) ArenaServer.combatTip(owner, "使用其他技能打断了终幕礼炮");
            return true;
        }
        if (EngineV2ArtilleryPlanes.artilleryRooted(owner) && index != 3) {
            EngineV2ArtilleryPlanes.cancelArtillery(owner, this, now);
            ArenaServer.combatTip(owner, "使用其他技能打断了泣天炮台");
            return true;
        }
        // Allow casting skills to cleanly cancel basic-attack recovery (LoL-style auto->skill cancel) so skills never feel dropped!
        if (recovery.serial() != 0 && recovery.skill() == null) finishFramedAction(now);
        if (pending != null || frameWindup != null || !sting.canFollow(now, index)
                || recovery.serial() != 0 && !recovery.canFollow(now,dashSlot(index))) return false;
        String id = activeSkill(index); if (id == null) return false;
        var skill = skills.getAsJsonObject(id).deepCopy(); clock = now;
        boolean recast = recastState(id, now) != null;
        boolean linkedRecast = heroId.equals("zombie") && id.equals("lunge")
                ? SkillLifecycle.prepareBite(skill, recast)
                : recast && SkillLifecycle.prepareLinkedRecast(skill);
        if (linkedRecast) selectedTarget = null;
        if (beeSting(id) && ArenaStatuses.stacks(owner, "bee_stingless") > 0) return false;
        if (heldCharge != null && heldCharge.id.equals(id) && !obj(skill,"charge").isEmpty()) {
            skill.addProperty("_chargeStarted",heldCharge.tick);
            skill.addProperty("_chargeSerial",heldCharge.serial);
        }
        if (selectedTarget != null && !TargetCastRules.pointTarget(skill)) return false;
        if (runtime != null && !runtime.available(id)) return false;
        skill.addProperty("_castScale", Math.clamp(scale, .1, 8));
        if (skill.has("area")) {
            var area = dev.mobarena.fullmod.data.SkillShapeGeometry.resolveArea(skill,scale);
            skill.add("area",area);
            if (skill.has("travel") && area.has("chargeGeometry")) {
                var travel = obj(skill,"travel");
                travel.addProperty("distance",num(area,"length",num(travel,"distance",5)));
                travel.addProperty("ticks",dev.mobarena.fullmod.data.SkillShapeGeometry.travelTicks(skill,scale,integer(travel,"ticks",6)));
            }
            if (skill.has("channel")) {
                int duration = integer(obj(skill, "channel"), "durationTicks", 20);
                int interval = integer(obj(skill, "channel"), "intervalTicks", 0);
                if (MageCastRules.timedSalvo(heroId, id, area)) {
                    MageCastRules.prepareSalvo(area, duration, interval);
                } else {
                    area.addProperty("duration", duration + 1);
                    if (interval == 0) area.addProperty("delay", duration);
                    else {
                        area.addProperty("every", interval);
                        int minDelay = heroId.equals("panda") && id.equals("nap") ? 0 : hasFirstPulse(skill) ? 1 : interval;
                        area.addProperty("delay", Math.max(minDelay, integer(area, "delay", 0)));
                    }
                }
            }
            if (dragOrigin != null && dragDirection != null) {
                skill.addProperty("_dragged", true);
                area.addProperty("shape", "line"); area.addProperty("anchor", "fixed"); area.addProperty("length", dragDirection.length());
            } else if (dragOrigin != null && !TargetCastRules.cursorLanding(skill)) skill.addProperty("_groundPicked", true);
        }
        if (rank(id, skill) < 1) { ArenaServer.unlearnedSkill(owner, index + 2); return false; }
        if (!ArenaStatuses.canCast(owner) && !ArenaStatuses.canCleanseCast(owner,skill)) { ArenaServer.combatTip(owner, "当前控制状态无法施法"); return false; }
        if (bool(hero, "riderInertia", false) && id.equals("edge") && ArenaStatuses.stacks(owner, "horse_dismounted_v6") > 0) {
            ArenaServer.combatTip(owner, "重新上马才能使用马上旋矛扫");
            return false;
        }
        // Stride pays its cost first. Only its ordered cleanse effect can unlock the subsequent dash.
        if ((skill.has("travel") || arr(skill, "effects").asList().stream().anyMatch(e -> MOBILITY.contains(str(e.getAsJsonObject(), "type", ""))))
                && !ArenaStatuses.canDash(owner)
                && !(heroId.equals("piglin_brute") && id.equals("stride") && ArenaStatuses.canCleanseCast(owner, skill))) {
            ArenaServer.combatTip(owner, "禁锢或残废期间无法使用位移"); return false;
        }
        if (!OpTraining.freeCooldown(owner) && cooldownTicks(index, now) > 0) { ArenaServer.combatTip(owner, "技能正在冷却"); return false; }
        var area = obj(skill, "area");
        double range = num(area, "range", num(skill, "targetRange", Math.max(8, ArenaServer.stat(owner, "attack_range"))));
        boolean crossLayers = bool(area, "crossLayers", false);
        LivingEntity target = selectedTarget;
        if (target != null) {
            if (!validCursorTarget(target, range, crossLayers)) return false;
        } else if (!linkedRecast) target = ArenaFields.aim(owner, range, crossLayers);
        if (heroId.equals("endermite") && id.equals("w") && !linkedRecast
                && (!validCursorTarget(target, range, crossLayers)
                || !V19SignatureMechanics.canAttach(owner, target, range))) return false;
        if (!EngineV2Mechanics.canCast(owner, id, skill, target, dragOrigin, now)) return false;
        if (heroId.equals("warden") && "pursue".equals(id) && (target == null || !matchesSkill(skill, target, now))) {
            target = owner.level().getEntitiesOfClass(LivingEntity.class,
                            ArenaGeometry.searchBox(owner, owner.position(), owner.position(), range),
                            enemy -> validCursorTarget(enemy, range, crossLayers) && matchesSkill(skill, enemy, now))
                    .stream().min(Comparator.<LivingEntity>comparingDouble(enemy -> ArenaGeometry.centerDistanceSqr(owner, enemy))
                            .thenComparingInt(LivingEntity::getId)).orElse(target);
        }
        LivingEntity castTarget = target;
        interruptChannels(now, false);
        return inChain(() -> activate(id, skill, castTarget, now, dragOrigin, dragDirection));
    }
    private boolean validCursorTarget(LivingEntity target, double range, boolean crossLayers) {
        return ArenaFields.recipient(owner, target, "enemy") && ArenaGeometry.centerInRange(owner, target, range, crossLayers)
                && owner.level().hasChunkAt(target.blockPosition())
                && (!target.isInvisibleTo(owner) || PillagerRuntime.revealed(owner, target)) && CombatVision.entity(owner, target)
                && ArenaFields.sight(owner, owner.getEyePosition(), lockSightPoint(target));
    }
    boolean earlyOffensiveHit() { return earlyOffensiveHit; }
    double healthResistance(String key) {
        int steps = healthResistanceSteps();
        if (steps == 0) return 0;
        var rule = obj(hero, "missingHealthResistance");
        String skill = str(rule, "skill", "");
        int rank = rank(skill, obj(skills, skill));
        return steps * (num(rule, key, 0) + (rank - 1) * num(rule, key + "PerRank", 0));
    }
    int healthResistanceSteps() {
        if (!hero.has("missingHealthResistance") || ArenaStatuses.has(owner, "break_passive")) return 0;
        var rule = obj(hero, "missingHealthResistance");
        String skill = str(rule, "skill", "");
        if (rank(skill, obj(skills, skill)) < 1) return 0;
        double maximumHealth = owner.getMaxHealth();
        return Math.clamp((int)Math.floor((maximumHealth - owner.getHealth()) * 5 / maximumHealth + 1e-6), 0, 4);
    }
    public boolean trigger(String trigger, LivingEntity target, long now) {
        return trigger(trigger, target, now, null);
    }
    boolean trigger(String trigger, LivingEntity target, long now, String sourceSkill) {
        if (!valid() || owner instanceof TrainingBot) return false;
        if (trigger.equals("hurt")) {
            var combat = ArenaServer.combat(owner);
            if (combat != null && combat.pillager() != null) combat.pillager().onHurt(now);
        }
        if (ArenaStatuses.has(owner, "break_passive")) return false;
        roleE.onTrigger(trigger,target,now);
        boolean hostileHit = ArenaServer.hostilePair(owner, target);
        if (trigger.equals("attack")) {
            mountedImpact(target, now);
            if (hostileHit) basicHits++;
            if (heroId.equals("enderman") && ArenaStatuses.stacks(owner, "enderman_cargo_060") > 0) {
                ArenaStatuses.refresh(owner, owner, "enderman_cargo_060", 140, now);
            }
        }
        clock = now;
        return inChain(() -> {
            boolean activated = false;
            for (var row : skills.entrySet()) {
                var skill = row.getValue().getAsJsonObject();
                String event = str(skill, "trigger", "");
                if (event.equals(trigger)) {
                    // ghastHit owns the skill-only echo and its per-victim cooldown.
                    if (heroId.equals("ghast") && row.getKey().equals("return_to_sender")) continue;
                    // These on-hit passives own per-caster state, resolved on a real hit in ArenaServer.
                    if ("attack".equals(trigger) && switch (row.getKey()) {
                        case "frost_blight", "bog_venom", "martial_poise", "solar_tap" -> true;
                        default -> false;
                    }) continue;
                    if (bool(skill, "hostileTrigger", false) && !hostileHit) continue;
                    if (skill.has("triggerSource") && !str(skill, "triggerSource", "").equals(sourceSkill)) continue;
                    if (skill.has("attackEvery") && (!hostileHit || basicHits % integer(skill, "attackEvery", 1) != 0)) continue;
                    activated |= activate(row.getKey(), skill, target, now);
                }
                else if (event.equals("basic_hit_or_blink")) {
                    if (trigger.equals("attack") && hostile(target)) activate(row.getKey(), skill, target, now);
                    else if (trigger.equals("skill_blink")) triggerAtLanding(row.getKey(), skill, now);
                }
            }
            return activated;
        });
    }
    private boolean hostile(LivingEntity target) {
        return ArenaFields.recipient(owner, target, "enemy") && (target instanceof ServerPlayer
                || AutoTargetRules.monsterOrDummy(target)
                || target instanceof Mob mob && mob.getTarget() == owner);
    }
    private void triggerAtLanding(String id, JsonObject skill, long now) {
        double range = num(skill, "blinkRadius", 0);
        var bounds = ArenaGeometry.usePlanar(owner) ? ArenaGeometry.searchBox(owner, owner.position(), owner.position(), range)
                : owner.getBoundingBox().inflate(range);
        boolean crossLayers = bool(obj(skill, "area"), "crossLayers", false);
        var candidates = owner.level().getEntitiesOfClass(LivingEntity.class, bounds,
                target -> hostile(target) && validCursorTarget(target, range, crossLayers));
        candidates.sort(Comparator.<LivingEntity, Boolean>comparing(target -> !(target instanceof ServerPlayer))
                .thenComparingDouble(target -> ArenaGeometry.centerDistanceSqr(owner, target)).thenComparingInt(LivingEntity::getId));
        for (var target : candidates) if (activate(id, skill, target, now)) return;
    }

    private Vec3 lockSightPoint(LivingEntity target) {
        return ArenaGeometry.usePlanar(owner) ? ArenaGeometry.actorCenter(owner, target) : target.getEyePosition();
    }
    private static boolean inChain(java.util.function.BooleanSupplier work) {
        boolean outer = chainDepth == 0;
        if (outer) { FIRED.clear(); effectsInChain = 0; }
        if (chainDepth >= 32) return false;
        chainDepth++;
        try { return work.getAsBoolean(); } finally { chainDepth--; if (outer) FIRED.clear(); }
    }
    private boolean activate(String id, JsonObject skill, LivingEntity target, long now) {
        return activate(id, skill, target, now, null, null);
    }
    private boolean activate(String id, JsonObject skill, LivingEntity target, long now, Vec3 explicitOrigin, Vec3 explicitDirection) {
        if (!valid()) return false;
        boolean manual = MANUAL.contains(str(skill, "trigger", "cast")); int rank = rank(id, skill);
        if (obj(skill,"v9").has("targetRetreat") && !v9BValidRetreatTarget(skill,target)) return false;
        if (obj(skill,"v9").has("jumpChain")) {
            Vec3 point = explicitOrigin != null ? explicitOrigin : ArenaFields.ground(owner,num(obj(skill,"area"),"range",10));
            if (v9BRetarget(id,point,now)) return true;
        }
        String token = owner.getUUID() + "/" + id;
        if (rank < 1 || FIRED.contains(token) || FIRED.size() >= 64 || effectsInChain >= 2048) return false;
        if (manual && !matches(obj(skill,"initialTargetCondition"),target,now)) return false;
        boolean recasting = recastState(id, now) != null, free = manual && OpTraining.freeCooldown(owner);
        if (!free && !recasting && (skill.has("charges") ? lifecycle.charges(id, skill, rank, now) <= 0 : cooldowns.getOrDefault(id, 0L) > now)) return false;
        var area = obj(skill, "area"); boolean regional = skill.has("area");
        if (!regional && !matchesSkill(skill, target, now)) return false;
        if (regional && bool(skill, "requireInitialTarget", false) && (target == null || !matchesSkill(skill, target, now))) {
            if (manual) ArenaServer.combatTip(owner, "需要瞄准满足条件的目标");
            return false;
        }
        if (!regional && !obj(skill,"v9").has("targetRetreat") && arr(skill, "effects").asList().stream().noneMatch(e -> ArenaFields.recipient(owner, target, str(e.getAsJsonObject(), "target", "self")))) return false;
        if (regional && area.has("aura") && !auraEnabled(area)) return false;
        // Keep the world point through the windup without relocating the caster or the start effects.
        Vec3 landingPick = TargetCastRules.cursorLanding(skill) ? explicitOrigin : null;
        if (landingPick != null) explicitOrigin = null;
        Vec3 heading = explicitDirection == null ? ArenaFields.heading(owner,area) : explicitDirection.normalize();
        Vec3 origin = explicitOrigin != null ? explicitOrigin : regional ? ArenaFields.origin(owner, area, target, heading) : owner.position();
        if (origin == null) { if (manual) ArenaServer.combatTip(owner, "请瞄准范围内可站立的地面或无遮挡目标"); return false; }
        String anchor = str(area, "anchor", "fixed");
        if (anchor.equals("lock") && (target == null || !ArenaFields.recipient(owner, target, "enemy")
                || !ArenaFields.sight(owner, owner.getEyePosition(), lockSightPoint(target)))) return false;
        double surface = ArenaCombatLayers.surface(owner);
        if (ArenaGeometry.usePlanar(owner)) {
            if (anchor.equals("lock")) surface = ArenaCombatLayers.surface(target);
            else if (anchor.equals("ground") || explicitOrigin != null) surface = ArenaCombatLayers.floor(owner, origin);
            if (!bool(area, "crossLayers", false) && !ArenaCombatLayers.same(surface, owner)) return false;
        }
        if (regional && area.has("aura") && !manual) for (var zone : zones) if (zone.id.equals(id)) {
            zone.until = now + Math.max(1, EngineClock.legacyTicksToEngine(integer(area, "duration", 20))); zone.rank = rank; FIRED.add(token);
            showRegion(zone, Wire.REGION_REFRESH, now); return true;
        }
        Zone replacedAura = regional && area.has("aura") && manual ? zones.stream().filter(z -> z.id.equals(id)).findFirst().orElse(null) : null;
        int replacing = replacedAura == null ? 0 : 1;
        int volley = zoneReservation(area);
        if (regional && (zones.size() - replacing + volley > 12 || liveZones - replacing + volley > 256)) { if (manual) ArenaServer.tip(owner, "持续区域已达上限"); return false; }
        for (var e : arr(skill, "effects")) if (str(e.getAsJsonObject(), "type", "").equals("function") && !objects.available(str(e.getAsJsonObject(), "key", ""))) {
            if (manual) ArenaServer.tip(owner, "数据包缺少函数 " + str(e.getAsJsonObject(), "key", "")); return false;
        }
        double cost = SkillLifecycle.cost(skill, "cost", recasting);
        boolean freeCost = manual && OpTraining.freeResource(owner);
        double resourceBeforeCost = ArenaServer.resource(owner);
        if (!freeCost && resourceBeforeCost < cost) { if (manual) ArenaServer.resourceShortage(owner); return false; }
        double healthCost = SkillLifecycle.cost(skill, "healthCost", recasting);
        if (owner.getHealth() <= healthCost) { if (manual) ArenaServer.combatTip(owner, "生命不足，无法支付技能消耗"); return false; }
        boolean deferred = beeSting(id) && SkillPresentation.castWindup(skill) > 0;
        FrameProfile frame = manual ? FrameProfile.of(skill) : null;
        FIRED.add(token);
        if (frame == null && !deferred) payCost(id, now, manual, freeCost, cost, healthCost);
        String consumed = str(skill, "consumeBuff", "");
        boolean hasConsumable = !consumed.isEmpty() && ArenaStatuses.stacks(owner, consumed) > 0;
        CastLease effects = new CastLease(resourceBeforeCost, hasConsumable ? consumed : "", num(skill,"_castScale",1),
                skill.has("_chargeStarted") ? skill.get("_chargeStarted").getAsLong() : now,integer(skill,"_chargeSerial",0));
        if (skill.has("charge")) effects.chargeReleased = now;
        effects.landingPick = landingPick;
        if (frame == null && hasConsumable) ArenaStatuses.remove(owner, consumed);
        if (frame == null && !deferred) beginCooldown(id, skill, now, free, recasting);
        if (manual) finishFramedAction(now);
        if (frame != null) {
            frameWindup = new FrameWindup(id,skill,effects,frame,recasting);
        }
        if (manual) {
            TerrorStormRework.beforeCast(owner, id, now);
            ArenaStatuses.breakConceal(owner);
            int legacyWindup = SkillPresentation.castWindup(skill);
            if (legacyWindup == 0 && EngineV2Mechanics.ownsCast(skill) && !skill.has("charge")
                    && !skill.has("channel") && !SkillPresentation.selfCleanse(skill)) {
                int areaDelay = integer(obj(skill, "area"), "delay", 0);
                if (areaDelay > 0) {
                    legacyWindup = recasting ? Math.min(2, areaDelay) : Math.clamp(areaDelay, 1, 18);
                }
            }
            int windup = frame != null && frame.windupMs() > 0 && legacyWindup > 0 && !recasting
                    ? frame.windupEngineTicks()
                    : EngineClock.legacyTicksToEngine(legacyWindup);
            if (windup > 0) {
                pending = new PendingCast(id,skill,target,rank,origin,heading,
                        explicitOrigin != null || anchor.equals("ground"),now+windup,effects,ArenaServer.inputSequence(owner));
                refreshFrameControl(now);
                cueTarget(effects.feedbackSerial,target);
                ArenaServer.cue(owner,id,Wire.CUE_WINDUP,effects.feedbackSerial,origin,heading,windup,cueFlags(rank,effects));
                if (heroId.equals("spider") && id.equals("pounce")) {
                    double dist = num(obj(skill, "travel"), "distance", 3) * SkillValues.movementScale(skill);
                    summons.windupDecoyPounce(landingPick != null ? landingPick : origin.add(heading.scale(dist)), windup, now);
                }
                CombatSounds.skill(owner,skill,"charge");
                return true;
            }
        }
        boolean borrowed = frame != null && borrowsWindup(frame,skill);
        if (borrowed) refreshFrameControl(now);
        return releaseFrame(id,skill,target,rank,origin,heading,surface,effects,replacedAura,now,borrowed);
    }

    /** Travel, instant first pulses and charge releases already have active gameplay on deployment.
     * A preparation buff instead accompanies the telegraph up to the first channel/zone impact. */
    static boolean borrowsWindup(FrameProfile frame, JsonObject skill) {
        if (skill.has("travel") || skill.has("charge") || hasFirstPulse(skill)) return false;
        if (skill.has("smokeImpact") || skill.has("powderTrail") || skill.has("salvo")) return false;
        if (frame.windupSource().equals("channel") && skill.has("channel"))
            return !skill.has("area") || integer(obj(skill,"area"),"delay",0) > 0;
        return frame.windupSource().equals("area") && integer(obj(skill,"area"),"delay",0) > 0;
    }

    /** A channel can pulse many times. Only its first active frame starts the actor's recovery clip. */
    private void castCue(String id, JsonObject skill, CastLease lease, Vec3 at, Vec3 direction, int rank) {
        boolean framed = FrameProfile.of(skill) != null;
        if (framed && lease.framedActionSent) return;
        lease.framedActionSent = framed;
        ArenaServer.cue(owner,id,Wire.CUE_CAST,lease.feedbackSerial,at,direction,animationTicks(id,skill),cueFlags(rank,lease));
    }

    private boolean canPayFrame(FrameWindup cast, long now) {
        if (cast.recast) return true;
        boolean free = OpTraining.freeResource(owner);
        double mana = num(cast.skill,"cost",0), health = num(cast.skill,"healthCost",0);
        if (owner.getHealth() <= health || !free && ArenaServer.resource(owner) < mana) {
            if (owner.getHealth() <= health) ArenaServer.combatTip(owner, "生命不足，无法支付技能消耗");
            else ArenaServer.resourceShortage(owner);
            clearFrameWindup(cast.lease,now);
            ArenaServer.cue(owner,cast.id,Wire.CUE_CANCEL,cast.lease.feedbackSerial,owner.position(),Vec3.ZERO,0,0);
            return false;
        }
        return true;
    }

    private boolean releaseFrame(String id, JsonObject skill, LivingEntity target, int rank, Vec3 origin,
                                 Vec3 heading, double surface, CastLease lease, Zone replaced, long now, boolean borrowed) {
        FrameWindup cast = frameWindup;
        JsonObject travel = obj(skill, "travel");
        boolean picked = TargetCastRules.cursorLanding(skill);
        // Don't spend a barter window or energy when the wall leaves nowhere to blink.
        if (bool(skill, "blinkOverWall", false)) for (var entry : arr(skill, "effects")) {
            JsonObject blink = entry.getAsJsonObject();
            if (!str(blink, "type", "").equals("blink")) continue;
            Vec3 direction = heading.multiply(1, 0, 1).normalize();
            if (str(blink, "key", "").equals("return")) {
                if (returnAnchor != null && returnUntil > now && owner.distanceToSqr(returnAnchor) <= 32 * 32)
                    lease.blinkEnd = MatchRooms.arena(owner) != null
                            ? arenaGround(owner.position(), returnAnchor, 32) : returnAnchor;
            } else {
                double distance = magnitude(id, blink, rank, owner) * SkillValues.movementScale(skill);
                lease.blinkEnd = direction.lengthSqr() < .0001 || owner.isPassenger() || owner.isChangingDimension()
                        ? null : ServerMotion.wallBlinkDestination(owner, direction, distance, this::floor);
            }
            if (lease.blinkEnd == null) {
                clearFrameWindup(lease, now);
                ArenaServer.cue(owner, id, Wire.CUE_CANCEL, lease.feedbackSerial, origin, heading, 0, 0);
                return false;
            }
            break;
        }
        if (!EngineV2Mechanics.ownsMotion(skill) && (picked || bool(travel, "targetGround", false))) {
            if (cast != null && cast.lease == lease && !canPayFrame(cast, now)) return false;
            Vec3 feet = owner.position();
            float arc = (float)num(travel, "arc", .45);
            Vec3 end = origin;
            if (picked) {
                Vec3 request = lease.landingPick != null ? lease.landingPick
                        : feet.add(heading.multiply(1, 0, 1).normalize().scale(TargetCastRules.landingDistance(skill)));
                Vec3 pick = TargetCastRules.landingPoint(skill, feet, request);
                end = ServerMotion.landingPoint(owner, pick, arc);
            }
            int ticks = integer(travel, "ticks", 6);
            boolean moved = end != null && (MatchRooms.arena(owner) != null
                    ? ServerMotion.wallFlight(owner, end, ticks, arc)
                    : ServerMotion.move(owner, end, ticks, arc, ArenaServer.inputSequence(owner), false));
            if (!moved) {
                clearFrameWindup(lease, now);
                ArenaServer.cue(owner, id, Wire.CUE_CANCEL, lease.feedbackSerial, origin, heading, 0, 0);
                if (heroId.equals("spider") && id.equals("pounce")) summons.cancelDecoyPounce(now);
                return false;
            }
            lease.landingEnd = end;
            Vec3 movement = end.subtract(feet).multiply(1, 0, 1);
            if (movement.lengthSqr() > .00001) heading = movement.normalize();
        }
        if (cast == null || cast.lease != lease)
            return executeAccepted(id,skill,target,rank,origin,heading,surface,lease,replaced,now);
        JsonObject options = obj(skill,"v9");
        boolean needsDestination = options.has("targetRetreat") || options.has("jumpChain");
        // The motion planner may find no collision-safe landing after a valid initial target pick.
        if (needsDestination ? !canPayFrame(cast,now) : !borrowed && !commitFrame(lease,now)) return false;
        // Applying a preparation buff is already a benefit. Pay once at application, but keep the
        // original windup until first contact so its interruption and recovery windows still apply.
        if (borrowed && !obj(skill,"startBuff").isEmpty() && !payFrame(cast,now)) return false;
        boolean accepted = executeAccepted(id,skill,target,rank,origin,heading,surface,lease,replaced,now);
        if (accepted && needsDestination) return commitFrame(lease,now);
        if (accepted && borrowed && frameWindup != null && frameWindup.lease == lease) {
            boolean ownedByRuntime = (channel != null && channel.lease == lease)
                    || zones.stream().anyMatch(z -> z.effects == lease);
            if (!ownedByRuntime) return commitFrame(lease, now);
        }
        if (!accepted) {
            clearFrameWindup(lease,now);
            ArenaServer.cue(owner,id,Wire.CUE_CANCEL,lease.feedbackSerial,origin,heading,0,0);
        }
        return accepted;
    }

    private boolean commitFrame(CastLease lease, long now) {
        FrameWindup cast = frameWindup;
        if (cast == null || cast.lease != lease) return true;
        if (!payFrame(cast,now)) return false;
        frameWindup = null;
        FrameProfile f = cast.profile;
        // Persistent damage and interruptible channels manage their own lifetime.
        int activeLock = switch (cast.id) {
            case "creeper_crowstorm", "gunpowder_siphon", "solar_barrage" -> 0;
            default -> f.activeEngineTicks();
        };
        recovery.beginDual(cast.id, now, lease.feedbackSerial, activeLock, f.logicRecoveryEngineTicks(),
                f.animRecoveryEngineTicks(), f.bufferEngineTicks(), f.earlyDash());
        refreshFrameControl(now);
        return true;
    }

    private boolean payFrame(FrameWindup cast, long now) {
        CastLease lease = cast.lease;
        if (lease.framePaid) return true;
        if (!canPayFrame(cast,now)) return false;
        lease.framePaid = true;
        lease.resourceBeforeCost = ArenaServer.resource(owner);
        String consumed = str(cast.skill,"consumeBuff","");
        // The release itself already broke concealment. Gnaw keeps that pre-release
        // snapshot for all contacts, even if it was charged up before entering stealth.
        boolean ambushSnapshot = heroId.equals("silverfish") && cast.id.equals("gnaw") && consumed.equals("camouflage");
        if (!ambushSnapshot)
            lease.consumedBuff = !consumed.isEmpty() && ArenaStatuses.stacks(owner,consumed)>0 ? consumed : "";
        payCost(cast.id, now, true, OpTraining.freeResource(owner),
                SkillLifecycle.cost(cast.skill, "cost", cast.recast), SkillLifecycle.cost(cast.skill, "healthCost", cast.recast));
        if (!lease.consumedBuff.isEmpty()) ArenaStatuses.remove(owner,lease.consumedBuff);
        beginCooldown(cast.id,cast.skill,now,OpTraining.freeCooldown(owner),cast.recast);
        return true;
    }

    private void payCost(String id, long now, boolean manual, boolean free, double cost, double healthCost) {
        // A manual cast commits once, even for channels, volleys and zero-cost skills.
        if (manual) WardenEcho.released(owner, now);
        if (!free) ArenaServer.resource(owner, -cost);
        if (healthCost <= 0) return;
        owner.setHealth((float)(owner.getHealth() - healthCost));
        if (manual) trigger("health_spent", null, now, id);
    }

    private void beginCooldown(String id, JsonObject skill, long now, boolean free, boolean recasting) {
        long cooldown = cooldownLength(id, skill);
        if (cooldown > 0 && !free && !recasting && !skill.has("charges")) cooldowns.put(id, now + cooldown);
        if (heroId.equals("ender_dragon")) DragonRework.syncUltimate(cooldowns, id);
        lifecycle.accepted(id, skill, now, free, recasting);
        if (heroId.equals("cave_spider") && id.equals("pinch")) roleC.biteReward.begin(recasting);
        if (!recasting) SeasonGear.cast(owner,id,integer(skill,"slot",0)-1);
    }

    private boolean startStingImpact(PendingCast cast, long now) {
        boolean freeResource = OpTraining.freeResource(owner);
        double mana = num(cast.skill,"cost",0), health = num(cast.skill,"healthCost",0);
        if (owner.getHealth() <= health || !freeResource && ArenaServer.resource(owner) < mana) {
            if (owner.getHealth() <= health) ArenaServer.combatTip(owner, "生命不足，无法支付技能消耗");
            else ArenaServer.resourceShortage(owner);
            ArenaServer.cue(owner,cast.id,Wire.CUE_CANCEL,cast.lease.feedbackSerial,owner.position(),cast.direction,0,0);
            return false;
        }
        payCost(cast.id, now, true, freeResource, mana, health);
        beginCooldown(cast.id, cast.skill, now, OpTraining.freeCooldown(owner), false);
        sting.begin(now, cast.lease.feedbackSerial);
        refreshStingControl(now);
        return true;
    }

    private boolean executeAccepted(String id, JsonObject skill, LivingEntity target, int rank, Vec3 origin,
                                    Vec3 heading, double surface, CastLease effects, Zone replacedAura, long now) {
        boolean manual = MANUAL.contains(str(skill,"trigger","cast")), regional = skill.has("area");
        JsonObject area = obj(skill,"area");
        if (manual) {
            roleE.onCast(id, rank, origin, heading, effects.feedbackSerial, now);
            boolean v2Direct = EngineV2Mechanics.ownsCast(skill);
            boolean warning = !v2Direct && (integer(area, "delay", 0) > 0 || !regional && skill.has("channel"));
            // Holding a charge already played the windup on the accepted key-down.
            if (!warning || !TargetCastRules.heldCharge(skill))
                CombatSounds.skill(owner, skill, warning ? "windup" : "release");
            JsonObject start = obj(skill, "startBuff");
            // Each accepted mutant flight applies its own immunity, never a failed landing request.
            if (!start.isEmpty() && !(heroId.equals("mutant_zombie") && obj(skill, "v9").has("jumpChain"))) {
                if (start.has("remove")) ArenaStatuses.remove(owner, str(start, "remove", ""));
                ArenaStatuses.apply(owner, owner, str(start, "key", ""), num(start, "amount", 0),
                        integer(start, "duration", 20), 1, "", 1, false, now);
                if (heroId.equals("wither") && id.equals("storm"))
                    WitherSoulRules.snapshotStorm(skill, ArenaServer.stat(owner, "ability_power"));
            }
        }
        if (manual && EngineV2Mechanics.ownsCast(skill)) {
            if (replacedAura != null) stop(replacedAura, 0, now);
            Vec3 flat = heading.multiply(1, 0, 1);
            Vec3 flatHeading = flat.lengthSqr() > 1e-6 ? flat.normalize() : owner.getLookAngle().multiply(1, 0, 1);
            if (flatHeading.lengthSqr() <= 1e-6) flatHeading = new Vec3(0, 0, 1);
            else flatHeading = flatHeading.normalize();
            boolean pickedGround = TargetCastRules.groundPoint(skill) || bool(skill, "_dragged", false);
            Vec3 center;
            if (pickedGround) {
                center = origin;
            } else if (target != null && TargetCastRules.pointTarget(skill)) {
                center = target.position();
            } else {
                double reach = Math.max(4.0, num(area, "length", num(area, "range", 6.5)));
                center = origin.add(flatHeading.scale(reach));
            }
            double castScale = num(skill, "_castScale", 1.0);
            boolean executed = false;
            EngineV2Mechanics.beginCast(flatHeading, castScale);
            try {
                for (var item : arr(skill, "effects")) {
                    JsonObject e = item.getAsJsonObject();
                    LivingEntity receiver = target != null ? target : owner;
                    executed |= EngineV2Mechanics.executeEffect(this, owner, summons, id, e, receiver,
                            magnitude(id, e, rank, receiver), rank, center, false, now, origin);
                }
            } finally {
                EngineV2Mechanics.endCast();
            }
            if (!executed) return false;
            castCue(id, skill, effects, origin, heading, rank);
            return true;
        }
        var pillagerCombat = ArenaServer.combat(owner);
        Boolean special = v9BExecuteAccepted(id,skill,target,rank,origin,heading,surface,effects,now);
        if (special != null) return special;
        special = v9GuardianRicochet(id,skill,target,rank,origin,heading,surface,effects,now);
        if (special != null) return special;
        if (manual && roleE.startSpecial(id, skill, rank, origin, heading, effects.feedbackSerial, now)) return true;
        if (manual && pillagerCombat != null && pillagerCombat.pillager() != null
                && pillagerCombat.pillager().activate(id,skill,rank,origin,now,effects.feedbackSerial)) return true;
        if (replacedAura != null) stop(replacedAura, 0, now);
        // These skills own their projectile, zone or channel. Dispatch once even on an empty lane.
        boolean groundKit = TerrorStormRework.ownsField(id) || TargetCastRules.groundPoint(skill);
        if (manual && (TerrorStormRework.ownsField(id) || switch (id) {
            case "ricochet_slug", "mirage_strut", "vitrified_rain", "solar_barrage",
                 "bog_ambush", "mire_flask", "toxic_expunge", "piercing_barrage",
                 "pierce_prism", "mirror_sentinel", "magic_box_call" -> true;
            default -> false;
        })) {
            castCue(id, skill, effects, origin, heading, rank);
            if (id.equals("solar_barrage")) CombatSounds.skill(owner, skill, "release");
            Vec3 flatH = heading.multiply(1, 0, 1);
            flatH = flatH.lengthSqr() > 1e-6 ? flatH.normalize() : new Vec3(0, 0, 1);
            Vec3 center = groundKit ? origin : origin.add(flatH.scale(num(area, "length", 6.5)));
            if (id.equals("mire_flask")) {
                FrostVenomRework.castBoggedW(owner, id, owner.position(), flatH, rank, now);
                return true;
            }
            if (id.equals("vitrified_rain")) {
                SunPrismRework.castParchedE(owner, id, owner.position(), flatH,
                        48 + (rank - 1) * 18 + ArenaServer.stat(owner, "attack_damage") * 0.38, now);
                return true;
            }
            for (var item : arr(skill, "effects")) {
                JsonObject e = item.getAsJsonObject();
                SixHeroReworkMechanics.executeEffect(this, owner, summons, id, e, owner,
                        magnitude(id, e, rank, owner), rank, center, false, now, origin);
            }
            if (id.equals("solar_barrage")) {
                kitChannelSerial = effects.feedbackSerial;
                SunPrismRework.bindChannel(owner, kitChannelSerial);
            }
            return true;
        }
        if (!regional) {
            if (manual && skill.has("channel")) {
                int duration = EngineClock.legacyTicksToEngine(integer(obj(skill, "channel"), "durationTicks", 20));
                int interval = EngineClock.legacyTicksToEngine(integer(obj(skill, "channel"), "intervalTicks", 0));
                int serial = effects.feedbackSerial;
                channel = new Channel(id, skill, target, rank, origin, heading, now + duration, interval, serial, effects);
                channelStartTick = now;
                refreshFrameControl(now);
                nextChannelPulse = interval > 0 ? now + interval : now + duration;
                cueTarget(serial, target);
                if (FrameProfile.of(skill) != null && frameWindup == null) castCue(id,skill,effects,origin,heading,rank);
                else {
                    int warning = frameWindup == null ? duration : (int)(nextChannelPulse-now);
                    ArenaServer.cue(owner,id,Wire.CUE_WINDUP,serial,origin,heading,warning,cueFlags(rank,effects));
                }
                return true;
            }
            if (heroId.equals("warden") && "pursue".equals(id)) {
                double pursueRange = num(area, "range", num(skill, "targetRange", Math.max(8, ArenaServer.stat(owner, "attack_range"))));
                boolean crossLayers = bool(area, "crossLayers", false);
                List<LivingEntity> pulled = new ArrayList<>();
                if (target != null && validCursorTarget(target, pursueRange, crossLayers) && matchesSkill(skill, target, now)) {
                    pulled.add(target);
                }
                owner.level().getEntitiesOfClass(LivingEntity.class,
                                ArenaGeometry.searchBox(owner, owner.position(), owner.position(), pursueRange),
                                enemy -> enemy != target && validCursorTarget(enemy, pursueRange, crossLayers)
                                        && matchesSkill(skill, enemy, now))
                        .stream().sorted(Comparator.<LivingEntity>comparingDouble(enemy -> ArenaGeometry.centerDistanceSqr(owner, enemy))
                                .thenComparingInt(LivingEntity::getId))
                        .limit(8).forEach(pulled::add);
                int serial = effects.feedbackSerial;
                if (manual) {
                    cueTarget(serial, pulled.isEmpty() ? target : pulled.getFirst());
                    ArenaServer.cue(owner, id, Wire.CUE_CAST, serial, origin, heading, animationTicks(id, skill), cueFlags(rank, effects));
                }
                for (int i = 0; i < pulled.size() && i < 8; i++) {
                    LivingEntity victim = pulled.get(i);
                    var before = StatusCountSync.snapshot(victim);
                    apply(id, skill, victim, rank, i == 0, true, origin, null, effects, now);
                    if (manual && victim.isAlive() && !effects.blockedSpells.contains(victim.getUUID())) {
                        int impactSerial = ArenaServer.nextCueSerial();
                        StatusCountSync.confirmed(owner, impactSerial, victim, before);
                        ArenaServer.cue(owner, id, Wire.CUE_IMPACT, impactSerial, victim.position(),
                                owner.position().subtract(victim.position()), EngineClock.legacyTicksToEngine(14),
                                cueFlags(rank, effects) | WardenEcho.tierFlags(before));
                    }
                }
                return true;
            }
            // An accepted counter has no input cast. Send its own release, with target IDs filtered per viewer.
            if (manual || heroId.equals("skeleton") && id.equals("skeleton_counter_v9")) {
                int serial = effects.feedbackSerial;
                cueTarget(serial, target);
                ArenaServer.cue(owner, id, Wire.CUE_CAST, serial, origin, heading, animationTicks(id, skill), cueFlags(rank, effects));
            }
            apply(id, skill, target, rank, true, true, origin, null, effects, now);
            if (id.equals("gunpowder_siphon")) {
                kitChannelSerial = effects.feedbackSerial;
                TerrorStormRework.bindChannel(owner, kitChannelSerial);
            }
        } else {
            var travel = obj(skill, "travel");
            Vec3 destination = null;
            if (!travel.isEmpty()) {
                effects.tideLaunch = travel.has("tideDistance") && tideReady(now);
                applyTravelStart(id,skill,rank,origin,effects,now);
                String restore = str(travel, "restoreForm", "");
                if (!restore.isEmpty()) ArenaStatuses.remove(owner, restore);
                String impact = str(travel, "impact", "field");
                if (!impact.equals("line")) {
                    int ticks = integer(travel, "ticks", 6);
                    float arc = (float)num(travel, "arc", .45);
                    if (TargetCastRules.freeTakeoff(skill) && (bool(skill, "blinkOverWall", false) || MatchRooms.arena(owner) != null)) {
                        // The kick/web hits at takeoff, independent of the landing point.
                        Vec3 forward = heading.multiply(1, 0, 1).normalize();
                        double reach = num(travel, "distance", 4.2) * SkillValues.movementScale(skill);
                        Vec3 foot = forward.lengthSqr() < .0001 ? null
                                : ServerMotion.wallBlinkDestination(owner, forward, reach, this::floor);
                        if (ServerMotion.wallFlight(owner, foot, ticks, arc)) destination = foot;
                        else destination = ServerMotion.travel(owner, forward, reach, ticks, arc);
                    } else if (dev.mobarena.fullmod.data.CaveSpiderBite.matches(heroId, id)) {
                        double reach = V9RoleCRuntime.biteDistance(owner, heading, num(travel, "distance", 2.5));
                        destination = ServerMotion.travel(owner, heading, reach, ticks, arc);
                        if (destination == null) {
                            // In contact or against a wall the bite still resolves at the feet, never beyond the wall.
                            destination = owner.position();
                            ServerMotion.move(owner, destination, ticks, arc, ArenaServer.inputSequence(owner), false);
                        }
                    } else if (effects.landingEnd != null) {
                        destination = effects.landingEnd;
                    } else {
                        double reach = effects.tideLaunch ? DrownedTideRules.distance(skill, true)
                                : num(travel, "distance", 5) * SkillValues.movementScale(skill);
                        destination = ServerMotion.travel(owner, heading, reach, ticks, arc);
                    }
                    if (destination != null && impact.equals("landing")) {
                        origin = destination;
                        if (ArenaGeometry.usePlanar(owner)) surface = ArenaCombatLayers.floor(owner, destination);
                    }
                }
            }
            int volley = volleyCount(area);
            String originPreset = str(obj(area, "projectile"), "originPreset", "");
            List<Vec3> headStarts = originPreset.isEmpty() ? List.of() : headOrigins(originPreset);
            boolean headShot = !headStarts.isEmpty();
            Vec3 reference = headShot ? headStarts.get(headStarts.size() == 3 ? 1 : 0) : origin;
            Vec3 projectileEnd = null;
            if (headShot) {
                Vec3 flatHeading = heading.multiply(1, 0, 1);
                if (flatHeading.lengthSqr() > 1.0e-10) heading = flatHeading.normalize();
                double pathLimit = num(area, "speed", .7) * Math.max(1, integer(area, "duration", 21) - 1);
                Vec3 requested = WitherCastOrigins.convergeEndpoint(reference, heading,
                        Math.min(14, num(area, "range", 14)), headStarts, pathLimit);
                var wall = ArenaFields.clip(owner, reference, requested);
                projectileEnd = wall.getType() == HitResult.Type.MISS ? requested : wall.getLocation();
                if (manual) ArenaServer.cue(owner, id, integer(area, "delay", 0) > 0 ? Wire.CUE_WINDUP : Wire.CUE_CAST,
                        effects.feedbackSerial, reference, heading,
                        integer(area, "delay", 0) > 0 ? EngineClock.legacyTicksToEngine(integer(area, "delay", 0)) : animationTicks(id, skill), cueFlags(rank, effects));
            }
            int emitted = 0;
            for (int shot=0;shot<volley;shot++) {
                Vec3 right = new Vec3(-heading.z,0,heading.x).normalize();
                Vec3 shotOrigin = headShot ? headStarts.get(shot) : origin.add(right.scale((shot-(volley-1)*.5)*.55));
                if (headShot) {
                    // A detached head on the far side of a solid wall cannot birth a shot through it.
                    if (!owner.level().hasChunkAt(net.minecraft.core.BlockPos.containing(shotOrigin))
                            || !ArenaFields.sight(owner, owner.getEyePosition(), shotOrigin)
                            || projectileEnd.distanceToSqr(shotOrigin) < 1.0e-10) continue;
                } else if (!ArenaFields.sight(owner,origin.add(0,.15,0),shotOrigin.add(0,.15,0))) shotOrigin = origin;
                Vec3 shotHeading = headShot ? projectileEnd.subtract(shotOrigin).normalize() : heading;
                Vec3 shotEnd = projectileEnd;
                if (headShot) {
                    var wall = ArenaFields.clip(owner, shotOrigin, projectileEnd);
                    if (wall.getType() != HitResult.Type.MISS) shotEnd = wall.getLocation();
                    if (shotEnd.distanceToSqr(shotOrigin) < 1.0e-10) continue;
                }
                CastLease shotLease = emitted==0 ? effects
                        : new CastLease(effects.resourceBeforeCost,effects.consumedBuff,effects.strength,effects.started);
                if (emitted>0) {
                    shotLease.launchEffects.addAll(effects.launchEffects);
                    if (headShot) {
                        int index = 0;
                        for (var row : arr(skill, "effects")) {
                            if (str(row.getAsJsonObject(), "target", "self").equals("self")) shotLease.launchEffects.add(index);
                            index++;
                        }
                    }
                }
                boolean creepingWeb = heroId.equals("cave_spider") && id.equals("mine") && area.has("advance");
                if (creepingWeb) shotOrigin = new Vec3(shotOrigin.x, surface, shotOrigin.z);
                var zone = new Zone(id, skill, rank, now, shotOrigin, shotHeading, target, shotLease, surface);
                if (manual && emitted == 0) zone.audio = SkillFieldAudio.of(skill);
                if (heroId.equals("husk") && id.equals("w"))
                    zone.entryBuff = deferSandRecovery(zone.skill, shotLease.launchEffects);
                if (creepingWeb)
                    zone.web = new GroundWeb(owner, zone.serial, zone.area, shotOrigin, shotHeading, now, zone.until);
                zone.projectileEnd = shotEnd;
                zone.travelEnd = destination;
                if (destination != null) zone.travelUntil = now + EngineClock.legacyTicksToEngine(integer(travel,"ticks",6));
                if (heroId.equals("spider") && (id.equals("pounce") || id.equals("snare")) && emitted == 0) {
                    zone.sharedHit = new HashSet<>();
                }
                zones.add(zone); liveZones++;
                if (manual && skill.has("channel")) {
                    channelStartTick = now;
                    refreshFrameControl(now);
                }
                cueTarget(zone.serial, target);
                showRegion(zone, Wire.REGION_START, now);
                ArenaServer.cue(owner, id, Wire.CUE_FIELD_START, zone.serial, shotOrigin, zone.direction, (int)(zone.until - now), cueFlags(rank, shotLease));
                if (manual && !headShot) {
                    int delay = integer(area,"delay",0);
                    FrameProfile f = FrameProfile.of(skill);
                    boolean activeDeployment = f != null && frameWindup == null && !f.windupSource().equals("charge");
                    if (delay == 0 || activeDeployment) castCue(id,skill,shotLease,shotOrigin,zone.direction,rank);
                    else ArenaServer.cue(owner,id,Wire.CUE_WINDUP,zone.serial,shotOrigin,zone.direction,EngineClock.legacyTicksToEngine(delay),cueFlags(rank,shotLease));
                }
                if (heroId.equals("spider") && id.equals("pounce") && emitted == 0 && !bool(skill, "_decoyPounce", false)) {
                    if (destination != null) summons.startDecoyPounce(destination, integer(travel, "ticks", 6), rank,
                            zone.sharedHit, zone.effects.blockedSpells, now);
                    else summons.cancelDecoyPounce(now);
                }
                if (heroId.equals("spider") && id.equals("snare") && emitted == 0 && !bool(skill, "_decoySnare", false)) {
                    int snareDelay = EngineClock.legacyTicksToEngine(integer(area, "delay", 11));
                    for (Mob decoy : summons.spiderDecoys(now)) {
                        if (zones.size() >= 12 || liveZones >= 256) break;
                        JsonObject decoySkill = skill.deepCopy();
                        decoySkill.addProperty("_decoySnare", true);
                        Vec3 decoyOrigin = decoy.position();
                        Vec3 decoyDir = decoy.getLookAngle().multiply(1, 0, 1);
                        if (decoyDir.lengthSqr() < 1e-6) decoyDir = zone.direction;
                        else decoyDir = decoyDir.normalize();
                        double decoySurface = ArenaGeometry.usePlanar(owner) ? ArenaCombatLayers.floor(owner, decoyOrigin) : decoyOrigin.y;
                        CastLease decoyLease = new CastLease(shotLease.resourceBeforeCost, shotLease.consumedBuff, shotLease.strength, shotLease.started);
                        var decoyZone = new Zone(id, decoySkill, rank, now, decoyOrigin, decoyDir, null, decoyLease, decoySurface);
                        decoyZone.visualActor = decoy;
                        decoyZone.parentSerial = zone.serial;
                        decoyZone.sharedHit = zone.sharedHit;
                        zones.add(decoyZone); liveZones++;
                        showRegion(decoyZone, Wire.REGION_START, now);
                        ArenaServer.cueAs(decoy, owner, id, Wire.CUE_FIELD_START, decoyZone.serial, decoyOrigin, decoyDir,
                                (int)(decoyZone.until - now), cueFlags(rank, decoyLease));
                        ArenaServer.cueAs(decoy, owner, id, Wire.CUE_WINDUP, decoyZone.serial, decoyOrigin, decoyDir,
                                snareDelay, cueFlags(rank, decoyLease));
                    }
                }
                if (integer(area, "delay", 0) == 0) {
                    zone.released = true;
                    if (!str(travel, "impact", "").equals("line")) scan(zone, now);
                }
                else if (hasFirstPulse(skill)) {
                    zone.starting = true;
                    scan(zone, now);
                    zone.starting = false;
                    zone.hit.clear();
                    zone.selfHit = false;
                }
                emitted++;
            }
        }
        return true;
    }
    /** Absolute feet-space mouth sampling shares the model's combat clock and status gates. */
    private List<Vec3> headOrigins(String preset) {
        double ticks = EngineClock.engineTicksToLegacy(ArenaServer.now(owner));
        double remaining = EngineClock.engineTicksToLegacy(ArenaStatuses.remainingTicks(owner, WitherCastOrigins.CHORUS));
        double formation = remaining > 0 ? WitherCastOrigins.intro(WitherCastOrigins.CHORUS_TICKS - remaining) : 0;
        HeroHover definition = HeroHover.read(hero);
        boolean hovering = definition.enabled()
                && (definition.requiredBuff().isEmpty() || ArenaStatuses.stacks(owner, definition.requiredBuff()) > 0)
                && (definition.disabledBuff().isEmpty() || ArenaStatuses.stacks(owner, definition.disabledBuff()) == 0);
        double hover = hovering ? WitherCastOrigins.hover(definition, ticks, owner.getId()) : 0;
        double yaw = Math.toRadians(owner.getYRot());
        Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        return WitherCastOrigins.worldOrigins(owner.position(), forward, ticks, formation, hover, preset);
    }
    private void cueTarget(int serial, LivingEntity target) {
        if (target != null) StatusCountSync.confirmed(owner, serial, target, StatusCountSync.snapshot(target));
    }
    private static int cueFlags(int rank, CastLease lease) {
        return (rank & 7) | (!lease.consumedBuff.isEmpty() ? Wire.CUE_CONSUMED : 0)
                | (lease.tideLaunch ? Wire.CUE_EMPOWERED : 0);
    }
    private static int volleyCount(JsonObject area) {
        return Set.of("projectile","path").contains(str(area,"anchor","fixed"))
                ? Math.clamp(integer(obj(area,"projectile"),"volleyCount",1),1,3) : 1;
    }
    private static int zoneReservation(JsonObject area) {
        return area.has("ricochet") ? Math.clamp(integer(obj(area,"ricochet"),"maxBounces",3)+1,1,4) : volleyCount(area);
    }
    private boolean inOwnArea(String key, long now) {
        return zones.stream().anyMatch(zone -> zone.id.equals(key) && zone.released && zone.until > now
                && ArenaFields.inside(owner, zone.area, zone.center, zone.previous, zone.direction, owner, zone.surface));
    }
    boolean tideReady(long now) {
        return ArenaStatuses.stacks(owner, DrownedTideRules.SURGE) > 0 || inOwnArea(DrownedTideRules.POOL, now);
    }
    private static boolean launchCondition(JsonObject condition) {
        return "own_area".equals(str(condition, "type", "always"))
                || arr(condition, "children").asList().stream().anyMatch(c -> launchCondition(c.getAsJsonObject()));
    }
    private void applyTravelStart(String id,JsonObject skill,int rank,Vec3 center,CastLease lease,long now) {
        int index = 0;
        for (var item : arr(skill,"effects")) {
            JsonObject effect = item.getAsJsonObject(); int effectIndex = index++;
            if (!str(effect,"target","self").equals("self") || !str(effect,"type","").equals("buff")
                    || !launchCondition(obj(effect,"condition"))) continue;
            // Lock both results before movement. The dash itself may trigger the next tide.
            lease.launchEffects.add(effectIndex);
            if (!matches(obj(effect,"condition"),owner,now,lease)) continue;
            try (var feedback = ArenaHitFeedback.scope(owner,id,lease.feedbackSerial)) {
                effect(id,effect,owner,magnitude(id,effect,rank,owner),rank,center,false,now);
            }
        }
    }
    private void endTravel(Zone zone,long now) {
        if (zone.travelEnded || !zone.skill.has("travel") || zone.travelEnd==null && zone.travelPrevious==null) return;
        // Spring's next jump can begin one design tick before the previous crater pulses.
        // Only remember an actual landing. An interrupted jump cannot create a remote hit.
        zone.landedRecast = zone.skill.has("recast") && SkillLifecycle.atLanding(owner.position(), zone.travelEnd);
        zone.travelEnded = true;
    }
    private void cancelPending() {
        PendingCast current = pending;
        pending = null;
        if (current != null && heroId.equals("spider") && current.id.equals("pounce")) {
            summons.cancelDecoyPounce(ArenaServer.now(owner));
        }
        if (current != null) clearFrameWindup(current.lease,ArenaServer.now(owner));
        if (current != null) ArenaServer.cue(owner,current.id,Wire.CUE_CANCEL,current.lease.feedbackSerial,
                current.origin,current.direction,0,cueFlags(current.rank,current.lease));
    }
    private boolean withFacing(Vec3 direction, java.util.function.BooleanSupplier work) {
        float yaw = owner.getYRot(), pitch = owner.getXRot();
        try {
            if (direction.lengthSqr()>.00001) {
                owner.setYRot((float)Math.toDegrees(Math.atan2(-direction.x,direction.z)));
                owner.setXRot((float)-Math.toDegrees(Math.atan2(direction.y,direction.horizontalDistance())));
            }
            return work.getAsBoolean();
        } finally { owner.setYRot(yaw); owner.setXRot(pitch); }
    }
    private void tickPending(long now) {
        PendingCast current = pending;
        if (current == null) return;
        boolean lockedSting = beeSting(current.id);
        FrameWindup framed = frameWindup != null && frameWindup.lease == current.lease ? frameWindup : null;
        if (!valid() || (!lockedSting && owner.containerMenu != owner.inventoryMenu)
                || (framed != null ? controlled(framed.profile) : lockedSting ? !ArenaStatuses.canChannel(owner, false)
                        : !ArenaStatuses.canCast(owner) && !ArenaStatuses.canCleanseCast(owner,current.skill))
                || (current.skill.has("travel") || arr(current.skill,"effects").asList().stream()
                    .anyMatch(e -> MOBILITY.contains(str(e.getAsJsonObject(),"type","")))) && !ArenaStatuses.canDash(owner)) {
            cancelPending(); return;
        }
        if (now < current.releaseAt) return;
        JsonObject area = obj(current.skill,"area");
        double range = num(area,"range",num(current.skill,"targetRange",Math.max(8,ArenaServer.stat(owner,"attack_range"))));
        LivingEntity target = current.target;
        boolean required = TargetCastRules.pointTarget(current.skill) || bool(current.skill,"requireInitialTarget",false);
        if (target != null && (target.level()!=world || world.getEntity(target.getId())!=target
                || !validCursorTarget(target, range + 1.75, bool(area,"crossLayers",false)))) target = null;
        if (required && target == null) { cancelPending(); return; }
        if (framed != null && framed.recast
                && (!V19SignatureMechanics.recastAvailable(owner, summons, current.id, current.skill, now)
                || !EngineV2Mechanics.recastAvailable(owner, current.id, current.skill, now))) {
            cancelPending(); return;
        }
        if (required && heroId.equals("endermite") && current.id.equals("w")
                && !V19SignatureMechanics.canAttach(owner, target, range)) { cancelPending(); return; }
        if (heroId.equals("warden") && current.id.equals("pursue") && !matchesSkill(current.skill, target, now)) {
            // A cleanse during the reach must never turn a zero-stack target into a one-stack hit.
            cancelPending();
            return;
        }
        boolean terrainMove = MatchRooms.arena(owner) != null
                && (TargetCastRules.groundVault(current.skill) || phantomFlight(current.id, current.skill));
        if (current.fixedOrigin && (!world.hasChunkAt(net.minecraft.core.BlockPos.containing(current.origin))
                || !world.getWorldBorder().isWithinBounds(net.minecraft.core.BlockPos.containing(current.origin))
                || owner.position().subtract(current.origin).horizontalDistanceSqr()
                    > Math.pow(Math.max(range,num(obj(current.skill,"drag"),"startRange",range))+1+(terrainMove ? ArenaLanding.MAX_EXTENSION : 0),2)
                || !terrainMove && !ArenaFields.sight(owner,owner.getEyePosition(),current.origin.add(0,.2,0)))) { cancelPending(); return; }
        Zone replaced = area.has("aura") ? zones.stream().filter(z -> z.id.equals(current.id)).findFirst().orElse(null) : null;
        int replacing = replaced == null ? 0 : 1;
        if (current.skill.has("area") && (zones.size()-replacing+zoneReservation(area)>12
                || liveZones-replacing+zoneReservation(area)>256)) { cancelPending(); return; }
        Vec3 direction = SkillPresentation.releaseAim(current.skill) ? ArenaFields.heading(owner,area) : current.direction;
        LivingEntity releaseTarget = target;
        pending = null;
        ArenaServer.withInputSequence(owner,current.sequence,() -> withFacing(direction,() -> {
            Vec3 request = current.fixedOrigin ? current.origin : current.skill.has("area")
                    ? ArenaFields.origin(owner,area,releaseTarget,direction) : owner.position();
            boolean dragged = bool(current.skill, "_dragged", false) && current.skill.has("drag");
            boolean groundPicked = bool(current.skill, "_groundPicked", false) || dragged;
            double startRange = dragged ? num(obj(current.skill, "drag"), "startRange", range) : range;
            Vec3 origin = terrainMove ? arenaGround(owner.position(), request, startRange) : request;
            Vec3 supported = groundPicked && !terrainMove ? resolveGround(area, origin, startRange) : origin;
            // Recheck a movement endpoint against terrain. Ordinary areas still require line of sight.
            if (supported == null || groundPicked && !terrainMove && (supported.distanceToSqr(origin) > .0001 || !legalGround(area, supported))) {
                clearFrameWindup(current.lease,now);
                ArenaServer.cue(owner,current.id,Wire.CUE_CANCEL,current.lease.feedbackSerial,current.origin,direction,0,cueFlags(current.rank,current.lease));
                return false;
            }
            double surface = str(area,"anchor","").equals("lock") && releaseTarget != null
                    ? ArenaCombatLayers.surface(releaseTarget) : current.fixedOrigin
                    ? ArenaCombatLayers.floor(owner,origin) : ArenaCombatLayers.surface(owner);
            if (ArenaGeometry.usePlanar(owner) && !bool(area,"crossLayers",false) && !ArenaCombatLayers.same(surface,owner)) {
                clearFrameWindup(current.lease,now);
                ArenaServer.cue(owner,current.id,Wire.CUE_CANCEL,current.lease.feedbackSerial,origin,direction,0,cueFlags(current.rank,current.lease));
                return false;
            }
            return inChain(() -> {
                // The original sting lacked a frame profile. A framed sting commits through
                // releaseFrame like the other skills, including its payment, cooldown and W cancel.
                if (lockedSting && framed == null && !startStingImpact(current, now)) return false;
                return releaseFrame(current.id,current.skill,releaseTarget,current.rank,
                        origin,direction,surface,current.lease,replaced,now,false);
            });
        }));
    }
    public void tick(long now) {
        clock = now; if (!valid()) { motionPulses.clear(); cancelPending(); finishStingAction(); clearCharges(); v9BClose(); return; }
        if (hero.has("missingHealthResistance")) {
            int steps = healthResistanceSteps();
            if (steps > shownResistanceSteps) confirmedPassive(owner, now, false);
            shownResistanceSteps = steps;
        }
        while (!motionPulses.isEmpty() && motionPulses.peek().due <= now) motionPulses.remove().fire(now);
        boolean movementLocked = chargeMovementLocked() || channelStartupLocked(now);
        if (movementLocked != chargeLockPresented || movementLocked && now % EngineClock.legacyTicksToEngine(10) == 0) {
            chargeLockPresented = movementLocked; ArenaStatuses.refreshControl(owner);
        }
        v9BTick(now);
        Vec3 position = owner.position();
        walkedDirection = lastObservedPosition == null ? Vec3.ZERO : position.subtract(lastObservedPosition).multiply(1,0,1);
        double minWalkSq = .0004 / (EngineClock.scale() * EngineClock.scale());
        walkedThisTick = walkedDirection.horizontalDistanceSqr() > minWalkSq && walkedDirection.horizontalDistanceSqr() <= 9;
        if (walkedThisTick) lastAudibleStep = now;
        lastObservedPosition = position;
        sampleRiderMomentum();
        tickSting(now);
        tickFrames(now);
        roleE.tick(now);
        tickPending(now);
        tickCharges(now);
        if (channel != null) {
            var config = obj(channel.skill, "channel");
            if (bool(config, "interruptible", true) && (!ArenaStatuses.canChannel(owner, bool(config, "interruptOnSilence", true))
                    || movingChannel(config)))
                interruptChannels(now, false);
            else if (now >= nextChannelPulse && frameWindup != null && frameWindup.lease == channel.lease
                    && channel.target != null && (!channel.target.isAlive() || channelTarget(channel) == null))
                interruptChannels(now,false);
            else if (now >= nextChannelPulse && !commitFrame(channel.lease,now)) interruptChannels(now,false);
            else if (now >= nextChannelPulse) {
                Channel current = channel;
                LivingEntity target = channelTarget(current);
                if (!current.lease.framedActionSent) CombatSounds.skill(owner, current.skill, "release");
                JsonObject targetCounts = target == null ? null : StatusCountSync.snapshot(target);
                java.util.function.BooleanSupplier pulse = () -> inChain(() -> {
                    if (matchesSkill(current.skill, target, now))
                        apply(current.id, current.skill, target, current.rank, true, true, current.origin, null, current.lease, now);
                    return true;
                });
                if (FrameProfile.of(current.skill) != null && !SkillPresentation.releaseAim(current.skill))
                    withFacing(current.direction,pulse);
                else pulse.getAsBoolean();
                if (channel == current) {
                    if (target != null) StatusCountSync.confirmed(owner, current.serial, target, targetCounts);
                    castCue(current.id,current.skill,current.lease,current.origin,current.direction,current.rank);
                    if (now >= current.end || current.interval == 0) {
                        endChannelBuff(current.skill);
                        channel = null;
                    }
                    else nextChannelPulse = now + current.interval;
                }
            }
            if (channel != null && now > channel.end) {
                endChannelBuff(channel.skill);
                channel = null;
            }
        }
        for (var row : skills.entrySet()) {
            var skill = row.getValue().getAsJsonObject(); String trigger = str(skill, "trigger", "cast");
            if (!Set.of("pulse", "area").contains(trigger) || now < pulses.getOrDefault(row.getKey(), 0L)) continue;
            if (ArenaStatuses.has(owner, "break_passive")) continue;
            pulses.put(row.getKey(), now + Math.max(1, EngineClock.legacyTicksToEngine(integer(skill, "interval", 20))));
            if (heroId.equals("blaze") && row.getKey().equals("cage") && skill.has("area")) {
                var ring = MageCastRules.fireRing(skill, ArenaServer.resource(owner));
                if (ring != null) inChain(() -> activate(row.getKey(), ring, null, now));
            } else inChain(() -> activate(row.getKey(), skill, null, now));
        }
        for (var zone : List.copyOf(zones)) {
            if (!valid() || !zones.contains(zone)) break;
            if (zone.travelEnd != null && (now>=zone.travelUntil || !ServerMotion.active(owner))) {
                boolean stoppedEarly = !ServerMotion.active(owner) && now < zone.travelUntil
                        && bool(obj(zone.skill, "travel"), "stopOnEnemy", false);
                endTravel(zone,now);
                if (stoppedEarly) {
                    ArenaServer.cue(owner, zone.id, Wire.CUE_CAST, zone.serial, owner.position(), zone.direction,
                            EngineClock.legacyTicksToEngine(8), cueFlags(zone.rank, zone.effects) | Wire.CUE_TERMINAL);
                    stop(zone, 0, now);
                    continue;
                }
            }
            if (zone.skill.has("channel")) {
                var config = obj(zone.skill, "channel");
                if (bool(config, "interruptible", true) && (!ArenaStatuses.canChannel(owner, bool(config, "interruptOnSilence", true))
                        || movingChannel(config))) {
                    stop(zone, 0, now);
                    continue;
                }
            }
            boolean payout = zone.id.equals("payout") && heroId.equals("piglin");
            if (payout && (zone.lock == null || !matchesSkill(zone.skill, zone.lock, now)
                    || zone.lock.isInvisibleTo(owner) && !PillagerRuntime.revealed(owner, zone.lock)
                    || !CombatVision.entity(owner, zone.lock))) {
                stop(zone, 0, now);
                continue;
            }
            double lockRange = num(zone.area, "range", 10) + (zone.skill.has("channel") || payout ? 0.0 : 2.25);
            if (now >= zone.until || zone.lock != null && (!zone.lock.isAlive()
                    || !ArenaStatuses.canCast(owner) || !ArenaGeometry.centerInRange(owner, zone.lock, lockRange, bool(zone.area, "crossLayers", false))
                    || !ArenaFields.sight(owner, owner.getEyePosition(), lockSightPoint(zone.lock)))
                    || zone.area.has("aura") && (!auraEnabled(zone.area) || ArenaStatuses.has(owner, "break_passive") && !MANUAL.contains(str(zone.skill, "trigger", "cast")))) {
                stop(zone, integer(obj(zone.area, "aura"), "linger", 0), now); continue;
            }
            if (!advance(zone, now)) { stop(zone, integer(obj(zone.area, "aura"), "linger", 0), now); continue; }
            if (zone.area.has("aura")) checkAura(zone, now);
            int age = (int) (now - zone.born), delay = EngineClock.legacyTicksToEngine(integer(zone.area, "delay", 0));
            if (age < delay) continue;
            if (!zone.released) {
                // Commit the swing at the feet at release. Keep the accepted facing and do
                // not move the hit area again during recovery, even if the player walks.
                boolean melee = SkillShapeGeometry.followsMeleeWindup(zone.skill, zone.area);
                if (melee) {
                    var contact = ArenaFields.origin(owner, zone.area, null, zone.direction);
                    if (contact == null) { stop(zone, 0, now); continue; }
                    zone.previous = zone.center = contact;
                    zone.surface = ArenaCombatLayers.surface(owner);
                }
                if (!commitFrame(zone.effects,now)) { stop(zone,0,now); continue; }
                if (payout) zone.payout = new PiglinPayout(zone.effects.resourceBeforeCost,
                        num(zone.skill, "cost", 20), OpTraining.freeResource(owner));
                zone.released = true;
                if (melee) showRegion(zone, Wire.REGION_REFRESH, now);
                if (MANUAL.contains(str(zone.skill, "trigger", ""))) {
                    LivingEntity actor = zone.cueActor(owner);
                    if (actor == owner) {
                        CombatSounds.skill(owner, zone.skill, "release");
                        cueTarget(zone.serial, zone.lock);
                        castCue(zone.id,zone.skill,zone.effects,zone.center,zone.direction,zone.rank);
                    } else {
                        ArenaServer.cueAs(actor, owner, zone.id, Wire.CUE_CAST, zone.serial, zone.center, zone.direction,
                                animationTicks(zone.id, zone.skill), cueFlags(zone.rank, zone.effects));
                    }
                }
            }
            // Entry can happen between two damage pulses. Never grant the rider
            // from a distant hit or from standing on the warning before release.
            if (zone.entryBuff != null && ArenaFields.inside(owner, zone.area, zone.center, zone.previous,
                    zone.direction, owner, zone.surface)) {
                var recovery = zone.entryBuff;
                zone.entryBuff = null;
                effect(zone.id, recovery, owner, magnitude(zone.id, recovery, zone.rank, owner),
                        zone.rank, zone.center, false, now);
            }
            String impact = str(obj(zone.skill, "travel"), "impact", "");
            if (impact.equals("line")) {
                if (!tickTravelLine(zone, now)) stop(zone, 0, now);
                continue;
            }
            if (impact.equals("landing") && !zone.landedRecast && !SkillLifecycle.atLanding(owner.position(), zone.travelEnd)) {
                stop(zone, 0, now);
                continue;
            }
            // Long-lived fields can have several seconds between damage pulses.
            if (zone.audio != null) zone.audio.tick(owner, zone.skill, zone.center, now);
            // A zero-delay area may already have hit on acceptance before this same tick's
            // world update. Other zones (e.g. a delayed echo) still need their first scan.
            int every = Math.max(1, EngineClock.legacyTicksToEngine(integer(zone.area, "every", 1)));
            if (zone.lastScan != now && (zone.flushSweep || (age - delay) % every == 0))
                inChain(() -> { scan(zone, now); return true; });
        }
        if (heroId.equals("cave_spider")) roleC.tick(now, ArenaStatuses.remainingTicks(owner, V9RoleCRuntime.STRIDE) > 0
                && poisonWebAt(owner, now));
        objects.tick(now);
        summons.tick(now);
        V19SignatureMechanics.tickPlayer(owner, this, now);
        SixHeroReworkMechanics.tickPlayer(owner, this, now);
        EngineV2Mechanics.tickPlayer(owner, this, now);
    }

    void rewardVenomBite(String id, long now) {
        if (!valid() || !roleC.biteReward.claim()) return;
        long remaining = cooldowns.getOrDefault(id, now) - now;
        long reduction = V9RoleCRuntime.BiteReward.reduction(remaining);
        if (reduction > 0) shaveCooldownTicks(id, reduction, now);
        ArenaServer.resource(owner, 8);
    }

    /** A direct weapon contact consumes the fang before the normal full-poison reward check. */
    void caveFangHit(LivingEntity target, long now) {
        if (!valid() || !ArenaStatuses.hasFrom(owner, V9RoleCRuntime.FANG, owner)
                || !ArenaStatuses.remove(owner, V9RoleCRuntime.FANG)) return;
        if (!target.isAlive() || !ArenaFields.recipient(owner, target, "enemy")) return;
        JsonObject passive = obj(skills, "poison");
        roleC.fangHit(target, passive, rank("poison", passive), poisonWebAt(owner, now), now);
    }

    private boolean poisonWebAt(ServerPlayer player, long now) {
        for (var z : zones) {
            if (now >= z.until || !z.released) continue;
            if (z.web != null ? z.web.contains(player) : z.id.equals("sac")
                    && ArenaFields.inside(owner, z.area, z.center, z.center, z.direction, player, z.surface)) return true;
        }
        return false;
    }

    /** Only successful direct weapon contacts reach here. The ward and siege paths exit earlier. */
    void zombieRushHit(LivingEntity target, long now) {
        if (!valid() || !ArenaServer.hostilePair(owner, target)
                || !ArenaStatuses.consumeStacksFrom(owner, owner, "zombie_rush", 1)) return;
        // A lethal hit or a slow-immune target still spends the sprint. The shield has a separate lease.
        if (!ArenaFields.recipient(owner, target, "enemy")) return;
        var slow = obj(obj(skills, "ironhide"), "rushContact");
        if (slow.isEmpty() || !ArenaStatuses.apply(owner, target, "slow", num(slow, "amount", 0),
                integer(slow, "duration", 0), 1, "", 1, false, now)) return;
        ArenaServer.cue(owner, "ironhide", Wire.CUE_IMPACT, ArenaServer.nextCueSerial(),
                target.position(), target.position().subtract(owner.position()),
                EngineClock.legacyTicksToEngine(9), Wire.CUE_TERMINAL);
    }

    private LivingEntity channelTarget(Channel channel) {
        LivingEntity target = channel.target;
        if (!ArenaGeometry.usePlanar(owner) || target == null) return target;
        double range = num(channel.skill, "targetRange", Math.max(8, ArenaServer.stat(owner, "attack_range")));
        boolean crossLayers = bool(obj(channel.skill, "area"), "crossLayers", false);
        return target.isAlive() && ArenaGeometry.centerInRange(owner, target, range, crossLayers)
                && ArenaFields.sight(owner, owner.getEyePosition(), lockSightPoint(target)) ? target : null;
    }
    private boolean movingChannel(JsonObject config) {
        if (channelStartupLocked(clock)) return false;
        String buff = str(config,"moveWhileBuff","");
        return walkedThisTick && (buff.isEmpty() || ArenaStatuses.stacks(owner,buff) == 0 && !ArenaStatuses.has(owner,buff));
    }
    private boolean tickTravelLine(Zone zone, long now) {
        if (EngineV2Mechanics.ownsMotion(zone.skill)) return false;
        if (!ArenaStatuses.canDash(owner)) return false;
        JsonObject travel = obj(zone.skill, "travel");
        boolean flight = phantomFlight(zone.id, zone.skill);
        double approachSpeed = num(travel, "approachSpeedMultiplier", 0);
        double startTolerance = approachSpeed > 0 ? .025 : .45;
        if (zone.approachingLine && now < zone.travelUntil) return ServerMotion.active(owner);
        if (zone.approachingLine && zone.travelEnd != null
                && owner.distanceToSqr(zone.travelEnd) > .45 * .45) return false;
        if (zone.approachingLine || zone.travelPrevious == null) {
            if (owner.distanceToSqr(zone.origin) > startTolerance * startTolerance) {
                if (zone.approachingLine && approachSpeed <= 0) return false;
                Vec3 delta = zone.origin.subtract(owner.position());
                int needed = approachSpeed > 0 ? V9RoleBRuntime.approachTicks(delta.length(),
                        ArenaServer.stat(owner, "move_speed"), approachSpeed) : 6;
                int ticks = Math.min(40, needed);
                // The motion planner caps each plan at 40 ticks. Shorten its distance too,
                // then renew at the same ordinary-speed ratio instead of accelerating to fit.
                Vec3 step = owner.position().add(delta.scale(ticks / (double)needed));
                zone.approachingLine = flight ? ServerMotion.wallFlight(owner, step, ticks, 0)
                        : ServerMotion.move(owner, step, ticks, approachSpeed > 0 ? 0 : .45f, ArenaServer.inputSequence(owner), false);
                zone.travelEnd = step;
                zone.travelUntil = now + EngineClock.legacyTicksToEngine(ticks);
                zone.until = Math.max(zone.until, zone.travelUntil + EngineClock.legacyTicksToEngine(integer(travel, "ticks", 12) + 2));
                return zone.approachingLine;
            }
            int ticks = integer(travel, "ticks", 12);
            zone.approachingLine = false;
            if (flight) {
                Vec3 landing = floor(zone.origin.add(zone.direction.scale(num(zone.area, "length", 14))));
                if (!flybyGroundAllowed(zone.area, landing) ||
                        !ServerMotion.wallFlight(owner, landing, ticks, (float)num(travel, "arc", .1))) return false;
                zone.travelEnd = landing;
            } else zone.travelEnd = ServerMotion.travel(owner, zone.direction, num(zone.area, "length", 15),
                    ticks, (float) num(travel, "arc", .1));
            if (zone.travelEnd == null) {
                finishTravelLine(zone, now);
                return false;
            }
            zone.travelPrevious = owner.position();
            zone.travelUntil = now + EngineClock.legacyTicksToEngine(ticks);
            zone.until = Math.max(zone.until, zone.travelUntil + EngineClock.scale());
            if (str(zone.area, "shape", "").equals("line_fan")) {
                // Publish the collision-shortened endpoint, so its terminal fan and trail agree.
                zone.area.addProperty("length", zone.travelEnd.subtract(owner.position()).horizontalDistance());
                zone.skill.addProperty("_dragged", true);
                showRegion(zone, Wire.REGION_REFRESH, now);
            }
            return true;
        }
        Vec3 current = owner.position();
        Vec3 delta = current.subtract(zone.travelPrevious).multiply(1, 0, 1);
        if (flight && delta.lengthSqr() < 1.0e-6 && now < zone.travelUntil && ServerMotion.active(owner)) {
            // The vertical parts of a wall crossing are motion, but sweep no ground this tick.
            zone.travelPrevious = current;
            return true;
        }
        if (delta.lengthSqr() < 1.0e-6 || delta.lengthSqr() > 9
                || delta.normalize().dot(zone.direction) < .95) {
            if (!ServerMotion.active(owner) && delta.lengthSqr() < 1.0e-6) finishTravelLine(zone, now);
            return false;
        }
        Vec3 center = zone.center;
        double length = num(zone.area, "length", 15);
        String shape = str(zone.area, "shape", "sphere");
        zone.center = zone.previous = zone.travelPrevious;
        // A flying Phantom sweeps the original combat layer, even when the wall is several blocks high.
        if (flight) zone.center = zone.previous = new Vec3(zone.center.x, zone.surface, zone.center.z);
        else if (ArenaGeometry.usePlanar(owner)) zone.surface = ArenaCombatLayers.surface(owner);
        zone.area.addProperty("length", delta.length());
        // Only the swept straight strip deals travel damage; the fan belongs to the final endpoint.
        if (shape.equals("line_fan")) zone.area.addProperty("shape", "line");
        try {
            inChain(() -> { scan(zone, now); return true; });
        } finally {
            zone.center = zone.previous = center;
            zone.area.addProperty("length", length);
            zone.area.addProperty("shape", shape);
            // Only the first swept segment includes enemies touching the launch point.
            // The same zone.hit set also governs the terminal slash.
            zone.area.remove("startSweepRadius");
        }
        zone.travelPrevious = current;
        if (!zone.carried.isEmpty()) {
            pinCarriedEnemies(zone, current, delta, now);
        }
        if (now < zone.travelUntil) return true;
        finishTravelLine(zone, now);
        return false;
    }

    private void pinCarriedEnemies(Zone zone, Vec3 current, Vec3 riderVel, long now) {
        Vec3 forward = zone.direction.multiply(1, 0, 1);
        if (forward.lengthSqr() < 1.0e-6) forward = owner.getLookAngle().multiply(1, 0, 1);
        forward = forward.lengthSqr() < 1.0e-6 ? new Vec3(0, 0, 1) : forward.normalize();
        Vec3 frontTarget = current.add(forward.scale(1.35));
        var wallClip = ArenaFields.clip(owner, current.add(0, 0.5, 0), frontTarget.add(0, 0.5, 0));
        Vec3 safeBase = wallClip.getType() != HitResult.Type.MISS
                ? wallClip.getLocation().subtract(forward.scale(0.45)) : frontTarget;
        safeBase = new Vec3(safeBase.x, current.y, safeBase.z);
        for (LivingEntity victim : List.copyOf(zone.carried)) {
            if (victim == null || !victim.isAlive() || victim.isRemoved() || victim.level() != owner.level()) continue;
            if (!ArenaStatuses.canDisplace(victim) && !ArenaStatuses.hasFrom(victim, "grab", owner)) continue;
            Vec3 goal = safeBase;
            var box = victim.getBoundingBox().move(goal.subtract(victim.position()));
            if (!owner.level().noCollision(victim, box)) {
                Vec3 back = goal.subtract(current).multiply(1, 0, 1);
                double len = back.length();
                Vec3 resolved = null;
                for (double s = Math.max(0, len - 0.25); s >= 0; s -= 0.25) {
                    Vec3 candidate = len > 1e-4 ? current.add(back.scale(s / len)) : current;
                    if (owner.level().noCollision(victim, victim.getBoundingBox().move(candidate.subtract(victim.position())))) {
                        resolved = candidate;
                        break;
                    }
                }
                goal = resolved != null ? resolved : current;
            }
            Vec3 clipped = MatchUnits.clipTowers(victim, victim.position(), goal);
            boolean stopped = !ArenaLanding.reaches(clipped, goal);
            if (stopped && !owner.level().noCollision(victim, victim.getBoundingBox().move(clipped.subtract(victim.position()))))
                continue;
            goal = clipped;
            var lane = MatchUnits.laneMotion(owner, victim);
            if (lane != null) {
                // Keep the carrier's velocity out of the minion's native physics and tracking packets.
                if (ArenaStatuses.apply(owner, victim, "grab", 0, 3, 1, "", 1, false, now, goal))
                    lane.carry(goal);
                continue;
            }
            ArenaStatuses.apply(owner, victim, "grab", 0, 3, 1, "", 1, false, now, null);
            Vec3 carriedVelocity = stopped ? Vec3.ZERO : riderVel;
            if (victim instanceof ServerPlayer player) {
                ServerMotion.commitCarried(player, goal, carriedVelocity);
            } else {
                victim.setPos(goal.x, goal.y, goal.z);
                victim.setDeltaMovement(carriedVelocity);
                victim.fallDistance = 0;
                victim.hurtMarked = true;
            }
            var tp = ClientboundTeleportEntityPacket.teleport(victim.getId(), PositionMoveRotation.of(victim), Set.of(), victim.onGround());
            var vel = new ClientboundSetEntityMotionPacket(victim.getId(), carriedVelocity);
            for (ServerPlayer viewer : PlayerLookup.tracking(victim)) {
                viewer.connection.send(tp);
                viewer.connection.send(vel);
            }
            if (owner.level() == victim.level() && owner.distanceToSqr(victim) <= 96 * 96) {
                owner.connection.send(tp);
                owner.connection.send(vel);
            }
        }
    }

    private void finishTravelLine(Zone zone, long now) {
        for (LivingEntity victim : zone.carried) {
            if (victim != null && victim.isAlive() && ArenaStatuses.hasFrom(victim, "grab", owner)) {
                ArenaStatuses.remove(victim, "grab");
            }
        }
        zone.carried.clear();
        JsonObject travel = obj(zone.skill, "travel");
        double radius = num(travel, "finishRadius", 0);
        if (radius <= 0 || zone.finishing) return;
        boolean terminalFan = str(travel, "finishShape", "").equals("cone")
                || str(zone.area, "shape", "").equals("line_fan");
        zone.finishing = true;
        zone.center = zone.previous = owner.position();
        if (ArenaGeometry.usePlanar(owner)) zone.surface = ArenaCombatLayers.surface(owner);
        zone.area.addProperty("shape", terminalFan ? "cone" : "sphere");
        zone.area.addProperty("radius", terminalFan ? num(travel, "finishLength", radius) : radius);
        zone.area.addProperty("length", terminalFan ? num(travel, "finishLength", radius) : 0);
        if (terminalFan) {
            zone.area.addProperty("angle", num(travel, "finishAngle", num(zone.area, "endAngle", 140)));
            if (hasFinishOnly(zone.skill)) {
                zone.hit.clear();
                zone.selfHit = false;
            }
        } else {
            zone.hit.clear();
            zone.selfHit = false;
        }
        ArenaServer.cue(owner, zone.id, Wire.CUE_CAST, zone.serial, zone.center, zone.direction,
                animationTicks(zone.id, zone.skill), cueFlags(zone.rank, zone.effects) | Wire.CUE_TERMINAL);
        inChain(() -> { scan(zone, now); return true; });
    }

    private boolean ridingForAttack() {
        return roleE.ridingForAttack();
    }
    private void sampleRiderMomentum() {
        // V8RoleERuntime.tick(now) is invoked once by the owning tick path.
    }
    double riderAttackMultiplier() {
        return roleE.riderAttackMultiplier();
    }
    double riderMoveSpeedMultiplier() { return roleE.riderMoveSpeedMultiplier(); }
    private void mountedImpact(LivingEntity target, long now) {
        // Successful basic hits and collisions are resolved by roleE event
        // hooks. A second late callback must not spend a newly filled state.
    }
    public void interruptDamage(long now) { interruptChannels(now, true); }
    public void interruptChannelByAction(long now) { interruptChannels(now, false); }
    private void endChannelBuff(JsonObject skill) {
        String key = str(obj(skill, "channel"), "endBuff", "");
        if (!key.isEmpty()) ArenaStatuses.remove(owner, key);
    }
    private void interruptChannels(long now, boolean damageOnly) {
        if (channel != null && (!damageOnly || bool(obj(channel.skill, "channel"), "interruptible", true)
                && bool(obj(channel.skill, "channel"), "interruptOnDamage", true))) {
            clearFrameWindup(channel.lease,now);
            ArenaServer.cue(owner, channel.id, Wire.CUE_CANCEL, channel.serial, channel.origin, channel.direction, 0, cueFlags(channel.rank, channel.lease));
            endChannelBuff(channel.skill);
            channel = null;
        }
        for (Zone zone : List.copyOf(zones)) if (zone.skill.has("channel") && (!damageOnly
                || bool(obj(zone.skill, "channel"), "interruptible", true)
                && bool(obj(zone.skill, "channel"), "interruptOnDamage", true))) stop(zone, 0, now);
    }
    private boolean auraEnabled(JsonObject area) { String key = str(obj(area, "aura"), "requiresBuff", ""); return key.isEmpty() || ArenaStatuses.stacks(owner, key) > 0; }
    private static boolean hasFirstPulse(JsonObject skill) {
        return arr(skill, "effects").asList().stream().anyMatch(effect -> bool(effect.getAsJsonObject(), "firstPulse", false));
    }
    private static boolean hasFinishOnly(JsonObject skill) {
        return arr(skill, "effects").asList().stream().anyMatch(effect -> bool(effect.getAsJsonObject(), "finishOnly", false));
    }
    private int animationTicks(String id, JsonObject skill) {
        FrameProfile f = FrameProfile.of(skill);
        if (f != null) return Math.max(1, f.totalAnimEngineTicks());
        return EngineClock.legacyTicksToEngine(SkillPresentation.castTiming(skill) ? Math.max(2, SkillPresentation.castRecovery(skill))
                : SkillPresentation.duration(heroId, id, skill));
    }
    private Wire.Region region(Zone zone, int mode, long now) {
        var snapshot = ArenaCatalog.snapshot();
        boolean settledSwing = zone.released && SkillShapeGeometry.followsMeleeWindup(zone.skill, zone.area);
        Vec3 at = mode == Wire.REGION_START && !settledSwing ? zone.origin : zone.center;
        Vec3 dir = mode == Wire.REGION_START ? zone.pathDirection : zone.direction;
        int flags = zone.rank & 7;
        if (!zone.effects.consumedBuff.isEmpty()) flags |= Wire.REGION_CONSUMED;
        if (zone.effects.tideLaunch) flags |= Wire.REGION_EMPOWERED;
        if (zone.projectileEnd != null) flags |= Wire.REGION_PROJECTILE;
        boolean dragged = bool(zone.skill, "_dragged", false);
        if (dragged) flags |= Wire.REGION_DRAGGED;
        if (mode != Wire.REGION_START && zone.returning) flags |= Wire.REGION_RETURNING;
        else if (mode != Wire.REGION_START && zone.reflectionNormal != null) {
            flags |= Wire.REGION_REFLECTED;
            at = zone.reflectionPoint; dir = zone.reflectionNormal;
        } else if (mode != Wire.REGION_START && zone.bounced) {
            // For a straight projectile, the checkpoint is its new position and reflected direction.
            dir = zone.direction;
        }
        double returnSpeed = zone.projectileEnd != null ? num(zone.area, "speed", .7) : num(zone.area, "returnSpeed", zone.returnSpeed);
        float lengthOverride = zone.projectileEnd != null ? (float)zone.origin.distanceTo(zone.projectileEnd)
                : dragged ? (float)num(zone.area, "length", 0) : -1;
        return new Wire.Region(snapshot.revision(), zone.cueActor(owner).getId(), CueIds.hero(snapshot, heroId), CueIds.skill(snapshot, heroId, zone.id),
                zone.serial, now, mode, at.x, at.y, at.z, (float)dir.x, (float)dir.y, (float)dir.z,
                (int)Math.clamp(zone.until - now, 0, 12000 * EngineClock.scale()), zone.lock == null ? -1 : zone.lock.getId(), flags,
                (int)Math.clamp(now - zone.born, 0, Integer.MAX_VALUE), (float)returnSpeed,
                (float)num(zone.skill, "_castScale", 1), lengthOverride);
    }
    private void showRegion(Zone zone, int mode, long now) { ArenaServer.region(owner, region(zone, mode, now)); }
    public void replay(ServerPlayer viewer) {
        long now = ArenaServer.now(owner);
        v9BReplay(viewer,now);
        var combat = ArenaServer.combat(owner);
        if (combat != null && combat.pillager() != null) combat.pillager().replay(viewer, now);
        var snapshot = ArenaCatalog.snapshot();
        int heroIndex = CueIds.hero(snapshot, heroId);
        for (ChargeBegin charge : charging.values()) if (charge.serial>0) {
            JsonObject skill = obj(skills,charge.id);
            int chargeWindupTicks = Math.max(integer(obj(skill,"charge"),"maxTicks",40), integer(obj(skill,"charge"),"holdTicks",0));
            long remaining = Math.max(1, EngineClock.legacyTicksToEngine(Math.clamp(chargeWindupTicks,1,200)) - (now-charge.tick));
            Vec3 dir = owner.getLookAngle();
            if (bool(obj(skill,"charge"),"allowTurn",false)) {
                Vec3 intent = ServerAimIntent.direction(owner);
                if (intent != null && intent.lengthSqr() > 1e-6) dir = intent;
            }
            replayWindup(viewer,charge.id,charge.serial,owner.position(),dir,remaining,rank(charge.id,skill)&7,now);
        }
        if (pending != null && pending.releaseAt > now)
            replayWindup(viewer,pending.id,pending.lease.feedbackSerial,pending.origin,pending.direction,
                    pending.releaseAt-now,cueFlags(pending.rank,pending.lease),now);
        for (Zone zone : zones) {
            StatusCountSync.replayTarget(owner, zone.serial, zone.lock, viewer);
            ArenaServer.sendRegion(viewer, region(zone, Wire.REGION_START, now));
            if (zone.web != null) zone.web.replay(viewer, now);
            if (zone.returning || zone.bounced) ArenaServer.sendRegion(viewer, region(zone, Wire.REGION_REDIRECT, now));
            ArenaServer.sendCue(viewer, new Wire.Cue(snapshot.revision(), zone.cueActor(owner).getId(), heroIndex,
                    CueIds.skill(snapshot, heroId, zone.id), Wire.CUE_FIELD_START, zone.serial, now,
                    zone.center.x, zone.center.y, zone.center.z, (float)zone.direction.x, (float)zone.direction.y,
                    (float)zone.direction.z, (int)Math.clamp(zone.until - now, 0, 12000 * EngineClock.scale()), cueFlags(zone.rank, zone.effects)));
            if (zone.firstContact != Long.MIN_VALUE && zone.until > now) {
                // Re-entering vision restores the original age and current centre, never a fresh blast.
                Vec3 dir = zone.direction.normalize();
                ArenaServer.sendCue(viewer, new Wire.Cue(snapshot.revision(), zone.cueActor(owner).getId(), heroIndex,
                        CueIds.skill(snapshot, heroId, zone.id), Wire.CUE_IMPACT, zone.serial, zone.firstContact,
                        zone.center.x, zone.center.y, zone.center.z, (float)dir.x, (float)dir.y, (float)dir.z,
                        (int)Math.clamp(zone.until - zone.firstContact, 1, 12000),
                        cueFlags(zone.rank, zone.effects) | Wire.CUE_FIELD_CONTACT));
            }
            long remaining = zone.born + EngineClock.legacyTicksToEngine(integer(zone.area, "delay", 0)) - now;
            if (!zone.released && !zone.effects.framedActionSent && remaining > 0)
                replayWindup(viewer, zone.cueActor(owner), zone.id, zone.serial, zone.center, zone.direction, remaining, cueFlags(zone.rank, zone.effects), now);
        }
        if (channel != null && channel.end > now && !channel.lease.framedActionSent) {
            StatusCountSync.replayTarget(owner, channel.serial, channel.target, viewer);
            long due = frameWindup != null && frameWindup.lease == channel.lease ? nextChannelPulse : channel.end;
            if (due > now) replayWindup(viewer, channel.id, channel.serial, channel.origin, channel.direction, due - now, cueFlags(channel.rank, channel.lease), now);
        }
        objects.replay(viewer);
    }
    private void replayWindup(ServerPlayer viewer, String skill, int serial, Vec3 origin, Vec3 direction, long duration, int flags, long now) {
        replayWindup(viewer, owner, skill, serial, origin, direction, duration, flags, now);
    }
    private void replayWindup(ServerPlayer viewer, LivingEntity actor, String skill, int serial, Vec3 origin, Vec3 direction, long duration, int flags, long now) {
        var snapshot = ArenaCatalog.snapshot();
        ArenaServer.sendCue(viewer, new Wire.Cue(snapshot.revision(), actor.getId(), CueIds.hero(snapshot, heroId),
                CueIds.skill(snapshot, heroId, skill), Wire.CUE_WINDUP, serial, now, origin.x, origin.y, origin.z,
                (float)direction.x, (float)direction.y, (float)direction.z, (int)Math.min(12000L * EngineClock.scale(), duration), flags));
    }
    private Vec3 local(Vec3 origin, Vec3 direction, JsonObject point) {
        Vec3 front = direction.multiply(1, 0, 1).normalize(), right = new Vec3(-front.z, 0, front.x);
        return origin.add(right.scale(num(point, "x", 0))).add(0, num(point, "y", 0), 0).add(front.scale(num(point, "z", 0)));
    }
    private boolean advance(Zone z, long now) {
        z.previous = z.moving ? ProjectileRules.sweepOrigin(z.previous, z.center, z.released, z.lastScan, now) : z.center;
        String anchor = str(z.area, "anchor", "fixed"); long age = now - z.born;
        if (age == 0) return true;
        Vec3 next = z.center;
        boolean redirect = false, vertex = false;
        if (z.returning) {
            if (z.restartLeg) {
                z.restartLeg = false; z.hit.clear(); z.selfHit = false;
                if (bool(z.area, "penetrationPerLeg", false)) z.impactScale = 1;
            }
            double speed = EngineClock.perLegacyTickToEngine(num(z.area, "returnSpeed", z.returnSpeed)), remaining = z.center.distanceTo(z.origin);
            if (remaining <= speed) { next = z.origin; z.until = now + 1; }
            else next = z.center.add(z.origin.subtract(z.center).normalize().scale(speed));
        } else if (bool(z.area, "trackOriginToEnd", false)) {
            Vec3 lockedEnd = z.origin.add(z.pathDirection.multiply(1, 0, 1).normalize().scale(num(z.area, "length", 9)));
            next = owner.position().add(0, num(z.area, "originHeight", 0), 0);
            Vec3 toEnd = lockedEnd.subtract(next).multiply(1, 0, 1);
            if (toEnd.lengthSqr() > 1e-4) z.direction = toEnd.normalize();
            z.surface = ArenaCombatLayers.surface(owner);
        } else if (anchor.equals("follow")) {
            next = owner.position().add(0, num(z.area, "originHeight", 0), 0);
            if (!z.fixedFacing) {
                Vec3 intent = (bool(obj(z.skill, "charge"), "allowTurn", false)
                        || bool(obj(z.skill, "channel"), "allowTurn", false)) ? ServerAimIntent.direction(owner) : null;
                if (intent != null && intent.lengthSqr() > 1e-6) {
                    Vec3 flat = intent.multiply(1, 0, 1);
                    z.direction = num(z.area, "originHeight", -1) >= 0 ? intent.normalize()
                            : (flat.lengthSqr() > 1e-6 ? flat.normalize() : ArenaFields.heading(owner, z.area));
                } else {
                    z.direction = ArenaFields.heading(owner, z.area);
                }
            }
            z.surface = ArenaCombatLayers.surface(owner);
        } else if (z.area.has("advance")) {
            next = SkillShapeGeometry.advanceCenter(z.area, z.origin, z.pathDirection, EngineClock.engineTicksToLegacy(age));
            if (!world.hasChunkAt(net.minecraft.core.BlockPos.containing(next))) return false;
            if (z.web != null) z.web.update(next, now);
        } else if (anchor.equals("lock")) {
            next = z.lock.position();
            z.surface = ArenaCombatLayers.surface(z.lock);
        }
        else if (anchor.equals("projectile")) {
            double speed = EngineClock.perLegacyTickToEngine(num(z.area, "speed", .8));
            if (z.projectileEnd == null) next = z.center.add(z.direction.scale(speed));
            else {
                Vec3 remaining = z.projectileEnd.subtract(z.center);
                if (remaining.length() <= speed + 1.0e-9) {
                    next = z.projectileEnd;
                    z.until = Math.min(z.until, now + 1);
                } else next = z.center.add(remaining.normalize().scale(speed));
            }
        }
        else if (anchor.equals("path")) {
            var path = arr(z.area, "path");
            if (path.size() >= 2) {
                double legacyAge = EngineClock.engineTicksToLegacy(age);
                JsonObject a = path.get(0).getAsJsonObject(), b = path.get(path.size() - 1).getAsJsonObject();
                int segment = path.size() - 2;
                for (int i = 1; i < path.size(); i++) if (legacyAge <= num(path.get(i).getAsJsonObject(), "tick", 0)) { a = path.get(i - 1).getAsJsonObject(); b = path.get(i).getAsJsonObject(); segment = i - 1; break; }
                if (segment != z.pathSegment && str(z.area, "hit", "once").equals("per_leg")) {
                    z.hit.clear(); z.selfHit = false;
                    if (bool(z.area, "penetrationPerLeg", false)) z.impactScale = 1;
                }
                z.pathSegment = segment;
                vertex = legacyAge == num(b, "tick", 0);
                double t = Math.clamp((legacyAge - num(a, "tick", 0)) / Math.max(1, num(b, "tick", 0) - num(a, "tick", 0)), 0, 1);
                Vec3 pa = local(z.origin, z.pathDirection, a), pb = local(z.origin, z.pathDirection, b); next = pa.lerp(pb, t);
                if (z.reflectionNormal != null) next = next.subtract(z.reflectionNormal.scale(2 * next.subtract(z.reflectionPoint).dot(z.reflectionNormal))).add(z.reflectionNormal.scale(.06));
            }
        }
        if (z.moving && !owner.level().hasChunkAt(net.minecraft.core.BlockPos.containing(next))) return false;
        if (z.moving && z.projectile.blockByWalls()) {
            double collisionHeight = z.projectileEnd == null && num(z.area, "originHeight", -1) < 0 ? .5 : 0;
            var wall = ArenaFields.clip(owner, z.center.add(0, collisionHeight, 0), next.add(0, collisionHeight, 0));
            if (wall.getType() != HitResult.Type.MISS) {
                String mode = str(z.area, "obstacle", "stop");
                Vec3 surface = wall.getLocation().add(0, -collisionHeight, 0);
                if (mode.equals("return") && !z.returning) {
                    var path = arr(z.area, "path");
                    if (path.size() >= 3) {
                        var tip = path.get(1).getAsJsonObject(); var end = path.get(2).getAsJsonObject();
                        z.returnSpeed = local(z.origin, z.direction, tip).distanceTo(z.origin) / Math.max(1, num(end, "tick", 20) - num(tip, "tick", 10));
                    }
                    z.returning = true;
                    z.restartLeg = true;
                    redirect = true;
                    next = ArenaGeometry.beforeWall(z.center, surface);
                    z.until = now + (long) Math.ceil(next.distanceTo(z.origin) / Math.max(.003, EngineClock.perLegacyTickToEngine(z.returnSpeed))) + 1;
                }
                else if (mode.equals("bounce") && !z.bounced) {
                    var normal = switch (wall.getDirection()) { case UP -> new Vec3(0, 1, 0); case DOWN -> new Vec3(0, -1, 0); case EAST -> new Vec3(1, 0, 0); case WEST -> new Vec3(-1, 0, 0); case NORTH -> new Vec3(0, 0, -1); case SOUTH -> new Vec3(0, 0, 1); };
                    z.direction = z.direction.subtract(normal.scale(2 * z.direction.dot(normal))).normalize(); z.bounced = true; next = surface.add(normal.scale(.06));
                    redirect = true;
                    if (anchor.equals("path")) { z.reflectionPoint = surface; z.reflectionNormal = normal; }
                }
                else {
                    next = ArenaGeometry.beforeWall(z.center, surface);
                    z.until = now + 1;
                    if (z.projectileEnd != null) z.projectileEnd = next;
                }
            }
        }
        // Finish the outgoing sweep before a turn, or before a clipped endpoint expires between pulses.
        z.flushSweep = z.moving && ProjectileRules.endsSegment(redirect, vertex, now, z.until);
        z.center = next;
        if (redirect) showRegion(z, Wire.REGION_REDIRECT, now);
        else if (z.projectileEnd != null && z.until <= now + 1) showRegion(z, Wire.REGION_REFRESH, now);
        return true;
    }
    static JsonObject deferSandRecovery(JsonObject skill, Set<Integer> skipOnImpact) {
        int index = 0;
        for (var row : arr(skill, "effects")) {
            var effect = row.getAsJsonObject();
            if (str(effect, "type", "").equals("buff") && str(effect, "target", "self").equals("self")
                    && str(effect, "key", "").equals("famine_regen_v18")) {
                skipOnImpact.add(index);
                return effect;
            }
            index++;
        }
        return null;
    }
    private boolean passiveSensor(JsonObject skill) {
        // A conditional scan (e.g. detecting footsteps) cannot broadcast the entire sensor
        // on a timer. Only a confirmed recipient gets a visibility-filtered passive cue.
        return str(skill, "trigger", "").equals("area") && usesTarget(obj(skill, "condition"));
    }
    private void fieldContact(Zone z, long now) {
        // Projectile/body scans are flight samples, not explosions. The region itself owns flight.
        // A travelling strike can also have a separately adjudicated terminal sweep.
        if (z.moving || !z.released || z.starting || heroId.equals("wither_skeleton")
                || !z.finishing && z.firstContact != Long.MIN_VALUE || passiveSensor(z.skill)) return;
        boolean live = false;
        for (var row : arr(z.skill, "effects")) {
            JsonObject effect = row.getAsJsonObject();
            if (bool(effect, "firstPulse", false) || bool(effect, "finishOnly", false) != z.finishing
                    || str(effect, "type", "").equals("visual")) continue;
            live = true;
            break;
        }
        if (!live) return;
        if (!z.finishing) z.firstContact = now;
        ArenaServer.cueAs(z.cueActor(owner), owner, z.id, Wire.CUE_IMPACT, z.serial, z.center, z.direction,
                z.finishing ? 1 : (int)Math.clamp(z.until - now, 1, 12000),
                Wire.CUE_FIELD_CONTACT | cueFlags(z.rank, z.effects) | (z.finishing ? Wire.CUE_TERMINAL : 0));
    }
    private void scan(Zone z, long now) {
        // A cast can precede a dash or a moving windup. Only this first verified scan owns contact.
        if (z.lastScan == Long.MIN_VALUE && z.released && !z.starting && heroId.equals("wither_skeleton")
                && (z.id.equals("edge") || z.id.equals("scabbard") || z.id.equals("sentence"))) {
            ArenaServer.cue(owner, z.id, Wire.CUE_IMPACT, z.serial, z.center, z.direction,
                    1, Wire.CUE_FIELD_CONTACT);
        }
        z.lastScan = now;
        // Immediate fields and moving sweeps can complete before the next world tick.
        if (z.audio != null && z.released && !z.starting) z.audio.tick(owner, z.skill, z.center, now);
        if (heroId.equals("wither") && z.id.equals("storm") && now > z.born)
            ArenaServer.cue(owner, z.id, Wire.CUE_CAST, ArenaServer.nextCueSerial(), z.center, z.direction,
                    EngineClock.legacyTicksToEngine(12), cueFlags(z.rank, z.effects) | Wire.CUE_TERMINAL);
        if (z.payout != null) {
            // Lock, visibility, range, silence and the warrant were checked before this pulse.
            // Charge a released bolt even when its target absorbs it with a spell shield.
            double debit = z.payout.release(ArenaServer.resource(owner), OpTraining.freeResource(owner));
            if (debit < 0) { stop(z, 0, now); return; }
            if (debit > 0) ArenaServer.resource(owner, -debit);
            fieldContact(z, now);
            apply(z.id, z.skill, z.lock, z.rank, false, true, z.center, z, now);
            if (z.payout.finished()) stop(z, 0, now);
            return;
        }
        fieldContact(z, now);
        FrostVenomRework.scan(owner, z.id, z.serial, z.center, z.area, now, z.born);
        if (z.fixedFacing) withFacing(z.direction,() -> { scanShape(z,now); return true; });
        else scanShape(z,now);
    }
    private void scanShape(Zone z, long now) {
        z.effects.returning = z.returning && !z.restartLeg || str(z.area,"anchor","").equals("path")
                && z.center.distanceToSqr(z.origin)+1e-6 < z.previous.distanceToSqr(z.origin);
        boolean repeat = str(z.area, "hit", "once").equals("repeat"), aura = z.area.has("aura");
        if (aura) z.seenMembers.clear();
        if (repeat && !aura) { z.hit.clear(); z.selfHit = false; }
        boolean moving = z.moving;
        var targets = moving && str(z.area, "shape", "sphere").equals("sphere")
                ? z.projectile.sweep(owner, z.previous, z.center, num(z.area, "radius", .5), z.surface, bool(z.area, "crossLayers", false)).stream()
                        .filter(t -> !"permafrost_chain".equals(z.id) || t instanceof ServerPlayer || t instanceof TrainingDummy)
                        .limit(Math.clamp(integer(z.area, "maxTargets", 64), 1, 64)).toList()
                : ArenaFields.targets(owner, z.area, z.center, z.previous, z.direction, z.surface, target ->
                        (!"permafrost_chain".equals(z.id) || target instanceof ServerPlayer || target instanceof TrainingDummy) && (moving
                        ? z.projectile.blocksBody(owner, target)
                        : (z.web == null || z.web.contains(target)) && arr(z.skill, "effects").asList().stream().anyMatch(item -> {
                            String selection = str(item.getAsJsonObject(), "target", "self");
                            return selection.equals("self") ? target == owner : ArenaFields.recipient(owner, target, selection);
                        })));
        if (heroId.equals("elder_guardian") && z.id.equals("warding_tide") && z.tideWard == null) {
            // Snapshot once, before applying any cleanse or shield. Minions and summons may
            // receive a white shield, but cannot take the allied hero's control immunity.
            z.tideWard = new ElderTideWard();
            Vec3 source = z.center.add(0, .15, 0);
            for (var ally : targets) {
                if (ally instanceof ServerPlayer && ArenaFields.recipient(owner, ally, "ally")
                        && ArenaFields.sight(owner, source, ArenaGeometry.actorCenter(owner, ally))) {
                    z.tideWard.consider(ally.getId(), ally.getHealth(), ally.getMaxHealth());
                }
            }
        }
        boolean selfEligible = matches(obj(z.skill, "condition"), null, now);
        boolean hitEnemy = false;
        for (var target : targets) {
            if (!valid()) return;
            if (bool(z.area, "lockedTargetOnly", false) && target != z.lock) continue;
            if (moving) {
                if (!repeat && z.hit.contains(target.getUUID())) continue;
                var contact = z.projectile.contact(owner, target);
                if (contact == ProjectileRules.BodyContact.PASS) continue;
                if (contact == ProjectileRules.BodyContact.BLOCK) { stop(z, 0, now); return; }
            }
            if (moving && bool(z.area, "penetrationPerLeg", false) && !z.hit.isEmpty()
                    && z.projectile.stopsAfter(z.hit.size() - 1)) continue;
            if (!matchesSkill(z.skill, target, now)) continue;
            Vec3 sightOrigin = z.center.add(0, .15, 0);
            if (moving && ArenaGeometry.usePlanar(owner)) {
                sightOrigin = ArenaGeometry.contact(owner, target, z.previous, z.center, num(z.area, "radius", .5));
                double safeY = Math.max(sightOrigin.y, z.surface + .85);
                if (safeY > sightOrigin.y) sightOrigin = new Vec3(sightOrigin.x, safeY, sightOrigin.z);
            }
            // Connected support tiles have already resolved this ground effect's terrain contact.
            if (z.web == null && !str(z.area, "occlusion", "sight").equals("ignore")
                    && !ArenaFields.sight(owner, sightOrigin, ArenaGeometry.actorCenter(owner, target))) continue;
            boolean targeted = aura || (!z.hit.contains(target.getUUID()) && (z.sharedHit == null || !z.sharedHit.contains(target.getUUID())));
            if (targeted) {
                if (moving && ArenaFields.recipient(owner, target, "enemy") && ArenaStatuses.interceptProjectile(owner,target,z.previous)) { stop(z, 0, now); return; }
                z.skill.addProperty("_impactScale", z.impactScale);
                int previousHits = z.hit.size();
                if (heroId.equals("spider") && z.id.equals("spool") && target != owner) {
                    cueTarget(z.serial, target);
                    ArenaServer.cue(owner, z.id, Wire.CUE_IMPACT, z.serial, target.position(),
                            owner.position().subtract(target.position()), EngineClock.legacyTicksToEngine(10), cueFlags(z.rank, z.effects));
                }
                apply(z.id, z.skill, target, z.rank, !z.selfHit, true, z.center, z, now);
                if (target != owner && ArenaFields.recipient(owner, target, "enemy")) {
                    hitEnemy = true;
                }
                if (bool(z.area,"consumeOnHit",false) && target != owner) {
                    if (z.skill.has("travel") && ServerMotion.active(owner)) ServerMotion.cancel(owner);
                    stop(z,0,now); return;
                }
                if (!aura) {
                    z.hit.add(target.getUUID());
                    if (z.sharedHit != null) z.sharedHit.add(target.getUUID());
                    z.selfHit = true;
                }
                if (moving && z.projectile.stopsAfter(previousHits) && !bool(z.area, "penetrationPerLeg", false)) { stop(z, 0, now); return; }
                if (moving) z.impactScale *= z.projectile.falloff();
            }
            selfEligible = true;
        }
        if (!z.selfHit && selfEligible) { apply(z.id, z.skill, null, z.rank, true, false, z.center, z, now); z.selfHit = !aura; }
        if (hitEnemy && z.skill.has("travel") && bool(obj(z.skill, "travel"), "stopOnEnemy", false)) {
            if (ServerMotion.active(owner)) ServerMotion.cancel(owner);
            ArenaServer.cue(owner, z.id, Wire.CUE_CAST, z.serial, owner.position(), z.direction,
                    EngineClock.legacyTicksToEngine(8), cueFlags(z.rank, z.effects) | Wire.CUE_TERMINAL);
            stop(z, 0, now);
            return;
        }
        String linkedPassive = str(z.skill, "linkedPassive", "");
        if (!linkedPassive.isEmpty() && !z.linkedResolved && selfEligible && !ArenaStatuses.has(owner, "break_passive")) {
            z.linkedResolved = true;
            JsonObject linked = obj(skills, linkedPassive).deepCopy();
            double areaScale = num(z.skill, "linkedAreaScale", 1);
            if (Math.abs(areaScale - 1) > 1e-4) {
                linked.addProperty("_castScale", areaScale);
                linked.add("area", SkillShapeGeometry.resolveArea(linked, areaScale));
            }
            if (activate(linkedPassive, linked, null, now, z.center, z.direction)
                    && heroId.equals("magma_cube") && linkedPassive.equals("hearth"))
                CombatSounds.heroAt(owner, "passive_proc", z.center);
        }
        if (aura) for (String key : List.copyOf(z.members.keySet())) if (!z.seenMembers.contains(key)) {
            ArenaStatuses.releaseLease(z.members.remove(key), key.substring(key.indexOf('/') + 1), integer(obj(z.area, "aura"), "linger", 0), now);
        }
    }
    private boolean usesTarget(JsonObject condition) {
        String type = str(condition, "type", "always");
        if (Set.of("all", "any", "not").contains(type)) return arr(condition, "children").asList().stream().anyMatch(c -> usesTarget(c.getAsJsonObject()));
        return type.equals("looking_at") || !Set.of("always", "chance").contains(type) && str(condition, "subject", "self").equals("target");
    }
    private boolean matchesSkill(JsonObject skill, LivingEntity other, long now) {
        var condition = obj(skill, "condition");
        if (usesTarget(condition)) {
            boolean nonSelf = false, eligible = false;
            for (var row : arr(skill, "effects")) {
                String selection = str(row.getAsJsonObject(), "target", "self");
                if (selection.equals("self")) continue;
                nonSelf = true; eligible |= ArenaFields.recipient(owner, other, selection);
            }
            if (nonSelf && !eligible) return false;
        }
        return matches(condition, other, now);
    }
    boolean matches(JsonObject c, LivingEntity other, long now) {
        return matches(c, other, now, null);
    }
    private boolean matches(JsonObject c, LivingEntity other, long now, CastLease cast) {
        String type = str(c, "type", "always"), subject = str(c, "subject", "self"), key = str(c, "key", "");
        LivingEntity target = subject.equals("target") ? other : owner; double value = num(c, "value", 1);
        return switch (type) {
            case "always" -> true;
            case "all" -> arr(c, "children").asList().stream().allMatch(child -> matches(child.getAsJsonObject(), other, now, cast));
            case "any" -> arr(c, "children").asList().stream().anyMatch(child -> matches(child.getAsJsonObject(), other, now, cast));
            case "not" -> arr(c, "children").size() == 1 && !matches(arr(c, "children").get(0).getAsJsonObject(), other, now, cast);
            case "buff" -> target != null && ArenaStatuses.stacks(target, key) >= value;
            case "owned_buff" -> target != null && ArenaStatuses.hasFrom(target,key,owner);
            case "returning" -> cast != null && cast.returning;
            case "chasing_mark" -> chasingMark(key,value,num(c,"angle",60));
            // A brick thrown at the very end of its hold window retains its bonus through flight.
            case "effect" -> target != null && ArenaStatuses.recent(target, key, value,
                    cast != null && key.equals("v5_wall_enderman_borrow") ? cast.started : now);
            case "surface_tag" -> target != null && ArenaFields.onSurface(target, key);
            case "own_area" -> target == owner && inOwnArea(key, now);
            case "wall_nearby" -> target != null && ArenaFields.nearTaggedWall(target, key) && ArenaStatuses.canDash(target);
            case "solid_wall_nearby" -> target != null && ArenaFields.nearSolidWall(target, value);
            case "climbable_wall" -> target == owner && roleE.canStartClimb();
            case "health_below" -> target != null && target.getHealth() < target.getMaxHealth() * value;
            case "resource_at_least" -> target instanceof ServerPlayer p && ArenaServer.resource(p) >= value;
            case "cast_resource_at_least" -> cast != null && cast.resourceBeforeCost >= value;
            case "cast_strength_at_least" -> cast != null && cast.strength + 1e-8 >= value;
            case "cast_time_at_least" -> cast != null && SkillContactRules.timeReached(cast.started, cast.chargeReleased, now, value);
            case "consumed_buff" -> cast != null && !key.isEmpty() && cast.consumedBuff.equals(key);
            case "level_at_least" -> target instanceof ServerPlayer p && ArenaServer.level(p) >= value;
            case "distance_at_least" -> other != null && ArenaGeometry.centerDistanceSqr(owner, other) >= value * value;
            case "distance_at_most" -> other != null && ArenaGeometry.centerDistanceSqr(owner, other) <= value * value;
            case "sprinting" -> target != null && target.isSprinting();
            case "moving" -> target != null
                    && (target == owner && walkedThisTick || target.getDeltaMovement().horizontalDistanceSqr() > .0004 / (EngineClock.scale() * EngineClock.scale())
                        || target instanceof TrainingDummy dummy && dummy.recentlyMoved(now)
                        || heroId.equals("warden") && target instanceof ServerPlayer p && recentStep(p, now));
            case "chance" -> ThreadLocalRandom.current().nextDouble() < value;
            case "looking_at" -> SkillContactRules.lookingAt(owner, target, target == owner ? other : owner, c);
            default -> false;
        };
    }
    // Player position packets arrive less frequently than the combat clock and rarely set velocity.
    private static boolean recentStep(ServerPlayer player, long now) {
        var combat = ArenaServer.combat(player);
        if (combat == null) return false;
        long step = combat.skills().lastAudibleStep;
        return step >= 0 && now >= step && now - step <= EngineClock.legacyTicksToEngine(2);
    }
    private boolean chasingMark(String key, double range, double angle) {
        if (key.isEmpty() || !walkedThisTick) return false;
        double reach = Math.clamp(range,0,32), cone = Math.cos(Math.toRadians(Math.clamp(angle,0,180)));
        Vec3 travel = walkedDirection.normalize();
        return owner.level().getEntitiesOfClass(LivingEntity.class,ArenaGeometry.searchBox(owner,owner.position(),owner.position(),reach),
                target -> ArenaFields.recipient(owner,target,"enemy") && ArenaStatuses.hasFrom(target,key,owner)
                        && ArenaGeometry.centerInRange(owner,target,reach,false)
                        && (!target.isInvisibleTo(owner) || PillagerRuntime.revealed(owner,target)) && CombatVision.entity(owner,target)
                        && travel.dot(target.position().subtract(owner.position()).multiply(1,0,1).normalize()) >= cone
                        && ArenaFields.sight(owner,owner.getEyePosition(),lockSightPoint(target))).stream().findAny().isPresent();
    }
    private double passiveValue(String key, int rank, double fallback) {
        return SkillValues.passiveValue(hero, key, rank, fallback);
    }
    static double zombieFrenzyHeal(double missingHealth, double maxHealth, double healPerStep) {
        if (maxHealth <= 0 || missingHealth <= 0) return 0;
        return Math.floor(missingHealth * 10 / maxHealth) * healPerStep;
    }
    static double capMonsterScaling(JsonObject effect, boolean hero, double scaled) {
        if (hero || !effect.has("monsterPercentCap")) return scaled;
        return Math.min(scaled, Math.max(0, num(effect, "monsterPercentCap", scaled)));
    }

    private double magnitude(String id, JsonObject effect, int rank, LivingEntity target) {
        if (heroId.equals("warden") && id.equals("pursue") && target != null && str(effect, "type", "").equals("pull"))
            return WardenEcho.pullPower(owner, target, SkillValues.baseMagnitude(hero, heroId, id, effect, rank));
        if (heroId.equals("cave_spider") && str(effect, "type", "").equals("buff") && str(effect, "key", "").equals("poison")) {
            // Q/E only update this caster's poison. Keep the passive's level and AP scaling.
            JsonObject passive = obj(skills, "poison");
            return V9RoleCRuntime.poisonPower(passive, rank("poison", passive), ArenaServer.stat(owner, "ability_power"));
        }
        if (heroId.equals("wither") && str(effect, "key", "").equals("wither"))
            return WitherSoulRules.damagePerTick(hero, effect, rank("armor", obj(skills, "armor")), ArenaServer.stat(owner, "ability_power"));
        var scaling = obj(effect, "scaling");
        double missingHealth = Math.max(0, owner.getMaxHealth() - owner.getHealth());
        double dynamic = num(scaling, "ownerMaxHealth", 0) * owner.getMaxHealth()
                + num(scaling, "ownerMissingHealth", 0) * missingHealth
                + num(scaling, "resource", 0) * ArenaServer.resource(owner)
                + num(scaling, "attackSpeed", 0) * ArenaServer.stat(owner, "attack_speed");
        if (target != null) dynamic += capMonsterScaling(effect, target instanceof ServerPlayer,
                num(scaling, "targetMaxHealth", 0) * target.getMaxHealth()
                + num(scaling, "targetMissingHealth", 0) * Math.max(0, target.getMaxHealth() - target.getHealth()));
        double base = SkillValues.baseMagnitude(hero, heroId, id, effect, rank);
        if (heroId.equals("zombie") && id.equals("frenzy") && bool(effect, "perMissingHealthTenth", false))
            return zombieFrenzyHeal(missingHealth, owner.getMaxHealth(), base + dynamic);
        if (bool(effect, "perMissingHealthTenth", false)) base *= Math.floor(missingHealth * 10 / owner.getMaxHealth());
        return base + dynamic
                + num(effect, "adRatio", 0) * ArenaServer.stat(owner, "attack_damage")
                + num(effect, "apRatio", 0) * ArenaServer.stat(owner, "ability_power");
    }
    private void apply(String id, JsonObject skill, LivingEntity other, int rank, boolean self, boolean targeted, Vec3 center, Zone aura, long now) {
        apply(id, skill, other, rank, self, targeted, center, aura, aura.effects, now);
    }
    private void apply(String id, JsonObject skill, LivingEntity other, int rank, boolean self, boolean targeted,
                       Vec3 center, Zone aura, CastLease cast, long now) {
        try (var feedback = ArenaHitFeedback.scope(owner, id, cast.feedbackSerial)) {
            applyScoped(id, skill, other, rank, self, targeted, center, aura, cast, now);
        }
    }
    private void applyScoped(String id, JsonObject skill, LivingEntity other, int rank, boolean self, boolean targeted,
                       Vec3 center, Zone aura, CastLease cast, long now) {
        try (var contactOrigin = DamageOrigin.at(owner, aura != null
                && (bool(skill,"_ricochetSegment",false) || Set.of("projectile", "path").contains(str(aura.area, "anchor", "fixed")))
                ? aura.previous : owner.position())) {
        boolean passive = !MANUAL.contains(str(skill, "trigger", "cast")); int index = 0;
        // The terminal fan can still fear a carried enemy, but the charge has already hit it.
        boolean paidOnRoute = EffectTarget.routeHit(heroId, id, aura != null && aura.finishing,
                cast.roleHits, other == null ? null : other.getUUID());
        boolean damageHit = paidOnRoute;
        // A kill clears marks synchronously, including when the match keeps a spectator at 1 HP.
        // Snapshot each reward separately for this contact, never across targets or pulses.
        JsonArray effects = arr(skill, "effects");
        BitSet earned = null;
        if (other != null && other != owner && targeted) {
            BitSet rewards = cast.impactRewards(effects);
            if (!rewards.isEmpty()) {
                earned = (BitSet) rewards.clone();
                for (int i = earned.nextSetBit(0); i >= 0; i = earned.nextSetBit(i + 1))
                    if (!matches(obj(effects.get(i).getAsJsonObject(), "condition"), other, now, cast)) earned.clear(i);
            }
        }
        boolean leased = aura != null && aura.area.has("aura");
        boolean showBenefit = passive && self && benefitPassive(id) && passiveCueUntil.getOrDefault(id,0L) <= now;
        boolean visibleBenefit = false;
        // Areas, damage, ally pulses, and legacy hero-specific cues have their own authoritative routes.
        boolean procCandidate = passive && (aura == null && !skill.has("area") || passiveSensor(skill))
                && !cast.passiveImpactSent
                && !heroId.equals("wither_skeleton") && !id.equals("passive") && !benefitPassive(id)
                && !PassiveVisuals.statusOwnsProc(heroId, id)
                && (id.equals(str(hero, "passiveId", "")) || PassiveVisuals.auxiliary(heroId, id));
        boolean periodicProc = procCandidate && str(skill, "trigger", "").equals("pulse");
        LivingEntity procRecipient = null;
        LivingEntity passiveContact = null;
        boolean blocked = other != null && cast.blockedSpells.contains(other.getUUID());
        boolean spellChecked = blocked || paidOnRoute;
        double shieldedMultiplier = num(skill, "shieldedDamageMultiplier", 1);
        AllyPulse allyPulse = null;
        if (other == null || shieldedMultiplier == 1 || ArenaStatuses.shieldAmount(other) <= 0) shieldedMultiplier = 1;
        for (var item : effects) {
            if (!valid() || effectsInChain >= 2048) return;
            var effect = item.getAsJsonObject(); String selection = str(effect, "target", "self"), type = str(effect, "type", ""); boolean isSelf = selection.equals("self");
            int effectIndex = index++;
            if (bool(effect, "requireHeroHit", false) && !EngineV2Mechanics.heroTarget(other)) continue;
            if (aura != null && FrostVenomRework.skipPulse(id, effect, now, aura.born, aura.area)) continue;
            if (cast.launchEffects.contains(effectIndex)) continue;
            boolean shieldIgnoringExecute = type.equals("execute") && bool(effect,"ignoreShield",true) && other != null
                    && other.getHealth()<other.getMaxHealth()*num(effect,"threshold",.15);
            if (bool(effect, "firstPulse", false) != (aura != null && aura.starting)) continue;
            if (bool(effect, "finishOnly", false) != (aura != null && aura.finishing)) continue;
            if (paidOnRoute && type.equals("damage")) continue;
            if (type.equals("execute") && EffectTarget.markedExecute(effect)
                    && (earned == null || !earned.get(effectIndex))) continue;
            if (isSelf ? !EffectTarget.eligible(effect, self, damageHit) : !targeted || other == null) continue;
            if (!isSelf && blocked && !shieldIgnoringExecute) continue;
            if (!isSelf && bool(effect, "requireHit", false) && !damageHit) continue;
            if (leased && isSelf && (other != owner || !ArenaFields.inside(owner, aura.area, center, center, aura.direction, owner, aura.surface))) continue;
            boolean lethalRefund = type.equals("cooldown") && damageHit && bool(effect, "requireHit", false)
                    && str(effect, "recipient", "target").equals("self");
            boolean lethalMarkReward = damageHit && earned != null && earned.get(effectIndex)
                    && (!other.isAlive() || other instanceof ServerPlayer p && MatchParticipant.waiting(p));
            if ((!ArenaFields.recipient(owner, other, selection) && !lethalRefund)
                    || !lethalMarkReward && !matches(obj(effect, "condition"), other, now, cast)) continue;
            LivingEntity target = isSelf ? owner : other;
            if (target == null || !target.isAlive() && !lethalRefund) continue;
            if (aura != null && aura.tideWard != null && selection.equals("ally") && type.equals("shield")
                    && !aura.tideWard.accepts(target.getId(), str(effect, "shieldType", "universal"))) continue;
            EffectTarget once = bool(effect, "oncePerCast", false)
                    ? EffectTarget.once(effect, effectIndex, owner.getUUID(), target.getUUID()) : null;
            String lease = !leased ? "" : aura.lease + "/" + effectIndex;
            if (once != null && cast.completed.contains(once)) {
                if (leased && type.equals("buff")) {
                    String membership = target.getUUID() + "/" + lease;
                    if (aura.members.containsKey(membership)) aura.seenMembers.add(membership);
                }
                continue;
            }
            if (once != null && cast.completed.size() >= 4096) continue;
            double amount = magnitude(id, effect, rank, target); if (!Double.isFinite(amount)) continue;
            if (!isSelf && !passive && !spellChecked && !type.equals("visual") && !shieldIgnoringExecute) {
                spellChecked = true;
                if (ArenaStatuses.blockSpell(owner, target)) {
                    blocked = true;
                    if (cast.blockedSpells.size() < 256) cast.blockedSpells.add(target.getUUID());
                    continue;
                }
            }
            boolean damageEffect = Set.of("damage", "blink_strike", "chain_damage", "execute",
                    "corpse_infect", "soul_tether_duel", "skewer_toss", "sky_abduct", "parasite_attach").contains(type);
            if ((damageEffect || type.equals("shield")) && !bool(effect, "chainSecondaryOnly", false))
                amount *= (damageEffect && !bool(obj(skill,"charge"),"scaleDamage",true) ? 1 : num(skill, "_castScale", 1)) * num(skill, "_impactScale", 1);
            if (damageEffect) amount *= roleE.damageMultiplier(id,now);
            if (damageEffect && !passive && !isSelf && hero.has("resourceSpellBoost") && !ArenaStatuses.has(owner, "break_passive")) {
                var boost = obj(hero, "resourceSpellBoost");
                double resource = ArenaServer.resource(owner);
                if (resource >= num(boost, "minimum", 0) && resource < num(boost, "maximum", 0))
                    amount *= num(boost, "multiplier", 1);
            }
            if (!isSelf && type.equals("damage")) {
                amount *= shieldedMultiplier;
                double centerBonus = num(effect, "centerDamageBonus", 0);
                if (centerBonus > 0 && aura != null) {
                    double radius = Math.max(0.1, num(aura.area, "radius", 2.5));
                    double dist = ArenaGeometry.usePlanar(owner)
                            ? Math.sqrt(target.position().subtract(center).horizontalDistanceSqr())
                            : target.getBoundingBox().getCenter().distanceTo(center);
                    double proximity = 1.0 - Math.clamp(dist / radius, 0.0, 1.0);
                    amount *= 1.0 + centerBonus * proximity;
                }
            }
            effectsInChain++;
            boolean done;
            int priorStacks = (showBenefit && isSelf || periodicProc) && type.equals("buff")
                    ? ArenaStatuses.stacks(target, str(effect, "key", "")) : -1;
            if (type.equals("sky_abduct")) {
                try (var feedback = ArenaHitFeedback.impact(owner, target, id)) {
                    var result = V19SignatureMechanics.abduct(owner, id, effect, target, amount,
                            aura != null ? aura.direction : owner.getLookAngle());
                    done = result.hit();
                    if (result.dragged() && !cast.abductRefunded) {
                        cast.abductRefunded = true;
                        reduceCooldown(id, 0, .30, now);
                    }
                }
            } else if (type.equals("skewer_toss")) {
                if (cast.skewered) continue;
                done = effect(id, effect, target, amount, rank, center, passive, now);
                cast.skewered = done;
            } else if (isSelf && skill.has("motionEffect") && (type.equals("dash") || type.equals("blink"))) {
                done = startMotionEffect(id, skill, rank, cast, type, amount, now);
            } else if (isSelf && type.equals("blink") && cast.blinkEnd != null) {
                done = commitBlink(str(effect, "key", "forward"), cast.blinkEnd, integer(effect, "duration", 0), now);
            } else if (isSelf && effect.has("allyRadius") && CatalogValidator.NEARBY_ALLY_EFFECTS.contains(type)) {
                boolean useCenter = bool(effect, "useCenter", false);
                Vec3 source = useCenter ? center : owner.position();
                double surface = useCenter ? aura == null ? ArenaCombatLayers.floor(owner, source) : aura.surface : ArenaCombatLayers.surface(owner);
                double radius = num(effect, "allyRadius", 0);
                boolean nearest = str(effect, "allyOrder", "").equals("nearest");
                if (allyPulse == null || !allyPulse.reusable(source, radius, nearest))
                    allyPulse = new AllyPulse(owner, AllyPulse.scope(heroId, id), source, radius, surface,
                            bool(obj(skill, "area"), "crossLayers", false), nearest);
                done = applyNearbyAllies(id, effect, source, allyPulse, rank, passive, cast, now);
            } else if (leased && type.equals("buff") && !(heroId.equals("panda") && id.equals("grove")
                    && isSelf && "panda_tai_chi_v6".equals(str(effect, "key", "")))) {
                // Grove earns normal, spendable Tai Chi stacks. Only its slow and life steal
                // use area leases, which replace previous pulses and expire on leaving.
                double scale = auraScale(aura, target, rank);
                done = ArenaStatuses.apply(owner, target, str(effect, "key", ""), amount * scale, Math.max(integer(effect, "duration", 0), integer(aura.area, "every", 4) + integer(obj(aura.area, "aura"), "linger", 0) + 2), integer(effect, "stacks", 1), lease, scale, passive, now);
                if (done) {
                    String membership = target.getUUID() + "/" + lease;
                    aura.members.put(membership, target); aura.seenMembers.add(membership);
                }
            } else if ("chain_damage".equals(type) && heroId.equals("drowned")) {
                try (var feedback = ArenaHitFeedback.impact(owner, target, id)) {
                    done = chainDamage(target, amount, str(effect, "key", ""), id, effect, now, cast.chained);
                }
            } else done = effect(id, effect, target, amount, rank, center, passive, now,
                    other != null && (damageHit && bool(effect, "requireHit", false)
                            || Set.of("attack", "offensive_hit", "support_hit", "basic_hit_or_blink", "hurt", "shield_absorbed", "kill")
                            .contains(str(skill, "trigger", ""))) ? other : target);
            if (done && type.equals("pull") && heroId.equals("zombified_piglin") && id.equals("drag")) {
                EngineV2VisualEvents.beam(owner,"feud_drag",owner.getBoundingBox().getCenter(),
                        target.getBoundingBox().getCenter(),integer(effect,"duration",12));
                // The normal hit also applies a mark. Only a successful grab should tighten the chain.
                ArenaServer.cue(owner, id, Wire.CUE_IMPACT, cast.feedbackSerial, target.position().add(0, .1, 0),
                        owner.position().subtract(target.position()), EngineClock.legacyTicksToEngine(integer(effect, "duration", 12)),
                        cueFlags(rank, cast) | Wire.CUE_EMPOWERED);
            }
            // An immune first contact spends the attempt too. Later pulses must not
            // suppress the same victim after immunity wears off.
            if (once != null && (done || heroId.equals("iron_golem") && id.equals("watch")
                    && str(effect, "key", "").equals("suppression"))) cast.completed.add(once);
            if (done && showBenefit && isSelf) {
                if (priorStacks >= 0) visibleBenefit |= ArenaStatuses.stacks(owner,str(effect,"key","")) > priorStacks;
                else visibleBenefit |= type.equals("heal") || type.equals("cooldown") || type.equals("resource") && amount > 0;
            }
            // Ally effects resolve their actual recipients in applyNearbyAllies. The
            // placeholder here would duplicate rescue cues or obscure a hostile hit.
            if (done && passive && id.equals("passive") && passiveContact == null && !effect.has("allyRadius"))
                passiveContact = target;
            if (done && procCandidate && !effect.has("allyRadius") && !damageEffect
                    && (procRecipient == null || procRecipient == owner)) {
                // A periodic refresh of the same stack is not a new proc. In particular, white heat
                // refreshes every five legacy ticks and should only flare when the buff first appears.
                boolean visible = periodicProc
                        ? priorStacks >= 0 && ArenaStatuses.stacks(target, str(effect, "key", "")) > priorStacks
                        : !type.equals("visual") && (!type.equals("resource") || amount > 0);
                if (visible) procRecipient = target;
            }
            if (done && damageEffect) {
                v9BDamageSucceeded(aura,target,now);
                // Only the conditional strike can trigger this impact. The base bite and
                // drain application follow it and must not advertise a second ambush.
                if (heroId.equals("silverfish") && id.equals("gnaw") && effect.has("condition"))
                    ArenaServer.cue(owner, id, Wire.CUE_IMPACT, ArenaServer.nextCueSerial(),
                            target.getBoundingBox().getCenter(), Vec3.ZERO, EngineClock.legacyTicksToEngine(10),
                            cueFlags(rank, cast) | Wire.CUE_EMPOWERED);
                // Magma Cube Q (splash): on hitting an enemy, trigger a matching secondary shockwave centered on that enemy!
                if (!passive && target != owner && bool(skill, "echoOnHit", false) && !bool(skill, "_echoSecondary", false)) {
                    spawnHitEcho(id, skill, target, rank, aura != null ? aura.direction : owner.getLookAngle(), cast, now);
                }
                if (!passive && target != owner && cast.roleHits.size()<256 && cast.roleHits.add(target.getUUID())) {
                    if (heroId.equals("ravager") && id.equals("watch"))
                        roleE.onRavagerWatchHit(cast.feedbackSerial, target, now);
                    else roleE.onSkillHit(id,target,now);
                }
                // Skeleton Horse Rider 4 (sentence): carry hit enemies forward along the charge until the terminal fan slash!
                if (!passive && aura != null && !aura.finishing && aura.id.equals("sentence")
                        && str(hero, "id", "").equals("skeleton_horse_rider")
                        && target != owner && ArenaStatuses.canDisplace(target) && !aura.carried.contains(target)) {
                    aura.carried.add(target);
                }
                damageHit = true;
                if (earlyOffensiveHit && !passive && other != null && other != owner && !cast.offensiveReaction)
                    cast.offensiveReaction = offensiveHit(other, now);
            }
            if (done && !passive && !isSelf && ((damageEffect && selection.equals("enemy"))
                    || type.equals("heal") && selection.equals("ally") && other instanceof ServerPlayer))
                supportHit(other, cast, now);
            if (done && !str(effect, "tag", "").isEmpty() && target.isAlive()) ArenaStatuses.tag(target, str(effect, "tag", ""), now);
        }
        // Direct damage already sent the impact with confirmed hit feedback. Other
        // procs (including shield, heal and debuff) share one cue per activation.
        if (passiveContact != null && !cast.passiveImpactSent) {
            cast.passiveImpactSent = true;
            if (!damageHit && !passiveVisuals.alreadySent(id, passiveContact.getId(), now))
                ArenaServer.cue(owner, id, Wire.CUE_IMPACT, ArenaServer.nextCueSerial(),
                        passiveContact.getBoundingBox().getCenter(), owner.getLookAngle(),
                        EngineClock.legacyTicksToEngine(8), cueFlags(rank, cast));
        }
        if (procRecipient != null && !damageHit && !cast.passiveImpactSent) {
            cast.passiveImpactSent = true;
            passiveFx(id, procRecipient, cueFlags(rank, cast), now, false);
        }
        if (visibleBenefit && !passiveVisuals.alreadySent(id, owner.getId(), now)) {
            passiveCueUntil.put(id, now + EngineClock.legacyTicksToEngine(4));
            ArenaServer.cue(owner,id,Wire.CUE_IMPACT,cast.feedbackSerial,owner.position(),Vec3.ZERO,EngineClock.legacyTicksToEngine(4),cueFlags(rank,cast));
        }
        if (damageHit && skill.has("travel")) mountedImpact(other, now);
        if (!earlyOffensiveHit && !passive && damageHit && other != null && other != owner && !cast.offensiveReaction)
            cast.offensiveReaction = offensiveHit(other, now);
        }
    }
    private void supportHit(LivingEntity target, CastLease cast, long now) {
        if (hasSupportReaction && !cast.supportReaction && (!(target instanceof ServerPlayer player) || ArenaServer.active(player)))
            cast.supportReaction = trigger("support_hit", target, now);
    }

    private boolean applyNearbyAllies(String id, JsonObject effect, Vec3 center, AllyPulse pulse,
                                     int rank, boolean passive, CastLease cast, long now) {
        int count = AllyPulse.limit(pulse.scope, integer(effect, "allyCount", 64));
        boolean applied = false;
        if (pulse.solo && effect.has("soloShieldScale")) {
            double value = magnitude(id, effect, rank, owner) * num(effect, "soloShieldScale", 0);
            if (!effect(id, effect, owner, value, rank, center, passive, now)) return false;
            rescueShieldCue(id, owner);
            return true;
        }
        for (int index = 0; index < Math.min(count, pulse.ordered.size()); index++) {
            var selected = pulse.ordered.get(index);
            ServerPlayer ally = selected.target();
            if (!ally.isAlive() || MatchParticipant.waiting(ally)) continue;
            if (!effect(id, effect, ally, magnitude(id, effect, rank, ally), rank, center, passive, now)) continue;
            if (effect.has("soloShieldScale") || heroId.equals("drowned") && id.equals("shore")
                    && str(effect, "shieldType", "").equals("black")) rescueShieldCue(id, ally);
            if (beeSting(id) && str(effect,"type","").equals("shield"))
                ArenaServer.fxOn(owner, ally, "bee_sting_ward", owner.position(), Vec3.ZERO, EngineClock.legacyTicksToEngine(60));
            if (heroId.equals("silverfish") && id.equals("sidetrack") && str(effect,"type","").equals("shield"))
                ArenaServer.cueAs(ally, owner, id, Wire.CUE_IMPACT, ArenaServer.nextCueSerial(), ally.position(),
                        Vec3.ZERO, EngineClock.legacyTicksToEngine(12), Wire.CUE_EMPOWERED);
            applied = true;
            if (!passive && str(effect, "type", "").equals("heal")) supportHit(ally, cast, now);
        }
        return applied;
    }
    private void rescueShieldCue(String id, ServerPlayer actor) {
        ArenaServer.cueAs(actor, owner, id, Wire.CUE_IMPACT, ArenaServer.nextCueSerial(), actor.position(),
                Vec3.ZERO, EngineClock.legacyTicksToEngine(12), Wire.CUE_TERMINAL | (actor == owner ? 0 : Wire.CUE_EMPOWERED));
    }
    private boolean effect(String id, JsonObject e, LivingEntity target, double amount, int rank, Vec3 center, boolean passive, long now) {
        return effect(id, e, target, amount, rank, center, passive, now, target);
    }
    private boolean effect(String id, JsonObject e, LivingEntity target, double amount, int rank, Vec3 center, boolean passive,
                           long now, LivingEntity origin) {
        try (var feedback = ArenaHitFeedback.impact(owner, origin, id)) {
            return effectScoped(id, e, target, amount, rank, center, passive, now, origin);
        }
    }
    private boolean effectScoped(String id, JsonObject e, LivingEntity target, double amount, int rank, Vec3 center, boolean passive,
                                 long now, LivingEntity origin) {
        String type = str(e, "type", ""), key = str(e, "key", ""); int duration = integer(e, "duration", 0), stacks = integer(e, "stacks", 1);
        if (MOBILITY.contains(type) && !ArenaStatuses.canDash(owner)) return false;
        if (SixHeroReworkMechanics.EFFECT_TYPES.contains(type))
            return SixHeroReworkMechanics.executeEffect(this, owner, summons, id, e, target, amount, rank, center,
                    passive, now, origin == null ? null : origin.position());
        if (EngineV2Mechanics.EFFECT_TYPES.contains(type))
            return EngineV2Mechanics.executeEffect(this, owner, summons, id, e, target, amount, rank, center,
                    passive, now, origin == null ? null : origin.position());
        if (Set.of("pull", "knockback").contains(type) && !ArenaStatuses.canDisplace(target)) return false;
        return switch (type) {
            case "damage" -> {
                String damage = key.isEmpty() ? "physical" : key;
                String anchor = str(obj(skills.getAsJsonObject(id), "area"), "anchor", "fixed");
                if (!damage.equals("true") && Set.of("path", "projectile").contains(anchor)) damage += "_projectile";
                if (target == owner && damage.equals("true")) yield ArenaServer.trueSelfDamage(owner, amount);
                if (passive && Set.of("attack", "offensive_hit").contains(str(obj(skills, id), "trigger", "")))
                    yield amount > 0 && ArenaServer.riderDamage(owner, target, amount, damage, id);
                if ("stray".equals(heroId) && (id.equals("pierce_lance") || id.equals("icicle_hail")))
                    yield FrostVenomRework.iceHit(owner, target, amount, damage, id, now);
                yield amount > 0 && ArenaServer.damage(owner, target, amount, damage, false, id);
            }
            case "chain_damage" -> chainDamage(target, amount, key, id, e, now);
            case "heal" -> {
                if (amount <= 0) yield false;
                float before = target.getHealth();
                if (RuneEffects.selected(owner,"axiom")) amount *= SorceryRunes.axiomMultiplier(skills.getAsJsonObject(id));
                ArenaServer.heal(owner, target, amount);
                yield target.getHealth() > before;
            }
            case "shield" -> {
                boolean granted = ArenaStatuses.shield(owner, target, amount, duration, str(e, "shieldMode", "timed"),
                        num(e, "decayPerSecond", 0), stacks, now, id, str(e, "shieldKey", ""),
                        str(e, "shieldType", "universal"), str(e, "stackPolicy", "replace"), passive, bool(e, "projectileOnly", false));
                yield granted;
            }
            case "cooldown" -> {
                boolean changed = false;
                double seconds = num(e, "seconds", 0);
                double percent = Math.clamp(num(e, "percent", 0), 0, 1);
                LivingEntity beneficiary = str(e, "recipient", "target").equals("self") ? owner : target;
                ArenaCombat combat = beneficiary instanceof ServerPlayer player ? ArenaServer.combat(player) : null;
                if (combat == null) yield false;
                ArenaSkills recipient = combat.skills();
                if (bool(e, "refillCharge", false)) {
                    long before = recipient.lifecycle.ready(key, now);
                    boolean refilled = bool(e, "refillAll", false) ? recipient.lifecycle.refillAllCharges(key, now)
                            : recipient.lifecycle.refillCharge(key, now);
                    ArenaHitFeedback.benefit(owner, beneficiary, origin, "cooldown",
                            Math.max(0, before - Math.max(now, recipient.lifecycle.ready(key, now))) / (double) EngineClock.targetTps(), key);
                    yield refilled;
                }
                for (String skillId : recipient.skills.keySet()) if (key.equals("all") || key.isEmpty() && skillId.equals(id) || key.equals(skillId)) {
                    changed |= recipient.reduceCooldown(skillId, seconds, percent, now, owner, origin);
                }
                yield changed;
            }
            case "execute" -> {
                if (target == owner) yield false;
                double threshold = target.getMaxHealth() * num(e, "threshold", .15);
                if (target.getHealth() < threshold || !bool(e, "exclusiveThreshold", false) && target.getHealth() == threshold)
                    yield ArenaServer.damage(owner, target, target.getHealth() + target.getAbsorptionAmount() + 1,
                            "true_execute", false, id, bool(e, "ignoreShield", true));
                yield amount > 0 && ArenaServer.damage(owner, target, amount, "true", false, id);
            }
            case "summon" -> {
                var spec = obj(e, "summon");
                yield summons.create(key, id, spec, bool(spec, "atCaster", false) ? owner.position() : center,
                        amount, integer(e, "count", 1), duration, now);
            }
            case "summon_buff" -> summons.buffAll(key,amount,duration,stacks,now);
            case "buff" -> {
                if ("mire_flask".equals(id) && SixHeroReworkMechanics.BOGGED_VENOM.equals(key))
                    yield FrostVenomRework.flask(owner, target, now);
                if (bool(e,"refreshOnly",false)) yield ArenaStatuses.refresh(owner,target,key,duration,now);
                if (e.has("summonStacks")) {
                    var config = obj(e, "summonStacks");
                    int count = summons.count(str(config, "type", ""), num(config, "radius", 14), now);
                    if (count == 0) yield ArenaStatuses.remove(target, key);
                    yield ArenaStatuses.apply(owner, target, key, amount, duration, Math.min(count, integer(config, "max", 5)),
                            id + "/summons", 1, passive, now);
                }
                double scale = 1;
                if (passive && key.equals("blaze_rods")) scale = passiveValue("armor", Math.min(4, 1 + Math.max(0, ArenaServer.level(owner) - 1) / 5), 16) / 16;
                Vec3 grabCenter = bool(e, "grabToCenter", false) ? center : null;
                // The one-mark limit applies per avenger. Another caster cannot steal a live grudge.
                String lease = key.equals("zombified_piglin_grudge") ? key + "/" + owner.getUUID() : "";
                if (id.equals("bank_shot") && key.equals(V9RoleBRuntime.SLIME_BASIC)) lease = id;
                yield ArenaStatuses.apply(owner, target, key, amount, duration, stacks, lease, scale, passive, now, grabCenter);
            }
            case "remove_buff" -> EffectTarget.spendsOwnMark(e)
                    ? ArenaStatuses.consumeStacksFrom(owner, target, key, ArenaStatuses.stacksFrom(owner, target, key))
                    : ArenaStatuses.remove(target, key);
            case "toggle_buff" -> ArenaStatuses.toggle(owner, target, key, amount, duration, stacks, passive, now);
            case "cleanse" -> ArenaStatuses.cleanse(target, key.isEmpty() ? "debuff" : key);
            case "slow" -> ArenaStatuses.apply(owner, target, "slow", amount, duration, 1, "", 1, passive, now);
            case "resource" -> {
                if (!(target instanceof ServerPlayer p)) yield false;
                double before = ArenaServer.resource(p); ArenaServer.resource(p, amount);
                double delta = ArenaServer.resource(p) - before;
                ArenaHitFeedback.benefit(owner, p, origin, "resource", delta, str(obj(hero, "resource"), "type", "energy"));
                if (heroId.equals("wither") && id.equals("brand") && origin != null && origin != owner) {
                    Vec3 soul = origin.getBoundingBox().getCenter();
                    ArenaServer.cue(owner, id, Wire.CUE_IMPACT, ArenaServer.nextCueSerial(), soul,
                            owner.getBoundingBox().getCenter().subtract(soul), EngineClock.legacyTicksToEngine(12), Wire.CUE_EMPOWERED);
                }
                yield delta != 0;
            }
            case "break_shield" -> ArenaStatuses.breakShield(target, amount);
            case "terrain" -> (e.has("ringRadius")
                    ? ArenaFields.terrainRing(owner, key, center, num(e, "ringRadius", 3.6), duration, now, id)
                    : ArenaFields.terrain(owner, key, center, duration, now, id, e)) != null;
            case "break_wall" -> heroId.equals("mutant_zombie") && id.equals("lunge")
                    ? ArenaFields.breakMutantCover(owner, obj(obj(skills, id), "area"), center)
                    : ArenaFields.breakWall(owner) != null;
            case "visual" -> { ArenaServer.fx(owner, "visual:" + key, target.position(), owner.getLookAngle(), EngineClock.legacyTicksToEngine(Math.max(6, duration))); yield true; }
            case "recoil", "dash", "knockback", "pull" -> {
                if (type.equals("pull") && ArenaFields.recipient(owner, target, "ally") && bool(e, "pullToCaster", false)) {
                    Vec3 toAlly = target.position().subtract(owner.position()).multiply(1, 0, 1);
                    double dist = toAlly.length();
                    Vec3 dirFromCaster = dist > 1.0e-4 ? toAlly.scale(1.0 / dist) : owner.getLookAngle().multiply(1, 0, 1).normalize();
                    double stopOffset = Math.min(1.15, Math.max(0.65, dist * 0.22));
                    Vec3 destination = owner.position().add(dirFromCaster.scale(stopOffset));
                    yield ServerMotion.rescuePull(owner, target, destination, 6);
                }
                if ((type.equals("knockback") || type.equals("pull")) && !ArenaStatuses.canDisplace(target)) yield false;
                Vec3 pullCenter = type.equals("pull") && bool(e,"pullToCaster",false) ? owner.position() : center;
                Vec3 dir = type.equals("pull") ? pullCenter.subtract(target.position()).multiply(1, 0, 1).normalize() : owner.getLookAngle().multiply(1, 0, 1).normalize();
                if (type.equals("pull") && bool(e,"pullToCaster",false) && duration>0) {
                    Vec3 toTarget = target.position().subtract(owner.position()).multiply(1, 0, 1);
                    double dist = toTarget.length();
                    double frontOffset = num(e, "toCasterFront", 1.2);
                    Vec3 destination;
                    if (e.has("maxPullDistance") && dist > 1.0e-4) {
                        double maxPull = Math.max(0.5, num(e, "maxPullDistance", 4.0));
                        double pullDist = Math.max(0.0, Math.min(dist - frontOffset, maxPull));
                        if (pullDist < 0.15) yield false;
                        Vec3 towardCaster = toTarget.scale(-1.0 / dist);
                        destination = target.position().add(towardCaster.scale(pullDist));
                    } else {
                        Vec3 facing = owner.getLookAngle().multiply(1, 0, 1).normalize();
                        destination = owner.position().add(facing.scale(frontOffset));
                    }
                    yield ServerMotion.grab(owner,target,destination,duration);
                }
                var lane = MatchUnits.laneMotion(owner, target);
                if (type.equals("knockback") && bool(e, "radial", false)) {
                    dir = target.position().subtract(center).multiply(1, 0, 1).normalize();
                    if (lane != null && dir.lengthSqr() < .0001)
                        dir = owner.getLookAngle().multiply(1, 0, 1).normalize();
                }
                if (type.equals("recoil")) dir = dir.scale(-1);
                if (amount <= 0 || dir.lengthSqr() < .0001) yield false;
                float arc = e.has("verticalLift")
                        ? (float)Math.clamp(num(e,"verticalLift",0),0,1.5) * MotionCurve.DASH_TICKS / 4
                        : MotionCurve.DASH_ARC;
                if (type.equals("pull")) {
                    // Radial/center pulls must stop cleanly AT the pull center and never overshoot past it!
                    double dist = pullCenter.subtract(target.position()).horizontalDistance();
                    double maxPull = Math.min(Math.max(0.0, dist - 0.45), Math.min(3.5, MotionCurve.dashDistance(amount)));
                    if (maxPull < 0.12) yield false;
                    Vec3 dest = target.position().add(dir.scale(maxPull));
                    if (lane != null) yield lane.impulse(dir, Math.min(amount, maxPull / 4.8), arc, maxPull);
                    yield ServerMotion.grab(owner, target, dest, Math.max(4, duration > 0 ? duration : 6));
                }
                if (lane != null) {
                    yield lane.impulse(dir, amount, arc, Double.POSITIVE_INFINITY);
                }
                if (target instanceof ServerPlayer player) {
                    if (player == owner && type.equals("dash") && MatchRooms.arena(owner) != null) {
                        double range = MotionCurve.dashDistance(amount * SkillValues.movementScale(skills.getAsJsonObject(id)));
                        yield ServerMotion.arenaDash(owner, dir, range, MotionCurve.DASH_TICKS, arc, null);
                    }
                    yield ServerMotion.impulse(player, dir, Math.min(3.5, amount * (player == owner && MOBILITY.contains(type)
                                    ? SkillValues.movementScale(skills.getAsJsonObject(id)) : 1)),
                            player == owner ? ArenaServer.inputSequence(owner) : 0,
                            player == owner && (type.equals("dash") || type.equals("recoil")), arc);
                }
                double lift = Math.clamp(num(e,"verticalLift",type.equals("dash") || type.equals("recoil") ? .25 : .12),0,1.5);
                target.setDeltaMovement(dir.scale(EngineClock.perLegacyTickToEngine(Math.min(3.5, amount)))
                        .add(0, EnginePhysics.scaleJumpPower(target.level(), (float) lift), 0)); target.hurtMarked = true; yield true;
            }
            case "blink" -> {
                JsonObject skill = skills.getAsJsonObject(id);
                yield blink(key, amount * SkillValues.movementScale(skill), duration, now, bool(skill, "blinkOverWall", false));
            }
            case "blink_strike" -> {
                boolean planar = ArenaGeometry.usePlanar(owner);
                if (target == owner || target.level() != owner.level() || !CombatVision.entity(owner, target)
                        || planar && !ArenaCombatLayers.same(owner, target)
                        || !ArenaFields.sight(owner, owner.getEyePosition(), planar ? ArenaGeometry.actorCenter(owner, target) : target.getEyePosition())) yield false;
                Vec3 feet = planar ? new Vec3(target.getX(), ArenaCombatLayers.surface(target), target.getZ()) : target.position();
                var dir = target.getLookAngle().multiply(1, 0, 1).normalize();
                Vec3 to = MatchRooms.arena(owner) != null ? ServerMotion.rearPoint(owner, feet, dir) : floor(feet.subtract(dir.scale(1.5)));
                yield to != null && skillBlink(to, now) && target.isAlive()
                        && (planar ? ArenaGeometry.centerInRange(owner, target, 4, false) : owner.distanceToSqr(target) <= 16)
                        && ArenaServer.damage(owner, target, amount, key.isEmpty() ? "physical" : key, false, id);
            }
            case "wall_climb" -> target == owner && roleE.startClimb();
            case "function" -> objects.function(target, key, rank, amount, center, now);
            case "object" -> objects.create(key, amount, center, obj(e, "object"), now, id);
            case "parasite_attach", "caravan_mount", "burrow_tunnel", "corpse_infect",
                    "consume_summon_blast", "bodyguard_bond", "undying_pact", "split_rebirth",
                    "swap_decoy", "skewer_toss", "sky_abduct", "damage_store_release",
                    "soul_tether_duel", "brew_cycle", "alchemical_splash",
                    "projectile_reflect_field", "coin_toss",
                    "dragon_fireball_pool", "dragon_form_shift",
                    "dragon_perch_cataclysm" ->
                    V19SignatureMechanics.executeEffect(this, owner, summons, id, e, target, amount, rank, center, passive, now, origin);
            default -> throw new IllegalStateException("Unsupported configured effect: " + type);
        };
    }
    void refundCooldown(String id, double fraction, long now) {
        reduceCooldown(id, 0, Math.clamp(fraction, 0, 1), now);
    }
    void shaveCooldownTicks(String id, long engineTicks, long now) {
        reduceCooldown(id, Math.max(0, engineTicks), 0, now, owner, owner);
    }
    boolean reduceCooldown(String skill, double seconds, double percent, long now) {
        return reduceCooldown(skill, seconds, percent, now, owner, owner);
    }
    private boolean reduceCooldown(String skill, double seconds, double percent, long now, ServerPlayer source, LivingEntity origin) {
        return reduceCooldown(skill, Math.max(0, (long)Math.ceil(seconds * EngineClock.targetTps())), percent, now, source, origin);
    }
    private boolean reduceCooldown(String skill, long ticks, double percent, long now, ServerPlayer source, LivingEntity origin) {
        long readyBefore = Math.max(cooldowns.getOrDefault(skill, now), lifecycle.ready(skill, now));
        long before = cooldowns.getOrDefault(skill, now);
        long after = now + Math.max(0, (long)Math.ceil(Math.max(0, before - now) * (1 - percent)) - ticks);
        if (after < before) cooldowns.put(skill, after);
        if (after < before && heroId.equals("ender_dragon")) DragonRework.syncUltimate(cooldowns, skill);
        boolean reduced = lifecycle.reduce(skill, ticks, percent, now) || after < before;
        long readyAfter = Math.max(cooldowns.getOrDefault(skill, now), lifecycle.ready(skill, now));
        ArenaHitFeedback.benefit(source, owner, origin, "cooldown", Math.max(0, readyBefore - Math.max(now, readyAfter)) / (double) EngineClock.targetTps(), skill);
        return reduced;
    }
    private void spawnHitEcho(String id, JsonObject skill, LivingEntity hitTarget, int rank, Vec3 heading, CastLease parentLease, long now) {
        if (!valid() || hitTarget == null || zones.size() >= 12 || liveZones >= 256) return;
        JsonObject echo = skill.deepCopy();
        echo.addProperty("_echoSecondary", true);
        echo.remove("echoOnHit");
        echo.remove("charge");
        // Random 0.5s ~ 1.0s (10..20 ticks) delayed secondary shockwave!
        int delayTicks = 10 + owner.getRandom().nextInt(11);
        JsonObject area = obj(echo, "area");
        area.addProperty("anchor", "fixed");
        area.addProperty("delay", delayTicks);
        area.addProperty("duration", delayTicks + 2);
        area.addProperty("every", 1);
        area.addProperty("hit", "once");
        Vec3 echoOrigin = hitTarget.position();
        Vec3 flatHeading = heading.multiply(1, 0, 1);
        Vec3 dir = flatHeading.lengthSqr() > 1e-5 ? flatHeading.normalize() : owner.getLookAngle().multiply(1, 0, 1).normalize();
        if (dir.lengthSqr() < 1e-5) dir = new Vec3(0, 0, 1);
        double surface = ArenaGeometry.usePlanar(owner) ? ArenaCombatLayers.floor(owner, echoOrigin) : echoOrigin.y;
        CastLease echoLease = new CastLease(parentLease.resourceBeforeCost, parentLease.consumedBuff, 1.0, now);
        Zone z = new Zone(id, echo, rank, now, echoOrigin, dir, null, echoLease, surface);
        z.released = true;
        zones.add(z); liveZones++;
        showRegion(z, Wire.REGION_START, now);
        ArenaServer.cue(owner, id, Wire.CUE_FIELD_START, z.serial, echoOrigin, dir, EngineClock.legacyTicksToEngine(delayTicks + 12), cueFlags(rank, echoLease));
    }

    /** Lightning gives away both endpoints. A viewer must see both units, including in brush. */
    private void surgeContact(String skillId, LivingEntity previous, LivingEntity target, Vec3 origin, Vec3 delta) {
        int heroIndex = CueIds.hero(generation, heroId);
        int skillIndex = CueIds.skill(generation, heroId, skillId);
        if (heroIndex < 0 || skillIndex < 0) return;
        Vec3 direction = delta.normalize();
        int flags = previous == null ? 0 : Wire.CUE_EMPOWERED | SurgeCue.lengthFlags(delta.length());
        Wire.Cue arc = new Wire.Cue(generation.revision(), owner.getId(), heroIndex, skillIndex,
                Wire.CUE_IMPACT, ArenaServer.nextCueSerial(), ArenaServer.now(owner), origin.x, origin.y, origin.z,
                (float) direction.x, (float) direction.y, (float) direction.z, EngineClock.legacyTicksToEngine(7), flags);
        for (var viewer : world.players()) {
            if (viewer.distanceToSqr(owner) > 96 * 96 && viewer.distanceToSqr(origin) > 96 * 96) continue;
            if (!CombatVision.entity(viewer, target) || previous != null && !CombatVision.entity(viewer, previous)) continue;
            ArenaServer.sendCue(viewer, arc);
        }
    }

    private boolean chainDamage(LivingEntity first, double amount, String type, String id, JsonObject effect, long now) {
        return chainDamage(first, amount, type, id, effect, now, new HashSet<>());
    }

    private boolean chainDamage(LivingEntity first, double amount, String type, String id, JsonObject effect,
                                long now, Set<UUID> contacts) {
        Set<UUID> seen = new HashSet<>();
        LivingEntity target = first;
        Vec3 prevAnchor = null;
        LivingEntity previousVictim = null;
        boolean applied = false;
        boolean secondaryOnly = bool(effect, "chainSecondaryOnly", false);
        boolean surge = heroId.equals("drowned") && id.equals("surge");
        boolean chorus = heroId.equals("wither") && id.equals("chorus_skull");
        String damageType = type.isEmpty() ? "magic" : type;
        if (chorus) damageType += "_projectile";
        for (int hop = 0; hop < 3 && target != null && valid(); hop++) {
            if (hop > 0 || !secondaryOnly) {
                if (!contacts.add(target.getUUID())) break;
                // The initial skull passed both checks in scan/apply. Bounces enter neither path.
                if (chorus && hop > 0 && (ArenaStatuses.interceptProjectile(owner, target, prevAnchor)
                        || ArenaStatuses.blockSpell(owner, target))) break;
                if (!ArenaServer.damage(owner, target, amount, damageType, false, id)) break;
                if (surge && hop == 0) {
                    // A zero direction distinguishes the vertical bolt from ordinary hit cues and chained arcs.
                    surgeContact(id, null, target, target.position(), Vec3.ZERO);
                } else if (hop > 0 && prevAnchor != null) {
                    Vec3 nextAnchor = lockSightPoint(target);
                    Vec3 link = nextAnchor.subtract(prevAnchor);
                    if (surge) surgeContact(id, previousVictim, target, prevAnchor, link);
                    else ArenaServer.cue(owner, id, Wire.CUE_IMPACT, ArenaServer.nextCueSerial(),
                            prevAnchor, link, EngineClock.legacyTicksToEngine(16), Wire.CUE_EMPOWERED);
                }
                for (var value : arr(effect, "chainBuffs")) {
                    var buff = value.getAsJsonObject();
                    String key = str(buff, "key", "");
                    boolean decay = chorus && key.equals("wither");
                    if (decay && ArenaStatuses.has(owner, "break_passive")) continue;
                    ArenaStatuses.apply(owner, target, key, decay ? magnitude(id, buff, 1, target) : num(buff, "amount", 0),
                            integer(buff, "duration", 20), 1, "", 1, false, now);
                }
                applied = true;
            }
            seen.add(target.getUUID());
            if (hop == 2) break;
            LivingEntity source = secondaryOnly ? first : target;
            Vec3 previous = lockSightPoint(source);
            previousVictim = source;
            prevAnchor = previous;
            boolean planar = ArenaGeometry.usePlanar(owner);
            boolean crossLayers = bool(obj(obj(skills, id), "area"), "crossLayers", false);
            java.util.function.ToDoubleFunction<LivingEntity> distance = next -> {
                Vec3 delta = lockSightPoint(next).subtract(previous);
                return planar ? delta.horizontalDistanceSqr() : delta.lengthSqr();
            };
            target = owner.level().getEntitiesOfClass(LivingEntity.class, ArenaGeometry.searchBox(owner, previous, previous, 4),
                            t -> ArenaFields.recipient(owner, t, "enemy") && !seen.contains(t.getUUID())
                                    && !contacts.contains(t.getUUID())
                                    && distance.applyAsDouble(t) <= 16 && (!planar || crossLayers || ArenaCombatLayers.same(source, t))
                                    && ArenaFields.sight(owner, previous, lockSightPoint(t)))
                    .stream().min(Comparator.comparingDouble(distance)
                            .thenComparingInt(LivingEntity::getId)).orElse(null);
        }
        return applied;
    }
    private Vec3 floor(Vec3 guess) {
        var hit = ArenaFields.clip(owner, guess.add(0, 1.1, 0), guess.add(0, -2.1, 0));
        if (hit.getType() == HitResult.Type.MISS || hit.getDirection() != Direction.UP) return null;
        return new Vec3(guess.x, hit.getLocation().y + .001, guess.z);
    }
    private final Queue<MotionPulse> motionPulses = new PriorityQueue<>(Comparator.comparingLong(p -> p.due));

    private boolean startMotionEffect(String id, JsonObject skill, int rank, CastLease lease, String type,
                                      double power, long now) {
        if (!ArenaStatuses.canDash(owner)) return false;
        Vec3 start = owner.position();
        Vec3 dir = ArenaGeometry.basicHeading(owner, owner.getLookAngle()).multiply(1, 0, 1).normalize();
        MotionPulse pulse = new MotionPulse(id, obj(skill, "motionEffect"), rank, lease, start, dir);
        if (type.equals("dash") && MatchRooms.arena(owner) != null)
            return ServerMotion.arenaDash(owner, dir, MotionCurve.dashDistance(power * SkillValues.movementScale(skill)),
                    MotionCurve.DASH_TICKS, MotionCurve.DASH_ARC, pulse);
        if (type.equals("dash"))
            return ServerMotion.impulse(owner, dir, power * SkillValues.movementScale(skill),
                    ArenaServer.inputSequence(owner), true, MotionCurve.DASH_ARC, pulse);
        if (lease.blinkEnd == null || !ServerMotion.commitWallBlink(owner, lease.blinkEnd, ArenaServer.inputSequence(owner))) return false;
        trigger("skill_blink", null, now);
        pulse.arrive(owner.position(), now);
        return true;
    }

    /** A departure/arrival pulse stays at its confirmed world point. A sweep follows
     * only committed movement segments and shares its contact set for the whole dash. */
    private final class MotionPulse implements ServerMotion.DashStep {
        final String id;
        final JsonObject rule;
        final int rank;
        final CastLease cast;
        final Vec3 dir;
        final String anchor;
        final Set<UUID> touched = new HashSet<>();
        Vec3 point;
        long due;
        MotionPulse(String id, JsonObject rule, int rank, CastLease cast, Vec3 point, Vec3 dir) {
            this.id = id;
            this.rule = rule;
            this.rank = rank;
            this.cast = cast;
            this.point = point;
            this.dir = dir;
            this.anchor = str(rule, "anchor", "arrival");
        }
        @Override public void moved(Vec3 to, boolean arrived) {
            if (!valid()) return;
            if (anchor.equals("path")) {
                double length = to.subtract(point).horizontalDistance();
                if (length > 1e-6) contact(length, ArenaServer.now(owner));
                point = new Vec3(to.x, point.y, to.z);
                if (arrived) CombatSounds.skillById(owner, id, "end", to);
            } else if (arrived) arrive(to, ArenaServer.now(owner));
        }
        void arrive(Vec3 to, long now) {
            if (!anchor.equals("departure")) point = to;
            int delay = integer(rule, "delay", 0);
            due = now + EngineClock.legacyTicksToEngine(delay);
            ArenaServer.cue(owner, id, Wire.CUE_IMPACT, ArenaServer.nextCueSerial(), point, dir,
                    EngineClock.legacyTicksToEngine(delay + integer(rule, "tail", 10)), Wire.CUE_TERMINAL);
            if (delay == 0) fire(now);
            else motionPulses.add(this);
        }
        void fire(long now) { if (valid()) contact(0, now); }

        private void contact(double length, long now) {
            var area = new JsonObject();
            area.addProperty("shape", length > 0 ? "line" : "sphere");
            area.addProperty("radius", num(rule, "radius", 0));
            area.addProperty("length", length);
            double surface = ArenaCombatLayers.floor(owner, point);
            var targets = ArenaFields.targets(owner, area, point, point, dir, surface,
                    t -> !touched.contains(t.getUUID()) && ArenaFields.recipient(owner, t, "enemy"));
            boolean single = bool(rule, "preferHero", false);
            if (single) targets.sort(Comparator.comparingInt(t -> t instanceof ServerPlayer ? 0 : 1));
            String mark = str(rule, "empowerMark", "");
            inChain(() -> {
                for (LivingEntity target : targets) {
                    if (!valid() || touched.size() >= 64) break;
                    if (!ArenaFields.sight(owner, point.add(0, .65, 0), ArenaGeometry.actorCenter(owner, target))) continue;
                    if (!touched.add(target.getUUID())) continue;
                    boolean empowered = !mark.isEmpty() && ArenaStatuses.stacks(target, mark) > 0;
                    apply(id, rule, target, rank, false, true, point, null, cast, now);
                    if (length > 0 && !cast.blockedSpells.contains(target.getUUID()))
                        ArenaServer.cue(owner, id, Wire.CUE_IMPACT, ArenaServer.nextCueSerial(),
                                target.getBoundingBox().getCenter(), dir, EngineClock.legacyTicksToEngine(integer(rule, "tail", 10)),
                                Wire.CUE_TERMINAL | (empowered ? Wire.CUE_EMPOWERED : 0));
                    if (single) break;
                }
                return true;
            });
        }
    }

    private boolean commitBlink(String mode, Vec3 destination, int duration, long now) {
        Vec3 from = owner.position();
        if (destination == null || !ArenaStatuses.canDash(owner)
                || !ServerMotion.commitWallBlink(owner, destination, ArenaServer.inputSequence(owner))) return false;
        if (mode.equals("depart")) {
            returnAnchor = from;
            returnUntil = now + Math.max(1, EngineClock.legacyTicksToEngine(duration));
        } else if (mode.equals("return")) returnAnchor = null;
        if (owner.distanceToSqr(from) > 1e-4) trigger("skill_blink", null, now);
        return true;
    }

    private boolean blink(String mode, double amount, int duration, long now, boolean crossWall) {
        if (mode.equals("return")) {
            if (returnAnchor == null || returnUntil <= now || owner.position().distanceToSqr(returnAnchor) > 32 * 32) return false;
            if (crossWall && heroId.equals("enderman"))
                return commitBlink(mode, MatchRooms.arena(owner) == null ? returnAnchor
                        : arenaGround(owner.position(), returnAnchor, 32), duration, now);
            boolean done = skillBlink(returnAnchor, now); if (done) returnAnchor = null; return done;
        }
        Vec3 from = owner.position(), direction = owner.getLookAngle().multiply(1, 0, 1).normalize();
        if (direction.lengthSqr() < .0001) return false;
        if (crossWall) return commitBlink(mode, ServerMotion.wallBlinkDestination(owner, direction, amount, this::floor), duration, now);
        for (double distance = Math.min(32, amount); distance >= 1; distance -= .5) {
            var guess = from.add(direction.scale(distance));
            if (!owner.level().hasChunkAt(net.minecraft.core.BlockPos.containing(guess)) || !ArenaFields.sight(owner, from.add(0, .9, 0), guess.add(0, .9, 0))) continue;
            Vec3 to = floor(guess); if (to != null && skillBlink(to, now)) {
                if (mode.equals("depart")) { returnAnchor = from; returnUntil = now + Math.max(1, EngineClock.legacyTicksToEngine(duration)); }
                return true;
            }
        }
        return false;
    }
    ArenaSummons summons() { return summons; }

    boolean blinkTo(Vec3 to, long now) { return skillBlink(to, now); }

    private boolean skillBlink(Vec3 to, long now) {
        Vec3 from = owner.position();
        if (!ArenaFields.move(owner, to)) return false;
        if (owner.position().distanceToSqr(from) > 1.0e-4) trigger("skill_blink", null, now);
        return true;
    }
    private double auraScale(Zone z, LivingEntity target, int rank) {
        var aura = obj(z.area, "aura");
        double radius = Math.max(.01, num(z.area, "radius", 3));
        Vec3 offset = target.position().subtract(z.center);
        double distance = Math.clamp((ArenaGeometry.usePlanar(owner) ? offset.horizontalDistance() : offset.length()) / radius, 0, 1);
        if (heroId.equals("panda") && z.id.equals(str(hero, "passiveId", "belly"))) {
            String key = distance < 1d / 3 ? "inner_weaken_percent" : distance < 2d / 3 ? "middle_weaken_percent" : "outer_weaken_percent";
            return passiveValue(key, rank, 25) / 25;
        }
        if (str(aura, "falloff", "none").equals("none")) return 1;
        if (str(aura, "falloff", "none").equals("steps")) { int count = Math.max(2, integer(aura, "steps", 3)); distance = Math.min(count - 1, Math.floor(distance * count)) / (count - 1); }
        return 1 - (1 - num(aura, "minMultiplier", .25)) * distance;
    }
    private void checkAura(Zone z, long now) {
        for (String key : List.copyOf(z.members.keySet())) {
            var target = z.members.get(key);
            if (!target.isAlive() || target.level() != owner.level() || !ArenaFields.inside(owner, z.area, z.center, z.center, z.direction, target, z.surface)) {
                int start = key.indexOf('/'); String lease = key.substring(start + 1); ArenaStatuses.releaseLease(target, lease, integer(obj(z.area, "aura"), "linger", 0), now); z.members.remove(key);
            }
        }
    }
    private void stop(Zone z, int linger, long now) {
        if (!zones.remove(z)) return; liveZones--;
        if (!closed && z.audio != null && z.audio.finish())
            CombatSounds.skillAt(owner, z.skill, "end", z.travelPrevious == null ? z.center : z.travelPrevious);
        if (heroId.equals("spider") && z.id.equals("snare") && !z.released && z.parentSerial == 0) {
            // A lost cast cost during the telegraph must also cancel its mirrored web.
            for (Zone copy : List.copyOf(zones)) if (copy.parentSerial == z.serial) stop(copy, 0, now);
        }
        for (LivingEntity victim : z.carried) {
            if (victim != null && victim.isAlive() && ArenaStatuses.hasFrom(victim, "grab", owner)) {
                ArenaStatuses.remove(victim, "grab");
            }
        }
        z.carried.clear();
        clearFrameWindup(z.effects,now);
        if (z.web != null) z.web.close(now);
        endTravel(z,now);
        endChannelBuff(z.skill);
        showRegion(z, Wire.REGION_END, now);
        // A swept line temporarily restores its launch position between scans. Close the strip at
        // the last actual contact, even if every movement tick fell between two rendered frames.
        Vec3 endAt = z.travelPrevious != null && z.firstContact != Long.MIN_VALUE ? z.travelPrevious : z.center;
        ArenaServer.cueAs(z.cueActor(owner), owner, z.id, Wire.CUE_FIELD_END, z.serial, endAt, Vec3.ZERO, 0, cueFlags(z.rank, z.effects));
        if (!z.released) ArenaServer.cueAs(z.cueActor(owner), owner, z.id, Wire.CUE_CANCEL, z.serial, z.center, Vec3.ZERO, 0, cueFlags(z.rank, z.effects));
        for (var row : z.members.entrySet()) ArenaStatuses.releaseLease(row.getValue(), row.getKey().substring(row.getKey().indexOf('/') + 1), linger, now);
        z.members.clear();
    }

    void decoyPounceImpact(Mob decoy, Vec3 landingSpot, Vec3 dir, int rank, int serial, Set<UUID> alreadyHit,
                           Set<UUID> blockedSpells, long now) {
        if (!valid() || decoy == null || !decoy.isAlive()) return;
        JsonObject skill = obj(skills, "pounce");
        if (skill.isEmpty()) return;
        JsonObject area = obj(skill, "area").deepCopy();
        area.addProperty("anchor", "fixed");
        double surface = ArenaGeometry.usePlanar(owner) ? ArenaCombatLayers.floor(owner, landingSpot) : landingSpot.y;
        double baseDmg = 0;
        JsonObject grounded = null;
        for (var row : arr(skill, "effects")) {
            var eff = row.getAsJsonObject();
            if (str(eff, "type", "").equals("damage")) baseDmg = magnitude("pounce", eff, rank, null);
            if (str(eff, "key", "").equals("grounded")) grounded = eff;
        }
        ArenaServer.cueAs(decoy, owner, "pounce", Wire.CUE_CAST, serial, landingSpot, dir, EngineClock.legacyTicksToEngine(6), (rank & 7) | Wire.CUE_TERMINAL);
        // The mirrored leap never creates a Zone. A cancelled leap cannot reach this landing handler.
        ArenaServer.cueAs(decoy, owner, "pounce", Wire.CUE_IMPACT, serial, landingSpot, dir, 1,
                (rank & 7) | Wire.CUE_FIELD_CONTACT);
        var targets = ArenaFields.targets(owner, area, landingSpot, landingSpot, dir, surface,
                target -> ArenaFields.recipient(owner, target, "enemy"));
        try (var feedback = ArenaHitFeedback.scope(owner, "pounce", serial)) {
            for (LivingEntity target : targets) {
                if (!valid() || !target.isAlive() || target == decoy) continue;
                if (!ArenaFields.sight(owner, landingSpot.add(0, 0.35, 0), ArenaGeometry.actorCenter(owner, target))) continue;
                UUID victim = target.getUUID();
                if (blockedSpells.contains(victim)) continue;
                boolean duplicate = !alreadyHit.add(victim);
                if (!duplicate && ArenaStatuses.blockSpell(owner, target)) {
                    blockedSpells.add(victim);
                    continue;
                }
                double dmg = duplicate ? baseDmg * 0.50 : baseDmg;
                if (ArenaServer.damage(owner, target, dmg, "physical", false, "pounce")) {
                    if (target.isAlive()) {
                        if (!duplicate && grounded != null)
                            effect("pounce", grounded, target, magnitude("pounce", grounded, rank, target), rank, landingSpot, false, now);
                        ArenaServer.cueAs(decoy, owner, "pounce", Wire.CUE_IMPACT, serial, target.position(), dir, EngineClock.legacyTicksToEngine(6), 0);
                    }
                }
            }
        }
    }
    /**
     * Accepted instant optical beam. Null delegates to the ordinary skill path;
     * every segment below is authoritative, with one damage/contact set per cast.
     * The coordinator invokes this after ordinary acceptance/onCast and before
     * creating the legacy single straight region.
     */
    private Boolean v9GuardianRicochet(String id, JsonObject skill, LivingEntity target, int rank,
                                       Vec3 origin, Vec3 heading, double surface, CastLease effects, long now) {
        JsonObject area = obj(skill, "area");
        if (!area.has("ricochet")) return null;
        var path = ArenaFields.v9GuardianRicochet(owner, area, heading);
        boolean enemyChain = SkillShapeGeometry.chainsOnlyOnContact(area);
        var branches = new ArrayList<Zone>();
        for (var segment : path.segments()) {
            Vec3 delta = segment.to().subtract(segment.from());
            // A body already overlapping the muzzle is still a valid first hit.
            if (delta.lengthSqr() < 1.0e-10 && segment.target() < 0) continue;
            JsonObject part = skill.deepCopy();
            JsonObject geometry = obj(part, "area");
            geometry.remove("ricochet");
            geometry.addProperty("shape", "line"); geometry.addProperty("anchor", "fixed");
            geometry.addProperty("originHeight", 0); geometry.addProperty("length", delta.length());
            geometry.addProperty("delay", 0); geometry.addProperty("duration", 1);
            geometry.addProperty("every", 1); geometry.addProperty("hit", "once");
            part.addProperty("_dragged", true); // Existing wire's exact segment-length override.
            part.addProperty("_ricochetSegment", true);
            if (enemyChain) part.addProperty("_chainRecipient", segment.target());
            CastLease branch = branches.isEmpty() ? effects : new CastLease(effects.resourceBeforeCost,
                    effects.consumedBuff, effects.strength, effects.started);
            branches.add(new Zone(id, part, rank, now, segment.from(),
                    delta.lengthSqr() < 1.0e-8 ? heading : delta.normalize(), null, branch, surface));
        }
        if (zones.size() + branches.size() > 12 || liveZones + branches.size() > 256) return false;
        if (MANUAL.contains(str(skill, "trigger", "cast")))
            ArenaServer.cue(owner, id, Wire.CUE_CAST, effects.feedbackSerial,
                    branches.isEmpty() ? origin : branches.getFirst().origin, heading,
                    animationTicks(id, skill), cueFlags(rank, effects));
        for (Zone branch : branches) {
            branch.released = true;
            zones.add(branch); liveZones++;
            showRegion(branch, Wire.REGION_START, now);
            ArenaServer.cue(owner, id, Wire.CUE_FIELD_START, branch.serial, branch.origin, branch.direction,
                    EngineClock.legacyTicksToEngine(1), cueFlags(rank, effects));
        }
        var hit = new HashSet<UUID>();
        boolean selfApplied = false;
        int maximum = Math.clamp(integer(area, "maxTargets", 64), 1, 64);
        double height = num(obj(area, "ricochet"), "originHeight", 1);
        for (Zone branch : branches) {
            if (!valid()) return true;
            Vec3 end = branch.origin.add(branch.direction.scale(num(branch.area, "length", 0)));
            double halfWidth = num(branch.area, "width", 1.4) * .5;
            int recipientId = integer(branch.skill, "_chainRecipient", -1);
            if (enemyChain && recipientId < 0) continue;
            // Reflected lines resolve directly below and clear their effects before a normal scan.
            fieldContact(branch, now);
            var contacts = owner.level().getEntitiesOfClass(LivingEntity.class,
                    ArenaGeometry.searchBox(owner, branch.origin, end, halfWidth),
                    enemy -> (!enemyChain || enemy.getId() == recipientId) && ArenaFields.recipient(owner, enemy, "enemy")
                            && (bool(area, "crossLayers", false) || ArenaCombatLayers.same(surface, enemy))
                            && (!enemy.isInvisibleTo(owner) || PillagerRuntime.revealed(owner, enemy))
                            && CombatVision.entity(owner, enemy)).stream()
                    .filter(enemy -> Double.isFinite(v9GuardianContact(enemy, branch.origin, end, halfWidth)))
                    .sorted(Comparator.comparingDouble((LivingEntity enemy) -> v9GuardianContact(enemy, branch.origin, end, halfWidth))
                            .thenComparingInt(LivingEntity::getId)).toList();
            for (LivingEntity enemy : contacts) {
                if (!valid()) return true;
                if (hit.size() >= maximum) break;
                if (hit.contains(enemy.getUUID()) || !matchesSkill(skill, enemy, now)) continue;
                Vec3 contact = branch.origin.lerp(end, v9GuardianContact(enemy, branch.origin, end, halfWidth));
                Vec3 recipient = new Vec3(enemy.getX(), ArenaCombatLayers.surface(enemy) + height, enemy.getZ());
                if (!ArenaFields.sight(owner, contact, recipient)) continue;
                hit.add(enemy.getUUID());
                apply(id, branch.skill, enemy, rank, !selfApplied, true, branch.origin, branch, effects, now);
                selfApplied = true;
            }
        }
        if (!selfApplied) apply(id, skill, null, rank, true, false, origin, null, effects, now);
        for (Zone branch : branches) {
            branch.hit.addAll(hit); branch.selfHit = true;
            // The instantaneous union was resolved above. Retain geometry for
            // replay/expiry, but an ordinary same-tick zone scan cannot hit again.
            branch.skill.add("effects", new JsonArray());
        }
        return true;
    }
    private static double v9GuardianContact(LivingEntity target, Vec3 from, Vec3 to, double halfWidth) {
        return dev.mobarena.fullmod.data.PlanarGeometry.segmentContact(from.x, from.z, to.x, to.z,
                target.getX(), target.getZ(), ArenaRadii.hit(target) + halfWidth);
    }
    public boolean deflect() { finishFramedAction(ArenaServer.now(owner)); finishStingAction(); cancelPending(); clearCharges(); return objects.deflect(ArenaServer.now(owner)); }

    // v9 role B: owner-scoped jump/slam execution. Shared cast/scan/tick hooks are wired by the integration owner.
    private static final class V9BCast {
        final String id;
        final JsonObject skill;
        final int rank, sequence;
        final CastLease lease;
        final Vec3 heading;
        V9BCast(String id, JsonObject skill, int rank, CastLease lease, Vec3 heading, int sequence) {
            this.id = id; this.skill = skill.deepCopy(); this.rank = rank; this.lease = lease;
            this.heading = heading.multiply(1, 0, 1).normalize(); this.sequence = sequence;
        }
    }
    private record V9BFlight(V9BCast cast, Vec3 destination, long until, int stage) {}
    private record V9BFragmentFlight(V9BCast cast, int stage, int serial, Vec3 from, Vec3 to,
                                      double radius, double multiplier, long launched, long landed) {}
    private record V9BSplit(V9BCast cast, V9RoleBRuntime.SplitTimeline timeline, List<V9BFragmentFlight> flights) {}
    private record V9BJump(V9BCast cast, V9RoleBRuntime.JumpChain timeline) {}
    private V9BFlight v9BFlight;
    private V9BSplit v9BSplit;
    private V9BJump v9BJump;

    /** null means the ordinary implementation owns this skill; a Boolean is a handled accepted cast. */
    private Boolean v9BExecuteAccepted(String id, JsonObject skill, LivingEntity target, int rank,
                                        Vec3 origin, Vec3 heading, double surface, CastLease lease, long now) {
        JsonObject retreat = obj(obj(skill, "v9"), "targetRetreat");
        if (heroId.equals("killer_rabbit") && id.equals("sneeze") && !retreat.isEmpty()) {
            if (!v9BValidRetreatTarget(skill, target)) return false;
            Vec3 away = V9RoleBRuntime.retreatDirection(target.position(), owner.position());
            if (away.lengthSqr() < 1.0e-8) return false;
            Vec3 destination = ServerMotion.travel(owner, away, num(retreat, "distance", 3.2),
                    integer(retreat, "ticks", 9), (float)num(retreat, "arc", .75));
            if (destination == null) return false;
            cueTarget(lease.feedbackSerial, target);
            ArenaServer.cue(owner, id, Wire.CUE_CAST, lease.feedbackSerial, owner.position(), away,
                    animationTicks(id, skill), cueFlags(rank, lease));
            return true;
        }
        boolean split = heroId.equals("slime") && id.equals("quiver") && obj(skill, "v9").has("splitSlam");
        boolean chain = heroId.equals("mutant_zombie") && id.equals("carrion") && obj(skill, "v9").has("jumpChain");
        if (!split && !chain) return null;
        v9BClose();
        V9BCast cast = new V9BCast(id, skill, rank, lease, heading, ArenaServer.inputSequence(owner));
        if (chain) {
            v9BJump = new V9BJump(cast, new V9RoleBRuntime.JumpChain(origin, obj(obj(skill, "v9"), "jumpChain"), now));
            v9BTick(now);
            return v9BFlight != null;
        }
        return v9BStartFlight(cast, origin, obj(obj(skill, "v9"), "splitSlam"), 0, now);
    }

    /** Check before payment; a cancelled/absent target must not consume E's cooldown. */
    private boolean v9BValidRetreatTarget(JsonObject skill, LivingEntity target) {
        return target != null && target.isAlive() && target.level() == world
                && ArenaFields.recipient(owner, target, "enemy")
                && ArenaGeometry.centerInRange(owner, target, num(skill, "targetRange", 9), false)
                && CombatVision.entity(owner, target)
                && ArenaFields.sight(owner, owner.getEyePosition(), lockSightPoint(target))
                && V9RoleBRuntime.retreatDirection(target.position(), owner.position()).lengthSqr() > 1.0e-8;
    }

    /** True while Mutant Zombie's R 3-hop chain is waiting for the player's next click/recast. */
    public boolean hasJumpChainWaiting() {
        return v9BJump != null && v9BFlight == null && v9BJump.timeline.waitingForClick();
    }

    /** Accept an early point without skipping the landing pause or also issuing a basic attack. */
    public boolean jumpChainClick(Vec3 destination, long now) {
        if (v9BJump == null || v9BFlight != null || !v9BJump.timeline.waitingForClick()) return false;
        double range = num(obj(v9BJump.cast.skill, "area"), "range", 8);
        Vec3 target = destination;
        if (target == null || !Double.isFinite(target.x) || !Double.isFinite(target.y) || !Double.isFinite(target.z)) {
            target = ArenaFields.ground(owner, range);
        }
        if (target == null) {
            Vec3 flat = owner.getLookAngle().multiply(1, 0, 1);
            if (flat.lengthSqr() > 1e-5) target = owner.position().add(flat.normalize().scale(Math.min(5.5, range * 0.7)));
        }
        if (target == null) return false;
        Vec3 delta = target.subtract(owner.position());
        if (delta.horizontalDistanceSqr() > range * range) {
            target = owner.position().add(delta.scale(range / delta.horizontalDistance()));
        }
        boolean inArena = MatchRooms.arena(owner) != null;
        Vec3 legal = inArena ? arenaGround(owner.position(), target, range) : floor(target);
        if (legal == null && inArena) return false;
        if (legal == null) legal = target;
        if (!v9BJump.timeline.queueClick(legal, now)) return false;
        Vec3 launchTo = v9BJump.timeline.poll(owner.position(), now);
        if (launchTo == null) return true;
        if (!v9BStartFlight(v9BJump.cast, launchTo,
                obj(obj(v9BJump.cast.skill, "v9"), "jumpChain"), v9BJump.timeline.stage(), now)) {
            v9BClose();
            return false;
        }
        return true;
    }

    /** Route a repeated R input here before resource/cooldown consumption; it never restarts the current hop. */
    private boolean v9BRetarget(String id, Vec3 destination, long now) {
        if (v9BJump == null || !v9BJump.cast.id.equals(id)) return false;
        if (v9BFlight == null && v9BJump.timeline.waitingForClick()) {
            return jumpChainClick(destination, now);
        }
        double range = num(obj(v9BJump.cast.skill, "area"), "range", 8);
        if (MatchRooms.arena(owner) != null) {
            Vec3 legal = arenaGround(owner.position(), destination, range);
            if (legal != null) v9BJump.timeline.retarget(legal);
            return true;
        }
        if (destination != null && Double.isFinite(destination.x) && Double.isFinite(destination.y)
                && Double.isFinite(destination.z) && owner.position().subtract(destination).horizontalDistanceSqr() <= range * range
                && world.hasChunkAt(net.minecraft.core.BlockPos.containing(destination))
                && ArenaFields.sight(owner, owner.getEyePosition(), destination.add(0, .2, 0))) {
            Vec3 legal = floor(destination);
            if (legal != null && (!ArenaGeometry.usePlanar(owner)
                    || ArenaCombatLayers.same(ArenaCombatLayers.floor(owner, legal), owner))) v9BJump.timeline.retarget(legal);
        }
        return true;
    }

    private boolean v9BStartFlight(V9BCast cast, Vec3 requested, JsonObject rule, int stage, long now) {
        if (!valid() || !ArenaStatuses.canDash(owner) || requested == null) return false;
        Vec3 from = owner.position(), delta = requested.subtract(from);
        double range = num(obj(cast.skill, "area"), "range", 8);
        if (delta.horizontalDistanceSqr() > range * range)
            delta = delta.scale(range / delta.horizontalDistance());
        int ticks = Math.clamp(integer(rule, "jumpTicks", 10), 4, 30);
        float arc = (float)Math.clamp(num(rule, "jumpArc", 1.25), .3, 3);
        Vec3 destination = null;
        // Use fresh server-owned motion sequence (0) on hops 2 & 3 so the expired Hop-1 sequence never blocks the leap!
        int motionSeq = stage == 0 ? cast.sequence : 0;
        if (MatchRooms.arena(owner) != null) {
            Vec3 legal = arenaGround(from, requested, range);
            if (legal != null && ServerMotion.wallFlight(owner, legal, ticks, arc, motionSeq, null)) destination = legal;
        } else for (int attempt = 10; attempt >= 0; attempt--) {
            Vec3 guess = from.add(delta.scale(attempt / 10d));
            if (!world.hasChunkAt(net.minecraft.core.BlockPos.containing(guess))) continue;
            Vec3 legal = floor(guess);
            if (legal == null || ArenaGeometry.usePlanar(owner)
                    && !ArenaCombatLayers.same(ArenaCombatLayers.floor(owner, legal), owner)) continue;
            if (ServerMotion.move(owner, legal, ticks, arc, motionSeq, false)) { destination = legal; break; }
        }
        if (destination == null) {
            ArenaServer.cue(owner, cast.id, Wire.CUE_CANCEL, cast.lease.feedbackSerial,
                    from, cast.heading, 0, cueFlags(cast.rank, cast.lease));
            return false;
        }
        Vec3 jumpDelta = destination.subtract(from).multiply(1, 0, 1);
        Vec3 jumpHeading = jumpDelta.lengthSqr() > 1e-4 ? jumpDelta.normalize() : cast.heading;
        if (jumpDelta.lengthSqr() > 1e-4) {
            float jumpYaw = (float) Math.toDegrees(Math.atan2(-jumpHeading.x, jumpHeading.z));
            owner.setYRot(jumpYaw);
            owner.setYHeadRot(jumpYaw);
            owner.yBodyRot = jumpYaw;
        }
        int engineTicks = EngineClock.legacyTicksToEngine(ticks);
        v9BFlight = new V9BFlight(cast, destination, now + engineTicks, stage);
        if (heroId.equals("mutant_zombie")) {
            JsonObject immunity = obj(cast.skill, "startBuff");
            if (!immunity.isEmpty()) ArenaStatuses.apply(owner, owner, str(immunity, "key", ""),
                    num(immunity, "amount", 0), integer(immunity, "duration", 10), 1, "", 1, false, now);
        }
        ArenaServer.cue(owner, cast.id, Wire.CUE_WINDUP, cast.lease.feedbackSerial,
                destination, jumpHeading, engineTicks, cueFlags(cast.rank, cast.lease));
        return true;
    }

    /** Call once per owning skill tick, after ServerMotion's authoritative sample. */
    private void v9BTick(long now) {
        if (!valid()) { v9BClose(); return; }
        if ((v9BFlight != null || v9BJump != null) && (!ArenaStatuses.canDash(owner)
                || !ArenaStatuses.canChannel(owner, false))) { v9BClose(); return; }
        V9BFlight flight = v9BFlight;
        if (flight != null) {
            boolean moving = ServerMotion.active(owner);
            if (now < flight.until && moving) return;
            if (owner.position().distanceToSqr(flight.destination) > .4 * .4) { v9BClose(); return; }
            if (now < flight.until) { v9BClose(); return; }
            v9BFlight = null;
            Vec3 actual = floor(owner.position());
            if (actual == null) { v9BClose(); return; }
            V9BCast cast = flight.cast;
            if (heroId.equals("slime")) {
                v9BSplit = new V9BSplit(cast, new V9RoleBRuntime.SplitTimeline(actual, cast.heading,
                        obj(obj(cast.skill, "v9"), "splitSlam"), now), new ArrayList<>());
                v9BImpact(cast, actual, num(obj(cast.skill, "area"), "radius", 3.2), 1, 0, now);
                v9BLaunchFragments(actual, now);
            } else if (v9BJump != null && v9BJump.cast == cast) {
                v9BImpact(cast, actual, num(obj(cast.skill, "area"), "radius", 2.6), 1, flight.stage, now);
                v9BJump.timeline.landed(now);
                if (v9BJump.timeline.done()) v9BJump = null;
            }
        }
        if (v9BSplit != null) {
            if (v9BSplit.timeline.expired(now)) {
                for (var fragment : v9BSplit.flights) ArenaServer.region(owner, v9BFlightRegion(fragment, Wire.REGION_END, now));
                v9BSplit = null;
            } else for (var fragment : List.copyOf(v9BSplit.flights)) {
                if (now < fragment.landed) continue;
                v9BSplit.flights.remove(fragment);
                ArenaServer.region(owner, v9BFlightRegion(fragment, Wire.REGION_END, now));
                Vec3 legal = floor(fragment.to);
                if (legal == null || legal.distanceToSqr(fragment.to) > .1 * .1 || ArenaGeometry.usePlanar(owner)
                        && !ArenaCombatLayers.same(ArenaCombatLayers.floor(owner, legal), owner)) continue;
                v9BImpact(fragment.cast, legal, fragment.radius, fragment.multiplier, fragment.stage, now);
            }
        }
        if (v9BJump != null && v9BFlight == null) {
            if (v9BJump.timeline.expired(now)) {
                v9BJump = null;
                return;
            }
            Vec3 next = v9BJump.timeline.poll(owner.position(), now);
            if (next != null) {
                if (!v9BStartFlight(v9BJump.cast, next,
                        obj(obj(v9BJump.cast.skill, "v9"), "jumpChain"), v9BJump.timeline.stage(), now)) v9BClose();
            }
        }
    }

    private void v9BLaunchFragments(Vec3 mainLanding, long now) {
        V9BSplit split = v9BSplit;
        if (split == null || !valid()) return;
        for (var plan : split.timeline.flightPlans()) {
            Vec3 destination = floor(plan.center());
            if (destination == null || ArenaGeometry.usePlanar(owner)
                    && !ArenaCombatLayers.same(ArenaCombatLayers.floor(owner, destination), owner)) continue;
            var flight = new V9BFragmentFlight(split.cast, plan.stage(), ArenaServer.nextCueSerial(),
                    mainLanding, destination, plan.radius(), plan.multiplier(), now, plan.landingTick());
            split.flights.add(flight);
            // Presentation only: no Zone, target scan, control, or damage exists along this airborne path.
            ArenaServer.region(owner, v9BFlightRegion(flight, Wire.REGION_START, now));
        }
    }

    private Wire.Region v9BFlightRegion(V9BFragmentFlight flight, int mode, long now) {
        Vec3 delta = flight.to.subtract(flight.from), direction = delta.normalize();
        int duration = (int)Math.max(1, flight.landed - flight.launched);
        int age = (int)Math.clamp(now - flight.launched, 0, duration);
        int remaining = mode == Wire.REGION_END ? 0 : Math.max(0, duration - age);
        var snapshot = ArenaCatalog.snapshot();
        return new Wire.Region(snapshot.revision(), owner.getId(), CueIds.hero(snapshot, heroId),
                CueIds.skill(snapshot, heroId, "quiver_fragment"), flight.serial, now, mode,
                flight.from.x, flight.from.y, flight.from.z, (float)direction.x, (float)direction.y, (float)direction.z,
                remaining, -1, (flight.cast.rank & 7) | Wire.REGION_PROJECTILE | Wire.REGION_DRAGGED, age,
                (float)(delta.length() / Math.max(0.01, EngineClock.engineTicksToLegacy(duration))), 1, (float)delta.length());
    }

    /** Replay an existing flight's actual server age, never restart it for a newly tracking viewer. */
    private void v9BReplay(ServerPlayer viewer, long now) {
        if (v9BSplit == null || !valid()) return;
        for (var flight : v9BSplit.flights) if (now < flight.landed)
            ArenaServer.sendRegion(viewer, v9BFlightRegion(flight, Wire.REGION_START, now));
    }

    private void v9BImpact(V9BCast cast, Vec3 center, double radius, double multiplier, int stage, long now) {
        if (!valid() || zones.size() >= 12 || liveZones >= 256) return;
        boolean fragment = heroId.equals("slime") && stage > 0;
        String zoneId = fragment ? "quiver_fragment" : cast.id;
        JsonObject skill = fragment ? obj(skills, zoneId).deepCopy() : cast.skill.deepCopy();
        for (String field : List.of("travel", "recast", "charge", "channel", "startBuff")) skill.remove(field);
        // A hidden helper has active spell semantics while it runs, without becoming a selectable skill.
        skill.addProperty("trigger", "cast");
        skill.addProperty("_v9BStage", stage);
        skill.addProperty("_v9BParentSerial", cast.lease.feedbackSerial);
        skill.addProperty("_impactScale", fragment ? 1 : multiplier);
        JsonObject area = obj(skill, "area");
        area.addProperty("shape", "sphere"); area.addProperty("anchor", "fixed");
        area.addProperty("radius", radius); area.addProperty("delay", 0);
        area.addProperty("duration", 2); area.addProperty("every", 1); area.addProperty("hit", "once");
        CastLease lease = fragment ? new CastLease(cast.lease.resourceBeforeCost, cast.lease.consumedBuff,
                cast.lease.strength, cast.lease.started) : cast.lease;
        lease.blockedSpells.addAll(cast.lease.blockedSpells);
        var zone = new Zone(zoneId, skill, cast.rank, now, center, cast.heading, null, lease,
                ArenaGeometry.usePlanar(owner) ? ArenaCombatLayers.floor(owner, center) : center.y);
        zone.impactScale = fragment ? 1 : multiplier; zone.released = true;
        if (!fragment) zone.audio = SkillFieldAudio.of(skill);
        zones.add(zone); liveZones++;
        showRegion(zone, Wire.REGION_START, now);
        ArenaServer.cue(owner, zoneId, Wire.CUE_FIELD_START, zone.serial, center, cast.heading, EngineClock.legacyTicksToEngine(2), cueFlags(cast.rank, lease));
        if (!fragment) ArenaServer.cue(owner, cast.id, Wire.CUE_CAST, zone.serial, center, cast.heading,
                animationTicks(cast.id, cast.skill), cueFlags(cast.rank, lease));
        inChain(() -> { scan(zone, now); return true; });
        cast.lease.blockedSpells.addAll(lease.blockedSpells);
    }

    /** Only accepted damage, including the main landing, may advance the same-cast repeat bonus. */
    private void v9BDamageSucceeded(Zone zone, LivingEntity target, long now) {
        V9BSplit split = v9BSplit;
        if (split == null || zone == null || integer(zone.skill, "_v9BParentSerial", 0) != split.cast.lease.feedbackSerial
                || !zone.skill.has("_v9BStage")
                || target == owner || !ArenaFields.recipient(owner, target, "enemy")
                || !split.timeline.damageSucceeded(integer(zone.skill, "_v9BStage", -1), target.getUUID())) return;
        JsonObject rule = obj(obj(split.cast.skill, "v9"), "splitSlam"), bonus = obj(rule, "bonus");
        try (var feedback = ArenaHitFeedback.scope(owner, split.cast.id, split.cast.lease.feedbackSerial)) {
            if (!bonus.isEmpty() && effect(split.cast.id, bonus, target,
                    magnitude(split.cast.id, bonus, split.cast.rank, target), split.cast.rank, zone.center, false, now)) {
                Vec3 point = CombatVision.entity(owner, target) ? target.position() : zone.center;
                ArenaServer.cue(owner, split.cast.id, Wire.CUE_IMPACT, ArenaServer.nextCueSerial(),
                        point.add(0, .1, 0), Vec3.ZERO, EngineClock.legacyTicksToEngine(12),
                        cueFlags(split.cast.rank, split.cast.lease) | SlimeCue.REPEAT_HIT);
            }
            JsonObject debuff = obj(rule, "repeatDebuff");
            if (target.isAlive() && !debuff.isEmpty()) effect(split.cast.id, debuff, target,
                    magnitude(split.cast.id, debuff, split.cast.rank, target), split.cast.rank, zone.center, false, now);
        }
    }

    /** Invoke only after the ordinary attack's real contact succeeds, never on its input or windup. */
    void v9BBasicHit(LivingEntity target, long now) {
        if (!valid() || !heroId.equals("slime") || target == null
                || ArenaStatuses.stacks(owner, V9RoleBRuntime.SLIME_BASIC) <= 0
                || !ArenaServer.hostilePair(owner, target) || MatchUnits.building(target)) return;
        boolean armed = ArenaStatuses.hasLease(owner, V9RoleBRuntime.SLIME_BASIC, "bank_shot", now);
        ArenaStatuses.remove(owner, V9RoleBRuntime.SLIME_BASIC);
        // Picking up a passive blob also grants knockback. Only Q itself can generate more blobs.
        if (armed && !ArenaStatuses.has(owner, "break_passive")) {
            var passive = obj(skills, "molt");
            for (var raw : arr(passive, "effects")) {
                var drop = raw.getAsJsonObject();
                if ("blob".equals(str(drop, "key", ""))) {
                    objects.create("blob", magnitude("molt", drop, rank("molt", passive), owner),
                            target.position(), obj(drop, "object"), now, "bank_shot");
                    break;
                }
            }
        }
        if (!target.isAlive() || !ArenaFields.recipient(owner, target, "enemy")) return;
        if (armed && EngineV2PhysicsBailout.consumeSlimeQ(owner, target, now)) return;
        if (!ArenaStatuses.canDisplace(target)) return;
        double power = num(obj(obj(obj(skills, "bank_shot"), "v9"), "basicKnockback"), "power", .45);
        Vec3 direction = target.position().subtract(owner.position()).multiply(1, 0, 1).normalize();
        if (direction.lengthSqr() < 1.0e-8) direction = owner.getLookAngle().multiply(1, 0, 1).normalize();
        if (target instanceof ServerPlayer player) ServerMotion.impulse(player, direction, power, 0, false);
        else {
            var lane = MatchUnits.laneMotion(owner, target);
            if (lane != null) {
                lane.impulse(direction, power, MotionCurve.DASH_ARC);
                return;
            }
            target.setDeltaMovement(direction.scale(EngineClock.perLegacyTickToEngine(Math.clamp(power, 0, 1.6)))
                    .add(0, Math.max(EnginePhysics.scaleJumpPower(target.level(), .12F), target.getDeltaMovement().y), 0));
            target.hurtMarked = true;
        }
    }

    private void v9BClose() {
        if (v9BFlight != null) {
            V9BCast cast = v9BFlight.cast;
            if (ServerMotion.active(owner)) ServerMotion.cancel(owner);
            ArenaServer.cue(owner, cast.id, Wire.CUE_CANCEL, cast.lease.feedbackSerial,
                    owner.position(), cast.heading, 0, cueFlags(cast.rank, cast.lease));
        }
        if (v9BSplit != null) for (var flight : v9BSplit.flights)
            ArenaServer.region(owner, v9BFlightRegion(flight, Wire.REGION_END, clock));
        v9BFlight = null; v9BSplit = null; v9BJump = null;
    }
    // End v9 role B.

    @Override public void close() {
        if (closed) return; closed = true;
        motionPulses.clear();
        frameWindup = null; finishFramedAction(clock);
        cancelPending(); finishStingAction(); interruptChannels(clock, false); clearCharges(); v9BClose(); roleC.close();
        for (var z : List.copyOf(zones)) stop(z, 0, clock);
        objects.close(); summons.close(); roleE.close(); V19SignatureMechanics.clearPlayer(owner);
        SixHeroReworkMechanics.clearPlayer(owner); EngineV2Mechanics.clearPlayer(owner); ArenaFields.clearSource(owner); ArenaStatuses.clearSource(owner); returnAnchor = null;
    }
}
