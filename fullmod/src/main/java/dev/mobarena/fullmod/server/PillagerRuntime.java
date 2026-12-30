package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.PillagerPackets;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Four-chamber combat lease. Rules, ammunition, hits and refunds are entirely server owned. */
public final class PillagerRuntime implements AutoCloseable {
    public record View(int remaining, int capacity, int reloadTicksLeft, int reloadTicks, double nextShotBoost,
                       boolean salvo, int salvoRounds, int salvoCapacity, int salvoTicksLeft) {}
    private enum Kind { SCATTER, FINALE, POWDER, SALVO }
    private static final Set<PillagerRuntime> ACTIVE = new LinkedHashSet<>();
    private record SmokeToken(UUID actor, int serial, long until) {}
    private record SmokeSent(ServerPlayer viewer, ServerLevel world, long revision, List<SmokeToken> signature, long tick) {}
    private static final Map<UUID, SmokeSent> SMOKE_SENT = new HashMap<>();
    private static final String OMEN = "pillager_omen", SMOKE = "pillager_smoke_blind", ARMOR = "pillager_hard_plate";
    private final ArenaCombat combat;
    private final ServerPlayer owner;
    private final ServerLevel world;
    private final JsonObject config;
    private final PillagerMagazine magazine;
    private final List<Missile> missiles = new ArrayList<>();
    private final List<PowderBlast> powderBlasts = new ArrayList<>();
    private final Set<Integer> explodedTrails = new HashSet<>();
    private final List<Smoke> smoke = new ArrayList<>();
    private final Set<ServerPlayer> stateAudience = new HashSet<>();
    private View lastState;
    private long lastStateTick;
    private long salvoUntil, salvoBorn, nextSalvoShot;
    private int salvoRounds, salvoSerial, salvoRank;
    private Vec3 salvoDirection, salvoOrigin;
    private double salvoSurface;
    private Set<UUID> salvoChecked = new HashSet<>(), salvoBlocked = new HashSet<>();
    private boolean closed;

    private static final class Volley {
        final int serial;
        final double attackDamage;
        final double damage;
        final double boost;
        final Map<LivingEntity, Integer> contacts = new LinkedHashMap<>();
        final Set<UUID> shieldChecked = new HashSet<>(), intercepted = new HashSet<>();
        int pending;
        boolean refunded;
        Volley(int serial, double attackDamage, int pending, double boost) {
            this.serial = serial; this.attackDamage = attackDamage; this.damage = attackDamage * boost;
            this.pending = pending; this.boost = boost;
        }
    }
    private static final class Missile {
        final Kind kind;
        final long born;
        final int serial, rank;
        final boolean finalRound;
        final Vec3 origin, direction;
        final double surface, speed, radius, damage, reach;
        final ProjectileRules rules;
        final Set<UUID> hit = new HashSet<>();
        Set<UUID> checkedSpells = new HashSet<>(), blockedSpells = new HashSet<>();
        final Volley volley;
        Vec3 position;
        double left;
        Missile(long born, Kind kind, int serial, int rank, boolean finalRound, Vec3 origin, Vec3 direction, double surface,
                double range, double speed, double radius, double damage, ProjectileRules rules, Volley volley) {
            this.born = born;
            this.kind = kind; this.serial = serial; this.rank = rank; this.finalRound = finalRound;
            this.position = this.origin = origin; this.direction = direction; this.surface = surface;
            this.left = this.reach = range; this.speed = speed; this.radius = radius; this.damage = damage;
            this.rules = rules; this.volley = volley;
        }
    }
    private record PowderBlast(int serial, int feedbackSerial, int rank, Vec3 from, Vec3 to, Vec3 direction, double surface, long born, long at,
                               Set<UUID> checkedSpells, Set<UUID> blockedSpells) {}
    static final class Smoke {
        final int serial, rank;
        final Vec3 center, direction;
        final double surface, radius;
        final long born, opens, until;
        boolean impacted;
        SkillFieldAudio audio;
        final Set<UUID> checkedSpells = new HashSet<>(), blockedSpells = new HashSet<>();
        Smoke(int serial, int rank, Vec3 center, Vec3 direction, double surface, double radius, long now, int delay, int duration) {
            this.serial = serial; this.rank = rank; this.center = center; this.direction = direction;
            this.surface = surface; this.radius = radius; this.born = now; this.opens = now + delay; this.until = now + duration;
        }
        int maskTicks(long now) {
            return now >= opens && now < until ? (int)(until - now) : 0;
        }
    }

