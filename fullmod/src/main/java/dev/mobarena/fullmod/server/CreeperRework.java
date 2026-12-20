package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.engine.EnginePhysics;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Server-owned fuses, storm strikes and contact reactions. All times use the owner's room clock. */
final class CreeperRework {
    private static final String NORMAL = "creeper", CHARGED = "charged_creeper", STATIC = "charged_static_v6";
    private static final String STALK = "creeper/stalk";
    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final Map<UUID, Long> MARTYR_READY = new HashMap<>();
    private static final Set<String> BLASTS = Set.of("spark", "leap", "defuse", "overload");
    private static int retaliationDepth;

    private CreeperRework() {}

    private record Burst(String skill, double damage, double radius, long at, boolean empowered) {}
    private record Martyr(DamageSource cause, long at) {}
    private record BlastTail(String skill, Vec3 position, long due) {
        BlastTail tick(ServerPlayer owner, long now) {
            if (now < due) return this;
            CombatSounds.skillById(owner, skill, "end", position);
            return null;
        }
    }
    static MatchVision.Trap groundTrap(ServerPlayer owner) {
        var s = STATES.get(owner.getUUID());
        return s != null && s.owner == owner && s.bomb != null && s.bomb.host == null ? s.bomb : null;
    }

    private static final class Bomb implements MatchVision.Trap {
        @Override public Vec3 point() { return position; }
        @Override public boolean live(ServerPlayer owner) {
            return groundTrap(owner) == this && until > ArenaServer.now(owner);
        }
        @Override public void disarm(ServerPlayer owner) {
            if (groundTrap(owner) != this) return;
            STATES.get(owner.getUUID()).bomb = null;
            endBomb(owner, this);
        }
        final LivingEntity host;
        Vec3 position;
        final String skill;
        final long armed, until;
        long nextLoop;
        final double damage, radius;
        int stacks;
        Bomb(LivingEntity host, Vec3 position, String skill, long now, int fuse, double damage, double radius) {
            this.host = host;
            this.position = position;
            this.skill = skill;
            this.armed = now + ticks(6);
            this.nextLoop = armed;
            this.until = now + ticks(fuse);
            this.damage = damage;
            this.radius = radius;
        }
    }

