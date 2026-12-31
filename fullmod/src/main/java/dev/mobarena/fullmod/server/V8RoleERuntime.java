package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.engine.EnginePhysics;
import dev.mobarena.fullmod.movement.ClimbSurface;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Per-ArenaSkills v8 role state. No static owner registry or client authority. */
public final class V8RoleERuntime implements AutoCloseable {
    public static final String HORSE_FRACTURE = "skeleton_horse_rider_fracture";
    public static final String HORSE_HASTE = "skeleton_horse_rider_slow_immunity_v8";
    public static final String SPIDER_AMBUSH = "spider_ambush_v6";
    private static final Set<String> HARD = Set.of("stun", "suppression", "airborne", "grab", "charm", "fear", "taunt", "sleep", "root", "tether");

    private final ServerPlayer owner;
    private final ServerLevel world;
    private final ArenaSkills skills;
    private final ArenaCatalog.Snapshot generation;
    private final JsonObject hero;
    private final String heroId;
    /** Repair spends its only contact before spell blocking, even if the charge keeps moving. */
    static final class ChargeContact {
        private boolean spent;

        <T> T first(Supplier<List<T>> sweep, Comparator<? super T> order) {
            if (spent) return null;
            var candidates = sweep.get();
            if (candidates.isEmpty()) return null;
            spent = true;
            return Collections.min(candidates, order);
        }
    }

    private static final class AcceleratingCharge {
        final Vec3 origin, dir;
        final int rank, serial, durationTicks;
        final long startTick;
        final double totalDistance, halfWidth;
        Vec3 prevPos;
        final ChargeContact contact = new ChargeContact();
        AcceleratingCharge(Vec3 origin, Vec3 dir, int rank, int serial, long startTick, int durationTicks, double totalDistance, double halfWidth) {
            this.origin = origin; this.dir = dir; this.rank = rank; this.serial = serial;
            this.startTick = startTick; this.durationTicks = durationTicks;
            this.totalDistance = totalDistance; this.halfWidth = halfWidth;
            this.prevPos = origin;
        }
    }

    private static final class WallSlamWatch {
        final LivingEntity target;
        final int serial;
        final long untilTick;
        WallSlamWatch(LivingEntity target, int serial, long untilTick) {
            this.target = target; this.serial = serial; this.untilTick = untilTick;
        }
    }

    /** A blocked contact consumes that beast's attempt, but never half of a pincer. */
    static final class PincerHits {
        private final Set<UUID> playerHits = new HashSet<>();
        private final Set<UUID> companionHits = new HashSet<>();
        private final Set<UUID> attempts = new HashSet<>();

        boolean tryCompanion(UUID target) { return attempts.add(target); }
        boolean playerHit(UUID target) { return playerHits.add(target) && companionHits.contains(target); }
        boolean companionHit(UUID target) { return companionHits.add(target) && playerHits.contains(target); }
    }

    private static final class CompanionStampede {
        final Vec3 farEnd, backDir;
        final int rank, serial, durationTicks;
        final long startTick;
        final double halfDistance, halfWidth;
        Vec3 prevPos;
        final PincerHits hits = new PincerHits();
        CompanionStampede(Vec3 farEnd, Vec3 backDir, int rank, int serial, long startTick, int durationTicks, double halfDistance, double halfWidth) {
            this.farEnd = farEnd; this.backDir = backDir; this.rank = rank; this.serial = serial;
            this.startTick = startTick; this.durationTicks = durationTicks;
            this.halfDistance = halfDistance; this.halfWidth = halfWidth;
            this.prevPos = farEnd;
        }
    }

