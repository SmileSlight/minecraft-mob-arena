package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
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
    private final Map<String, Set<UUID>> hitTargets = new HashMap<>();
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
        return momentum > 0 && lastMoved != Long.MIN_VALUE && lastTick - lastMoved >= 40 ? -10 : 0;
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
        long elapsed = lastTick == Long.MIN_VALUE ? 1 : Math.clamp(now - lastTick, 0L, 5L);
        lastTick = now;
        Vec3 position = owner.position();
        double step = position.subtract(previousPosition).horizontalDistanceSqr();
        previousPosition = position;
        boolean moving = step >= .002 * .002 && step <= 4 && ArenaStatuses.canMove(owner);
        momentumMoving = moving;
        if (!passiveActive()) { clearMomentum(); wasClimbing = wasConcealed = false; return; }
        if (heroId.equals("ravager")) {
            if (lastMoved == Long.MIN_VALUE) lastMoved = now;
            if (moving) { lastMoved = now; gain(.5 * elapsed); }
            else if (lastMoved != Long.MIN_VALUE && now - lastMoved >= 40) momentum = Math.max(0, momentum - .5 * elapsed);
        } else if (heroId.equals("skeleton_horse_rider")) {
            if (hardControlled()) clearMomentum();
            else if (moving && momentum < 50) gain(Math.min(50 - momentum, .4 * elapsed));
            boolean sprinting = ArenaStatuses.stacks(owner, HORSE_HASTE) > 0;
            if (!sprinting && now < sprintUntil) sprintUntil = 0;
            while (nextSprintGain > 0 && nextSprintGain <= now && nextSprintGain <= sprintUntil) {
                nextSprintGain += 20;
                gain(20); // Hard control rejects the gain but still advances its interval.
            }
        } else if (heroId.equals("spider")) pollSpider(now);
    }

    public void onCast(String id, long now) {
        if (!valid()) return;
        hitTargets.remove(id);
        if (heroId.equals("skeleton_horse_rider")) {
            if (id.equals("scabbard")) { nextSprintGain = now + 20; sprintUntil = now + 60; }
            if (id.equals("sentence")) sentenceMultiplier = 1 + .5 * riderMomentum();
        } else if (heroId.equals("spider") && id.equals("molt")) {
            // This is an accepted instant cast; its self concealment effect is
            // applied in the same server call. Do not grant the attack yet.
            wasConcealed = true;
        }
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
            if (id.equals("watch") && firstHit(id, target)) { ravagerImpact(target, now); gain(30); }
        } else if (heroId.equals("skeleton_horse_rider")) {
            if (hardControlled()) { clearMomentum(); return; }
            if (id.equals("edge") && firstHit(id, target)) gain(25);
            if ((id.equals("sidestep") || id.equals("sentence")) && firstHit(id, target)) {
                horseImpact(target, now);
                if (id.equals("sidestep")) { gain(30); onTravelEnd(id, now); }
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
        if (valid() && heroId.equals("skeleton_horse_rider") && id.equals("sidestep"))
            ArenaStatuses.refresh(owner, owner, HORSE_GUARD, 30, now);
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
            double damage = 65 + 23 * (rank - 1) + owner.getMaxHealth() * .07;
            if (ArenaServer.damage(owner, target, damage, "physical", false, "cracks") && target.isAlive()) {
                Vec3 direction = target.position().subtract(owner.position()).multiply(1, 0, 1).normalize();
                if (direction.lengthSqr() > .001 && ArenaStatuses.canDisplace(target)) {
                    if (target instanceof ServerPlayer player) ServerMotion.impulse(player, direction, .25, 0, false);
                    else { target.setDeltaMovement(direction.scale(.25).add(0,.12,0)); target.hurtMarked = true; }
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
        if (heroId.equals("spider")) ArenaStatuses.remove(owner, SPIDER_AMBUSH);
        if (heroId.equals("ravager")) ArenaStatuses.remove(owner, RAVAGER_GUARD);
        if (heroId.equals("skeleton_horse_rider")) {
            ArenaStatuses.remove(owner, HORSE_GUARD); ArenaStatuses.remove(owner, HORSE_HASTE);
        }
    }
}