    private static final class State {
        final ServerPlayer owner;
        long combatAt, refresh, ionUntil;
        boolean stalk;
        Bomb bomb;
        Burst landing, pressure, mega, storm;
        long nextPulse, nextStormLoop;
        BlastTail bombTail, megaTail;
        int pulses;
        Martyr martyr;
        final Map<UUID, Integer> counts = new HashMap<>();
        final Map<UUID, Long> thorns = new HashMap<>(), paralysis = new HashMap<>();
        State(ServerPlayer owner, long now) { this.owner = owner; combatAt = now; }
    }
    private static State state(ServerPlayer owner, long now) {
        State old = STATES.get(owner.getUUID());
        if (old != null && old.owner == owner) return old;
        State next = new State(owner, now);
        STATES.put(owner.getUUID(), next);
        return next;
    }
    private static int ticks(int legacy) { return EngineClock.legacyTicksToEngine(legacy); }
    static void reset() { STATES.clear(); MARTYR_READY.clear(); retaliationDepth = 0; }
    static void forgetMatch(UUID id) { MARTYR_READY.remove(id); }
    static void clear(ServerPlayer owner) {
        State s = STATES.get(owner.getUUID());
        if (s != null && s.owner == owner) {
            STATES.remove(owner.getUUID());
            if (s.bomb != null) endBomb(owner, s.bomb);
            if (s.pressure != null) end(owner, "pressure");
            if (s.mega != null) end(owner, "mega");
            if (s.martyr != null) end(owner, "martyr");
            if (s.ionUntil != 0) end(owner, "ion");
            if (s.storm != null) end(owner, "storm");
        }
        if (MatchRooms.arena(owner) == null) forgetMatch(owner.getUUID());
    }
    private static void fx(ServerPlayer owner, String name, Vec3 origin, Vec3 data, int duration) {
        ArenaServer.fx(owner, "visual:v19_" + name, origin, data, ticks(duration));
    }
    private static void field(ServerPlayer owner, String name, double radius, int duration) {
        fx(owner, name, owner.position(), new Vec3(radius, hot(owner) ? 1 : 0, 0), duration);
    }
    private static void end(ServerPlayer owner, String name) {
        ArenaServer.fx(owner, "visual:v19_" + name, owner.position(), Vec3.ZERO, 0);
    }
    private static void endBomb(ServerPlayer owner, Bomb bomb) {
        if (bomb.host == null)
            ArenaServer.fx(owner, "visual:v19_tnt_ground", bomb.position, Vec3.ZERO, 0);
        else ArenaServer.fxOn(owner, bomb.host, "visual:v19_tnt_stuck", bomb.position, Vec3.ZERO, 0);
    }
    private static void blast(ServerPlayer owner, Vec3 pos, double radius, int variant, int duration) {
        fx(owner, "blast", pos, new Vec3(radius, variant, 0), duration);
    }
    private static void thunder(ServerPlayer owner, LivingEntity enemy, int variant) {
        if (CombatVision.entity(owner, enemy))
            ArenaServer.fxOn(owner, enemy, "visual:v19_thunder", enemy.position(), new Vec3(.85, variant, 0), ticks(10));
    }
    private static boolean enemy(ServerPlayer owner, LivingEntity target) {
        return ArenaFields.recipient(owner, target, "enemy") && MatchRooms.arena(owner) == MatchRooms.arena(target);
    }
    private static List<LivingEntity> enemies(ServerPlayer owner, Vec3 origin, double radius) {
        return owner.level().getEntitiesOfClass(LivingEntity.class, ArenaGeometry.searchBox(owner, origin, origin, radius),
                t -> enemy(owner, t) && ArenaCombatLayers.same(owner, t)
                        && t.position().subtract(origin).horizontalDistanceSqr() <= radius * radius
                        && ArenaFields.sight(owner, origin.add(0, .9, 0), ArenaGeometry.actorCenter(owner, t)));
    }
    private static Vec3 heading(ServerPlayer owner, Vec3 point) {
        Vec3 forward = point == null ? Vec3.ZERO : point.subtract(owner.position()).multiply(1, 0, 1);
        if (forward.horizontalDistanceSqr() < .0001) forward = owner.getLookAngle().multiply(1, 0, 1);
        return forward.horizontalDistanceSqr() < .0001 ? Vec3.directionFromRotation(0, owner.getYRot()) : forward.normalize();
    }
    private static LivingEntity firstContact(ServerPlayer owner, Vec3 from, Vec3 to, double radius) {
        return owner.level().getEntitiesOfClass(LivingEntity.class, ArenaGeometry.searchBox(owner, from, to, radius),
                e -> enemy(owner, e) && ArenaCombatLayers.same(owner, e)
                        && ArenaGeometry.contactFraction(owner, e, from, to, radius, false) <= 1
                        && ArenaFields.sight(owner, from, ArenaGeometry.actorCenter(owner, e)))
                .stream().min(Comparator.<LivingEntity>comparingDouble(e ->
                        ArenaGeometry.contactFraction(owner, e, from, to, radius, false))
                        .thenComparingInt(LivingEntity::getId)).orElse(null);
    }
    private static boolean harmful(ServerPlayer owner, LivingEntity target, double amount, String skill) {
        return ArenaServer.damage(owner, target, amount, "magic_area", false, skill);
    }
    private static void status(ServerPlayer source, LivingEntity target, String key, double amount, int duration, long now) {
        if (source == target || enemy(source, target))
            ArenaStatuses.apply(source, target, key, amount, duration, 1, "", 1, false, now);
    }
    private static void shock(ServerPlayer owner, LivingEntity enemy, int duration, long now) {
        status(owner, enemy, STATIC, .12, duration, now);
    }