    private final Map<String, Set<UUID>> hitTargets = new HashMap<>();
    private final List<WallSlamWatch> wallWatches = new ArrayList<>();
    private AcceleratingCharge ravagerCharge;
    private CompanionStampede companionStampede;
    private Vec3 previousPosition;
    private long lastTick = Long.MIN_VALUE, lastMoved = Long.MIN_VALUE, nextSprintGain, sprintUntil;
    private double momentum, sentenceMultiplier = 1;
    private boolean wasConcealed, resolvingBonus, closed, momentumMoving;
    private long spiderAmbushReadyAt;
    private long spiderLastCombatAt = Long.MIN_VALUE / 4;
    private MobEffectInstance climbLift;
    private double climbStartY;
    private long climbCooldownUntil = Long.MIN_VALUE;
    private final RiderMomentum rider = new RiderMomentum();

    public V8RoleERuntime(ServerPlayer owner, JsonObject hero, ArenaSkills skills) {
        this.owner = owner; this.world = owner.level(); this.hero = hero; this.skills = skills;
        this.generation = ArenaCatalog.snapshot(); this.heroId = str(hero, "id", ArenaServer.heroId(owner));
        this.previousPosition = owner.position();
    }

    private boolean valid() {
        var combat = ArenaServer.combat(owner);
        return !closed && owner.isAlive() && !owner.isRemoved() && !owner.isSpectator()
                && owner.level() == world && generation == ArenaCatalog.snapshot()
                && combat != null && combat.skills() == skills && heroId.equals(ArenaServer.heroId(owner));
    }
    private boolean passiveActive() {
        return valid() && ArenaServer.level(owner) > 0 && !ArenaStatuses.has(owner, "break_passive");
    }
    public boolean ridingForAttack() { return heroId.equals("skeleton_horse_rider") && passiveActive(); }
    public double riderMomentum() { return ridingForAttack() ? rider.fraction() : 0; }
    public double ravagerMomentum() { return heroId.equals("ravager") && passiveActive() ? momentum : 0; }
    /** Signed points/second from the same motion sample and wait clock as tick. */
    public double ravagerMomentumRate() {
        if (!heroId.equals("ravager") || !passiveActive()) return 0;
        if (momentumMoving) return momentum < 100 ? 10 : 0;
        return momentum > 0 && lastMoved != Long.MIN_VALUE && lastTick - lastMoved >= EngineClock.legacyTicksToEngine(40) ? -10 : 0;
    }
    public double riderAttackMultiplier() { return ridingForAttack() ? rider.attackMultiplier() : 1; }
    public double riderMoveSpeedMultiplier() { return 1; } // E grants haste via the status system.
    public double damageMultiplier(String id, long now) {
        return valid() && heroId.equals("skeleton_horse_rider") && id.equals("sentence") ? sentenceMultiplier : 1;
    }

    private boolean hardControlled() { return HARD.stream().anyMatch(key -> ArenaStatuses.has(owner, key)); }
    private void clearMomentum() { momentum = 0; rider.reset(); }
    private void gain(double amount) {
        if (!passiveActive() || amount <= 0) return;
        boolean wasReady = momentum >= 100;
        momentum = Math.clamp(momentum + amount, 0, 100);
        if (!wasReady && momentum >= 100 && heroId.equals("ravager"))
            ArenaSkills.confirmedPassive(owner, owner, ArenaServer.now(owner), true);
    }

    public void tick(long now) {
        if (!valid()) return;
        if (lastTick == now) return;
        long elapsed = lastTick == Long.MIN_VALUE ? 1 : Math.clamp(now - lastTick, 0L, 5L * EngineClock.scale());
        lastTick = now;
        Vec3 position = owner.position();
        double step = position.subtract(previousPosition).horizontalDistanceSqr();
        previousPosition = position;
        double minStep = .002 / EngineClock.scale();
        boolean moving = step >= minStep * minStep && step <= 4 && ArenaStatuses.canMove(owner);
        momentumMoving = moving;
        if (!passiveActive()) {
            clearMomentum();
            stopClimb();
            wasConcealed = false;
            // Breaking the passive cannot suspend an ongoing charge or its companion.
            if (!heroId.equals("ravager")) return;
        }
        if (heroId.equals("ravager")) {
            if (lastMoved == Long.MIN_VALUE) lastMoved = now;
            if (moving) { lastMoved = now; gain(EngineClock.perLegacyTickToEngine(.5) * elapsed); }
            else if (lastMoved != Long.MIN_VALUE && now - lastMoved >= EngineClock.legacyTicksToEngine(40))
                momentum = Math.max(0, momentum - EngineClock.perLegacyTickToEngine(.5) * elapsed);
            tickRavagerCharge(now);
            tickWallWatches(now);
            tickCompanionStampede(now);
        } else if (heroId.equals("skeleton_horse_rider")) {
            rider.control(hardControlled());
            if (moving) rider.run(elapsed / (double) EngineClock.targetTps());
        } else if (heroId.equals("spider") || climbLift != null) pollSpider(now, moving);
    }