    PillagerRuntime(ArenaCombat combat, long now) {
        this.combat = combat; this.owner = combat.owner; this.world = owner.level(); this.config = obj(combat.hero, "pillager");
        var m = obj(config, "magazine");
        double scatterReach = num(m, "scatterRange", num(obj(combat.hero, "stats"), "attack_range", 7.5));
        magazine = new PillagerMagazine(new PillagerMagazine.Rules(integer(m, "capacity", 4),
                EngineClock.legacyTicksToEngine(integer(m, "shotPeriodTicks", 15)),
                EngineClock.legacyTicksToEngine(integer(m, "reloadTicks", 44)),
                EngineClock.legacyTicksToEngine(integer(m, "idleRefillTicks", 140)), scatterReach,
                num(m, "finaleRange", Math.min(64, scatterReach + 1)), num(m, "slideBoost", .08), num(m, "slideBoostPerRank", .02)), now);
        ACTIVE.add(this);
    }
    private boolean valid() { return !closed && owner.isAlive() && !owner.isRemoved() && owner.level() == world && ArenaServer.combat(owner) == combat; }
    public View view(long now) {
        var v = magazine.view(now);
        return new View(v.remaining(), v.capacity(), v.reloadTicksLeft(), v.reloadTicks(), v.nextShotBoost(), salvo(),
                salvo() ? salvoRounds : 0, 4, salvo() ? (int)Math.max(0, salvoUntil - now) : 0);
    }
    public boolean salvo() { return salvoRounds > 0 && salvoUntil > 0; }
    /** Owner-private actual deployed-channel lease; no UI or cue duration is inferred. */
    public JsonObject progressSnapshot(long now) {
        if (!valid() || !salvo() || now >= salvoUntil) return null;
        var value = new JsonObject();
        value.addProperty("kind", "channel"); value.addProperty("skill", "curtain_salvo");
        value.addProperty("serial", salvoSerial); value.addProperty("startedTick", salvoBorn);
        value.addProperty("endTick", salvoUntil); value.addProperty("serverTick", now);
        return value;
    }
    int shotPeriodTicks() { return magazine.shotPeriodTicks(); }
    double range(long now) { return magazine.currentRange(now); }
    ProjectileRules basicProjectileRules(long now) {
        return magazine.view(now).remaining() == 1 ? ProjectileRules.of(obj(config, "finale"), false)
                : ProjectileRules.of(obj(combat.hero, "weapon"), true);
    }
    boolean canFireBasic(long now) { return !salvo() && magazine.canFire(now); }
    boolean available(String id) {
        return switch (id) {
            case "powder_bolt" -> missiles.size() < 64 && powderBlasts.size() < 12;
            case "smokescreen" -> smoke.size() < 12 && ACTIVE.stream().mapToInt(runtime -> runtime.smoke.size()).sum() < 256;
            default -> true;
        };
    }
    void recordCombat(long now) { magazine.recordCombat(now); }
    double bonusAttackSpeed() {
        // Compare equipment and temporary haste with this level's unmodified attack speed.
        double base = Math.max(.01, combat.statBlock().base(new dev.mobarena.combat.api.stat.StatKey("attack_speed")));
        double effective = (combat.base("attack_speed") + ArenaStatuses.bonus(owner, "attack_speed"))
                * ArenaStatuses.multiplier(owner, "attack_speed");
        return Math.max(0, effective / base - 1);
    }
    double attackMultiplier() {
        return combat.skills().resourceSkillEnabled("magazine")
                ? 1 + bonusAttackSpeed() * num(obj(config, "attackSpeedConversion"), "adPerBonus", .4) : 1;
    }
    private int passiveRank() {
        var skill = obj(obj(combat.hero, "skills"), "magazine");
        return Math.clamp(1 + (ArenaServer.level(owner) - integer(skill, "requiredLevel", 1)) / Math.max(1, integer(skill, "levelStep", 4)), 1, integer(skill, "maxRank", 5));
    }
    void releaseBasic(int serial, Vec3 origin, Vec3 direction, long now) {
        var shot = magazine.release(now); if (shot == null || salvo()) return;
        double attackDamage = Math.max(0, combat.stat("attack_damage"));
        double range = ArenaGeometry.basicTravel(owner, shot.range());
        double speed = EngineClock.perLegacyTickToEngine(num(obj(combat.hero, "weapon"), "projectileSpeed", 3));
        double surface = ArenaCombatLayers.surface(owner);
        if (shot.finale()) {
            var finale = obj(config, "finale");
            var volley = new Volley(serial, attackDamage, 1, shot.damageMultiplier());
            var missile = new Missile(now, Kind.FINALE, serial, passiveRank(), true, origin, direction, surface, range, speed, .18,
                    volley.damage, ProjectileRules.of(finale, false), volley);
            missiles.add(missile); missileRegion(missile, Wire.REGION_START, now, null);
            ArenaStatuses.apply(owner, owner, str(finale, "hasteStatus", "pillager_finale_stride"),
                    num(finale, "haste", .20) + bonusAttackSpeed() * num(obj(config, "attackSpeedConversion"), "finaleHastePerBonus", .2),
                    integer(finale, "hasteTicks", 36), 1, "", 1, true, now);
        } else {
            var scatter = obj(config, "scatter"); int pellets = Math.clamp(integer(scatter, "pellets", 3), 1, 3);
            var volley = new Volley(serial, attackDamage, pellets, shot.damageMultiplier());
            double angle = Math.toRadians(num(scatter, "angleDegrees", 24));
            for (int i = 0; i < pellets; i++) {
                double offset = pellets == 1 ? 0 : angle * (i / (double)(pellets - 1) - .5);
                Vec3 heading = direction.yRot((float)offset).normalize();
                var missile = new Missile(now, Kind.SCATTER, ArenaServer.nextCueSerial(), passiveRank(), false, origin, heading, surface, range, speed, .12,
                        volley.damage, ProjectileRules.of(obj(combat.hero, "weapon"), true), volley);
                missiles.add(missile); missileRegion(missile, Wire.REGION_START, now, null);
            }
        }
        ArenaStatuses.breakConceal(owner);
    }
    /** Invoked after the common skill gate has committed the one cast's cost and cooldown. */
    boolean activate(String id, JsonObject skill, int rank, Vec3 origin, long now) {
        return activate(id,skill,rank,origin,now,0);
    }
    boolean activate(String id, JsonObject skill, int rank, Vec3 origin, long now, int acceptedSerial) {
        Vec3 direction = ArenaGeometry.basicHeading(owner, owner.getLookAngle()).normalize();
        if (direction.lengthSqr() < .00001) direction = new Vec3(0, 0, 1);
        int serial = acceptedSerial>0 ? acceptedSerial : ArenaServer.nextCueSerial();
        switch (id) {
            case "powder_bolt" -> {
                var area = obj(skill, "area"); Vec3 start = owner.position().add(0, num(area, "originHeight", 1.22), 0);
                double range = num(area, "length", 10), speed = EngineClock.perLegacyTickToEngine(num(area, "speed", 1.25));
                var missile = new Missile(now, Kind.POWDER, serial, rank, false, start, direction, ArenaCombatLayers.surface(owner),
                        range, speed, num(area, "radius", .65), magnitude(id, powderImpact(skill), rank, null),
                        ProjectileRules.of(area, false), null);
                missiles.add(missile); missileRegion(missile, Wire.REGION_START, now, null);
                ArenaServer.cue(owner, id, Wire.CUE_CAST, serial, start, direction, EngineClock.legacyTicksToEngine(10), rank);
            }
            case "smokescreen" -> {
                var area = obj(skill, "area");
                int delay = EngineClock.legacyTicksToEngine(integer(area, "delay", 7));
                int duration = EngineClock.legacyTicksToEngine(integer(area, "duration", 51));
                var cloud = new Smoke(serial, rank, origin, direction, ArenaCombatLayers.floor(owner, origin),
                        num(area, "radius", 3), now, delay, duration);
                cloud.audio = SkillFieldAudio.of(skill);
                smoke.add(cloud);
                region(id, serial, Wire.REGION_START, origin, direction, now, (int)(cloud.until - now), 0, rank, 1, null);
                ArenaServer.cue(owner, id, Wire.CUE_WINDUP, serial, origin, direction, delay, rank);
            }
            case "quick_slide" -> {
                magazine.slide(rank, now);
                var slide = obj(config, "slide");
                ArenaStatuses.apply(owner, owner, str(slide, "armorStatus", ARMOR), 0, integer(slide, "armorTicks", 80), 1, "", 1, false, now);
                double distance = num(slide, "distance", 3.4) * SkillValues.movementScale(skill);
                int ticks = integer(slide, "durationTicks", 6);
                float arc = (float)num(slide, "arc", .08);
                if (MatchRooms.arena(owner) != null) ServerMotion.arenaDash(owner, direction, distance, ticks, arc, null);
                else ServerMotion.travel(owner, direction, distance, ticks, arc);
                ArenaServer.cue(owner, id, Wire.CUE_CAST, serial, owner.position(), direction, EngineClock.legacyTicksToEngine(8), rank);
            }
            case "curtain_salvo" -> {
                var salvo = obj(skill, "salvo");
                combat.pauseForSkill(); ServerMotion.interruptControl(owner);
                salvoRank = rank; salvoRounds = Math.clamp(integer(salvo, "rounds", 4), 1, 4);
                salvoChecked = new HashSet<>(); salvoBlocked = new HashSet<>();
                int salvoLegacyTicks = integer(salvo, "durationTicks", 120);
                salvoBorn = now; salvoUntil = now + EngineClock.legacyTicksToEngine(salvoLegacyTicks); nextSalvoShot = now;
                salvoDirection = direction; salvoOrigin = owner.position(); salvoSurface = ArenaCombatLayers.surface(owner); salvoSerial = serial;
                ArenaStatuses.apply(owner, owner, str(salvo, "aimingStatus", "pillager_curtain_salvo"), 0,
                        salvoLegacyTicks, 1, "", 1, false, now);
                region(id, serial, Wire.REGION_START, salvoOrigin, direction, now, (int)(salvoUntil - now), 0, rank, 1, null);
                ArenaServer.cue(owner, id, Wire.CUE_CAST, serial, salvoOrigin, direction, (int)(salvoUntil - now), rank);
            }
            default -> { return false; }
        }
        return true;
    }
    public boolean fire(long now) { Vec3 direction = ServerAimIntent.direction(owner); return fire(now, direction == null ? owner.getLookAngle() : direction); }
    public boolean fire(long now, Vec3 aim) {
        if (!valid() || !salvo()) return false;
        if (now >= salvoUntil || !ArenaStatuses.canChannel(owner, false) || ServerMotion.active(owner)) { finishSalvo(now); return false; }
        if (!ArenaStatuses.canAttack(owner) || now < nextSalvoShot || aim == null || !Double.isFinite(aim.lengthSqr())) return false;
        Vec3 direction = ArenaGeometry.basicHeading(owner, aim).normalize();
        Vec3 flat = direction.multiply(1, 0, 1).normalize(), base = salvoDirection.multiply(1, 0, 1).normalize();
        var skill = obj(obj(combat.hero, "skills"), "curtain_salvo"); var area = obj(skill, "area"); var rule = obj(skill, "salvo");
        double halfConeRad = Math.toRadians(num(area, "angle", 55) * 0.5);
        if (flat.lengthSqr() < .0001 || base.dot(flat) < Math.cos(halfConeRad)) return false;
        boolean last = salvoRounds == 1; salvoRounds--; nextSalvoShot = now + Math.max(1, EngineClock.legacyTicksToEngine(integer(rule, "shotPeriodTicks", 14)));
        int serial = ArenaServer.nextCueSerial();
        Vec3 origin = new Vec3(owner.getX(), salvoSurface + 1.05, owner.getZ());
        // Inset shell detonation center by blastRadius from both the 16m front arc and ±halfCone side lines so the entire explosion stays strictly inside the red cone!
        double coneLen = num(area, "length", 16);
        double blastR = num(rule, last ? "finaleRadius" : "radius", last ? 2.25 : 1.5);
        double maxCenterReach = Math.max(3.5, coneLen - blastR);
        double angularInset = Math.asin(Math.min(0.42, blastR / Math.max(5.0, maxCenterReach * 0.82)));
        double maxAllowedAng = Math.max(0.06, halfConeRad - angularInset);
        double curAng = Math.acos(Math.clamp(base.dot(flat), -1.0, 1.0));
        if (curAng > maxAllowedAng) {
            double crossY = base.z * flat.x - base.x * flat.z;
            double sign = crossY >= 0 ? 1.0 : -1.0;
            double c = Math.cos(maxAllowedAng), s = Math.sin(maxAllowedAng) * sign;
            Vec3 clampedFlat = new Vec3(base.x * c + base.z * s, 0, -base.x * s + base.z * c).normalize();
            direction = clampedFlat;
        }
        var missile = new Missile(now, Kind.SALVO, serial, salvoRank, last, origin, direction, salvoSurface,
                maxCenterReach, EngineClock.perLegacyTickToEngine(num(rule, "speed", 2.2)), num(rule, "collisionRadius", .9), 0,
                ProjectileRules.of(rule, true), null);
        missile.checkedSpells = salvoChecked; missile.blockedSpells = salvoBlocked;
        missiles.add(missile); missileRegion(missile, Wire.REGION_START, now, null);
        CombatSounds.basic(owner, "release");
        ArenaServer.cue(owner, "curtain_salvo", Wire.CUE_PROJECTILE, serial, origin, direction, EngineClock.legacyTicksToEngine(10),
                salvoRank | (last ? Wire.CUE_EMPOWERED | Wire.CUE_CRITICAL : 0));
        if (salvoRounds == 0) finishSalvo(now);
        return true;
    }
    public void finishSalvo(long now) {
        if (salvoUntil == 0) return;
        if (owner.isAlive() && !closed) CombatSounds.skillById(owner, "curtain_salvo", "end", owner.position());
        salvoUntil = 0; salvoRounds = 0; magazine.finishSalvo();
        ArenaStatuses.remove(owner, "pillager_curtain_salvo");
        ArenaStatuses.refreshControl(owner);
        syncState(now);
        region("curtain_salvo", salvoSerial, Wire.REGION_END, salvoOrigin, salvoDirection, now, 0, 0, salvoRank, 1, null);
        ArenaServer.cue(owner, "curtain_salvo", Wire.CUE_FIELD_END, salvoSerial, owner.position(), Vec3.ZERO, 0, 0);
    }
    void onHurt(long now) { /* v8 hard plate expires from its slide; hurt never refreshes it. */ }
    private void awardHeroHit(Volley volley, LivingEntity target, long now) {
        if (!valid() || !(target instanceof ServerPlayer) || volley.refunded) return;
        volley.refunded = true;
        combat.skills().reduceCooldown("quick_slide", num(obj(config, "slide"), "heroHitCooldownRefund", .5), 0, now);
    }
    void tick(long now) {
        if (MatchRooms.paused(owner) || !valid()) return;
        magazine.view(now);
        if (salvo() && (now >= salvoUntil || !ArenaStatuses.canChannel(owner, false) || ServerMotion.active(owner))) finishSalvo(now);
        for (var missile : List.copyOf(missiles)) {
            if (!valid()) return;
            String skill = switch (missile.kind) { case POWDER -> "powder_bolt"; case SALVO -> "curtain_salvo"; default -> null; };
            try (var feedback = ArenaHitFeedback.scope(owner, skill, missile.volley == null ? missile.serial : missile.volley.serial)) {
                if (!step(missile, now)) {
                    missiles.remove(missile);
                    if (missile.kind == Kind.SCATTER && --missile.volley.pending == 0) resolveScatter(missile.volley, now);
                }
            }
        }
        for (var blast : List.copyOf(powderBlasts)) {
            if (now >= blast.at + EngineClock.legacyTicksToEngine(12)) {
                powderBlasts.remove(blast); explodedTrails.remove(blast.serial);
                region("powder_bolt", blast.serial, Wire.REGION_END, blast.from, blast.direction, now, 0, 0, blast.rank, 1, null);
            } else if (now >= blast.at && explodedTrails.add(blast.serial)) powderBlast(blast, now);
        }
        for (var cloud : List.copyOf(smoke)) {
            if (now >= cloud.until) {
                smoke.remove(cloud);
                if (cloud.audio != null && cloud.audio.finish())
                    CombatSounds.skillById(owner, "smokescreen", "end", cloud.center);
                region("smokescreen", cloud.serial, Wire.REGION_END, cloud.center, cloud.direction, now, 0, 0, cloud.rank, 1, null);
                continue;
            }
            if (now < cloud.opens) continue;
            var skill = obj(obj(combat.hero, "skills"), "smokescreen");
            if (!cloud.impacted) CombatSounds.skill(owner, skill, "release");
            if (cloud.audio != null) cloud.audio.tick(owner, skill, cloud.center, now);
            int interval = Math.max(1, EngineClock.legacyTicksToEngine(integer(obj(skill, "area"), "every", 3)));
            if (cloud.impacted && (now - cloud.opens) % interval != 0) continue;
            try (var feedback = ArenaHitFeedback.scope(owner, "smokescreen", cloud.serial)) {
                var targets = area(cloud.center, cloud.radius, cloud.surface);
                if (!cloud.impacted) {
                    cloud.impacted = true;
                    var impact = obj(skill, "smokeImpact");
                    for (var target : targets)
                        if (spellAllowed(target, cloud.checkedSpells, cloud.blockedSpells))
                            ArenaServer.damage(owner, target, magnitude("smokescreen", impact, cloud.rank, target),
                                    str(impact, "key", "physical"), false, "smokescreen");
                    ArenaServer.cue(owner, "smokescreen", Wire.CUE_CAST, cloud.serial, cloud.center, cloud.direction,
                            EngineClock.legacyTicksToEngine(12), cloud.rank);
                }
                for (var target : targets) {
                    if (!target.isAlive() || !spellAllowed(target, cloud.checkedSpells, cloud.blockedSpells)) continue;
                    applyEnemyBuffs("smokescreen", skill, cloud.rank, target, now);
                }
            }
        }
        syncState(now);
    }
    static JsonObject powderImpact(JsonObject skill) {
        for (var value : arr(skill, "effects")) {
            var effect = value.getAsJsonObject();
            if ("damage".equals(str(effect, "type", "")) && "enemy".equals(str(effect, "target", ""))) return effect;
        }
        throw new IllegalArgumentException("powder_bolt requires direct enemy damage");
    }
    static int powderDelay(JsonObject trail, boolean wall) {
        return EngineClock.legacyTicksToEngine(integer(trail, wall ? "wallDelayTicks" : "delayTicks", wall ? 3 : 12));
    }
    private void applyEnemyBuffs(String id, JsonObject skill, int rank, LivingEntity target, long now) {
        for (var value : arr(skill, "effects")) {
            var effect = value.getAsJsonObject();
            if (!"buff".equals(str(effect, "type", "")) || !"enemy".equals(str(effect, "target", ""))) continue;
            ArenaStatuses.apply(owner, target, str(effect, "key", ""), magnitude(id, effect, rank, target),
                    integer(effect, "duration", 5), integer(effect, "stacks", 1), "", 1, false, now);
        }
    }
    private boolean step(Missile missile, long now) {
        if (!valid()) return false;
        Vec3 from = missile.position, to = from.add(missile.direction.scale(Math.min(missile.speed, missile.left)));
        if (!world.hasChunkAt(net.minecraft.core.BlockPos.containing(to))) { end(missile, from, now, false); return false; }
        var wall = ArenaFields.clip(owner, from, to); boolean blocked = missile.rules.blockByWalls() && wall.getType() != HitResult.Type.MISS;
        if (blocked) to = ArenaGeometry.beforeWall(from, wall.getLocation());
        boolean basic = missile.kind == Kind.SCATTER || missile.kind == Kind.FINALE;
        for (var target : missile.rules.sweep(owner, from, to, missile.radius, missile.surface, false, basic)) {
            if (!valid()) return false;
            if (missile.hit.contains(target.getUUID())) continue;
            if (!missile.rules.canDamage(owner, target)) {
                if (missile.kind != Kind.SALVO && missile.rules.blockByActors()) { end(missile, ArenaGeometry.contact(owner, target, from, to, missile.radius), now, false); return false; }
                continue;
            }
            if ((missile.kind == Kind.SCATTER || missile.kind == Kind.FINALE) && ArenaGeometry.usePlanar(owner)
                    && !ArenaGeometry.edgeInRange(owner, missile.origin, target, missile.reach)) continue;
            Vec3 contact = ArenaGeometry.contact(owner, target, from, to, missile.radius);
            boolean intercepted;
            if (missile.kind == Kind.SCATTER) {
                var volley = missile.volley;
                if (volley.shieldChecked.add(target.getUUID()) && ArenaStatuses.interceptProjectile(owner, target, from)) volley.intercepted.add(target.getUUID());
                intercepted = volley.intercepted.contains(target.getUUID());
            } else intercepted = ArenaStatuses.interceptProjectile(owner, target, from);
            if (intercepted) { finishVisual(missile, contact, now); return false; }
            missile.hit.add(target.getUUID());
            switch (missile.kind) {
                case SCATTER -> missile.volley.contacts.merge(target, 1, Integer::sum);
                case FINALE -> finaleHit(missile, target, 1, now);
                case POWDER -> {
                    if (spellAllowed(target, missile.checkedSpells, missile.blockedSpells)
                            && ArenaServer.damage(owner, target, missile.damage, "physical_projectile", false, "powder_bolt")
                            && target.isAlive())
                        applyEnemyBuffs("powder_bolt", obj(obj(combat.hero, "skills"), "powder_bolt"), missile.rank, target, now);
                }
                case SALVO -> { end(missile, contact, now, false); return false; }
            }
            if (MatchUnits.building(target)) { finishVisual(missile, contact, now); return false; }
            if (missile.rules.stopsAfter(missile.hit.size() - 1)) { end(missile, contact, now, false); return false; }
        }
        missile.position = to; missile.left -= from.distanceTo(to);
        if (blocked || missile.left <= .001) {
            if (blocked && missile.kind == Kind.POWDER) ArenaFields.breakWallAt(owner, wall.getBlockPos());
            end(missile, to, now, blocked); return false;
        }
        return true;
    }
    private void end(Missile missile, Vec3 at, long now, boolean wall) {
        finishVisual(missile, at, now);
        switch (missile.kind) {
            case POWDER -> {
                var skill = obj(obj(combat.hero, "skills"), "powder_bolt");
                var trail = obj(skill, "powderTrail");
                // Direct hit and fuse share one spell-shield check. Only the bolt applies armor break.
                var blast = new PowderBlast(ArenaServer.nextCueSerial(), missile.serial, missile.rank,
                        missile.origin, at, missile.direction, missile.surface, now, now + powderDelay(trail, wall),
                        missile.checkedSpells, missile.blockedSpells);
                powderBlasts.add(blast);
                powderRegion(blast, now, null);
            }
            case FINALE -> {
                var finale = obj(config, "finale");
                double blastRadius = num(finale, "blastRadius", 2.2);
                for (var target : area(at, blastRadius, missile.surface))
                    if (!missile.hit.contains(target.getUUID())) finaleHit(missile, target, num(finale, "splashRatio", .35), now);
                ArenaServer.fx(owner, "visual:pillager_finale_blast", at, new Vec3(blastRadius,0,0), EngineClock.legacyTicksToEngine(12));
            }
            case SALVO -> salvoBlast(missile, at, now);
            default -> {}
        }
    }
    private void finishVisual(Missile missile, Vec3 at, long now) {
        missile.position = at;
        missileRegion(missile, Wire.REGION_END, now, null);
        ArenaServer.cue(owner, missile.kind == Kind.POWDER ? "powder_bolt" : missile.kind == Kind.SALVO ? "curtain_salvo" : null,
                Wire.CUE_FIELD_END, missile.serial, at, Vec3.ZERO, 0, 0);
    }
    private void resolveScatter(Volley volley, long now) {
        var scatter = obj(config, "scatter");
        for (var row : volley.contacts.entrySet()) {
            double ratio = num(scatter, "firstHitRatio", .95) + Math.max(0, row.getValue() - 1) * num(scatter, "additionalHitRatio", .20);
            double damage = MatchUnits.building(row.getKey()) ? volley.attackDamage : volley.damage * ratio;
            if (ArenaServer.weaponHit(owner, row.getKey(), damage, "physical_projectile", owner.position())) {
                awardHeroHit(volley, row.getKey(), now);
                ArenaServer.fx(owner, "visual:pillager_scatter_hit", row.getKey().getBoundingBox().getCenter(), Vec3.ZERO, EngineClock.legacyTicksToEngine(5));
            }
        }
    }
    private void finaleHit(Missile missile, LivingEntity target, double splash, long now) {
        if (MatchUnits.building(target)) {
            // Only a direct contact can damage a building. Never apply the missing-health finisher.
            if (missile.hit.contains(target.getUUID()))
                ArenaServer.weaponHit(owner, target, missile.volley.attackDamage, "physical_projectile", owner.position());
            return;
        }
        var rule = obj(config, "finale"); boolean omen = ArenaStatuses.hasFrom(target, str(rule, "omen", OMEN), owner);
        double raw = missile.damage * num(rule, "attackRatio", 1.5)
                + Math.max(0, target.getMaxHealth() - target.getHealth()) * num(rule, "missingHealthRatio", .07) * missile.volley.boost;
        if (omen) raw += (num(rule, "omenDamage", 25) + (missile.rank - 1) * num(rule, "omenDamagePerRank", 10)) * missile.volley.boost;
        if (ArenaServer.damage(owner, target, raw * splash, splash < 1 ? "physical_area_critical_fixed" : "physical_projectile_critical_fixed", true)) {
            awardHeroHit(missile.volley, target, now);
            if (omen) ArenaStatuses.apply(owner, owner, str(rule, "hasteStatus", "pillager_finale_stride"),
                    num(rule, "haste", .20) + bonusAttackSpeed() * num(obj(config, "attackSpeedConversion"), "finaleHastePerBonus", .2),
                    integer(rule, "hasteTicks", 36) + integer(rule, "omenHasteExtraTicks", 16), 1, "", 1, true, now);
        }
    }
    private void powderBlast(PowderBlast blast, long now) {
        try (var feedback = ArenaHitFeedback.scope(owner, "powder_bolt", blast.feedbackSerial)) {
            powderBlastScoped(blast, now);
        }
    }
    private void powderBlastScoped(PowderBlast blast, long now) {
        var skill = obj(obj(combat.hero, "skills"), "powder_bolt"); var trail = obj(skill, "powderTrail");
        double radius = num(obj(skill, "area"), "radius", .65), blastRadius = num(trail, "blastRadius", 2);
        var targets = new LinkedHashSet<>(area(blast.to, blastRadius, blast.surface));
        for (var target : world.getEntitiesOfClass(LivingEntity.class, ArenaGeometry.searchBox(owner, blast.from, blast.to, radius),
                target -> ArenaCombat.target(owner, target) && ArenaCombatLayers.same(blast.surface, target))) {
            if (Double.isFinite(ArenaGeometry.contactFraction(owner, target, blast.from, blast.to, radius, false))
                    && ArenaFields.sight(owner, blast.from, ArenaGeometry.actorCenter(owner, target))) targets.add(target);
        }
        for (var target : targets) if (spellAllowed(target, blast.checkedSpells, blast.blockedSpells))
            ArenaServer.damage(owner, target, magnitude("powder_bolt", obj(trail, "damage"), blast.rank, target), "physical", false, "powder_bolt");
        ArenaServer.cue(owner, "powder_bolt", Wire.CUE_CAST, blast.serial, blast.to, blast.direction, EngineClock.legacyTicksToEngine(12),
                blast.rank | Wire.CUE_TERMINAL | Wire.CUE_EMPOWERED);
    }
    private void salvoBlast(Missile missile, Vec3 at, long now) {
        var skill = obj(obj(combat.hero, "skills"), "curtain_salvo"); var rule = obj(skill, "salvo");
        double radius = num(rule, missile.finalRound ? "finaleRadius" : "radius", missile.finalRound ? 2.25 : 1.5);
        for (var target : area(at, radius, missile.surface)) {
            boolean omen = ArenaStatuses.hasFrom(target, OMEN, owner);
            if (!spellAllowed(target, missile.checkedSpells, missile.blockedSpells)) continue;
            double damage = magnitude("curtain_salvo", obj(rule, missile.finalRound ? "finalDamage" : "shotDamage"), missile.rank, target);
            if (!ArenaServer.damage(owner, target, damage, missile.finalRound ? "physical_area_critical_fixed" : "physical_area", false, "curtain_salvo")) continue;
            if (missile.finalRound) {
                if (omen) ArenaStatuses.apply(owner, target, "stun", 0, integer(rule, "finalOmenStunTicks", 9), 1, "", 1, false, now);
            } else {
                for (var value : arr(rule, "onShot")) {
                    var effect = value.getAsJsonObject();
                    ArenaStatuses.apply(owner, target, str(effect, "key", ""), num(effect, "amount", 0), integer(effect, "duration", 20), 1, "", 1, false, now);
                }
            }
        }
        // Anchor terminal blast cue strictly on the arena floor surface (not floating at +1.05m barrel height) to eliminate overhead camera parallax overshoot!
        Vec3 groundBlastAt = new Vec3(at.x, missile.surface + 0.06, at.z);
        ArenaServer.cue(owner, "curtain_salvo", Wire.CUE_CAST, missile.serial, groundBlastAt, missile.direction, EngineClock.legacyTicksToEngine(14),
                missile.rank | Wire.CUE_TERMINAL | (missile.finalRound ? Wire.CUE_EMPOWERED | Wire.CUE_CRITICAL : 0));
    }
    private List<LivingEntity> area(Vec3 center, double radius, double surface) {
        return world.getEntitiesOfClass(LivingEntity.class, ArenaGeometry.searchBox(owner, center, center, radius),
                target -> ArenaCombat.target(owner, target) && (!ArenaGeometry.usePlanar(owner) || ArenaCombatLayers.same(surface, target)))
                .stream().filter(target -> (ArenaGeometry.usePlanar(owner) ? target.position().subtract(center).horizontalDistanceSqr()
                        : target.getBoundingBox().getCenter().distanceToSqr(center)) <= radius * radius
                        && ArenaFields.sight(owner, center, ArenaGeometry.actorCenter(owner, target))).limit(64).toList();
    }
    private double magnitude(String id, JsonObject effect, int rank, LivingEntity target) {
        return SkillValues.baseMagnitude(combat.hero, "pillager", id, effect, rank)
                + num(effect, "adRatio", 0) * combat.stat("attack_damage") + num(effect, "apRatio", 0) * combat.stat("ability_power")
                + (target == null ? 0 : num(obj(effect, "scaling"), "targetMissingHealth", 0) * Math.max(0, target.getMaxHealth() - target.getHealth()));
    }
    private boolean spellAllowed(LivingEntity target, Set<UUID> checked, Set<UUID> blocked) {
        if (!valid()) return false;
        if (checked.add(target.getUUID()) && ArenaStatuses.blockSpell(owner, target)) blocked.add(target.getUUID());
        return !blocked.contains(target.getUUID());
    }
    private void region(String id, int serial, int mode, Vec3 at, Vec3 direction, long now, int duration, int age, int rank,
                        double strength, ServerPlayer viewer) {
        region(id, serial, mode, at, direction, now, duration, age, rank, strength, viewer, -1);
    }
    private void region(String id, int serial, int mode, Vec3 at, Vec3 direction, long now, int duration, int age, int flags,
                        double strength, ServerPlayer viewer, float length) {
        region(id, serial, mode, at, direction, now, duration, age, flags, strength, viewer, length, .8f);
    }
    private void region(String id, int serial, int mode, Vec3 at, Vec3 direction, long now, int duration, int age, int flags,
                        double strength, ServerPlayer viewer, float length, float speed) {
        var snapshot = ArenaCatalog.snapshot();
        var packet = new Wire.Region(snapshot.revision(), owner.getId(), CueIds.hero(snapshot, "pillager"), CueIds.skill(snapshot, "pillager", id),
                serial, now, mode, at.x, at.y, at.z, (float)direction.x, (float)direction.y, (float)direction.z,
                duration, -1, flags, age, speed, (float)strength, length);
        if (viewer == null) ArenaServer.region(owner, packet); else ArenaServer.sendRegion(viewer, packet);
    }
    private void powderRegion(PowderBlast blast, long now, ServerPlayer viewer) {
        int duration = (int)Math.max(0, blast.at + EngineClock.legacyTicksToEngine(12) - now);
        region("powder_bolt", blast.serial, Wire.REGION_START, blast.from, blast.direction, now, duration,
                (int)Math.max(0, now - blast.born), blast.rank | Wire.REGION_DRAGGED, 1, viewer, (float)blast.from.distanceTo(blast.to));
    }
    void replay(ServerPlayer viewer, long now) {
        sendState(viewer, now, true);
        for (var missile : missiles) missileRegion(missile, Wire.REGION_START, now, viewer);
        for (var blast : powderBlasts) powderRegion(blast, now, viewer);
        for (var cloud : smoke) region("smokescreen", cloud.serial, Wire.REGION_START, cloud.center, cloud.direction, now,
                (int)Math.max(0, cloud.until - now), (int)Math.max(0, now - cloud.born), cloud.rank, 1, viewer);
        if (salvo()) region("curtain_salvo", salvoSerial, Wire.REGION_START, salvoOrigin, salvoDirection, now,
                (int)Math.max(0, salvoUntil - now), (int)Math.max(0, now - salvoBorn), salvoRank, 1, viewer);
    }
    /** A player joining a previously paused room may switch to a lower clock. */
    static boolean heartbeatDue(long last, long now) {
        return now < last || now - last >= EngineClock.targetTps();
    }
    private void syncState(long now) {
        View state = view(now);
        boolean changed = lastState == null || state.remaining != lastState.remaining || state.nextShotBoost != lastState.nextShotBoost
                || state.salvo != lastState.salvo || state.salvoRounds != lastState.salvoRounds;
        var viewers = new HashSet<>(PlayerLookup.tracking(owner));
        viewers.removeIf(viewer -> !canObserve(viewer)); viewers.add(owner);
        for (var prior : List.copyOf(stateAudience)) if (!viewers.contains(prior)) untrack(prior, now);
        boolean refresh = changed || heartbeatDue(lastStateTick, now);
        for (var viewer : viewers) if (refresh || !stateAudience.contains(viewer)) sendState(viewer, now, true);
        if (refresh) { lastState = state; lastStateTick = now; }
    }
    void sendState(ServerPlayer viewer, long now, boolean active) {
        if (viewer.hasDisconnected() || !ServerPlayNetworking.canSend(viewer, PillagerPackets.State.TYPE)) return;
        if (active && !canObserve(viewer)) return;
        var state = view(now);
        ServerPlayNetworking.send(viewer, new PillagerPackets.State(ArenaCatalog.snapshot().revision(), now, owner.getId(), owner.getUUID(), active,
                state.remaining, state.capacity, state.reloadTicksLeft, state.reloadTicks, (float)state.nextShotBoost,
                state.salvo, state.salvoRounds, state.salvoCapacity, state.salvoTicksLeft));
        if (active) stateAudience.add(viewer);
    }
    private boolean canObserve(ServerPlayer viewer) {
        return viewer == owner || viewer.level() == world && (!owner.isInvisibleTo(viewer) || revealed(viewer, owner))
                && CombatVision.entity(viewer, owner);
    }
    void untrack(ServerPlayer viewer, long now) { if (stateAudience.remove(viewer)) sendState(viewer, now, false); }
    private void missileRegion(Missile missile, int mode, long now, ServerPlayer viewer) {
        String id = switch (missile.kind) { case POWDER -> "powder_bolt"; case SALVO -> "curtain_salvo"; default -> "magazine"; };
        int flags = missile.rank | Wire.REGION_PROJECTILE | (missile.finalRound ? Wire.REGION_EMPOWERED : 0);
        region(id, missile.serial, mode, mode == Wire.REGION_END ? missile.position : missile.origin, missile.direction, now,
                mode == Wire.REGION_END ? 0 : (int)Math.ceil(missile.left / missile.speed) + 1,
                (int)Math.max(0, now - missile.born), flags, 1, viewer, (float)missile.reach, (float)(missile.speed * EngineClock.scale()));
    }
    public static boolean immobile(LivingEntity target) {
        if (!(target instanceof ServerPlayer player)) return false;
        var combat = ArenaServer.combat(player);
        return combat != null && combat.pillager() != null && combat.pillager().salvo()
                && ArenaServer.now(player) < combat.pillager().salvoUntil;
    }
    public static boolean revealed(ServerPlayer viewer, LivingEntity target) {
        return MatchVision.revealed(viewer, target) || ArenaStatuses.hasFrom(target, OMEN, viewer);
    }
    public static boolean canSee(ServerPlayer viewer, LivingEntity target) { return canExplore(viewer, target.position(), target); }
    public static boolean canExplore(ServerPlayer viewer, Vec3 point) { return canExplore(viewer, point, null); }
    private static boolean constrains(PillagerRuntime runtime, Smoke cloud, ServerPlayer viewer, long now) {
        return runtime.valid() && viewer.level() == runtime.world && ArenaFields.recipient(runtime.owner, viewer, "enemy")
                && cloud.maskTicks(now) > 0 && ArenaCombatLayers.same(cloud.surface, viewer)
                && !cloud.blockedSpells.contains(viewer.getUUID()) && ArenaStatuses.hasFrom(viewer, SMOKE, runtime.owner)
                && viewer.position().subtract(cloud.center).horizontalDistanceSqr() <= cloud.radius * cloud.radius;
    }
    /** Connection-private masks are the same effective clouds used by canExplore, including spell blocks. */
    static void syncSmoke(ServerPlayer viewer, long now) {
        if (viewer.hasDisconnected() || !ServerPlayNetworking.canSend(viewer, PillagerPackets.Smoke.TYPE)) return;
        var masks = new ArrayList<PillagerPackets.Mask>(); var signature = new ArrayList<SmokeToken>();
        for (var runtime : ACTIVE) {
            if (runtime.smoke.isEmpty()) continue;
            long cloudNow = ArenaServer.now(runtime.owner);
            for (var cloud : runtime.smoke) if (constrains(runtime, cloud, viewer, cloudNow)) {
                masks.add(new PillagerPackets.Mask(runtime.owner.getId(), cloud.serial, cloud.center.x, cloud.surface, cloud.center.z,
                        (float)cloud.radius, cloud.maskTicks(cloudNow)));
                signature.add(new SmokeToken(runtime.owner.getUUID(), cloud.serial, cloud.until));
            }
        }
        long revision = ArenaCatalog.snapshot().revision(); var prior = SMOKE_SENT.get(viewer.getUUID());
        if (prior != null && prior.viewer == viewer && prior.world == viewer.level() && prior.revision == revision
                && prior.signature.equals(signature) && !heartbeatDue(prior.tick, now)) return;
        ServerPlayNetworking.send(viewer, new PillagerPackets.Smoke(revision, now, viewer.getId(), viewer.getUUID(), masks));
        SMOKE_SENT.put(viewer.getUUID(), new SmokeSent(viewer, viewer.level(), revision, List.copyOf(signature), now));
    }
    static void forgetSmoke(ServerPlayer viewer) { SMOKE_SENT.remove(viewer.getUUID()); }
    static void resetSmoke() { SMOKE_SENT.clear(); }
    private static boolean canExplore(ServerPlayer viewer, Vec3 point, LivingEntity target) {
        for (var runtime : ACTIVE) {
            if (runtime.smoke.isEmpty()) continue;
            long now = ArenaServer.now(runtime.owner);
            for (var cloud : runtime.smoke) {
                if (!constrains(runtime, cloud, viewer, now)) continue;
                if (point.subtract(cloud.center).horizontalDistanceSqr() > cloud.radius * cloud.radius
                        || target != null && !ArenaCombatLayers.same(cloud.surface, target)) return false;
            }
        }
        return true;
    }
    @Override public void close() {
        if (closed) return;
        long now = ArenaServer.now(owner);
        finishSalvo(now); closed = true; ACTIVE.remove(this);
        for (var viewer : world.players()) syncSmoke(viewer, ArenaServer.now(viewer));
        for (var viewer : List.copyOf(stateAudience)) sendState(viewer, now, false);
        stateAudience.clear();
        for (var missile : missiles) {
            ArenaServer.cue(owner, null, Wire.CUE_FIELD_END, missile.serial, missile.position, Vec3.ZERO, 0, 0);
            missileRegion(missile, Wire.REGION_END, now, null);
        }
        for (var blast : powderBlasts) region("powder_bolt", blast.serial, Wire.REGION_END, blast.from, blast.direction, now, 0, 0, blast.rank, 1, null);
        for (var cloud : smoke) region("smokescreen", cloud.serial, Wire.REGION_END, cloud.center, cloud.direction, now, 0, 0, cloud.rank, 1, null);
        missiles.clear(); smoke.clear(); powderBlasts.clear(); explodedTrails.clear();
    }
}