    private static boolean hot(ServerPlayer owner) {
        return NORMAL.equals(ArenaServer.heroId(owner)) && ArenaServer.resource(owner) >= 50
                && !ArenaStatuses.has(owner, "break_passive");
    }
    private static void engage(State s, long now) {
        s.combatAt = now;
        if (s.stalk) {
            s.stalk = false;
            ArenaStatuses.releaseLease(s.owner, STALK, 0, now);
        }
    }
    private static void stalk(State s, long now) {
        ServerPlayer owner = s.owner;
        if (s.stalk && !ArenaStatuses.hasFrom(owner, "camouflage", owner)) engage(s, now);
        if (s.martyr != null || s.mega != null || now - s.combatAt < ticks(80)
                || ArenaStatuses.has(owner, "break_passive") || now < s.refresh) return;
        s.stalk = true;
        s.refresh = now + ticks(12);
        ArenaStatuses.apply(owner, owner, "camouflage", 0, 24, 1, STALK, 1, true, now);
        ArenaStatuses.apply(owner, owner, "haste", .14, 24, 1, STALK, 1, true, now);
    }

    static boolean castStickyTntToss(ServerPlayer owner, String skillId, JsonObject e, double amount, Vec3 center, long now) {
        State s = state(owner, now);
        engage(s, now);
        double range = Math.clamp(num(e, "length", 7.8), 4, 11);
        // Snapshot the footprint at release so subsequent attacks can increase the payload
        // without changing the danger radius already shown to nearby players.
        double radius = Math.clamp(num(e, "radius", 3.1), 2, 4.5) + (hot(owner) ? .45 : 0);
        Vec3 from = owner.position().add(0, .9, 0);
        double distance = center == null ? range : Math.min(range, center.subtract(owner.position()).horizontalDistance());
        Vec3 end = from.add(heading(owner, center).scale(distance));
        LivingEntity host = firstContact(owner, from, end, .7);
        Vec3 spot = host == null ? center == null ? end.add(0, -.9, 0) : center : host.position();
        Vec3 impact = host == null ? spot.add(0, .2, 0) : ArenaGeometry.actorCenter(owner, host);
        if (host == null || CombatVision.entity(owner, host)) fx(owner, "tnt_throw", from, impact.subtract(from), 6);
        if (host != null && (ArenaStatuses.interceptProjectile(owner, host, from) || ArenaStatuses.blockSpell(owner, host))) return true;
        if (s.bomb != null) endBomb(owner, s.bomb);
        int fuse = Math.clamp(integer(e, "duration", 22), 14, 40) + (host == null ? 8 : 0);
        s.bomb = new Bomb(host, spot, skillId, now, fuse, amount, radius);
        Vec3 data = new Vec3(radius, hot(owner) ? 1 : 0, 0);
        if (host == null) fx(owner, "tnt_ground", spot, data, fuse);
        else {
            ArenaServer.resource(owner, 18);
            ArenaServer.fxOn(owner, host, "visual:v19_tnt_stuck", spot, data, ticks(fuse));
        }
        return true;
    }

    private static void knock(ServerPlayer owner, LivingEntity target) {
        Vec3 direction = target.position().subtract(owner.position()).multiply(1, 0, 1).normalize();
        if (!enemy(owner, target) || !ArenaStatuses.canDisplace(target) || direction.lengthSqr() < .001) return;
        if (target instanceof ServerPlayer player) ServerMotion.impulse(player, direction, .85, 0, false);
        else {
            var minion = MatchUnits.laneMotion(owner, target);
            if (minion != null) minion.impulse(direction, .85, MotionCurve.DASH_ARC);
            else {
                target.setDeltaMovement(direction.scale(EngineClock.perLegacyTickToEngine(.75))
                        .add(0, EnginePhysics.scaleJumpPower(target.level(), .18f), 0));
                target.hurtMarked = true;
            }
        }
    }
    private static boolean jump(ServerPlayer owner, Vec3 dir, double distance, float arc) {
        if (!ArenaStatuses.canDash(owner)) return false;
        if (MatchRooms.arena(owner) != null) return ServerMotion.arenaDash(owner, dir, distance, MotionCurve.DASH_TICKS, arc, null);
        Vec3 land = ServerMotion.landingPoint(owner, owner.position().add(dir.scale(distance)), arc);
        return ServerMotion.wallFlight(owner, land, MotionCurve.DASH_TICKS, arc)
                || ServerMotion.travel(owner, dir, distance, MotionCurve.DASH_TICKS, arc) != null;
    }
    static boolean castBlastJumpCharge(ServerPlayer owner, String skillId, JsonObject e, double amount, Vec3 center, long now) {
        if (!ArenaStatuses.canDash(owner)) return false;
        State s = state(owner, now);
        engage(s, now);
        double range = Math.clamp(num(e, "length", 5.4), 3, 7.5);
        double distance = center == null ? range : Math.min(range, center.subtract(owner.position()).horizontalDistance());
        double radius = Math.clamp(num(e, "radius", 2.8), 1.8, 4);
        Vec3 from = owner.position(), dir = heading(owner, center);
        for (var victim : enemies(owner, from, radius)) {
            if (!harmful(owner, victim, amount * .55, skillId)) continue;
            status(owner, victim, "blind", 0, 18, now);
            knock(owner, victim);
        }
        blast(owner, from, radius, 1, 10);
        if (!owner.isAlive() || MatchParticipant.waiting(owner)) return true;
        jump(owner, dir, distance, .42f * MotionCurve.DASH_TICKS / 4);
        status(owner, owner, "creeper_slow_immune_v10", 0, 36, now);
        status(owner, owner, "haste", .24, 32, now);
        ArenaServer.resource(owner, 25);
        s.landing = new Burst(skillId, amount, 2.6, now + ticks(MotionCurve.DASH_TICKS + 1), false);
        return true;
    }