    public void onCast(String id, long now) {
        onCast(id, 1, owner.position(), owner.getLookAngle(), 0, now);
    }

    public void onCast(String id, int rank, Vec3 origin, Vec3 heading, int serial, long now) {
        if (!valid()) return;
        hitTargets.remove(id);
        if (heroId.equals("skeleton_horse_rider")) {
            if (id.equals("sentence")) sentenceMultiplier = passiveActive() ? rider.chargeMultiplier() : 1;
        } else if (heroId.equals("ravager")) {
            if (id.equals("watch")) {
                Vec3 dir = heading.multiply(1, 0, 1);
                if (dir.lengthSqr() < 1e-6) dir = owner.getLookAngle().multiply(1, 0, 1);
                if (dir.lengthSqr() < 1e-6) dir = new Vec3(0, 0, 1);
                dir = dir.normalize();
                var watch = obj(obj(hero, "skills"), id);
                var area = obj(watch, "area");
                double totalLength = num(area, "length", 12);
                Vec3 farEnd = origin.add(dir.scale(totalLength));
                // The summoned companion Ravager charges the full corridor all the way back to the cast start origin!
                int ticks = Math.max(2, integer(obj(watch, "travel"), "ticks", 16));
                companionStampede = new CompanionStampede(farEnd, dir.scale(-1), Math.max(1, rank), serial, now,
                        EngineClock.legacyTicksToEngine(ticks), Math.max(0, totalLength), num(area, "width", 2) * .5);
            }
        } else if (heroId.equals("spider") && id.equals("molt")) {
            // This is an accepted instant cast; its self concealment effect is
            // applied in the same server call. Do not grant the attack yet.
            wasConcealed = true;
        }
    }

    /** Intercepts Ravager 3 (repair: accelerating battering ram) so velocity starts slow and accelerates with wall-slam stun. */
    public boolean startSpecial(String id, JsonObject skill, int rank, Vec3 origin, Vec3 heading, int serial, long now) {
        if (!valid() || !heroId.equals("ravager") || !id.equals("repair")) return false;
        Vec3 dir = heading.multiply(1, 0, 1);
        if (dir.lengthSqr() < 1e-6) dir = owner.getLookAngle().multiply(1, 0, 1);
        if (dir.lengthSqr() < 1e-6) dir = new Vec3(0, 0, 1);
        dir = dir.normalize();
        var area = obj(skill, "area");
        int ticks = EngineClock.legacyTicksToEngine(Math.clamp(integer(area, "duration", 12), 1, 60));
        ArenaServer.cue(owner, id, Wire.CUE_CAST, serial, origin, dir, ticks, 0);
        var charge = new AcceleratingCharge(owner.position(), dir, Math.max(1, rank), serial, now,
                ticks, num(area, "length", 6.5), num(area, "width", 1.8) * .5);
        ravagerCharge = ArenaStatuses.canDash(owner) && planChargeStep(charge, 0) ? charge : null;
        return true;
    }

    static double chargeDistance(double length, double fraction) {
        double f = Math.clamp(fraction, 0, 1);
        return length * (.28 * f + .72 * f * f);
    }

