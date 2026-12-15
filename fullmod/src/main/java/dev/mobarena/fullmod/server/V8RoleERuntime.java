package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.engine.EnginePhysics;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Per-ArenaSkills v8 role state. No static owner registry or client authority. */
public final class V8RoleERuntime implements AutoCloseable {
    public static final String RAVAGER_GUARD = "ravager_projectile_guard_v8";
    public static final String HORSE_GUARD = "skeleton_horse_rider_front_guard_v8";
    public static final String HORSE_HASTE = "skeleton_horse_rider_slow_immunity_v8";
    public static final String SPIDER_AMBUSH = "spider_ambush_v6";
    private static final Set<String> HARD = Set.of("stun", "suppression", "airborne", "grab", "charm", "fear", "taunt", "sleep", "root", "tether");

    private final ServerPlayer owner;
    private final ServerLevel world;
    private final ArenaSkills skills;
    private final ArenaCatalog.Snapshot generation;
    private final JsonObject hero;
    private final String heroId;
    private static final class AcceleratingCharge {
        final Vec3 origin, dir;
        final int rank, serial, durationTicks;
        final long startTick;
        final double totalDistance, halfWidth;
        double prevDist;
        Vec3 prevPos;
        final Set<UUID> hit = new HashSet<>();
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

    private static final class CompanionStampede {
        final Vec3 farEnd, backDir;
        final int rank, serial, durationTicks;
        final long startTick;
        final double halfDistance, halfWidth;
        Vec3 prevPos;
        final Set<UUID> playerHits = new HashSet<>();
        final Set<UUID> companionHits = new HashSet<>();
        final Set<UUID> comboTriggered = new HashSet<>();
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
    private boolean fullStrikeReady, wasClimbing, wasConcealed, resolvingBonus, closed, momentumMoving;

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
    public double riderMomentum() { return ridingForAttack() ? momentum / 100 : 0; }
    public double ravagerMomentum() { return heroId.equals("ravager") && passiveActive() ? momentum : 0; }
    /** Signed points/second from the same motion sample and wait clock as tick. */
    public double ravagerMomentumRate() {
        if (!heroId.equals("ravager") || !passiveActive()) return 0;
        if (momentumMoving) return momentum < 100 ? 10 : 0;
        return momentum > 0 && lastMoved != Long.MIN_VALUE && lastTick - lastMoved >= EngineClock.legacyTicksToEngine(40) ? -10 : 0;
    }
    public double riderAttackMultiplier() { return ridingForAttack() ? 1 + .35 * momentum / 100 : 1; }
    public double riderMoveSpeedMultiplier() { return 1; } // W uses the real haste status, once.
    public double damageMultiplier(String id, long now) {
        return valid() && heroId.equals("skeleton_horse_rider") && id.equals("sentence") ? sentenceMultiplier : 1;
    }

    private boolean hardControlled() { return HARD.stream().anyMatch(key -> ArenaStatuses.has(owner, key)); }
    private void clearMomentum() { momentum = 0; fullStrikeReady = false; }
    private void gain(double amount) {
        if (!passiveActive() || amount <= 0) return;
        if (heroId.equals("skeleton_horse_rider") && hardControlled()) { clearMomentum(); return; }
        double prior = momentum; momentum = Math.clamp(momentum + amount, 0, 100);
        if (prior < 100 && momentum >= 100) fullStrikeReady = true;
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
        if (!passiveActive()) { clearMomentum(); wasClimbing = wasConcealed = false; return; }
        if (heroId.equals("ravager")) {
            if (lastMoved == Long.MIN_VALUE) lastMoved = now;
            if (moving) { lastMoved = now; gain(EngineClock.perLegacyTickToEngine(.5) * elapsed); }
            else if (lastMoved != Long.MIN_VALUE && now - lastMoved >= EngineClock.legacyTicksToEngine(40))
                momentum = Math.max(0, momentum - EngineClock.perLegacyTickToEngine(.5) * elapsed);
            tickRavagerCharge(now);
            tickWallWatches(now);
            tickCompanionStampede(now);
        } else if (heroId.equals("skeleton_horse_rider")) {
            if (hardControlled()) clearMomentum();
            else if (moving && momentum < 50) gain(Math.min(50 - momentum, EngineClock.perLegacyTickToEngine(.4) * elapsed));
        } else if (heroId.equals("spider")) pollSpider(now);
    }

    public void onCast(String id, long now) {
        onCast(id, 1, owner.position(), owner.getLookAngle(), 0, now);
    }