    static boolean castPressurizedShell(ServerPlayer owner, String skillId, JsonObject e, double amount, long now) {
        State s = state(owner, now);
        engage(s, now);
        double shield = amount + .1 * Math.max(0, owner.getMaxHealth() - owner.getHealth());
        double radius = Math.clamp(num(e, "radius", 3.2), 2, 4.5);
        ArenaStatuses.clearSlows(owner);
        ArenaStatuses.shield(owner, owner, shield, 50, "timed", 0, 1, now, skillId, "", "universal", "replace", false, false);
        status(owner, owner, "creeper_burning_run_v8", .32, 44, now);
        status(owner, owner, "creeper_slow_immune_v10", 0, 44, now);
        ArenaServer.resource(owner, 22);
        s.pressure = new Burst(skillId, shield * .68, radius, now + ticks(34), false);
        field(owner, "pressure", radius, 34);
        return true;
    }

    static boolean castMegaCreeperDetonate(ServerPlayer owner, String skillId, JsonObject e, double amount, long now) {
        State s = state(owner, now);
        engage(s, now);
        boolean red = hot(owner);
        double radius = Math.clamp(num(e, "radius", 4.8), 3.4, 6.2) + (red ? .5 : 0);
        ArenaStatuses.clearSlows(owner);
        status(owner, owner, "haste", .38, 13, now);
        status(owner, owner, "damage_reduction", .42, 13, now);
        status(owner, owner, "cc_immune", 0, 13, now);
        s.mega = new Burst(skillId, amount, radius, now + ticks(13), red);
        field(owner, "mega", radius, 13);
        return true;
    }

    static boolean castBallLightningArc(ServerPlayer owner, String skillId, JsonObject e, double amount, Vec3 center, long now) {
        double range = Math.clamp(num(e, "length", 8.2), 4.5, 11);
        double radius = Math.clamp(num(e, "radius", 4.6), 3, 6.5);
        Vec3 start = owner.position().add(0, .9, 0);
        Vec3 end = start.add(heading(owner, center).scale(range));
        LivingEntity target = firstContact(owner, start, end, .9);
        if (target == null) {
            Vec3 stop = ArenaFields.clip(owner, start, end).getLocation();
            fx(owner, "arc", start, stop.subtract(start), 9);
            CombatSounds.skillById(owner, skillId, "impact", stop);
            return true;
        }
        var hit = new HashSet<UUID>();
        for (int index = 0; index < 4 && target != null; index++) {
            if (!owner.isAlive() || MatchParticipant.waiting(owner)) break;
            Vec3 contact = ArenaGeometry.actorCenter(owner, target);
            if (CombatVision.entity(owner, target)) fx(owner, "arc", start, contact.subtract(start), 9);
            if (ArenaStatuses.interceptProjectile(owner, target, start) || ArenaStatuses.blockSpell(owner, target)) break;
            if (index == 0) CombatSounds.skillById(owner, skillId, "impact", contact);
            boolean marked = ArenaStatuses.stacks(target, STATIC) > 0;
            Vec3 origin = target.position();
            if (!ArenaServer.damage(owner, target, arcDamage(amount, index, marked),
                    "magic_projectile", false, skillId, false, start)) break;
            hit.add(target.getUUID());
            if (marked) {
                status(owner, target, "stun", 0, 15, now);
                ArenaServer.heal(owner, owner, 22 + Math.max(0, owner.getMaxHealth() - owner.getHealth()) * .05);
            }
            shock(owner, target, 75, now);
            if (index == 3) break;
            start = contact;
            target = enemies(owner, origin, radius).stream()
                    .filter(t -> !hit.contains(t.getUUID()) && CombatVision.entity(owner, t))
                    .min(Comparator.<LivingEntity>comparingDouble(t -> t.position().subtract(origin).horizontalDistanceSqr())
                            .thenComparingInt(LivingEntity::getId)).orElse(null);
        }
        if (!hit.isEmpty()) ArenaServer.resource(owner, 22);
        return true;
    }