    // ServerMotion.move takes legacy ticks. At 60 Hz each one-tick plan must run all three
    // simulation steps before it is replaced, or the charge only travels a third as far.
    private boolean planChargeStep(AcceleratingCharge ch, long elapsed) {
        double fraction = (elapsed + EngineClock.scale()) / (double)ch.durationTicks;
        Vec3 goal = ch.origin.add(ch.dir.scale(chargeDistance(ch.totalDistance, fraction)));
        Vec3 current = owner.position();
        Vec3 ahead = new Vec3(goal.x, current.y, goal.z);
        if (!ArenaFields.sight(owner, current.add(0, .65, 0), ahead.add(0, .65, 0).add(ch.dir.scale(.55)))) return false;
        Vec3 step = snapGround(ahead, current.y);
        return step != null && ServerMotion.move(owner, step, 1, .02f, ArenaServer.inputSequence(owner), false);
    }

    private void tickRavagerCharge(long now) {
        AcceleratingCharge ch = ravagerCharge;
        if (ch == null) return;
        long elapsed = now - ch.startTick;
        if (elapsed <= 0) return;
        if (elapsed > ch.durationTicks || !ArenaStatuses.canDash(owner) || hardControlled()) {
            ravagerCharge = null;
            return;
        }
        Vec3 nextPos = owner.position();
        Vec3 moved = nextPos.subtract(ch.prevPos).multiply(1, 0, 1);
        if (moved.dot(ch.dir) <= 0 || moved.lengthSqr() > 2.25) {
            ravagerCharge = null;
            return;
        }
        // Only the distance already swept by the server-owned body can hit an enemy.
        LivingEntity target = ch.contact.first(() -> hostileInSegment(ch.prevPos, nextPos, ch.halfWidth),
                Comparator.comparingDouble((LivingEntity enemy) ->
                        ArenaGeometry.contactFraction(owner, enemy, ch.prevPos, nextPos, ch.halfWidth, false))
                        .thenComparingInt(LivingEntity::getId));
        if (target != null && !ArenaStatuses.blockSpell(owner, target)) {
            double ad = ArenaServer.stat(owner, "attack_damage");
            double damage = ravagerDamage(ravagerEffect("repair", "damage"), ch.rank, ad, owner.getMaxHealth());
            if (ArenaServer.damage(owner, target, damage, "physical", false, "repair")) {
                ArenaServer.cue(owner, "repair", Wire.CUE_IMPACT, ch.serial, target.position(), ch.dir, EngineClock.legacyTicksToEngine(8), 0);
                ravagerImpact(target, now);
                gain(20);
                if (target.isAlive() && ArenaStatuses.canDisplace(target)) {
                    double impulse = num(ravagerEffect("repair", "knockback"), "amount", 0);
                    if (impulse > 0) applyKnockbackWithWallSlam(target, ch.dir, impulse, ch.serial, now);
                }
            }
        }
        ch.prevPos = nextPos;
        if (elapsed >= ch.durationTicks || elapsed % EngineClock.scale() == 0 && !planChargeStep(ch, elapsed))
            ravagerCharge = null;
    }

    private void applyKnockbackWithWallSlam(LivingEntity target, Vec3 dir, double impulse, int serial, long now) {
        double distance = MotionCurve.dashDistance(impulse);
        Vec3 from = target.position();
        var lane = MatchUnits.laneMotion(owner, target);
        var clip = ArenaFields.clip(owner, from.add(0, 0.6, 0), from.add(0, 0.6, 0).add(dir.scale(distance)));
        if (clip.getType() != HitResult.Type.MISS) {
            double clearance = target.getBbWidth() * .5 + .05;
            double gap = Math.max(0, clip.getLocation().subtract(from).horizontalDistance() - clearance);
            Vec3 dest = from.add(dir.scale(gap));
            if (target instanceof ServerPlayer player) {
                if (gap > .05 && !ServerMotion.ravagerWallSlam(player, dest)) return;
            } else if (lane != null) {
                lane.travel(dest.subtract(from), 4, .06);
            } else {
                target.setDeltaMovement(dir.scale(EngineClock.perLegacyTickToEngine(0.55))
                        .add(0, EnginePhysics.scaleJumpPower(target.level(), 0.14F), 0));
                target.hurtMarked = true;
            }
            wallStun(target, now);
            ArenaServer.cue(owner, "repair", Wire.CUE_IMPACT, serial, dest, dir, EngineClock.legacyTicksToEngine(10), Wire.CUE_TERMINAL);
            return;
        }
        if (target instanceof ServerPlayer player) {
            ServerMotion.impulse(player, dir, impulse, 0, false);
        } else if (lane != null) {
            lane.impulse(dir, impulse, MotionCurve.DASH_ARC);
        } else {
            target.setDeltaMovement(dir.scale(EngineClock.perLegacyTickToEngine(impulse))
                    .add(0, EnginePhysics.scaleJumpPower(target.level(), 0.22F), 0));
            target.hurtMarked = true;
        }
        wallWatches.add(new WallSlamWatch(target, serial, now + EngineClock.legacyTicksToEngine(6)));
    }

