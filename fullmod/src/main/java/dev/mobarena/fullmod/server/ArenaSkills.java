package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.data.SkillValues;

import com.google.gson.*;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.TargetCastRules;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Configured skill timelines; no hero-specific damage or range is hard-coded here. */
public final class ArenaSkills implements AutoCloseable {
    private static final Set<String> MANUAL = Set.of("cast", "variant");
    private static final Set<String> MOBILITY = Set.of("blink", "blink_strike", "recoil", "dash");
    private static int chainDepth, effectsInChain;
    private static final Set<String> FIRED = new HashSet<>();
    private static int liveZones;
    private final ServerPlayer owner;
    private final String heroId;
    private final JsonObject hero, skills;
    private final boolean hasOffensiveReaction;
    private final boolean hasSupportReaction;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<String, Long> pulses = new HashMap<>();
    private final List<Zone> zones = new ArrayList<>();
    private final ArenaObjects objects;
    private final ArenaSummons summons;
    private final SkillLifecycle lifecycle = new SkillLifecycle();
    private record ChargeBegin(String id, long tick) {}
    private final Map<Integer, ChargeBegin> charging = new HashMap<>();
    private record EffectTarget(int index, UUID target) {}
    private static final class CastLease {
        final int feedbackSerial = ArenaServer.nextCueSerial();
        final Set<EffectTarget> completed = new HashSet<>();
        final Set<UUID> blockedSpells = new HashSet<>();
        final double resourceBeforeCost;
        final String consumedBuff;
        final double strength;
        final long started;
        boolean offensiveReaction;
        boolean supportReaction;