    private static void pull(ServerPlayer owner, LivingEntity victim, double max, double gap, int duration) {
        if (!enemy(owner, victim) || !ArenaStatuses.canDisplace(victim)) return;
        Vec3 dir = owner.position().subtract(victim.position()).multiply(1, 0, 1);
        double distance = Math.min(max, dir.length() - gap);
        if (distance > .05)
            ServerMotion.grab(owner, victim, victim.position().add(dir.normalize().scale(distance)), duration);
    }

    static boolean castMagneticIonField(ServerPlayer owner, String skillId, JsonObject e, double amount, long now) {
        State s = state(owner, now);
        double radius = Math.clamp(num(e, "radius", 4.4), 2.5, 6);
        ArenaStatuses.clearSlows(owner);
        ArenaStatuses.shield(owner, owner, amount + .06 * owner.getMaxHealth(), 70, "timed",
                0, 1, now, skillId, "", "universal", "replace", false, false);
        s.ionUntil = now + ticks(70);
        ArenaServer.resource(owner, 18);
        field(owner, "ion", radius, 70);
        for (var victim : enemies(owner, owner.position(), radius)) {
            boolean marked = ArenaStatuses.stacks(victim, STATIC) > 0;
            if (!harmful(owner, victim, amount * (marked ? .55 : .35), skillId)) continue;
            shock(owner, victim, 70, now);
            status(owner, victim, "slow", .32, 30, now);
            pull(owner, victim, marked ? 2.1 : 1.35, 1.25, 6);
        }
        return true;
    }

    static boolean castLivingThunderstorm(ServerPlayer owner, String skillId, JsonObject e, double amount, long now) {
        State s = state(owner, now);
        double radius = Math.clamp(num(e, "radius", 4.6), 3, 6.5);
        int duration = Math.clamp(integer(e, "duration", 80), 30, 140);
        ArenaStatuses.clearSlows(owner);
        status(owner, owner, "haste", .28, duration, now);
        status(owner, owner, "damage_reduction", .22, duration, now);
        ArenaServer.resource(owner, 30);
        s.counts.clear();
        s.storm = new Burst(skillId, amount * .44, radius, now + ticks(duration), false);
        s.nextPulse = now + ticks(13);
        s.nextStormLoop = now + ticks(16);
        s.pulses = 0;
        field(owner, "storm", radius, duration);
        for (var victim : enemies(owner, owner.position(), radius)) {
            if (!harmful(owner, victim, amount, skillId)) continue;
            thunder(owner, victim, 3);
            shock(owner, victim, 80, now);
            pull(owner, victim, 1.6, 1.4, 5);
        }
        return true;
    }