    private void wallStun(LivingEntity target, long now) {
        int ticks = integer(obj(obj(hero, "skills"), "repair"), "wallStunTicks", 15);
        ArenaStatuses.apply(owner, target, "stun", 0, ticks, 1, "", 1, false, now);
    }

    private void tickWallWatches(long now) {
        if (wallWatches.isEmpty()) return;
        Iterator<WallSlamWatch> it = wallWatches.iterator();
        while (it.hasNext()) {
            WallSlamWatch w = it.next();
            if (!w.target.isAlive() || w.target.isRemoved() || now > w.untilTick) {
                it.remove();
                continue;
            }
            if (w.target.horizontalCollision) {
                wallStun(w.target, now);
                ArenaServer.cue(owner, "repair", Wire.CUE_IMPACT, w.serial, w.target.position(), Vec3.ZERO, EngineClock.legacyTicksToEngine(10), Wire.CUE_TERMINAL);
                it.remove();
            }
        }
    }

    private JsonObject ravagerEffect(String id, String type) {
        for (var row : arr(obj(obj(hero, "skills"), id), "effects")) {
            var effect = row.getAsJsonObject();
            if (str(effect, "type", "").equals(type)) return effect;
        }
        return new JsonObject();
    }

    // Special movement hits skip the ordinary zone resolver. Use the same rank and
    // stat coefficients so that the two halves of a pincer scale identically.
    static double ravagerDamage(JsonObject rule, int rank, double ad, double maxHealth) {
        return num(rule, "amount", 0) + (rank - 1) * num(rule, "perRank", 0)
                + num(rule, "adRatio", 0) * ad + num(obj(rule, "scaling"), "ownerMaxHealth", 0) * maxHealth;
    }

    private void tickCompanionStampede(long now) {
        CompanionStampede cs = companionStampede;
        if (cs == null) return;
        long elapsed = now - cs.startTick;
        if (elapsed <= 0) return;
        if (elapsed > cs.durationTicks) {
            // Keep tracker alive for 12 more ticks so player ravager can still trigger double-hit combo on enemies companion hit!
            if (elapsed > cs.durationTicks + EngineClock.legacyTicksToEngine(12)) companionStampede = null;
            return;
        }
        double frac = Math.clamp((double) elapsed / cs.durationTicks, 0.0, 1.0);
        Vec3 curPos = cs.farEnd.add(cs.backDir.scale(cs.halfDistance * frac));
        double ad = ArenaServer.stat(owner, "attack_damage");
        double damage = ravagerDamage(ravagerEffect("watch", "damage"), cs.rank, ad, owner.getMaxHealth());
        for (var value : arr(obj(obj(hero, "skills"), "watch"), "effects")) {
            var eff = value.getAsJsonObject();
            if (!"buff".equals(str(eff, "type", "")) || !"enemy".equals(str(eff, "target", ""))) continue;
        }
        var watchEffects = arr(obj(obj(hero, "skills"), "watch"), "effects");
        for (LivingEntity target : hostileInSegment(cs.prevPos, curPos, cs.halfWidth)) {
            if (!cs.hits.tryCompanion(target.getUUID()) || ArenaStatuses.blockSpell(owner, target)) continue;
            if (ArenaServer.damage(owner, target, damage, "physical", false, "watch", false, cs.prevPos)) {
                ArenaServer.cue(owner, "watch", Wire.CUE_IMPACT, cs.serial, target.position(), cs.backDir, EngineClock.legacyTicksToEngine(8), 0);
                if (target.isAlive()) {
                    for (var value : watchEffects) {
                        var eff = value.getAsJsonObject();
                        if (!"buff".equals(str(eff, "type", "")) || !"enemy".equals(str(eff, "target", ""))) continue;
                        ArenaStatuses.apply(owner, target, str(eff, "key", "slow"), num(eff, "amount", 0),
                                integer(eff, "duration", 11), 1, "", 1, false, now);
                    }
                    if (cs.hits.companionHit(target.getUUID())) {
                        triggerDoubleRavagerCombo(cs, target, now);
                    }
                }
            }
        }
        cs.prevPos = curPos;
    }