    public void onCast(String id, int rank, Vec3 origin, Vec3 heading, int serial, long now) {
        if (!valid()) return;
        hitTargets.remove(id);
        if (heroId.equals("skeleton_horse_rider")) {
            if (id.equals("sentence")) sentenceMultiplier = 1 + .5 * riderMomentum();
        } else if (heroId.equals("ravager")) {
            if (id.equals("watch")) {
                Vec3 dir = heading.multiply(1, 0, 1);
                if (dir.lengthSqr() < 1e-6) dir = owner.getLookAngle().multiply(1, 0, 1);
                if (dir.lengthSqr() < 1e-6) dir = new Vec3(0, 0, 1);
                dir = dir.normalize();
                double totalLength = 12.0;
                Vec3 farEnd = origin.add(dir.scale(totalLength));
                // Companion charges from farEnd toward midpoint (5.6m out of 12m), vanishing just before meeting player.
                companionStampede = new CompanionStampede(farEnd, dir.scale(-1), Math.max(1, rank), serial, now, EngineClock.legacyTicksToEngine(8), 5.6, 1.0);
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
        ArenaServer.cue(owner, id, Wire.CUE_CAST, serial, origin, dir, EngineClock.legacyTicksToEngine(16), 0);
        ravagerCharge = new AcceleratingCharge(origin, dir, Math.max(1, rank), serial, now, EngineClock.legacyTicksToEngine(12), 6.5, 0.9);
        return true;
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
        double frac = Math.clamp((double) elapsed / ch.durationTicks, 0.0, 1.0);
        // Starts slow (~0.28x) and accelerates quadratically to ~1.72x speed.
        double targetDist = ch.totalDistance * (0.28 * frac + 0.72 * frac * frac);
        double stepDist = Math.max(0.05, targetDist - ch.prevDist);
        Vec3 curPos = owner.position();
        Vec3 desired = curPos.add(ch.dir.scale(stepDist));
        // Wall check ahead
        var wallHit = ArenaFields.clip(owner, curPos.add(0, 0.65, 0), curPos.add(0, 0.65, 0).add(ch.dir.scale(stepDist + 0.55)));
        if (wallHit.getType() != HitResult.Type.MISS) {
            ravagerCharge = null;
            return;
        }
        Vec3 nextPos = snapGround(desired, curPos.y);
        if (nextPos == null) {
            ravagerCharge = null;
            return;
        }
        ServerMotion.move(owner, nextPos, 1, 0.02f, ArenaServer.inputSequence(owner), false);
        // Scan hostile enemies along [prevPos, nextPos]
        double ad = ArenaServer.stat(owner, "attack_damage");
        double speedBonus = 0.35 * frac + 0.25 * (momentum / 100.0);
        double damage = ravagerDamage(ravagerEffect("repair", "damage"), ch.rank, ad, owner.getMaxHealth())
                * (1.0 + speedBonus);
        for (LivingEntity target : hostileInSegment(ch.prevPos, nextPos, ch.halfWidth)) {
            if (!ch.hit.add(target.getUUID())) continue;
            if (ArenaServer.damage(owner, target, damage, "physical", false, "repair")) {
                ArenaServer.cue(owner, "repair", Wire.CUE_IMPACT, ch.serial, target.position(), ch.dir, EngineClock.legacyTicksToEngine(8), 0);
                ravagerImpact(target, now);
                gain(20);
                if (target.isAlive() && ArenaStatuses.canDisplace(target)) {
                    applyKnockbackWithWallSlam(target, ch.dir, 2.8, ch.serial, now);
                }
            }
        }
        ch.prevDist = targetDist;
        ch.prevPos = nextPos;
        if (elapsed >= ch.durationTicks) ravagerCharge = null;
    }

    private void applyKnockbackWithWallSlam(LivingEntity target, Vec3 dir, double distance, int serial, long now) {
        Vec3 from = target.position();
        var clip = ArenaFields.clip(owner, from.add(0, 0.6, 0), from.add(0, 0.6, 0).add(dir.scale(distance)));
        if (clip.getType() != HitResult.Type.MISS) {
            Vec3 stopAt = clip.getLocation().subtract(dir.scale(0.45));
            Vec3 dest = new Vec3(stopAt.x, from.y, stopAt.z);
            if (target instanceof ServerPlayer player) {
                ServerMotion.move(player, dest, 4, 0.06f, 0, false);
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
            ServerMotion.impulse(player, dir, 0.95, 0, false);
        } else {
            target.setDeltaMovement(dir.scale(EngineClock.perLegacyTickToEngine(0.85))
                    .add(0, EnginePhysics.scaleJumpPower(target.level(), 0.22F), 0));
            target.hurtMarked = true;
        }
        wallWatches.add(new WallSlamWatch(target, serial, now + EngineClock.legacyTicksToEngine(6)));
    }

    private void wallStun(LivingEntity target, long now) {
        int ticks = integer(obj(obj(hero, "skills"), "repair"), "wallStunTicks", 20);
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
        var launch = ravagerEffect("watch", "buff");
        for (LivingEntity target : hostileInSegment(cs.prevPos, curPos, cs.halfWidth)) {
            if (!cs.companionHits.add(target.getUUID())) continue;
            if (ArenaServer.damage(owner, target, damage, "physical", false, "watch")) {
                ArenaServer.cue(owner, "watch", Wire.CUE_IMPACT, cs.serial, target.position(), cs.backDir, EngineClock.legacyTicksToEngine(8), 0);
                if (target.isAlive()) {
                    ArenaStatuses.apply(owner, target, "airborne", num(launch, "amount", .5),
                            integer(launch, "duration", 10), 1, "", 1, false, now);
                    if (cs.playerHits.contains(target.getUUID())) {
                        triggerDoubleRavagerCombo(cs, target, now);
                    }
                }
            }
        }
        cs.prevPos = curPos;
    }

    private void triggerDoubleRavagerCombo(CompanionStampede cs, LivingEntity target, long now) {
        if (!target.isAlive() || resolvingBonus || !cs.comboTriggered.add(target.getUUID())) return;
        resolvingBonus = true;
        try {
            double ad = ArenaServer.stat(owner, "attack_damage");
            var pincer = obj(obj(obj(hero, "skills"), "watch"), "pincer");
            double bonusDamage = pincer.isEmpty() ? 65 + 20 * (cs.rank - 1) + .30 * ad
                    : ravagerDamage(pincer, cs.rank, ad, owner.getMaxHealth());
            ArenaServer.damage(owner, target, bonusDamage, "physical", false, "watch");
            if (target.isAlive()) {
                int ticks = integer(pincer, "duration", 50);
                ArenaStatuses.apply(owner, target, "armor_break", num(pincer, "armorBreak", 20), ticks, 1, "", 1, false, now);
                ArenaStatuses.apply(owner, target, "slow", num(pincer, "slow", .4), ticks, 1, "", 1, false, now);
            }
            ArenaServer.cue(owner, "watch", Wire.CUE_IMPACT, cs.serial, target.position(), Vec3.ZERO, EngineClock.legacyTicksToEngine(12), Wire.CUE_TERMINAL);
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
        double pad = halfWidth + 0.9;
        AABB box = new AABB(
                Math.min(a.x, b.x) - pad, Math.min(a.y, b.y) - 1.5, Math.min(a.z, b.z) - pad,
                Math.max(a.x, b.x) + pad, Math.max(a.y, b.y) + 2.5, Math.max(a.z, b.z) + pad);
        Vec3 ab = b.subtract(a).multiply(1, 0, 1);
        double lenSq = ab.lengthSqr();
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : world.getEntitiesOfClass(LivingEntity.class, box,
                entity -> entity != owner && entity.isAlive() && !entity.isRemoved() && ArenaServer.hostilePair(owner, entity))) {
            Vec3 ap = e.position().subtract(a).multiply(1, 0, 1);
            double t = lenSq < 1e-6 ? 0.0 : Math.clamp(ap.dot(ab) / lenSq, 0.0, 1.0);
            Vec3 closest = a.add(ab.scale(t));
            double dx = e.getX() - closest.x, dz = e.getZ() - closest.z;
            double reach = halfWidth + e.getBbWidth() * 0.5;
            if (dx * dx + dz * dz <= reach * reach) out.add(e);
        }
        return out;
    }

    public void onTrigger(String trigger, LivingEntity target, long now) {
        if (!passiveActive()) return;
        if (heroId.equals("spider")) pollSpider(now);
        if (heroId.equals("skeleton_horse_rider") && hardControlled()) clearMomentum();
        if (trigger.equals("attack") && ArenaServer.hostilePair(owner, target)) {
            if (heroId.equals("ravager")) ravagerImpact(target, now);
            else if (heroId.equals("skeleton_horse_rider")) horseImpact(target, now);
        }
    }

    private boolean firstHit(String id, LivingEntity target) {
        Set<UUID> seen = hitTargets.computeIfAbsent(id, ignored -> new HashSet<>());
        return seen.size() < 64 && seen.add(target.getUUID());
    }
    public void onSkillHit(String id, LivingEntity target, long now) {
        if (!passiveActive() || resolvingBonus || !ArenaServer.hostilePair(owner, target)) return;
        if (heroId.equals("ravager")) {
            if (id.equals("uppercut") && firstHit(id, target) && target instanceof ServerPlayer player && ArenaServer.active(player)) gain(25);
            if (id.equals("watch") && firstHit(id, target)) {
                ravagerImpact(target, now);
                gain(25);
                CompanionStampede cs = companionStampede;
                if (cs != null) {
                    cs.playerHits.add(target.getUUID());
                    if (cs.companionHits.contains(target.getUUID())) {
                        triggerDoubleRavagerCombo(cs, target, now);
                    }
                }
            }
        } else if (heroId.equals("skeleton_horse_rider")) {
            if (hardControlled()) { clearMomentum(); return; }
            if (id.equals("edge") && firstHit(id, target)) gain(25);
            if (id.equals("scabbard") && firstHit(id, target)) {
                horseImpact(target, now);
                gain(25);
            }
            if (id.equals("sidestep") && firstHit(id, target)) {
                horseImpact(target, now);
                gain(30);
            }
            if (id.equals("sentence") && firstHit(id, target)) {
                horseImpact(target, now);
            }
        }
    }

    /** Called only after ArenaShields commits a real front projectile block. */
    public void onProjectileBlocked(LivingEntity attacker, long now) {
        if (heroId.equals("ravager") && ArenaServer.hostilePair(owner, attacker)) gain(35);
    }
    /** Called only after a real damaging front hit under the horse E marker. */
    public void onFrontDamage(LivingEntity attacker, long now) {
        if (heroId.equals("skeleton_horse_rider") && ArenaServer.hostilePair(owner, attacker)) gain(30);
    }
    /** Refresh from the actual terminal instant, including an early wall/target stop. */
    public void onTravelEnd(String id, long now) {
        // sidestep is now a non-dash phantom hoof stomp; no post-dash guard refresh needed.
    }

    private int passiveRank(String id) {
        JsonObject rule = obj(obj(hero, "skills"), id);
        int level = ArenaServer.level(owner), required = integer(rule, "requiredLevel", 1);
        return level < required ? 0 : Math.min(integer(rule, "maxRank", 4), 1 + (level - required) / Math.max(1, integer(rule, "levelStep", 5)));
    }
    private void ravagerImpact(LivingEntity target, long now) {
        if (momentum < 100 || resolvingBonus) return;
        int rank = passiveRank("cracks"); if (rank < 1) return;
        clearMomentum(); resolvingBonus = true;
        try {
            var strike = obj(obj(obj(hero, "skills"), "cracks"), "momentumHit");
            double damage = strike.isEmpty() ? 65 + 23 * (rank - 1) + owner.getMaxHealth() * .07
                    : ravagerDamage(strike, rank, ArenaServer.stat(owner, "attack_damage"), owner.getMaxHealth());
            if (ArenaServer.damage(owner, target, damage, "physical", false, "cracks") && target.isAlive()) {
                Vec3 direction = target.position().subtract(owner.position()).multiply(1, 0, 1).normalize();
                if (direction.lengthSqr() > .001 && ArenaStatuses.canDisplace(target)) {
                    if (target instanceof ServerPlayer player) ServerMotion.impulse(player, direction, .25, 0, false);
                    else { target.setDeltaMovement(direction.scale(EngineClock.perLegacyTickToEngine(.25)).add(0, EnginePhysics.scaleJumpPower(target.level(), .12F), 0)); target.hurtMarked = true; }
                }
            }
        } finally { resolvingBonus = false; }
    }
    private void horseImpact(LivingEntity target, long now) {
        if (momentum < 100 || !fullStrikeReady) return;
        fullStrikeReady = false;
        // v8 does not say to consume horse momentum; only its full-state
        // first strike is consumed. Hard control is the specified reset.
        ArenaStatuses.apply(owner, target, "armor_break", 14, 50, 1, "", 1, true, now);
    }

    private void pollSpider(long now) {
        if (!heroId.equals("spider") || !passiveActive()) return;
        boolean concealed = ArenaStatuses.has(owner, "camouflage") || ArenaStatuses.has(owner, "invisible");
        boolean climbing = owner.isShiftKeyDown() && owner.hasEffect(MobEffects.LEVITATION)
                && ArenaFields.nearTaggedWall(owner, "mobarena:roster/climb");
        if (wasConcealed && !concealed || wasClimbing && !climbing)
            ArenaStatuses.apply(owner, owner, SPIDER_AMBUSH, 0, 60, 1, "", 1, true, now);
        wasConcealed = concealed; wasClimbing = climbing;
    }

    @Override public void close() {
        if (closed) return; closed = true;
        clearMomentum(); hitTargets.clear();
        wallWatches.clear(); ravagerCharge = null; companionStampede = null;
        if (heroId.equals("spider")) ArenaStatuses.remove(owner, SPIDER_AMBUSH);
        if (heroId.equals("ravager")) ArenaStatuses.remove(owner, RAVAGER_GUARD);
        if (heroId.equals("skeleton_horse_rider")) {
            ArenaStatuses.remove(owner, HORSE_GUARD); ArenaStatuses.remove(owner, HORSE_HASTE);
        }
    }
}