    static double arcDamage(double amount, int hop, boolean marked) {
        return amount * (hop == 0 ? 1 : .82) * (marked ? 1.22 : 1);
    }
    static double stickyDamage(double amount, int stacks) {
        return amount * (1 + .22 * Math.clamp(stacks, 0, 2));
    }
    static double coreBonus(double distanceSquared, double maxHealth) {
        return distanceSquared <= 2.5 * 2.5 ? Math.min(280, maxHealth * .12) : 0;
    }
    static boolean proc(Map<UUID, Long> timers, UUID victim, long now, int seconds) {
        if (timers.getOrDefault(victim, 0L) > now) return false;
        timers.put(victim, now + EngineClock.secondsToTicks(seconds));
        return true;
    }
    static boolean martyr(LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)) return false;
        State s = STATES.get(player.getUUID());
        return s != null && s.owner == player && s.martyr != null;
    }
    static double modify(LivingEntity source, LivingEntity target, double amount, boolean periodic, String skill) {
        if (martyr(target)) return 0;
        return !periodic && skill != null && BLASTS.contains(skill) && source instanceof ServerPlayer player && hot(player)
                ? amount * 1.18 : amount;
    }
    static void takedown(ServerPlayer killer) {
        if (killer == null || !killer.isAlive() || !NORMAL.equals(ArenaServer.heroId(killer))) return;
        var combat = ArenaServer.combat(killer);
        if (combat == null) return;
        combat.skills().reduceCooldown("leap", 0, .65, ArenaServer.now(killer));
        ArenaServer.resource(killer, 30);
    }
    static void hit(ServerPlayer source, LivingEntity target, double healthDealt, String kind, boolean basic, String skill) {
        if (!(healthDealt > 0) || source == null || target == source || !source.isAlive() || MatchParticipant.waiting(source)) return;
        String hero = ArenaServer.heroId(source);
        long now = ArenaServer.now(source);
        if (NORMAL.equals(hero)) {
            State s = state(source, now);
            engage(s, now);
            if (s.bomb != null && s.bomb.host == target && !"spark".equals(skill)) s.bomb.stacks = Math.min(2, s.bomb.stacks + 1);
        } else if (CHARGED.equals(hero) && "anger_hit".equals(skill)) {
            CombatSounds.heroAt(source, "passive_proc", target.position());
        } else if (CHARGED.equals(hero) && basic && retaliationDepth == 0 && ArenaServer.resource(source) >= 75
                && !ArenaStatuses.has(source, "break_passive") && enemy(source, target)
                && proc(state(source, now).paralysis, target.getUUID(), now, 5)) {
            ArenaServer.resource(source, -35);
            double amount = 28 + ArenaServer.level(source) * 5 + source.getMaxHealth() * .04;
            if (harmful(source, target, amount, "fuse")) {
                CombatSounds.heroAt(source, "passive_proc", target.position());
                shock(source, target, 70, now);
                status(source, target, "stun", 0, 11, now);
                thunder(source, target, 2);
            }
        }
    }

    /** Includes accepted shield hits from both hero and native damage paths. Retaliation may
     * consume a shield, but cannot recursively trigger another set of thorns. */
    static void damaged(LivingEntity attacker, LivingEntity victim, double total) {
        if (!(total > 0) || !(victim instanceof ServerPlayer owner) || !owner.isAlive()
                || MatchParticipant.waiting(owner) || attacker == owner) return;
        String hero = ArenaServer.heroId(owner);
        State s = STATES.get(owner.getUUID());
        long now = ArenaServer.now(owner);
        if (NORMAL.equals(hero)) {
            engage(state(owner, now), now);
            return;
        }
        if (s == null || s.owner != owner || !CHARGED.equals(hero) || attacker == null || !enemy(owner, attacker)
                || !ionContact(s.thorns, attacker.getUUID(), now, s.ionUntil, retaliationDepth, total)) return;
        retaliationDepth++;
        try {
            Vec3 start = ArenaGeometry.actorCenter(owner, owner);
            if (CombatVision.entity(owner, attacker))
                fx(owner, "arc", start, ArenaGeometry.actorCenter(owner, attacker).subtract(start), 8);
            if (harmful(owner, attacker, 24 + ArenaServer.level(owner) * 4 + owner.getMaxHealth() * .02, "defuse")) {
                shock(owner, attacker, 65, now);
                thunder(owner, attacker, 4);
            }
        } finally { retaliationDepth--; }
    }

    static boolean ionContact(Map<UUID, Long> attackers, UUID attacker, long now, long until, int depth, double received) {
        return depth == 0 && now < until && Double.isFinite(received) && received > 0
                && proc(attackers, attacker, now, 1);
    }

    static boolean interceptFatalDamage(DamageSource cause, ServerPlayer victim, long now) {
        if (martyr(victim)) return true;
        if (!NORMAL.equals(ArenaServer.heroId(victim)) || !victim.isAlive() || MatchParticipant.waiting(victim)
                || ArenaStatuses.has(victim, "break_passive") || !proc(MARTYR_READY, victim.getUUID(), now, 90)) return false;
        State s = state(victim, now);
        engage(s, now);
        s.martyr = new Martyr(cause, now + ticks(25));
        victim.setHealth(1);
        victim.setAbsorptionAmount(0);
        MatchRooms.cancelRecall(victim);
        ArenaStatuses.cleanse(victim, "debuff");
        status(victim, victim, "cc_immune", 0, 26, now);
        status(victim, victim, "haste", .45, 26, now);
        field(victim, "martyr", 4.2, 25);
        CombatSounds.heroAt(victim, "passive_proc", victim.position());
        return true;
    }

    private static void detonate(State s, Bomb bomb, long now) {
        ServerPlayer owner = s.owner;
        boolean detached = bomb.host != null && !enemy(owner, bomb.host);
        if (bomb.host != null && !detached) bomb.position = bomb.host.position();
        if (!detached && now < bomb.until && (bomb.host != null || now < bomb.armed
                || enemies(owner, bomb.position, 1.65).isEmpty())) {
            if (now >= bomb.nextLoop) {
                CombatSounds.skillById(owner, bomb.skill, "loop", bomb.position);
                bomb.nextLoop = now + ticks(16);
            }
            return;
        }
        s.bomb = null;
        endBomb(owner, bomb);
        // A spent fuse always explodes, even on empty ground. Cleanup of a replaced
        // bomb goes through endBomb alone and must not trigger either sound.
        CombatSounds.skillById(owner, bomb.skill, "impact", bomb.position);
        s.bombTail = new BlastTail(bomb.skill, bomb.position, now + ticks(14));
        double radius = bomb.radius;
        boolean hit = false;
        for (LivingEntity victim : enemies(owner, bomb.position, radius)) {
            if (!harmful(owner, victim, stickyDamage(bomb.damage, bomb.stacks), bomb.skill)) continue;
            hit = true;
            status(owner, victim, "slow", .30, 32, now);
        }
        if (hit) ArenaServer.resource(owner, 20);
        blast(owner, bomb.position, radius, 0, 14);
    }

    private static void detonateMega(State s, Burst mega, long now) {
        ServerPlayer owner = s.owner;
        Vec3 pos = owner.position();
        CombatSounds.skillById(owner, mega.skill, "impact", pos);
        s.megaTail = new BlastTail(mega.skill, pos, now + ticks(20));
        for (LivingEntity target : enemies(owner, pos, mega.radius)) {
            double d2 = target.position().subtract(pos).horizontalDistanceSqr();
            if (!harmful(owner, target, mega.damage + coreBonus(d2, target.getMaxHealth()), mega.skill)) continue;
            status(owner, target, "armor_break", 22, 80, now);
            status(owner, target, "mr_break", 22, 80, now);
            status(owner, target, "airborne", 0, 13, now);
        }
        blast(owner, pos, mega.radius, 4, 20);
        if (!owner.isAlive() || MatchParticipant.waiting(owner)) return;
        jump(owner, heading(owner, null).scale(-1), 2.8, .34f * MotionCurve.DASH_TICKS / 4);
        var combat = ArenaServer.combat(owner);
        if (mega.empowered && combat != null) {
            combat.skills().reduceCooldown("leap", 0, .50, now);
            combat.skills().reduceCooldown("defuse", 0, .50, now);
        }
    }

    static double martyrDamage(int level, double abilityPower) {
        return 110 + Math.max(1, level) * 18 + abilityPower * .65;
    }
    private static void resolveMartyr(ServerPlayer owner, Martyr martyr) {
        double damage = martyrDamage(ArenaServer.level(owner), ArenaServer.stat(owner, "ability_power"));
        Vec3 pos = owner.position();
        for (LivingEntity target : enemies(owner, pos, 4.2)) {
            harmful(owner, target, damage * .55, "fuse");
            if (enemy(owner, target)) ArenaServer.damage(owner, target, damage * .45, "true", false, "fuse");
        }
        blast(owner, pos, 4.2, 5, 20);
        // The original hit already passed shield and immunity checks. No second attack
        // or self-target is required, even if the original attacker died in this blast.
        MatchRoom room = MatchRooms.room(owner);
        if (room == null || !room.down(owner, martyr.cause)) {
            owner.setHealth(0);
            owner.die(martyr.cause);
        }
    }

    static boolean pulseDue(long now, long next, long until, int count) {
        return count < 6 && now >= next && now < until;
    }
    private static void storm(State s, long now) {
        ServerPlayer owner = s.owner;
        Burst storm = s.storm;
        if (now >= storm.at) {
            s.storm = null;
            s.counts.clear();
            end(owner, "storm");
            CombatSounds.skillById(owner, storm.skill, "end", owner.position());
            return;
        }
        // The storm moves with the caster. Its sound bed continues between hit pulses.
        if (now >= s.nextStormLoop) {
            CombatSounds.skillById(owner, storm.skill, "loop", owner.position());
            s.nextStormLoop = now + ticks(16);
        }
        if (!pulseDue(now, s.nextPulse, storm.at, s.pulses)) return;
        s.nextPulse += ticks(13);
        s.pulses++;
        boolean hit = false;
        for (LivingEntity target : enemies(owner, owner.position(), storm.radius)) {
            if (!harmful(owner, target, storm.damage, storm.skill)) continue;
            hit = true;
            int count = s.counts.merge(target.getUUID(), 1, Integer::sum);
            shock(owner, target, 65, now);
            if (count % 3 == 0 && enemy(owner, target)) {
                status(owner, target, "stun", 0, 14, now);
                ArenaServer.damage(owner, target, 32 + ArenaServer.level(owner) * 4, "true", false, storm.skill);
            }
            thunder(owner, target, count % 3 == 0 ? 1 : 0);
        }
        if (hit) ArenaServer.resource(owner, 8);
    }

    static void tick(ServerPlayer owner, long now) {
        String hero = ArenaServer.heroId(owner);
        if ((!NORMAL.equals(hero) && !CHARGED.equals(hero)) || MatchRooms.paused(owner)
                || !owner.isAlive() || MatchParticipant.waiting(owner)) return;
        State s = state(owner, now);
        if (CHARGED.equals(hero)) {
            if (s.ionUntil > 0 && now >= s.ionUntil) {
                s.ionUntil = 0;
                s.thorns.clear();
                end(owner, "ion");
            }
            if (!s.paralysis.isEmpty() && now % EngineClock.targetTps() == 0)
                s.paralysis.values().removeIf(until -> until <= now);
            if (s.storm != null) storm(s, now);
            return;
        }
        stalk(s, now);
        if (s.bombTail != null) s.bombTail = s.bombTail.tick(owner, now);
        if (s.megaTail != null) s.megaTail = s.megaTail.tick(owner, now);
        if (s.bomb != null) detonate(s, s.bomb, now);
        if (s.landing != null && now >= s.landing.at) {
            Burst land = s.landing;
            s.landing = null;
            CombatSounds.skillById(owner, land.skill, "impact", owner.position());
            for (var target : enemies(owner, owner.position(), land.radius))
                if (harmful(owner, target, land.damage, land.skill)) status(owner, target, "slow", .26, 26, now);
            blast(owner, owner.position(), land.radius, 2, 12);
        }
        if (s.pressure != null && now >= s.pressure.at) {
            Burst pressure = s.pressure;
            s.pressure = null;
            end(owner, "pressure");
            CombatSounds.skillById(owner, pressure.skill, "end", owner.position());
            for (var target : enemies(owner, owner.position(), pressure.radius))
                if (harmful(owner, target, pressure.damage, pressure.skill)) status(owner, target, "mr_break", 18, 70, now);
            blast(owner, owner.position(), pressure.radius, 3, 12);
        }
        if (s.mega != null && now >= s.mega.at) {
            Burst mega = s.mega;
            s.mega = null;
            end(owner, "mega");
            detonateMega(s, mega, now);
        }
        if (s.martyr != null) {
            owner.setHealth(1);
            if (now >= s.martyr.at) resolveMartyr(owner, s.martyr);
        }
    }
}