    private void triggerDoubleRavagerCombo(CompanionStampede cs, LivingEntity target, long now) {
        if (!target.isAlive() || resolvingBonus) return;
        resolvingBonus = true;
        try {
            double ad = ArenaServer.stat(owner, "attack_damage");
            var pincer = obj(obj(obj(hero, "skills"), "watch"), "pincer");
            double bonusDamage = ravagerDamage(pincer, cs.rank, ad, owner.getMaxHealth());
            if (!ArenaServer.damage(owner, target, bonusDamage, "physical", false, "watch")) return;
            if (target.isAlive()) {
                int ticks = integer(pincer, "duration", 45);
                int airborneTicks = integer(pincer, "airborneDuration", 22);
                ArenaStatuses.apply(owner, target, "armor_break", num(pincer, "armorBreak", 16), ticks, 1, "", 1, false, now);
                ArenaStatuses.apply(owner, target, "slow", num(pincer, "slow", .35), ticks, 1, "", 1, false, now);
                ArenaStatuses.apply(owner, target, "airborne", 0, airborneTicks, 1, "", 1, false, now);
            }
            ArenaServer.cue(owner, "watch", Wire.CUE_IMPACT, cs.serial, target.position().add(0, .1, 0), Vec3.ZERO, EngineClock.legacyTicksToEngine(12), Wire.CUE_TERMINAL);
        } finally {
            resolvingBonus = false;
        }
    }

    private Vec3 snapGround(Vec3 guess, double fallbackY) {
        if (!world.hasChunkAt(BlockPos.containing(guess))) return null;
        var ground = ArenaFields.clip(owner, guess.add(0, 1.1, 0), guess.add(0, -1.1, 0));
        if (ground.getType() != HitResult.Type.MISS && ground.getDirection() == net.minecraft.core.Direction.UP) {
            return new Vec3(guess.x, ground.getLocation().y, guess.z);
        }
        return new Vec3(guess.x, fallbackY, guess.z);
    }

    private List<LivingEntity> hostileInSegment(Vec3 a, Vec3 b, double halfWidth) {
        boolean planar = ArenaGeometry.usePlanar(owner);
        return world.getEntitiesOfClass(LivingEntity.class, ArenaGeometry.searchBox(owner, a, b, halfWidth),
                enemy -> ArenaFields.recipient(owner, enemy, "enemy")
                        && Double.isFinite(ArenaGeometry.contactFraction(owner, enemy, a, b, halfWidth, false))
                        && (!planar || ArenaCombatLayers.same(owner, enemy))
                        && ArenaFields.sight(owner, b.add(0, .65, 0), ArenaGeometry.actorCenter(owner, enemy)));
    }