        CastLease(double resourceBeforeCost, String consumedBuff, double strength, long started) {
            this.resourceBeforeCost = resourceBeforeCost;
            this.consumedBuff = consumedBuff;
            this.strength = strength;
            this.started = started;
        }
    }
    private record Channel(String id, JsonObject skill, LivingEntity target, int rank, Vec3 origin,
                           Vec3 direction, long end, int interval, int serial, CastLease lease) {}
    private Channel channel;
    private long nextChannelPulse;
    private Vec3 returnAnchor;
    private long returnUntil, clock;
    private Vec3 riderPosition;
    private Vec3 lastObservedPosition;
    private boolean walkedThisTick;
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
        final Vec3 origin, pathDirection;
        Vec3 center, previous, direction, reflectionPoint, reflectionNormal;
        double surface;
        final LivingEntity lock;
        final Set<UUID> hit = new HashSet<>();
        final CastLease effects;
        final ProjectileRules projectile;
        double impactScale = 1;
        final Map<String, LivingEntity> members = new HashMap<>();
        final Set<String> seenMembers = new HashSet<>();
        final String lease = "aura/" + UUID.randomUUID();
        boolean selfHit, returning, restartLeg, bounced, released, linkedResolved, starting;
        int pathSegment;
        double returnSpeed = .8;
        Vec3 travelEnd, travelPrevious;
        long travelUntil;
        boolean approachingLine, finishing;
        Zone(String id, JsonObject skill, int rank, long now, Vec3 origin, Vec3 direction, LivingEntity lock,
             CastLease effects, double surface) {
            this.id = id; this.skill = skill.deepCopy(); this.area = obj(this.skill, "area"); this.rank = rank; this.born = now;
            this.serial = effects.feedbackSerial;
            this.projectile = ProjectileRules.of(area, false);
            this.until = now + Math.max(1, integer(area, "duration", 1)); this.origin = this.center = this.previous = origin;
            this.direction = this.pathDirection = direction;
            this.lock = str(area, "anchor", "fixed").equals("lock") ? lock : null;
            this.effects = effects;
            this.surface = surface;
        }
    }
    public ArenaSkills(ServerPlayer owner, String heroId, JsonObject hero) {
        this.owner = owner; this.heroId = heroId; this.hero = hero; this.skills = obj(hero, "skills"); this.objects = new ArenaObjects(owner);
        this.summons = new ArenaSummons(owner);
        earlyOffensiveHit = bool(hero, "earlyOffensiveHit", false);
        hasShieldReaction = skills.entrySet().stream()
                .anyMatch(row -> "shield_absorbed".equals(str(row.getValue().getAsJsonObject(), "trigger", "")));
        hasOffensiveReaction = skills.entrySet().stream()
                .anyMatch(row -> "offensive_hit".equals(str(row.getValue().getAsJsonObject(), "trigger", "")));
        hasSupportReaction = skills.entrySet().stream()
                .anyMatch(row -> "support_hit".equals(str(row.getValue().getAsJsonObject(), "trigger", "")));
    }
    private boolean valid() { return !closed && owner.isAlive() && !owner.isRemoved() && heroId.equals(ArenaServer.heroId(owner)); }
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
    public int maxRank(int index) { return integer(baseSkill(index), "maxRank", 4); }
    public int requiredLevel(int index, int nextRank) {
        var skill = baseSkill(index);
        return integer(skill, "requiredLevel", index == 3 ? 6 : 1) + Math.max(0, nextRank - 1) * integer(skill, "levelStep", index == 3 ? 3 : 2);
    }
    public int cooldownTicks(int index, long now) {
        String id = activeSkill(index); if (id == null || lifecycle.recast(id, now)) return 0;
        var skill = skills.getAsJsonObject(id);
        if (skill.has("charges")) return lifecycle.charges(id, skill, now) > 0 ? 0
                : (int)Math.clamp(lifecycle.ready(id, now) - now, 0, Integer.MAX_VALUE);
        return (int)Math.clamp(cooldowns.getOrDefault(id, 0L) - now, 0L, Integer.MAX_VALUE);
    }
    public int chargeCount(int index, long now) { return chargeCount(activeSkill(index), now); }
    public int chargeCount(String id, long now) {
        return id == null || !skills.has(id) || !skills.getAsJsonObject(id).has("charges") ? 0
                : lifecycle.charges(id, skills.getAsJsonObject(id), now);
    }
    double riderMomentum() { return ridingForAttack() ? momentum : 0; }
    long basicHitCount() { return basicHits; }
    int ownedSummonCount(String type, double radius, long now) { return summons.count(type, radius, now); }
    boolean movingForResource() {
        return !owner.isShiftKeyDown() && (walkedThisTick || owner.getDeltaMovement().horizontalDistanceSqr() > .0004);
    }
    boolean resourceSkillEnabled(String id) {
        JsonObject skill = skills.has(id) ? skills.getAsJsonObject(id) : null;
        return skill != null && rank(id, skill) > 0 && !ArenaStatuses.has(owner, "break_passive");
    }
    public JsonObject cooldownState() { var out = new JsonObject(); cooldowns.forEach(out::addProperty); lifecycle.save(out); return out; }
    public List<Long> cooldownEnds() {
        var out = new ArrayList<Long>(); for (int i = 0; i < 4; i++) { String id = activeSkill(i); out.add(id == null ? 0 : cooldowns.getOrDefault(id, 0L)); } return List.copyOf(out);
    }
    public void restoreCooldowns(List<Long> ends) { for (int i = 0; i < Math.min(4, ends.size()); i++) { String id = activeSkill(i); if (id != null) cooldowns.put(id, ends.get(i)); } }
    public void restoreCooldowns(JsonObject saved) {
        saved.entrySet().stream().filter(row -> !row.getKey().startsWith("@charge/") && skills.has(row.getKey()))
                .forEach(e -> cooldowns.put(e.getKey(), e.getValue().getAsLong()));
        lifecycle.restore(saved, skills);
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
        charging.remove(index);
        String id = activeSkill(index);
        double scale = id == null ? 1 : num(obj(skills.getAsJsonObject(id), "charge"), "minMultiplier", 1);
        return castRuntime(index, now, scale, null, null);
    }
    public boolean beginCast(int index, long now) {
        String id = activeSkill(index);
        if (!valid() || id == null || !ArenaStatuses.canCast(owner) || rank(id, skills.getAsJsonObject(id)) < 1) return false;
        charging.put(index, new ChargeBegin(id, now)); return true;
    }
    public boolean releaseCast(int index, long now) { return castRuntime(index, now, chargeScale(index, now), null, null); }
    /** One explicit cursor release. The reference is validated and remains local to this invocation. */
    public boolean castTarget(int index, long now, LivingEntity target) {
        if (!valid() || target == null || !pointTargetSlot(index)) return false;
        charging.remove(index);
        String id = activeSkill(index);
        double scale = id == null ? 1 : num(obj(skills.getAsJsonObject(id), "charge"), "minMultiplier", 1);
        return castRuntime(index, now, scale, null, null, target);
    }
    public boolean releaseTargetCast(int index, long now, LivingEntity target) {
        return valid() && target != null && pointTargetSlot(index) && castRuntime(index, now, chargeScale(index, now), null, null, target);
    }
    private boolean pointTargetSlot(int index) {
        String id = index < 0 || index > 3 ? null : activeSkill(index);
        return id != null && TargetCastRules.pointTarget(skills.getAsJsonObject(id));
    }
    public void cancelCast(int index, long now) { charging.remove(index); }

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
        double fraction = start == null || !start.id.equals(id) ? 0
                : Math.clamp((double)(now - start.tick) / Math.max(1, integer(config, "maxTicks", 1)), 0, 1);
        return low + (high - low) * fraction;
    }
    public Vec3 validateDragOrigin(int index, Vec3 point) {
        String id = activeSkill(index); if (id == null || point == null || !valid()) return null;
        var drag = obj(skills.getAsJsonObject(id), "drag");
        if (drag.isEmpty() || !Double.isFinite(point.lengthSqr())
                || owner.getEyePosition().distanceToSqr(point) > Math.pow(num(drag, "startRange", 10), 2)
                || !owner.level().hasChunkAt(net.minecraft.core.BlockPos.containing(point))
                || !owner.level().getWorldBorder().isWithinBounds(net.minecraft.core.BlockPos.containing(point))) return null;
        Vec3 floor = floor(point);
        return floor != null && ArenaFields.sight(owner, owner.getEyePosition(), floor.add(0, .2, 0)) ? floor : null;
    }
    /** direction is an unnormalized world-space end-minus-start vector for a drag cast. */
    public boolean castAt(int index, long now, Vec3 origin, Vec3 direction) {
        String id = activeSkill(index); if (id == null) return false;
        if (!skills.getAsJsonObject(id).has("drag")) return releaseCast(index, now);
        Vec3 start = validateDragOrigin(index, origin);
        if (start == null || direction == null || !Double.isFinite(direction.lengthSqr())) return false;
        var drag = obj(skills.getAsJsonObject(id), "drag");
        Vec3 flat = direction.multiply(1, 0, 1);
        double length = Math.min(flat.length(), num(drag, "maxLength", 12));
        if (length < .1) return false;
        Vec3 heading = flat.normalize();
        for (double distance = 0; distance <= length; distance += .5) {
            Vec3 p = start.add(heading.scale(distance));
            if (!owner.level().hasChunkAt(net.minecraft.core.BlockPos.containing(p))
                    || !owner.level().getWorldBorder().isWithinBounds(net.minecraft.core.BlockPos.containing(p))) return false;
        }
        Vec3 end = floor(start.add(heading.scale(length)));
        if (end == null || !ArenaFields.sight(owner, start.add(0, .2, 0), end.add(0, .2, 0))) return false;
        return castRuntime(index, now, chargeScale(index, now), start, heading.scale(length));
    }
    private boolean castRuntime(int index, long now, double scale, Vec3 dragOrigin, Vec3 dragDirection) {
        return castRuntime(index, now, scale, dragOrigin, dragDirection, null);
    }
    private boolean castRuntime(int index, long now, double scale, Vec3 dragOrigin, Vec3 dragDirection, LivingEntity selectedTarget) {
        if (!valid() || index < 0 || index > 3) return false;
        var runtime = ArenaServer.combat(owner) == null ? null : ArenaServer.combat(owner).pillager();
        if (runtime != null && runtime.salvo()) {
            if (index == 3) { runtime.finishSalvo(now); return true; }
            return false;
        }
        String id = activeSkill(index); if (id == null) return false;
        var skill = skills.getAsJsonObject(id).deepCopy(); clock = now;
        if (selectedTarget != null && !TargetCastRules.pointTarget(skill)) return false;
        if (runtime != null && !runtime.available(id)) return false;
        skill.addProperty("_castScale", Math.clamp(scale, .1, 8));
        if (skill.has("area")) {
            var area = obj(skill, "area");
            if (bool(obj(skill, "charge"), "scaleRadius", true))
                for (String key : List.of("radius", "length", "width", "innerRadius", "centerRadius"))
                    if (area.has(key)) area.addProperty(key, Math.min(128, num(area, key, 0) * scale));
            if (skill.has("channel")) {
                int duration = integer(obj(skill, "channel"), "durationTicks", 20);
                int interval = integer(obj(skill, "channel"), "intervalTicks", 0);
                area.addProperty("duration", duration + 1);
                if (interval == 0) area.addProperty("delay", duration);
                else {
                    area.addProperty("every", interval);
                    int minDelay = hasFirstPulse(skill) ? 1 : interval;
                    area.addProperty("delay", Math.max(minDelay, integer(area, "delay", 0)));
                }
            }
            if (dragOrigin != null) {
                skill.addProperty("_dragged", true);
                area.addProperty("shape", "line"); area.addProperty("anchor", "fixed"); area.addProperty("length", dragDirection.length());
            }
        }
        if (rank(id, skill) < 1) { ArenaServer.unlearnedSkill(owner, index + 2); return false; }
        if (!ArenaStatuses.canCast(owner)) { ArenaServer.combatTip(owner, "当前控制状态无法施法"); return false; }
        if (bool(hero, "riderInertia", false) && id.equals("edge") && ArenaStatuses.stacks(owner, "horse_dismounted_v6") > 0) {
            ArenaServer.combatTip(owner, "重新上马才能使用马上旋矛扫");
            return false;
        }
        if ((skill.has("travel") || arr(skill, "effects").asList().stream().anyMatch(e -> MOBILITY.contains(str(e.getAsJsonObject(), "type", "")))) && !ArenaStatuses.canDash(owner)) {
            ArenaServer.combatTip(owner, "禁锢或残废期间无法使用位移"); return false;
        }
        if (!OpTraining.freeCooldown(owner) && cooldownTicks(index, now) > 0) { ArenaServer.combatTip(owner, "技能正在冷却"); return false; }
        var area = obj(skill, "area");
        double range = num(area, "range", num(skill, "targetRange", Math.max(8, ArenaServer.stat(owner, "attack_range"))));
        boolean crossLayers = bool(area, "crossLayers", false);
        LivingEntity target = selectedTarget;
        if (target != null) {
            if (!validCursorTarget(target, range, crossLayers)) return false;
        } else target = ArenaFields.aim(owner, range, crossLayers);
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
        if (!valid()) return false;
        if (trigger.equals("hurt")) {
            var combat = ArenaServer.combat(owner);
            if (combat != null && combat.pillager() != null) combat.pillager().onHurt(now);
        }
        if (ArenaStatuses.has(owner, "break_passive")) return false;
        boolean hostileHit = ArenaServer.hostilePair(owner, target);
        if (trigger.equals("attack")) {
            mountedImpact(target, now);
            if (hostileHit) basicHits++;
        }
        clock = now;
        return inChain(() -> {
            boolean activated = false;
            for (var row : skills.entrySet()) {
                var skill = row.getValue().getAsJsonObject();
                String event = str(skill, "trigger", "");
                if (event.equals(trigger)) {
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
                || target instanceof Enemy || target.getType().getCategory() == MobCategory.MONSTER
                || target instanceof Mob mob && mob.getTarget() == owner);
    }
    private void triggerAtLanding(String id, JsonObject skill, long now) {
        double range = num(skill, "blinkRadius", 0);
        var bounds = ArenaGeometry.usePlanar(owner) ? ArenaGeometry.searchBox(owner, owner.position(), owner.position(), range)
                : owner.getBoundingBox().inflate(range);
        boolean crossLayers = bool(obj(skill, "area"), "crossLayers", false);
        var candidates = owner.level().getEntitiesOfClass(LivingEntity.class, bounds,
                target -> hostile(target) && (!target.isInvisibleTo(owner) || PillagerRuntime.revealed(owner, target)) && ArenaGeometry.centerInRange(owner, target, range, crossLayers)
                        && ArenaFields.sight(owner, owner.getEyePosition(), lockSightPoint(target)));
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
        String token = owner.getUUID() + "/" + id;
        if (rank < 1 || FIRED.contains(token) || FIRED.size() >= 64 || effectsInChain >= 2048) return false;
        boolean recasting = lifecycle.recast(id, now), free = manual && OpTraining.freeCooldown(owner);
        if (!free && !recasting && (skill.has("charges") ? lifecycle.charges(id, skill, now) <= 0 : cooldowns.getOrDefault(id, 0L) > now)) return false;
        var area = obj(skill, "area"); boolean regional = skill.has("area");
        if (!regional && !matchesSkill(skill, target, now)) return false;
        if (regional && bool(skill, "requireInitialTarget", false) && (target == null || !matchesSkill(skill, target, now))) {
            if (manual) ArenaServer.combatTip(owner, "需要瞄准满足条件的目标");
            return false;
        }
        if (!regional && arr(skill, "effects").asList().stream().noneMatch(e -> ArenaFields.recipient(owner, target, str(e.getAsJsonObject(), "target", "self")))) return false;
        if (regional && area.has("aura") && !auraEnabled(area)) return false;
        Vec3 origin = explicitOrigin != null ? explicitOrigin : regional ? ArenaFields.origin(owner, area, target) : owner.position();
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
            zone.until = now + Math.max(1, integer(area, "duration", 20)); zone.rank = rank; FIRED.add(token);
            showRegion(zone, Wire.REGION_REFRESH, now); return true;
        }
        Zone replacedAura = regional && area.has("aura") && manual ? zones.stream().filter(z -> z.id.equals(id)).findFirst().orElse(null) : null;
        int replacing = replacedAura == null ? 0 : 1;
        if (regional && (zones.size() - replacing >= 12 || liveZones - replacing >= 256)) { if (manual) ArenaServer.tip(owner, "持续区域已达上限"); return false; }
        for (var e : arr(skill, "effects")) if (str(e.getAsJsonObject(), "type", "").equals("function") && !objects.available(str(e.getAsJsonObject(), "key", ""))) {
            if (manual) ArenaServer.tip(owner, "数据包缺少函数 " + str(e.getAsJsonObject(), "key", "")); return false;
        }
        double cost = num(skill, "cost", 0);
        double resourceBeforeCost = ArenaServer.resource(owner);
        if (resourceBeforeCost < cost) { if (manual) ArenaServer.resourceShortage(owner); return false; }
        double healthCost = num(skill, "healthCost", 0);
        if (owner.getHealth() <= healthCost) { if (manual) ArenaServer.combatTip(owner, "生命不足，无法支付技能消耗"); return false; }
        FIRED.add(token); ArenaServer.resource(owner, -cost);
        if (healthCost > 0) {
            owner.setHealth((float)(owner.getHealth() - healthCost));
            if (manual) trigger("health_spent", null, now, id);
        }
        String consumed = str(skill, "consumeBuff", "");
        boolean hasConsumable = !consumed.isEmpty() && ArenaStatuses.stacks(owner, consumed) > 0;
        CastLease effects = new CastLease(resourceBeforeCost, hasConsumable ? consumed : "", num(skill, "_castScale", 1), now);
        if (hasConsumable) ArenaStatuses.remove(owner, consumed);
        long cooldown = (long) Math.ceil(num(skill, "cooldown", 0) * 20 / (1 + Math.max(0, ArenaServer.stat(owner, "ability_haste")) / 100));
        if (cooldown > 0 && !free && !recasting && !skill.has("charges")) cooldowns.put(id, now + cooldown);
        lifecycle.accepted(id, skill, now, free);
        if (manual) {
            ArenaStatuses.breakConceal(owner);
            CombatSounds.skill(owner, skill, integer(area, "delay", 0) > 0 ? "charge" : "release");
            JsonObject start = obj(skill, "startBuff");
            if (!start.isEmpty()) {
                if (start.has("remove")) ArenaStatuses.remove(owner, str(start, "remove", ""));
                ArenaStatuses.apply(owner, owner, str(start, "key", ""), num(start, "amount", 0),
                        integer(start, "duration", 20), 1, "", 1, false, now);
            }
        }
        var pillagerCombat = ArenaServer.combat(owner);
        if (manual && pillagerCombat != null && pillagerCombat.pillager() != null
                && pillagerCombat.pillager().activate(id, skill, rank, origin, now)) return true;
        if (replacedAura != null) stop(replacedAura, 0, now);
        if (!regional) {
            if (manual && skill.has("channel")) {
                int duration = integer(obj(skill, "channel"), "durationTicks", 20);
                int interval = integer(obj(skill, "channel"), "intervalTicks", 0);
                int serial = effects.feedbackSerial;
                channel = new Channel(id, skill, target, rank, origin, owner.getLookAngle(), now + duration, interval, serial, effects);
                nextChannelPulse = interval > 0 ? now + interval : now + duration;
                cueTarget(serial, target);
                ArenaServer.cue(owner, id, Wire.CUE_WINDUP, serial, origin, owner.getLookAngle(), duration, cueFlags(rank, effects));
                return true;
            }
            if (manual) {
                int serial = effects.feedbackSerial;
                cueTarget(serial, target);
                ArenaServer.cue(owner, id, Wire.CUE_CAST, serial, origin, owner.getLookAngle(), animationTicks(id, skill), cueFlags(rank, effects));
            }
            apply(id, skill, target, rank, true, true, origin, null, effects, now);
        } else {
            Vec3 heading = explicitDirection == null ? ArenaFields.heading(owner, area) : explicitDirection.normalize();
            var travel = obj(skill, "travel");
            Vec3 destination = null;
            if (!travel.isEmpty()) {
                String restore = str(travel, "restoreForm", "");
                if (!restore.isEmpty()) ArenaStatuses.remove(owner, restore);
                String impact = str(travel, "impact", "field");
                if (!impact.equals("line")) {
                    int ticks = integer(travel, "ticks", 6);
                    float arc = (float)num(travel, "arc", .45);
                    if (bool(travel, "targetGround", false)) {
                        if (ServerMotion.move(owner, origin, ticks, arc, ArenaServer.inputSequence(owner), false)) destination = origin;
                    } else destination = ServerMotion.travel(owner, heading, num(travel, "distance", 5) * SkillValues.movementScale(skill), ticks, arc);
                    if (destination != null && impact.equals("landing")) {
                        origin = destination;
                        if (ArenaGeometry.usePlanar(owner)) surface = ArenaCombatLayers.floor(owner, destination);
                        if (bool(hero, "riderInertia", false)) momentum = 1;
                    }
                }
            }
            var zone = new Zone(id, skill, rank, now, origin, heading, target, effects, surface);
            zone.travelEnd = destination;
            zones.add(zone); liveZones++;
            cueTarget(zone.serial, target);
            showRegion(zone, Wire.REGION_START, now);
            ArenaServer.cue(owner, id, Wire.CUE_FIELD_START, zone.serial, origin, zone.direction, (int)(zone.until - now), cueFlags(rank, effects));
            if (manual) ArenaServer.cue(owner, id, integer(area, "delay", 0) > 0 ? Wire.CUE_WINDUP : Wire.CUE_CAST,
                    zone.serial, origin, zone.direction, integer(area, "delay", 0) > 0 ? integer(area, "delay", 0) : animationTicks(id, skill), cueFlags(rank, effects));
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
        }
        return true;
    }
    private void cueTarget(int serial, LivingEntity target) {
        if (target != null) StatusCountSync.confirmed(owner, serial, target, StatusCountSync.snapshot(target));
    }
    private static int cueFlags(int rank, CastLease lease) {
        return (rank & 7) | (!lease.consumedBuff.isEmpty() ? Wire.CUE_CONSUMED : 0);
    }
    public void tick(long now) {
        clock = now; if (!valid()) return;
        Vec3 position = owner.position();
        walkedThisTick = lastObservedPosition != null && position.subtract(lastObservedPosition).horizontalDistanceSqr() > .0004;
        lastObservedPosition = position;
        sampleRiderMomentum();
        charging.entrySet().removeIf(row -> now - row.getValue().tick > 400 || !ArenaStatuses.canCast(owner));
        if (channel != null) {
            var config = obj(channel.skill, "channel");
            if (bool(config, "interruptible", true) && !ArenaStatuses.canChannel(owner, bool(config, "interruptOnSilence", true)))
                interruptChannels(now, false);
            else if (now >= nextChannelPulse) {
                Channel current = channel;
                LivingEntity target = channelTarget(current);
                JsonObject targetCounts = target == null ? null : StatusCountSync.snapshot(target);
                inChain(() -> {
                    if (matchesSkill(current.skill, target, now))
                        apply(current.id, current.skill, target, current.rank, true, true, current.origin, null, current.lease, now);
                    return true;
                });
                if (channel == current) {
                    if (target != null) StatusCountSync.confirmed(owner, current.serial, target, targetCounts);
                    ArenaServer.cue(owner, current.id, Wire.CUE_CAST, current.serial, current.origin, current.direction,
                            animationTicks(current.id, current.skill), cueFlags(current.rank, current.lease));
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
            pulses.put(row.getKey(), now + Math.max(1, integer(skill, "interval", 20)));
            inChain(() -> activate(row.getKey(), skill, null, now));
        }
        for (var zone : List.copyOf(zones)) {
            if (!valid() || !zones.contains(zone)) break;
            if (zone.skill.has("channel")) {
                var config = obj(zone.skill, "channel");
                if (bool(config, "interruptible", true) && !ArenaStatuses.canChannel(owner, bool(config, "interruptOnSilence", true))) {
                    stop(zone, 0, now);
                    continue;
                }
            }
            if (now >= zone.until || zone.lock != null && (!zone.lock.isAlive()
                    || !ArenaStatuses.canCast(owner) || !ArenaGeometry.centerInRange(owner, zone.lock, num(zone.area, "range", 10), bool(zone.area, "crossLayers", false))
                    || !ArenaFields.sight(owner, owner.getEyePosition(), lockSightPoint(zone.lock)))
                    || zone.area.has("aura") && (!auraEnabled(zone.area) || ArenaStatuses.has(owner, "break_passive") && !MANUAL.contains(str(zone.skill, "trigger", "cast")))) {
                stop(zone, integer(obj(zone.area, "aura"), "linger", 0), now); continue;
            }
            if (!advance(zone, now)) { stop(zone, integer(obj(zone.area, "aura"), "linger", 0), now); continue; }
            if (zone.area.has("aura")) checkAura(zone, now);
            int age = (int) (now - zone.born), delay = integer(zone.area, "delay", 0);
            if (age < delay) continue;
            if (!zone.released) {
                zone.released = true;
                if (MANUAL.contains(str(zone.skill, "trigger", ""))) {
                    CombatSounds.skill(owner, zone.skill, "release");
                    cueTarget(zone.serial, zone.lock);
                    ArenaServer.cue(owner, zone.id, Wire.CUE_CAST, zone.serial, zone.center, zone.direction, animationTicks(zone.id, zone.skill), cueFlags(zone.rank, zone.effects));
                }
            }
            String impact = str(obj(zone.skill, "travel"), "impact", "");
            if (impact.equals("line")) {
                if (!tickTravelLine(zone, now)) stop(zone, 0, now);
                continue;
            }
            if (impact.equals("landing") && (zone.travelEnd == null || owner.distanceToSqr(zone.travelEnd) > .35 * .35)) {
                stop(zone, 0, now);
                continue;
            }
            if ((age - delay) % Math.max(1, integer(zone.area, "every", 1)) == 0) inChain(() -> { scan(zone, now); return true; });
        }
        objects.tick(now);
        summons.tick(now);
    }

    private LivingEntity channelTarget(Channel channel) {
        LivingEntity target = channel.target;
        if (!ArenaGeometry.usePlanar(owner) || target == null) return target;
        double range = num(channel.skill, "targetRange", Math.max(8, ArenaServer.stat(owner, "attack_range")));
        boolean crossLayers = bool(obj(channel.skill, "area"), "crossLayers", false);
        return target.isAlive() && ArenaGeometry.centerInRange(owner, target, range, crossLayers)
                && ArenaFields.sight(owner, owner.getEyePosition(), lockSightPoint(target)) ? target : null;
    }
    private boolean tickTravelLine(Zone zone, long now) {
        if (!ArenaStatuses.canDash(owner)) return false;
        if (zone.approachingLine && now < zone.travelUntil) return true;
        if (zone.approachingLine || zone.travelPrevious == null) {
            if (owner.distanceToSqr(zone.origin) > .45 * .45) {
                if (zone.approachingLine) return false;
                zone.approachingLine = ServerMotion.move(owner, zone.origin, 6, .45f, ArenaServer.inputSequence(owner), false);
                zone.travelUntil = now + 6;
                return zone.approachingLine;
            }
            var travel = obj(zone.skill, "travel");
            int ticks = integer(travel, "ticks", 12);
            zone.approachingLine = false;
            zone.travelEnd = ServerMotion.travel(owner, zone.direction, num(zone.area, "length", 15),
                    ticks, (float) num(travel, "arc", .1));
            if (zone.travelEnd == null) {
                finishTravelLine(zone, now);
                return false;
            }
            zone.travelPrevious = owner.position();
            zone.travelUntil = now + ticks;
            return true;
        }
        Vec3 current = owner.position();
        Vec3 delta = current.subtract(zone.travelPrevious).multiply(1, 0, 1);
        if (delta.lengthSqr() < 1.0e-6 || delta.lengthSqr() > 9
                || delta.normalize().dot(zone.direction) < .95) {
            if (!ServerMotion.active(owner) && delta.lengthSqr() < 1.0e-6) finishTravelLine(zone, now);
            return false;
        }
        Vec3 center = zone.center;
        double length = num(zone.area, "length", 15);
        zone.center = zone.previous = zone.travelPrevious;
        if (ArenaGeometry.usePlanar(owner)) zone.surface = ArenaCombatLayers.surface(owner);
        zone.area.addProperty("length", delta.length());
        try {
            inChain(() -> { scan(zone, now); return true; });
        } finally {
            zone.center = zone.previous = center;
            zone.area.addProperty("length", length);
        }
        zone.travelPrevious = current;
        if (now < zone.travelUntil) return true;
        finishTravelLine(zone, now);
        return false;
    }

    private void finishTravelLine(Zone zone, long now) {
        double radius = num(obj(zone.skill, "travel"), "finishRadius", 0);
        if (radius <= 0) return;
        zone.finishing = true;
        zone.center = zone.previous = owner.position();
        if (ArenaGeometry.usePlanar(owner)) zone.surface = ArenaCombatLayers.surface(owner);
        zone.area.addProperty("shape", "sphere");
        zone.area.addProperty("radius", radius);
        zone.area.addProperty("length", 0);
        zone.hit.clear();
        zone.selfHit = false;
        ArenaServer.cue(owner, zone.id, Wire.CUE_CAST, zone.serial, zone.center, zone.direction,
                animationTicks(zone.id, zone.skill), cueFlags(zone.rank, zone.effects) | Wire.CUE_TERMINAL);
        inChain(() -> { scan(zone, now); return true; });
    }

    private boolean ridingForAttack() {
        return bool(hero, "riderInertia", false) && ArenaServer.level(owner) > 0 && !ArenaStatuses.has(owner, "break_passive")
                && ArenaStatuses.stacks(owner, "horse_dismounted_v6") == 0;
    }
    private void sampleRiderMomentum() {
        if (!bool(hero, "riderInertia", false)) return;
        Vec3 position = owner.position();
        Vec3 step = riderPosition == null ? Vec3.ZERO : position.subtract(riderPosition).multiply(1, 0, 1);
        riderPosition = position;
        if (!ridingForAttack()) momentum = 0;
        else if (step.lengthSqr() >= .04 * .04 && step.lengthSqr() <= 4 && ArenaStatuses.canMove(owner))
            momentum = Math.min(1, momentum + .08);
        else momentum = Math.max(0, momentum - .10);
    }
    double riderAttackMultiplier() {
        if (!ridingForAttack() || momentum == 0) return 1;
        var combat = ArenaServer.combat(owner);
        if (combat == null) return 1;
        double boosted = Math.max(0, combat.stat("move_speed") / Math.max(.01, combat.base("move_speed")) - 1);
        double maximum = .20 + Math.clamp((ArenaServer.level(owner) - 1) / 17.0, 0, 1) * .15;
        return 1 + Math.min(maximum, (.10 + boosted) * momentum);
    }
    private void mountedImpact(LivingEntity target, long now) {
        if (momentum < 1 || !ridingForAttack() || !ArenaFields.recipient(owner, target, "enemy")) return;
        momentum = 0;
        ArenaStatuses.apply(owner, target, "armor_break", 12, 50, 1, "", 1, true, now);
    }
    public void interruptDamage(long now) { interruptChannels(now, true); }
    private void endChannelBuff(JsonObject skill) {
        String key = str(obj(skill, "channel"), "endBuff", "");
        if (!key.isEmpty()) ArenaStatuses.remove(owner, key);
    }
    private void interruptChannels(long now, boolean damageOnly) {
        if (channel != null && (!damageOnly || bool(obj(channel.skill, "channel"), "interruptible", true)
                && bool(obj(channel.skill, "channel"), "interruptOnDamage", true))) {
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
    private int animationTicks(String id, JsonObject skill) { return SkillPresentation.duration(heroId, id, skill); }
    private Wire.Region region(Zone zone, int mode, long now) {
        var snapshot = ArenaCatalog.snapshot();
        Vec3 at = mode == Wire.REGION_START ? zone.origin : zone.center;
        Vec3 dir = mode == Wire.REGION_START ? zone.pathDirection : zone.direction;
        int flags = zone.rank & 7;
        if (!zone.effects.consumedBuff.isEmpty()) flags |= Wire.REGION_CONSUMED;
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
        double returnSpeed = num(zone.area, "returnSpeed", zone.returnSpeed);
        return new Wire.Region(snapshot.revision(), owner.getId(), CueIds.hero(snapshot, heroId), CueIds.skill(snapshot, heroId, zone.id),
                zone.serial, now, mode, at.x, at.y, at.z, (float)dir.x, (float)dir.y, (float)dir.z,
                (int)Math.clamp(zone.until - now, 0, 12000), zone.lock == null ? -1 : zone.lock.getId(), flags,
                (int)Math.clamp(now - zone.born, 0, Integer.MAX_VALUE), (float)returnSpeed,
                (float)num(zone.skill, "_castScale", 1), dragged ? (float)num(zone.area, "length", 0) : -1);
    }
    private void showRegion(Zone zone, int mode, long now) { ArenaServer.region(owner, region(zone, mode, now)); }
    public void replay(ServerPlayer viewer) {
        long now = ArenaServer.now();
        var combat = ArenaServer.combat(owner);
        if (combat != null && combat.pillager() != null) combat.pillager().replay(viewer, now);
        var snapshot = ArenaCatalog.snapshot();
        int heroIndex = CueIds.hero(snapshot, heroId);
        for (Zone zone : zones) {
            StatusCountSync.replayTarget(owner, zone.serial, zone.lock, viewer);
            ArenaServer.sendRegion(viewer, region(zone, Wire.REGION_START, now));
            if (zone.returning || zone.bounced) ArenaServer.sendRegion(viewer, region(zone, Wire.REGION_REDIRECT, now));
            ArenaServer.sendCue(viewer, new Wire.Cue(snapshot.revision(), owner.getId(), heroIndex,
                    CueIds.skill(snapshot, heroId, zone.id), Wire.CUE_FIELD_START, zone.serial, now,
                    zone.center.x, zone.center.y, zone.center.z, (float)zone.direction.x, (float)zone.direction.y,
                    (float)zone.direction.z, (int)Math.clamp(zone.until - now, 0, 12000), cueFlags(zone.rank, zone.effects)));
            long remaining = zone.born + integer(zone.area, "delay", 0) - now;
            if (!zone.released && remaining > 0)
                replayWindup(viewer, zone.id, zone.serial, zone.center, zone.direction, remaining, cueFlags(zone.rank, zone.effects), now);
        }
        if (channel != null && channel.end > now) {
            StatusCountSync.replayTarget(owner, channel.serial, channel.target, viewer);
            replayWindup(viewer, channel.id, channel.serial, channel.origin, channel.direction, channel.end - now, cueFlags(channel.rank, channel.lease), now);
        }
        objects.replay(viewer);
    }
    private void replayWindup(ServerPlayer viewer, String skill, int serial, Vec3 origin, Vec3 direction, long duration, int flags, long now) {
        var snapshot = ArenaCatalog.snapshot();
        ArenaServer.sendCue(viewer, new Wire.Cue(snapshot.revision(), owner.getId(), CueIds.hero(snapshot, heroId),
                CueIds.skill(snapshot, heroId, skill), Wire.CUE_WINDUP, serial, now, origin.x, origin.y, origin.z,
                (float)direction.x, (float)direction.y, (float)direction.z, (int)Math.min(12000, duration), flags));
    }
    private Vec3 local(Vec3 origin, Vec3 direction, JsonObject point) {
        Vec3 front = direction.multiply(1, 0, 1).normalize(), right = new Vec3(-front.z, 0, front.x);
        return origin.add(right.scale(num(point, "x", 0))).add(0, num(point, "y", 0), 0).add(front.scale(num(point, "z", 0)));
    }
    private boolean advance(Zone z, long now) {
        z.previous = z.center; String anchor = str(z.area, "anchor", "fixed"); long age = now - z.born;
        if (age == 0) return true;
        Vec3 next = z.center;
        boolean redirect = false;
        if (z.returning) {
            if (z.restartLeg) {
                z.restartLeg = false; z.hit.clear(); z.selfHit = false;
                if (bool(z.area, "penetrationPerLeg", false)) z.impactScale = 1;
            }
            double speed = num(z.area, "returnSpeed", z.returnSpeed), remaining = z.center.distanceTo(z.origin);
            if (remaining <= speed) { next = z.origin; z.until = now + 1; }
            else next = z.center.add(z.origin.subtract(z.center).normalize().scale(speed));
        } else if (anchor.equals("follow")) {
            next = owner.position().add(0, num(z.area, "originHeight", 0), 0);
            z.direction = ArenaFields.heading(owner, z.area);
            z.surface = ArenaCombatLayers.surface(owner);
        } else if (anchor.equals("lock")) {
            next = z.lock.position();
            z.surface = ArenaCombatLayers.surface(z.lock);
        }
        else if (anchor.equals("projectile")) next = z.center.add(z.direction.scale(num(z.area, "speed", .8)));
        else if (anchor.equals("path")) {
            var path = arr(z.area, "path");
            if (path.size() >= 2) {
                JsonObject a = path.get(0).getAsJsonObject(), b = path.get(path.size() - 1).getAsJsonObject();
                int segment = path.size() - 2;
                for (int i = 1; i < path.size(); i++) if (age <= integer(path.get(i).getAsJsonObject(), "tick", 0)) { a = path.get(i - 1).getAsJsonObject(); b = path.get(i).getAsJsonObject(); segment = i - 1; break; }
                if (segment != z.pathSegment && str(z.area, "hit", "once").equals("per_leg")) {
                    z.hit.clear(); z.selfHit = false;
                    if (bool(z.area, "penetrationPerLeg", false)) z.impactScale = 1;
                }
                z.pathSegment = segment;
                double t = Math.clamp((age - num(a, "tick", 0)) / Math.max(1, num(b, "tick", 0) - num(a, "tick", 0)), 0, 1);
                Vec3 pa = local(z.origin, z.pathDirection, a), pb = local(z.origin, z.pathDirection, b); next = pa.lerp(pb, t);
                if (z.reflectionNormal != null) next = next.subtract(z.reflectionNormal.scale(2 * next.subtract(z.reflectionPoint).dot(z.reflectionNormal))).add(z.reflectionNormal.scale(.06));
            }
        }
        if ((anchor.equals("projectile") || anchor.equals("path")) && !owner.level().hasChunkAt(net.minecraft.core.BlockPos.containing(next))) return false;
        if ((anchor.equals("projectile") || anchor.equals("path")) && z.projectile.blockByWalls()) {
            double collisionHeight = num(z.area, "originHeight", -1) < 0 ? .5 : 0;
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
                    z.until = now + (long) Math.ceil(next.distanceTo(z.origin) / Math.max(.01, z.returnSpeed)) + 1;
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
                }
            }
        }
        z.center = next;
        if (redirect) showRegion(z, Wire.REGION_REDIRECT, now);
        return true;
    }
    private void scan(Zone z, long now) {
        boolean repeat = str(z.area, "hit", "once").equals("repeat"), aura = z.area.has("aura");
        if (aura) z.seenMembers.clear();
        if (repeat && !aura) { z.hit.clear(); z.selfHit = false; }
        boolean moving = Set.of("projectile", "path").contains(str(z.area, "anchor", "fixed"));
        var targets = moving && str(z.area, "shape", "sphere").equals("sphere")
                ? z.projectile.sweep(owner, z.previous, z.center, num(z.area, "radius", .5), z.surface, bool(z.area, "crossLayers", false)).stream()
                        .limit(Math.clamp(integer(z.area, "maxTargets", 64), 1, 64)).toList()
                : ArenaFields.targets(owner, z.area, z.center, z.previous, z.direction, z.surface, target -> moving
                        ? z.projectile.blocksBody(owner, target) : arr(z.skill, "effects").asList().stream().anyMatch(item -> {
                            String selection = str(item.getAsJsonObject(), "target", "self");
                            return selection.equals("self") ? target == owner : ArenaFields.recipient(owner, target, selection);
                        }));
        boolean selfEligible = matches(obj(z.skill, "condition"), null, now);
        for (var target : targets) {
            if (!valid()) return;
            if (bool(z.area, "lockedTargetOnly", false) && target != z.lock) continue;
            if (moving && !z.projectile.blocksBody(owner, target)) continue;
            if (moving && z.hit.contains(target.getUUID()) && !repeat) continue;
            if (moving && !z.projectile.canDamage(owner, target)) {
                if (z.projectile.blockByActors() && target != owner) { stop(z, 0, now); return; }
                continue;
            }
            if (moving && bool(z.area, "penetrationPerLeg", false) && !z.hit.isEmpty()
                    && z.projectile.stopsAfter(z.hit.size() - 1)) continue;
            if (!matchesSkill(z.skill, target, now)) continue;
            Vec3 sightOrigin = z.center.add(0, .15, 0);
            if (moving && ArenaGeometry.usePlanar(owner))
                sightOrigin = ArenaGeometry.contact(owner, target, z.previous, z.center, num(z.area, "radius", .5));
            if (!str(z.area, "occlusion", "sight").equals("ignore")
                    && !ArenaFields.sight(owner, sightOrigin, ArenaGeometry.actorCenter(owner, target))) continue;
            boolean targeted = aura || !z.hit.contains(target.getUUID());
            if (targeted) {
                if (moving && ArenaStatuses.interceptProjectile(target)) { stop(z, 0, now); return; }
                z.skill.addProperty("_impactScale", z.impactScale);
                int previousHits = z.hit.size();
                apply(z.id, z.skill, target, z.rank, !z.selfHit, true, z.center, z, now);
                if (!aura) { z.hit.add(target.getUUID()); z.selfHit = true; }
                if (moving && z.projectile.stopsAfter(previousHits) && !bool(z.area, "penetrationPerLeg", false)) { stop(z, 0, now); return; }
                if (moving) z.impactScale *= z.projectile.falloff();
            }
            selfEligible = true;
        }
        if (!z.selfHit && selfEligible) { apply(z.id, z.skill, null, z.rank, true, false, z.center, z, now); z.selfHit = !aura; }
        String linkedPassive = str(z.skill, "linkedPassive", "");
        if (!linkedPassive.isEmpty() && !z.linkedResolved && selfEligible && !ArenaStatuses.has(owner, "break_passive")) {
            z.linkedResolved = true;
            activate(linkedPassive, obj(skills, linkedPassive), null, now, z.center, z.direction);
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
    private boolean matches(JsonObject c, LivingEntity other, long now) {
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
            case "effect" -> target != null && ArenaStatuses.recent(target, key, value, now);
            case "surface_tag" -> target != null && ArenaFields.onSurface(target, key);
            case "in_water" -> target != null && target.isInWater();
            case "own_area" -> target == owner && zones.stream().anyMatch(zone -> zone.id.equals(key) && zone.until > now
                    && ArenaFields.inside(owner, zone.area, zone.center, zone.previous, zone.direction, owner, zone.surface));
            case "wall_nearby" -> target != null && ArenaFields.nearTaggedWall(target, key) && ArenaStatuses.canDash(target);
            case "solid_wall_nearby" -> target != null && ArenaFields.nearSolidWall(target, value);
            case "health_below" -> target != null && target.getHealth() < target.getMaxHealth() * value;
            case "resource_at_least" -> target instanceof ServerPlayer p && ArenaServer.resource(p) >= value;
            case "cast_resource_at_least" -> cast != null && cast.resourceBeforeCost >= value;
            case "cast_strength_at_least" -> cast != null && cast.strength + 1e-8 >= value;
            case "cast_time_at_least" -> cast != null && now - cast.started >= value;
            case "consumed_buff" -> cast != null && !key.isEmpty() && cast.consumedBuff.equals(key);
            case "level_at_least" -> target instanceof ServerPlayer p && ArenaServer.level(p) >= value;
            case "distance_at_least" -> other != null && ArenaGeometry.centerDistanceSqr(owner, other) >= value * value;
            case "distance_at_most" -> other != null && ArenaGeometry.centerDistanceSqr(owner, other) <= value * value;
            case "sprinting" -> target != null && target.isSprinting() && !target.isShiftKeyDown();
            case "moving" -> target != null && !target.isShiftKeyDown()
                    && (target == owner && walkedThisTick || target.getDeltaMovement().horizontalDistanceSqr() > .0004);
            case "chance" -> ThreadLocalRandom.current().nextDouble() < value;
            case "looking_at" -> {
                LivingEntity seen = target == owner ? other : owner;
                yield target != null && seen != null && target != seen && target.getLookAngle().dot(seen.getEyePosition().subtract(target.getEyePosition()).normalize()) >= Math.cos(Math.toRadians(value)) && ArenaFields.sight(owner, target.getEyePosition(), seen.getEyePosition());
            }
            default -> false;
        };
    }
    private double passiveValue(String key, int rank, double fallback) {
        return SkillValues.passiveValue(hero, key, rank, fallback);
    }
    private double magnitude(String id, JsonObject effect, int rank, LivingEntity target) {
        var scaling = obj(effect, "scaling");
        double missingHealth = Math.max(0, owner.getMaxHealth() - owner.getHealth());
        double dynamic = num(scaling, "ownerMaxHealth", 0) * owner.getMaxHealth()
                + num(scaling, "ownerMissingHealth", 0) * missingHealth
                + num(scaling, "resource", 0) * ArenaServer.resource(owner)
                + num(scaling, "attackSpeed", 0) * ArenaServer.stat(owner, "attack_speed");
        if (target != null) dynamic += num(scaling, "targetMaxHealth", 0) * target.getMaxHealth()
                + num(scaling, "targetMissingHealth", 0) * Math.max(0, target.getMaxHealth() - target.getHealth());
        double base = SkillValues.baseMagnitude(hero, heroId, id, effect, rank);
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
        boolean passive = !MANUAL.contains(str(skill, "trigger", "cast")); int index = 0;
        boolean damageHit = false;
        boolean leased = aura != null && aura.area.has("aura");
        boolean blocked = other != null && cast.blockedSpells.contains(other.getUUID());
        boolean spellChecked = blocked;
        double shieldedMultiplier = num(skill, "shieldedDamageMultiplier", 1);
        if (other == null || shieldedMultiplier == 1 || ArenaStatuses.shieldAmount(other) <= 0) shieldedMultiplier = 1;
        for (var item : arr(skill, "effects")) {
            if (!valid() || effectsInChain >= 2048) return;
            var effect = item.getAsJsonObject(); String selection = str(effect, "target", "self"), type = str(effect, "type", ""); boolean isSelf = selection.equals("self");
            int effectIndex = index++;
            if (bool(effect, "firstPulse", false) != (aura != null && aura.starting)) continue;
            if (bool(effect, "finishOnly", false) != (aura != null && aura.finishing)) continue;
            if (isSelf ? !self : !targeted || other == null) continue;
            if (!isSelf && blocked) continue;
            if (bool(effect, "requireHit", false) && !damageHit) continue;
            if (leased && isSelf && (other != owner || !ArenaFields.inside(owner, aura.area, center, center, aura.direction, owner, aura.surface))) continue;
            boolean lethalRefund = type.equals("cooldown") && damageHit && bool(effect, "requireHit", false)
                    && str(effect, "recipient", "target").equals("self");
            if ((!ArenaFields.recipient(owner, other, selection) && !lethalRefund)
                    || !matches(obj(effect, "condition"), other, now, cast)) continue;
            LivingEntity target = isSelf ? owner : other;
            if (target == null || !target.isAlive() && !lethalRefund) continue;
            EffectTarget once = bool(effect, "oncePerCast", false)
                    ? new EffectTarget(effectIndex, bool(effect, "onceAcrossTargets", false) ? owner.getUUID() : target.getUUID()) : null;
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
            if (!isSelf && !passive && !spellChecked && !type.equals("visual")) {
                spellChecked = true;
                if (ArenaStatuses.blockSpell(owner, target)) {
                    blocked = true;
                    if (cast.blockedSpells.size() < 256) cast.blockedSpells.add(target.getUUID());
                    continue;
                }
            }
            boolean damageEffect = Set.of("damage", "blink_strike", "chain_damage", "execute").contains(type);
            if ((damageEffect || type.equals("shield")) && !bool(effect, "chainSecondaryOnly", false))
                amount *= num(skill, "_castScale", 1) * num(skill, "_impactScale", 1);
            if (damageEffect && !passive && !isSelf && hero.has("resourceSpellBoost") && !ArenaStatuses.has(owner, "break_passive")) {
                var boost = obj(hero, "resourceSpellBoost");
                double resource = ArenaServer.resource(owner);
                if (resource >= num(boost, "minimum", 0) && resource < num(boost, "maximum", 0))
                    amount *= num(boost, "multiplier", 1);
            }
            if (!isSelf && type.equals("damage")) amount *= shieldedMultiplier;
            effectsInChain++;
            boolean done;
            if (effect.has("allyRadius")) {
                boolean useCenter = bool(effect, "useCenter", false);
                Vec3 source = useCenter ? center : owner.position();
                double surface = useCenter ? aura == null ? ArenaCombatLayers.floor(owner, source) : aura.surface : ArenaCombatLayers.surface(owner);
                done = applyNearbyAllies(id, effect, source, surface, bool(obj(skill, "area"), "crossLayers", false), rank, passive, cast, now);
            } else if (leased && type.equals("buff")) {
                double scale = auraScale(aura, target, rank);
                done = ArenaStatuses.apply(owner, target, str(effect, "key", ""), amount * scale, Math.max(integer(effect, "duration", 0), integer(aura.area, "every", 4) + integer(obj(aura.area, "aura"), "linger", 0) + 2), integer(effect, "stacks", 1), lease, scale, passive, now);
                if (done) {
                    String membership = target.getUUID() + "/" + lease;
                    aura.members.put(membership, target); aura.seenMembers.add(membership);
                }
            } else done = effect(id, effect, target, amount, rank, center, passive, now,
                    other != null && (damageHit && bool(effect, "requireHit", false)
                            || Set.of("attack", "offensive_hit", "support_hit", "basic_hit_or_blink", "hurt", "shield_absorbed", "kill")
                            .contains(str(skill, "trigger", ""))) ? other : target);
            if (done && once != null) cast.completed.add(once);
            if (done && damageEffect) {
                damageHit = true;
                if (earlyOffensiveHit && !passive && other != null && other != owner && !cast.offensiveReaction)
                    cast.offensiveReaction = offensiveHit(other, now);
            }
            if (done && !passive && !isSelf && other instanceof ServerPlayer allyOrEnemy
                    && ((damageEffect && selection.equals("enemy")) || (type.equals("heal") && selection.equals("ally"))))
                supportHit(allyOrEnemy, cast, now);
            if (done && !str(effect, "tag", "").isEmpty() && target.isAlive()) ArenaStatuses.tag(target, str(effect, "tag", ""), now);
        }
        if (damageHit && skill.has("travel")) mountedImpact(other, now);
        if (!earlyOffensiveHit && !passive && damageHit && other != null && other != owner && !cast.offensiveReaction)
            cast.offensiveReaction = offensiveHit(other, now);
    }
    private void supportHit(ServerPlayer target, CastLease cast, long now) {
        if (hasSupportReaction && !cast.supportReaction && ArenaServer.active(target))
            cast.supportReaction = trigger("support_hit", target, now);
    }

    private boolean applyNearbyAllies(String id, JsonObject effect, Vec3 center, double surface, boolean crossLayers,
                                     int rank, boolean passive, CastLease cast, long now) {
        double radius = num(effect, "allyRadius", 0);
        int count = integer(effect, "allyCount", 64);
        boolean planar = ArenaGeometry.usePlanar(owner);
        var allies = owner.level().getEntitiesOfClass(ServerPlayer.class, ArenaGeometry.searchBox(owner, center, center, radius),
                ally -> ArenaFields.recipient(owner, ally, "ally") && (planar
                        ? (crossLayers || ArenaCombatLayers.same(surface, ally)) && ally.position().subtract(center).horizontalDistanceSqr() <= radius * radius
                        : ally.distanceToSqr(center) <= radius * radius));
        allies.sort(Comparator.<ServerPlayer>comparingDouble(ally -> ally.getHealth() / ally.getMaxHealth())
                .thenComparingInt(ServerPlayer::getId));
        boolean applied = false;
        for (int index = 0; index < Math.min(count, allies.size()); index++) {
            ServerPlayer ally = allies.get(index);
            if (!effect(id, effect, ally, magnitude(id, effect, rank, ally), rank, center, passive, now)) continue;
            applied = true;
            if (!passive && str(effect, "type", "").equals("heal")) supportHit(ally, cast, now);
        }
        return applied;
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
        if (Set.of("pull", "knockback").contains(type) && !ArenaStatuses.canDisplace(target)) return false;
        return switch (type) {
            case "damage" -> {
                String damage = key.isEmpty() ? "physical" : key;
                String anchor = str(obj(skills.getAsJsonObject(id), "area"), "anchor", "fixed");
                if (!damage.equals("true") && Set.of("path", "projectile").contains(anchor)) damage += "_projectile";
                if (target == owner && damage.equals("true")) yield ArenaServer.trueSelfDamage(owner, amount);
                yield amount > 0 && ArenaServer.damage(owner, target, amount, damage, false, id);
            }
            case "chain_damage" -> chainDamage(target, amount, key, id, e, now);
            case "heal" -> {
                if (amount <= 0) yield false;
                float before = target.getHealth();
                ArenaServer.heal(owner, target, amount);
                yield target.getHealth() > before;
            }
            case "shield" -> ArenaStatuses.shield(owner, target, amount, duration, str(e, "shieldMode", "timed"),
                    num(e, "decayPerSecond", 0), stacks, now, id, str(e, "shieldKey", ""),
                    str(e, "shieldType", "universal"), str(e, "stackPolicy", "replace"), passive, bool(e, "projectileOnly", false));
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
                    boolean refilled = recipient.lifecycle.refillCharge(key, now);
                    ArenaHitFeedback.benefit(owner, beneficiary, origin, "cooldown",
                            Math.max(0, before - Math.max(now, recipient.lifecycle.ready(key, now))) / 20.0, key);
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
            case "buff" -> {
                if (e.has("summonStacks")) {
                    var config = obj(e, "summonStacks");
                    int count = summons.count(str(config, "type", ""), num(config, "radius", 14), now);
                    if (count == 0) yield ArenaStatuses.remove(target, key);
                    yield ArenaStatuses.apply(owner, target, key, amount, duration, Math.min(count, integer(config, "max", 5)),
                            id + "/summons", 1, passive, now);
                }
                double scale = 1;
                if (passive && key.equals("blaze_rods")) scale = passiveValue("armor", Math.min(4, 1 + Math.max(0, ArenaServer.level(owner) - 1) / 5), 16) / 16;
                if (passive && key.equals("wither_blue_mail_060")) scale = passiveValue("projectile_reduction_percent", Math.min(4, 1 + Math.max(0, ArenaServer.level(owner) - 1) / 5), 55) / 55;
                Vec3 grabCenter = bool(e, "grabToCenter", false) ? center : null;
                yield ArenaStatuses.apply(owner, target, key, amount, duration, stacks, "", scale, passive, now, grabCenter);
            }
            case "remove_buff" -> ArenaStatuses.remove(target, key);
            case "toggle_buff" -> ArenaStatuses.toggle(owner, target, key, amount, duration, stacks, passive, now);
            case "cleanse" -> ArenaStatuses.cleanse(target, key.isEmpty() ? "debuff" : key);
            case "slow" -> ArenaStatuses.apply(owner, target, "slow", amount, duration, 1, "", 1, passive, now);
            case "resource" -> {
                if (!(target instanceof ServerPlayer p)) yield false;
                double before = ArenaServer.resource(p); ArenaServer.resource(p, amount);
                double delta = ArenaServer.resource(p) - before;
                ArenaHitFeedback.benefit(owner, p, origin, "resource", delta, str(obj(hero, "resource"), "type", "energy"));
                yield delta != 0;
            }
            case "break_shield" -> ArenaStatuses.breakShield(target, amount);
            case "terrain" -> (e.has("ringRadius")
                    ? ArenaFields.terrainRing(owner, key, center, num(e, "ringRadius", 3.6), duration, now, id)
                    : ArenaFields.terrain(owner, key, duration, now, id)) != null;
            case "break_wall" -> ArenaFields.breakWall(owner) != null;
            case "visual" -> { ArenaServer.fx(owner, "visual:" + key, target.position(), owner.getLookAngle(), Math.max(6, duration)); yield true; }
            case "recoil", "dash", "knockback", "pull" -> {
                if ((type.equals("knockback") || type.equals("pull")) && !ArenaStatuses.canDisplace(target)) yield false;
                Vec3 dir = type.equals("pull") ? center.subtract(target.position()).multiply(1, 0, 1).normalize() : owner.getLookAngle().multiply(1, 0, 1).normalize();
                if (type.equals("knockback") && bool(e, "radial", false)) dir = target.position().subtract(center).multiply(1, 0, 1).normalize();
                if (type.equals("recoil")) dir = dir.scale(-1);
                if (amount <= 0 || dir.lengthSqr() < .0001) yield false;
                if (target instanceof ServerPlayer player)
                    yield ServerMotion.impulse(player, dir, Math.min(3.5, amount * (player == owner && MOBILITY.contains(type)
                                    ? SkillValues.movementScale(skills.getAsJsonObject(id)) : 1)),
                            player == owner ? ArenaServer.inputSequence(owner) : 0,
                            player == owner && (type.equals("dash") || type.equals("recoil")));
                target.setDeltaMovement(dir.scale(Math.min(3.5, amount)).add(0, type.equals("dash") || type.equals("recoil") ? .25 : .12, 0)); target.hurtMarked = true; yield true;
            }
            case "blink" -> {
                JsonObject skill = skills.getAsJsonObject(id);
                yield blink(key, amount * SkillValues.movementScale(skill), duration, now, bool(skill, "blinkOverWall", false));
            }
            case "blink_strike" -> {
                boolean planar = ArenaGeometry.usePlanar(owner);
                if (target == owner || target.level() != owner.level() || planar && !ArenaCombatLayers.same(owner, target)
                        || !ArenaFields.sight(owner, owner.getEyePosition(), planar ? ArenaGeometry.actorCenter(owner, target) : target.getEyePosition())) yield false;
                Vec3 feet = planar ? new Vec3(target.getX(), ArenaCombatLayers.surface(target), target.getZ()) : target.position();
                var dir = target.getLookAngle().multiply(1, 0, 1).normalize(); Vec3 to = floor(feet.subtract(dir.scale(1.5)));
                yield to != null && skillBlink(to, now) && target.isAlive()
                        && (planar ? ArenaGeometry.centerInRange(owner, target, 4, false) : owner.distanceToSqr(target) <= 16)
                        && ArenaServer.damage(owner, target, amount, key.isEmpty() ? "physical" : key, false, id);
            }
            case "function" -> objects.function(target, key, rank, amount, center, now);
            case "object" -> objects.create(key, amount, center, obj(e, "object"), now, id);
            default -> throw new IllegalStateException("Unsupported configured effect: " + type);
        };
    }
    boolean reduceCooldown(String skill, double seconds, double percent, long now) {
        return reduceCooldown(skill, seconds, percent, now, owner, owner);
    }
    private boolean reduceCooldown(String skill, double seconds, double percent, long now, ServerPlayer source, LivingEntity origin) {
        long readyBefore = Math.max(cooldowns.getOrDefault(skill, now), lifecycle.ready(skill, now));
        long ticks = Math.max(0, (long)Math.ceil(seconds * 20));
        long before = cooldowns.getOrDefault(skill, now);
        long after = now + Math.max(0, (long)Math.ceil(Math.max(0, before - now) * (1 - percent)) - ticks);
        if (after < before) cooldowns.put(skill, after);
        boolean reduced = lifecycle.reduce(skill, ticks, percent, now) || after < before;
        long readyAfter = Math.max(cooldowns.getOrDefault(skill, now), lifecycle.ready(skill, now));
        ArenaHitFeedback.benefit(source, owner, origin, "cooldown", Math.max(0, readyBefore - Math.max(now, readyAfter)) / 20.0, skill);
        return reduced;
    }
    private boolean chainDamage(LivingEntity first, double amount, String type, String id, JsonObject effect, long now) {
        Set<UUID> seen = new HashSet<>();
        LivingEntity target = first;
        boolean applied = false;
        boolean secondaryOnly = bool(effect, "chainSecondaryOnly", false);
        for (int hop = 0; hop < 3 && target != null && valid(); hop++) {
            if (hop > 0 || !secondaryOnly) {
                if (!ArenaServer.damage(owner, target, amount, type.isEmpty() ? "magic" : type, false, id)) break;
                for (var value : arr(effect, "chainBuffs")) {
                    var buff = value.getAsJsonObject();
                    ArenaStatuses.apply(owner, target, str(buff, "key", ""), num(buff, "amount", 0),
                            integer(buff, "duration", 20), 1, "", 1, false, now);
                }
                applied = true;
            }
            seen.add(target.getUUID());
            if (hop == 2) break;
            LivingEntity source = secondaryOnly ? first : target;
            Vec3 previous = lockSightPoint(source);
            boolean planar = ArenaGeometry.usePlanar(owner);
            boolean crossLayers = bool(obj(obj(skills, id), "area"), "crossLayers", false);
            java.util.function.ToDoubleFunction<LivingEntity> distance = next -> {
                Vec3 delta = lockSightPoint(next).subtract(previous);
                return planar ? delta.horizontalDistanceSqr() : delta.lengthSqr();
            };
            target = owner.level().getEntitiesOfClass(LivingEntity.class, ArenaGeometry.searchBox(owner, previous, previous, 4),
                            t -> ArenaFields.recipient(owner, t, "enemy") && !seen.contains(t.getUUID())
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
    private boolean blink(String mode, double amount, int duration, long now, boolean crossWall) {
        if (mode.equals("return")) {
            if (returnAnchor == null || returnUntil <= now || owner.position().distanceToSqr(returnAnchor) > 32 * 32) return false;
            boolean done = skillBlink(returnAnchor, now); if (done) returnAnchor = null; return done;
        }
        Vec3 from = owner.position(), direction = owner.getLookAngle().multiply(1, 0, 1).normalize();
        if (direction.lengthSqr() < .0001) return false;
        if (crossWall) {
            Vec3 destination = ServerMotion.wallBlinkDestination(owner, direction, amount, this::floor);
            if (destination == null || !ServerMotion.commitWallBlink(owner, destination, ArenaServer.inputSequence(owner))) return false;
            if (mode.equals("depart")) { returnAnchor = from; returnUntil = now + Math.max(1, duration); }
            trigger("skill_blink", null, now);
            return true;
        }
        for (double distance = Math.min(32, amount); distance >= 1; distance -= .5) {
            var guess = from.add(direction.scale(distance));
            if (!owner.level().hasChunkAt(net.minecraft.core.BlockPos.containing(guess)) || !ArenaFields.sight(owner, from.add(0, .9, 0), guess.add(0, .9, 0))) continue;
            Vec3 to = floor(guess); if (to != null && skillBlink(to, now)) {
                if (mode.equals("depart")) { returnAnchor = from; returnUntil = now + Math.max(1, duration); }
                return true;
            }
        }
        return false;
    }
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
        endChannelBuff(z.skill);
        showRegion(z, Wire.REGION_END, now);
        ArenaServer.cue(owner, z.id, Wire.CUE_FIELD_END, z.serial, z.center, Vec3.ZERO, 0, cueFlags(z.rank, z.effects));
        if (!z.released) ArenaServer.cue(owner, z.id, Wire.CUE_CANCEL, z.serial, z.center, Vec3.ZERO, 0, cueFlags(z.rank, z.effects));
        for (var row : z.members.entrySet()) ArenaStatuses.releaseLease(row.getValue(), row.getKey().substring(row.getKey().indexOf('/') + 1), linger, now);
        z.members.clear();
    }
    public boolean deflect() { return objects.deflect(ArenaServer.now()); }
    @Override public void close() {
        if (closed) return; closed = true;
        interruptChannels(clock, false); charging.clear();
        for (var z : List.copyOf(zones)) stop(z, 0, clock);
        objects.close(); summons.close(); ArenaFields.clearSource(owner); ArenaStatuses.clearSource(owner); returnAnchor = null;
    }
}