    public void onTrigger(String trigger, LivingEntity target, long now) {
        if (!passiveActive()) return;
        if (heroId.equals("spider")) {
            if (trigger.equals("attack") || trigger.equals("hurt")) spiderLastCombatAt = now;
            if (trigger.equals("attack")) ArenaStatuses.breakConceal(owner);
            pollSpider(now, false);
            // The attack trigger can arm and consume Ambush on the same tick.
            if (trigger.equals("attack") && ArenaServer.hostilePair(owner, target)
                    && ArenaStatuses.stacks(owner, SPIDER_AMBUSH) > 0)
                spiderAmbushReadyAt = now + EngineClock.secondsToTicks(4.5, world);
        }
        if (trigger.equals("attack") && ArenaServer.hostilePair(owner, target)) {
            if (heroId.equals("ravager")) ravagerImpact(target, now);
            else if (heroId.equals("skeleton_horse_rider")) horseImpact("attack", target, now);
        }
    }

    private boolean firstHit(String id, LivingEntity target) {
        Set<UUID> seen = hitTargets.computeIfAbsent(id, ignored -> new HashSet<>());
        return seen.size() < 64 && seen.add(target.getUUID());
    }
    void onRavagerWatchHit(int serial, LivingEntity target, long now) {
        if (!valid() || resolvingBonus || !ArenaServer.hostilePair(owner, target)) return;
        gain(25);
        CompanionStampede cs = companionStampede;
        // A fresh no-cooldown cast cannot complete the previous beast's pincer.
        if (cs != null && cs.serial == serial && cs.hits.playerHit(target.getUUID()))
            triggerDoubleRavagerCombo(cs, target, now);
    }

    public void onSkillHit(String id, LivingEntity target, long now) {
        if (!passiveActive() || resolvingBonus || !ArenaServer.hostilePair(owner, target)) return;
        if (heroId.equals("ravager")) {
            if (id.equals("uppercut") && firstHit(id, target) && target instanceof ServerPlayer player && ArenaServer.active(player)) gain(25);
        } else if (heroId.equals("skeleton_horse_rider") && firstHit(id, target)) {
            horseImpact(id, target, now);
        }
    }

    private int passiveRank(String id) {
        JsonObject rule = obj(obj(hero, "skills"), id);
        int level = ArenaServer.level(owner), required = integer(rule, "requiredLevel", 1);
        return level < required ? 0 : Math.min(integer(rule, "maxRank", 4), 1 + (level - required) / Math.max(1, integer(rule, "levelStep", 5)));
    }
    private void ravagerImpact(LivingEntity target, long now) {
        if (momentum < 100 || resolvingBonus || !passiveActive()) return;
        int rank = passiveRank("cracks"); if (rank < 1) return;
        clearMomentum(); resolvingBonus = true;
        try {
            var strike = obj(obj(obj(hero, "skills"), "cracks"), "momentumHit");
            double damage = ravagerDamage(strike, rank, ArenaServer.stat(owner, "attack_damage"), owner.getMaxHealth());
            if (ArenaServer.damage(owner, target, damage, "physical", false, "cracks") && target.isAlive()) {
                Vec3 direction = target.position().subtract(owner.position()).multiply(1, 0, 1).normalize();
                if (direction.lengthSqr() > .001 && ArenaStatuses.canDisplace(target)) {
                    var lane = MatchUnits.laneMotion(owner, target);
                    if (target instanceof ServerPlayer player) ServerMotion.impulse(player, direction, .25, 0, false);
                    else if (lane != null) lane.impulse(direction, .25, MotionCurve.DASH_ARC);
                    else { target.setDeltaMovement(direction.scale(EngineClock.perLegacyTickToEngine(.25)).add(0, EnginePhysics.scaleJumpPower(target.level(), .12F), 0)); target.hurtMarked = true; }
                }
            }
        } finally { resolvingBonus = false; }
    }
    private void horseImpact(String id, LivingEntity target, long now) {
        rider.control(hardControlled());
        if (!rider.hit(id)) return;
        ArenaServer.resource(owner, RiderMomentum.ENERGY_REFUND);
        // Q's normal armor break and the one-time full momentum proc stack independently.
        ArenaStatuses.apply(owner, target, HORSE_FRACTURE, 0, RiderMomentum.ARMOR_BREAK_TICKS, 1, "", 1, true, now);
    }

    private boolean canHoldClimb() {
        return !owner.isPassenger() && !owner.isSleeping()
                && !owner.isFallFlying() && !owner.isInWater() && !owner.isInLava()
                && ArenaStatuses.canDash(owner) && ClimbSurface.touching(owner);
    }

    boolean canStartClimb() {
        return (heroId.equals("spider") || heroId.equals("spider_jockey")) && passiveActive()
                && climbLift == null && !owner.hasEffect(MobEffects.LEVITATION)
                && lastTick >= climbCooldownUntil && canHoldClimb();
    }

    // Auto-climb engages when Spider or Spider Jockey pushes into a climbable wall
    // (vanilla Shift sneak is disabled for heroes). Keep the exact effect we installed
    // so jumping or external levitation cannot arm a spider ambush.
    boolean startClimb() {
        var lift = new MobEffectInstance(MobEffects.LEVITATION,
                EngineClock.secondsToTicks(1, world), 1, false, false);
        if (!owner.addEffect(lift, owner)) return false;
        climbLift = lift;
        climbStartY = owner.getY();
        return true;
    }

    private void stopClimb() {
        if (climbLift == null) return;
        if (owner.getEffect(MobEffects.LEVITATION) == climbLift && climbLift.getAmplifier() == 1)
            owner.removeEffect(MobEffects.LEVITATION);
        climbLift = null;
    }

    private void pollSpider(long now, boolean moving) {
        if (climbLift != null && (owner.getEffect(MobEffects.LEVITATION) != climbLift
                || climbLift.getAmplifier() != 1 || !canHoldClimb())) {
            stopClimb();
            climbCooldownUntil = now + EngineClock.legacyTicksToEngine(30);
        }
        if (!heroId.equals("spider") || !passiveActive()) return;
        // Shadow Ambush ("暗影伏击"): arm empowered first strike whenever targets lack vision of Spider
        // (concealed / brush / unseen by enemy heroes / out-of-combat ambush in practice).
        boolean concealed = ArenaStatuses.has(owner, "camouflage") || ArenaStatuses.has(owner, "invisible");
        boolean unseenByEnemies = concealed || isSpiderUnseen(now);
        if (unseenByEnemies && now >= spiderAmbushReadyAt) {
            ArenaStatuses.apply(owner, owner, SPIDER_AMBUSH, 0, 80, 1, "", 1, true, now);
        }
        wasConcealed = concealed;
    }

    private boolean isSpiderUnseen(long now) {
        var room = MatchRooms.room(owner);
        if (room != null && room.active()) {
            for (ServerPlayer other : world.players()) {
                if (other == owner || !other.isAlive() || other.isSpectator()) continue;
                if (!ArenaServer.hostilePair(owner, other)) continue;
                if (CombatVision.entity(other, owner)) return false;
            }
            return true;
        }
        // In training court / practice: arm when out of combat for 3.5s or positioned behind a target's facing!
        if (now - spiderLastCombatAt >= EngineClock.secondsToTicks(3.5, world)) return true;
        for (LivingEntity e : world.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(10.0),
                ent -> ent != owner && ent.isAlive() && ArenaServer.hostilePair(owner, ent))) {
            Vec3 toSpider = owner.position().subtract(e.position()).multiply(1, 0, 1);
            Vec3 look = e.getLookAngle().multiply(1, 0, 1);
            if (toSpider.lengthSqr() > 0.25 && look.lengthSqr() > 1e-4
                    && toSpider.normalize().dot(look.normalize()) < -0.15) {
                return true;
            }
        }
        return false;
    }

    @Override public void close() {
        if (closed) return; closed = true;
        stopClimb(); clearMomentum(); hitTargets.clear();
        wallWatches.clear(); ravagerCharge = null; companionStampede = null;
        if (heroId.equals("spider")) ArenaStatuses.remove(owner, SPIDER_AMBUSH);
        if (heroId.equals("skeleton_horse_rider")) {
            ArenaStatuses.remove(owner, HORSE_HASTE);
        }
    }
}
