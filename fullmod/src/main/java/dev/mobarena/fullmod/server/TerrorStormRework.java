package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.SixHeroReworkMechanics.*;

/** Creeper ambushes and charged creeper impacts. All deadlines use the participant's match clock. */
final class TerrorStormRework {
    private static final String TERROR = "creeper", STORM = "charged_creeper";
    private static final String HISS = "terrify_hiss", SIPHON = "gunpowder_siphon",
            REAP = "phosphor_reap", CROWS = "creeper_crowstorm", RUSH = "thundering_smash",
            MAUL = "frenzied_maul", SKY = "sky_splitter", LEAP = "stormbringer_leap";
    private static final String SLOW_GUARD = "creeper_slow_immune_v10";
    private static final Map<ServerPlayer, State> STATES = new IdentityHashMap<>();
    private static final Map<UUID, Map<UUID, Long>> TOWER_EMP = new HashMap<>();
    private static final int DRAIN_INTERVAL = 8, DRAIN_COUNT = 5, STORM_LENGTH = 80, STORM_INTERVAL = 11;
    private static final int EFFIGY_DURATION = 800;
    private static final int EFFIGY_AFTER_TRIGGER = 40;

    private TerrorStormRework() {}

    private static int ticks(int legacy) { return EngineClock.legacyTicksToEngine(legacy); }
    private static State state(ServerPlayer player, long now) {
        return STATES.computeIfAbsent(player, ignored -> new State(now));
    }

    private static final class State {
        long combat, nextConceal, rushUntil, nextTrapScan;
        final Map<UUID, FearTimers> fears = new HashMap<>();
        final List<Effigy> traps = new ArrayList<>();
        final List<Bolt> bolts = new ArrayList<>();
        final Map<String, Long> unseenUntil = new HashMap<>();
        Drain drain;
        Tempest crows;
        Landing landing;
        State(long now) { combat = now; }
    }

    /** Passive lockout and Q's damage window do not refresh one another. */
    static final class FearTimers {
        long passiveUntil, bonusUntil;
        boolean passiveReady(long now) { return now >= passiveUntil; }
        boolean amplified(long now) { return now < bonusUntil; }
        void feared(long now, boolean passive) {
            bonusUntil = now + ticks(160);
            if (passive) passiveUntil = now + ticks(240);
        }
        boolean expired(long now) { return now >= Math.max(passiveUntil, bonusUntil); }
    }

    private record Effigy(Mob entity, Vec3 at, Vec3 sensor, EffigyFuse fuse) {}

    /** The double outlives its one fear charge. All deadlines use the pausable match clock. */
    static final class EffigyFuse {
        private long until;
        private boolean spent;

        EffigyFuse(long now) {
            until = now + ticks(EFFIGY_DURATION);
        }

        boolean alive(long now) { return now < until; }
        boolean armed(long now) { return !spent && alive(now); }

        boolean trigger(long now) {
            if (!armed(now)) return false;
            spent = true;
            until = Math.min(until, now + ticks(EFFIGY_AFTER_TRIGGER));
            return true;
        }
    }
    private record Bolt(Vec3 at, double damage, double radius, long strike) {}
    private record Landing(double damage, double radius, long due) {}

    private static final class Tempest {
        final long start;
        final double radius, damage;
        final Set<UUID> shieldChecked = new HashSet<>(), blocked = new HashSet<>();
        int pulses;
        Tempest(long start, double radius, double damage) {
            this.start = start;
            this.radius = radius;
            this.damage = damage;
        }
    }

    private static final class Drain {
        final long start;
        final Vec3 anchor;
        final double radius, damage;
        final boolean hidden;
        final List<LivingEntity> tethers;
        boolean escaped, landed;
        int pulses, serial;
        Drain(long start, Vec3 anchor, double radius, double damage, boolean hidden, List<LivingEntity> tethers) {
            this.start = start;
            this.anchor = anchor;
            this.radius = radius;
            this.damage = damage;
            this.hidden = hidden;
            this.tethers = tethers;
        }
    }

    static void reset() {
        STATES.clear();
        TOWER_EMP.clear();
    }

    static void clearPlayer(ServerPlayer owner) {
        UUID key = owner.getUUID();
        State state = STATES.remove(owner);
        if (state != null) {
            if (state.drain != null && state.drain.serial != 0)
                ArenaServer.cue(owner, SIPHON, Wire.CUE_CANCEL, state.drain.serial, owner.position(), Vec3.ZERO, 0, 0);
            for (var trap : state.traps) discard(owner, trap);
            if (state.crows != null) SixHeroVisualEvents.area(owner, "crowstorm", owner.position(), state.crows.radius, 0);
            for (var bolt : state.bolts) SixHeroVisualEvents.area(owner, "sky_warning", bolt.at, bolt.radius, 0);
        }
        TOWER_EMP.values().removeIf(tags -> { tags.remove(key); return tags.isEmpty(); });
    }

    static void onEntityDeath(LivingEntity dead, DamageSource source) {
        if (dead instanceof ServerPlayer player) clearPlayer(player);
        UUID key = dead.getUUID();
        TOWER_EMP.remove(key);
        for (State state : STATES.values()) state.fears.remove(key);
    }

    static boolean channeling(ServerPlayer owner) { return channelStart(owner) >= 0; }

    static long channelStart(ServerPlayer owner) {
        State s = STATES.get(owner);
        return s == null || s.drain == null ? -1 : s.drain.start;
    }

    static void bindChannel(ServerPlayer owner, int serial) {
        State s = STATES.get(owner);
        if (s != null && s.drain != null) s.drain.serial = serial;
        else ArenaServer.cue(owner, SIPHON, Wire.CUE_CANCEL, serial, owner.position(), Vec3.ZERO, 0, 0);
    }

    /** A single, self-targeted dispatch at the cursor. Generic zones would start one bolt per victim. */
    static boolean ownsField(String id) {
        return SKY.equals(id) || LEAP.equals(id) || CROWS.equals(id);
    }

    static void hurt(LivingEntity target, long now) {
        if (target instanceof ServerPlayer player && TERROR.equals(ArenaServer.heroId(player))) {
            state(player, now).combat = now;
            if (ArenaStatuses.stacks(player, CREEPER_LURK) > 0) ArenaStatuses.remove(player, CREEPER_LURK);
        }
    }

    /** Called immediately before cast acceptance removes concealment, never after the blink. */
    static void beforeCast(ServerPlayer owner, String id, long now) {
        if (!TERROR.equals(ArenaServer.heroId(owner))) return;
        State s = state(owner, now);
        if (s.drain != null) endDrain(owner, s, false, null, now);
        var room = MatchRooms.arena(owner);
        boolean unseen = room != null && room.side(owner) >= 0
                ? !room.vision().sees(1 - room.side(owner), owner)
                : ArenaStealth.hidden(owner);
        s.combat = now;
        if (unseen && !ArenaStatuses.has(owner, "break_passive"))
            s.unseenUntil.put(id, now + ticks(CROWS.equals(id) ? 32 : 20));
        else s.unseenUntil.remove(id);
    }

    static boolean executeEffect(ArenaSkills skills, ServerPlayer owner, ArenaSummons summons,
                                 String id, JsonObject effect, LivingEntity target, double amount,
                                 int rank, Vec3 center, boolean passive, long now, Vec3 origin) {
        String type = str(effect, "type", "");
        return switch (type) {
            case "creeper_effigy_fear" -> effigy(owner, summons, center, REAP.equals(id), now);
            case "terrify_hiss_strike" -> hiss(owner, target, amount, now);
            case "gunpowder_siphon_drain" -> siphon(owner, amount, num(effect, "radius", 5.5), now);
            case "creeper_reap_core" -> ArenaFields.recipient(owner, target, "enemy") && inReapCore(target.position(), center)
                    && ArenaStatuses.apply(owner, target, "silence", 0, 17, 1, "", 1, false, now);
            // The 1350 ms interruptible windup has already elapsed in ArenaSkills.
            case "creeper_crowstorm_ambush" -> crowstorm(owner, center, amount, effect, now);
            case "thundering_smash_rush" -> rush(owner, now);
            case "frenzied_thunder_maul" -> maul(owner, target, amount, now);
            case "sky_splitter_bolt" -> bolt(owner, center, amount, num(effect, "radius", 3.4), now);
            case "stormbringer_leap" -> leap(owner, center, amount, effect, now);
            default -> false;
        };
    }

    static boolean inReapCore(Vec3 target, Vec3 center) {
        return center != null && target.subtract(center).horizontalDistanceSqr() <= 1.25 * 1.25;
    }

    static void tickPlayer(ServerPlayer owner, ArenaSkills skills, long now) {
        if (MatchRooms.paused(owner)) return;
        if (!owner.isAlive() || owner.isSpectator() || MatchParticipant.waiting(owner)) {
            if (STATES.containsKey(owner)) clearPlayer(owner);
            return;
        }
        State s = state(owner, now);
        if (TERROR.equals(ArenaServer.heroId(owner))) {
            if (s.crows == null && s.drain == null && now - s.combat >= ticks(70)
                    && now >= s.nextConceal && !ArenaStatuses.has(owner, "break_passive")) {
                ArenaStatuses.apply(owner, owner, CREEPER_LURK, 0, 60, 1, "", 1, true, now);
                s.nextConceal = now + ticks(40);
                // Without vanilla crouch, automatically deploy a silent effigy when lurking out of combat.
                if (s.traps.size() < 2) {
                    var combat = ArenaServer.combat(owner);
                    if (combat != null) skills.trigger("pulse", null, now);
                }
            }
            if (!s.traps.isEmpty() && now >= s.nextTrapScan) {
                s.nextTrapScan = now + ticks(2);
                tickEffigies(owner, s, now);
            }
            if (s.drain != null) tickDrain(owner, s, skills, now);
            if (s.crows != null) tickCrows(owner, s, now);
            if (now % ticks(20) == 0) s.fears.values().removeIf(f -> f.expired(now));
        } else if (STORM.equals(ArenaServer.heroId(owner))) {
            if (s.rushUntil > now && !ArenaStatuses.canMove(owner)) {
                clearRush(owner, s, now);
                skills.refundCooldown(RUSH, 1, now);
                CombatSounds.skillById(owner, RUSH, "end", owner.position());
            }
            if (!s.bolts.isEmpty()) for (var it = s.bolts.iterator(); it.hasNext();) {
                Bolt bolt = it.next();
                if (now >= bolt.strike) {
                    it.remove();
                    strike(owner, bolt, now);
                }
            }
            if (s.landing != null && now >= s.landing.due && !ServerMotion.active(owner))
                land(owner, s, now);
        }
    }

    private static boolean alive(LivingEntity target) {
        return target != null && target.isAlive() && !target.isRemoved()
                && !(target instanceof ServerPlayer player && MatchParticipant.waiting(player));
    }

    private static boolean within(Vec3 a, Vec3 b, double radius) {
        return a.subtract(b).horizontalDistanceSqr() <= radius * radius;
    }

    record Footprint(Vec3 point, double gap) {}

    // Keep the strike and fear sensor at the cursor. Only the physical, attackable body
    // moves sideways when it would be completely hidden inside the cast victim.
    static boolean placeDouble(Vec3 center, Vec3 forward, List<Footprint> bodies, Predicate<Vec3> place) {
        double radius = 0;
        for (var body : bodies) if (within(body.point, center, body.gap))
            radius = Math.max(radius, body.gap);
        if (radius > 0) {
            Vec3 side = new Vec3(-forward.z, 0, forward.x);
            for (double r : new double[] {radius, radius + .65}) {
                for (int angle : new int[] {0, 4, 1, -1, 3, -3, 2, -2}) {
                    double a = angle * Math.PI / 4;
                    Vec3 site = center.add(side.scale(r * Math.cos(a))).add(forward.scale(r * Math.sin(a)));
                    if (bodies.stream().noneMatch(body -> within(body.point, site, body.gap - .001))
                            && place.test(site)) return true;
                }
            }
        }
        // A crowded choke point should still receive its effigy if the floor is legal.
        return place.test(center);
    }

    private static List<Footprint> footprints(ServerPlayer owner, Vec3 at) {
        var room = MatchRooms.arena(owner);
        var bodies = new ArrayList<Footprint>();
        for (LivingEntity actor : owner.level().getEntitiesOfClass(LivingEntity.class,
                ArenaGeometry.searchBox(owner, at, at, 4), e -> alive(e) && !e.isSpectator()
                        && sameLayer(owner, e) && MatchVision.allowTracking(owner, e))) {
            double min = room != null && room.units().jungle(actor) ? 1.85 : 1.2;
            bodies.add(new Footprint(actor.position(), Math.clamp(ArenaRadii.hit(actor) + .7, min, 2.6)));
        }
        return bodies;
    }

    private static boolean effigy(ServerPlayer owner, ArenaSummons summons, Vec3 at, boolean reap, long now) {
        if (summons == null) return false;
        State s = state(owner, now);
        // Never spawn an automatic decoy immediately upon switching to Creeper in training or while in combat.
        if (!reap && (now - s.combat < ticks(70) || s.traps.size() >= 2 || ArenaStatuses.has(owner, "break_passive"))) {
            return false;
        }
        Vec3 spot = reap && at != null ? at : owner.position();
        var config = new JsonObject();
        config.addProperty("behavior", "decoy");
        config.addProperty("appearance", "owner_costume");
        config.addProperty("health", 80);
        config.addProperty("fireImmune", true);
        config.addProperty("range", 3.5);
        // A non-explosive, AI-free carrier receives the actual caster costume through DecoyPackets.
        String token = "effigy_decoy";
        Vec3 eye = spot.add(0, .9, 0);
        if (!placeDouble(spot, aimDir(owner, spot), reap ? footprints(owner, spot) : List.of(),
                site -> (site.equals(spot) || ArenaFields.sight(owner, eye, site.add(0, .9, 0)))
                        && summons.create("minecraft:skeleton", token, config, site, 0, 1, EFFIGY_DURATION, now)))
            return false;
        List<Mob> live = summons.liveEntities(token, true, now);
        if (live.isEmpty()) return false;
        Mob actor = live.getLast();
        while (s.traps.size() >= 2) discard(owner, s.traps.removeFirst());
        Effigy trap = new Effigy(actor, actor.position(), reap ? spot : actor.position(), new EffigyFuse(now));
        s.traps.add(trap);
        ArenaServer.fxOn(owner, trap.entity, "visual:v20_effigy", trap.at, new Vec3(3.5, 0, 0), ticks(EFFIGY_DURATION));
        return true;
    }

    private static void discard(ServerPlayer owner, Effigy trap) {
        ArenaServer.fxOn(owner, trap.entity, "visual:v20_effigy", trap.at, Vec3.ZERO, 0);
        if (!trap.entity.isRemoved()) trap.entity.discard();
    }

    private static void tickEffigies(ServerPlayer owner, State s, long now) {
        for (var it = s.traps.iterator(); it.hasNext();) {
            Effigy trap = it.next();
            if (!trap.fuse.alive(now) || !alive(trap.entity) || trap.entity.level() != owner.level()) {
                it.remove();
                discard(owner, trap);
                continue;
            }
            if (!trap.fuse.armed(now)) continue;
            LivingEntity target = nearestEnemy(owner, trap.sensor, 3.5);
            if (target == null || !trap.fuse.trigger(now)) continue;
            if (!ArenaStatuses.blockSpell(owner, target) && fear(owner, target, s, now, 11, false))
                ArenaSkills.confirmedPassive(owner, target, now, false);
            CombatSounds.heroAt(owner, "passive_proc", trap.at);
        }
    }

    private static boolean fear(ServerPlayer owner, LivingEntity target, State s, long now, int duration, boolean passive) {
        if (!alive(target)) return false;
        FearTimers timers = s.fears.computeIfAbsent(target.getUUID(), ignored -> new FearTimers());
        if (passive && (!timers.passiveReady(now) || ArenaStatuses.has(owner, "break_passive"))) return false;
        if (!ArenaStatuses.apply(owner, target, "fear", 0, duration, 1, "", 1, false, now)) return false;
        timers.feared(now, passive);
        if (passive) {
            ArenaSkills.confirmedPassive(owner, target, now, false);
            CombatSounds.heroAt(owner, "passive_proc", target.position());
        }
        return true;
    }

    static double hissDamage(double amount, double health, boolean amplified) {
        return (amount + .065 * Math.max(0, health)) * (amplified ? 1.75 : 1);
    }

    private static boolean hiss(ServerPlayer owner, LivingEntity target, double amount, long now) {
        if (!ArenaFields.recipient(owner, target, "enemy") || !ArenaGeometry.centerInRange(owner, target, 7.2, false))
            return false;
        State s = state(owner, now);
        FearTimers timers = s.fears.computeIfAbsent(target.getUUID(), ignored -> new FearTimers());
        boolean bonus = timers.amplified(now);
        boolean hit = ArenaServer.damage(owner, target, hissDamage(amount, target.getHealth(), bonus), "magic", false, HISS);
        SixHeroVisualEvents.beam(owner, "hiss", owner.getEyePosition(), target.getBoundingBox().getCenter(), 10);
        if (hit && !bonus) {
            fear(owner, target, s, now, 20, false);
            // Hiss already supplied the longer fear, so reserve the passive without a second application.
            if (timers.amplified(now) && s.unseenUntil.getOrDefault(HISS, 0L) > now && timers.passiveReady(now)) {
                timers.feared(now, true);
                ArenaSkills.confirmedPassive(owner, target, now, false);
            }
        }
        if (hit && bonus) CombatSounds.skillById(owner, HISS, "impact", target.position());
        return hit;
    }

    private static boolean siphon(ServerPlayer owner, double amount, double radius, long now) {
        State s = state(owner, now);
        List<LivingEntity> tethers = new ArrayList<>(enemiesInRadius(owner, owner.position(), radius));
        tethers.removeIf(target -> ArenaStatuses.blockSpell(owner, target));
        if (!tethers.isEmpty()) {
            s.drain = new Drain(now, owner.position(), radius, amount, s.unseenUntil.getOrDefault(SIPHON, 0L) > now, tethers);
            SixHeroVisualEvents.area(owner, "siphon_ring", owner.position(), radius, 42);
            for (LivingEntity t : tethers) {
                SixHeroVisualEvents.beam(owner, "siphon", t.getBoundingBox().getCenter(), owner.getBoundingBox().getCenter(), 10);
            }
            ArenaStatuses.refreshControl(owner);
        }
        return true;
    }

    static double drainDamage(double amount, double missing, int pulse) {
        return amount + (pulse == DRAIN_COUNT ? Math.max(0, missing) * .10 : 0);
    }

    static double drainHeal(double actualLoss, boolean hero) {
        return Math.max(0, actualLoss) * (hero ? .50 : .28);
    }

    static double healthLost(double before, double after, boolean downed) {
        // A match down leaves the vanilla body alive at 1 HP. The post-down value is not
        // the victim's combat health. Shields, prevented damage and overkill never count.
        return Math.max(0, before - (downed ? 0 : Math.max(0, after)));
    }

    static long drainDue(long start, int completed) {
        return start + ticks((completed + 1) * DRAIN_INTERVAL);
    }

    static boolean drainRefund(int pulse, boolean connected, boolean allKilled) {
        return connected && (pulse == DRAIN_COUNT || allKilled);
    }

    private static void tickDrain(ServerPlayer owner, State s, ArenaSkills skills, long now) {
        Drain drain = s.drain;
        if (!ArenaStatuses.canChannel(owner, true) || !within(owner.position(), drain.anchor, .08)) {
            endDrain(owner, s, false, skills, now);
            return;
        }
        if (now < drainDue(drain.start, drain.pulses)) return;
        int pulse = ++drain.pulses;
        boolean connected = false;
        for (var it = drain.tethers.iterator(); it.hasNext();) {
            LivingEntity target = it.next();
            if (!ArenaFields.recipient(owner, target, "enemy") || !ArenaGeometry.centerInRange(owner, target, drain.radius, false)) {
                it.remove();
                drain.escaped = true;
                continue;
            }
            connected = true;
            Vec3 point = target.getBoundingBox().getCenter();
            SixHeroVisualEvents.beam(owner, "siphon", point, owner.getBoundingBox().getCenter(), 10);
            double before = target.getHealth();
            double amount = drainDamage(drain.damage, target.getMaxHealth() - before, pulse);
            boolean dealt = ArenaServer.damage(owner, target, amount, "magic_area_periodic", false, SIPHON);
            if (s.drain != drain || STATES.get(owner) != s) return;
            // Periodic damage does not dispatch generic on-hit procs. Keep the channel's own ambush.
            if (dealt) {
                drain.landed = true;
                s.combat = now;
                if (drain.hidden) fear(owner, target, s, now, 18, true);
            }
            boolean downed = target instanceof ServerPlayer p && MatchParticipant.waiting(p);
            double loss = healthLost(before, target.getHealth(), downed);
            if (dealt && loss > 0) ArenaServer.heal(owner, owner, drainHeal(loss, target instanceof ServerPlayer));
            if (!alive(target)) it.remove();
        }
        boolean finished = pulse == DRAIN_COUNT;
        if (finished || drain.tethers.isEmpty()) {
            if (finished && connected) CombatSounds.skillById(owner, SIPHON, "impact", owner.position());
            boolean allKilled = !drain.escaped && drain.tethers.isEmpty();
            endDrain(owner, s, drainRefund(pulse, connected && drain.landed, allKilled), skills, now);
        } else CombatSounds.skillById(owner, SIPHON, "loop", owner.position());
    }

    private static void endDrain(ServerPlayer owner, State s, boolean refund, ArenaSkills skills, long now) {
        Drain ended = s.drain;
        s.drain = null;
        ArenaStatuses.refreshControl(owner);
        if (ended.serial != 0 && ended.pulses < DRAIN_COUNT)
            ArenaServer.cue(owner, SIPHON, Wire.CUE_CANCEL, ended.serial, owner.position(), Vec3.ZERO, 0, 0);
        if (refund && skills != null) skills.refundCooldown(SIPHON, .40, now);
        CombatSounds.skillById(owner, SIPHON, "end", owner.position());
    }

    private static Vec3 destination(ServerPlayer owner, Vec3 center, double maxRange) {
        if (!ArenaStatuses.canDash(owner) || center == null) return null;
        Vec3 delta = center.subtract(owner.position()).multiply(1, 0, 1);
        double reach = Math.min(delta.length(), maxRange);
        if (reach < .05) return owner.position();
        return ServerMotion.wallBlinkDestination(owner, delta.normalize(), reach, point -> findFloorSpot(owner, point, null));
    }

    private static boolean crowstorm(ServerPlayer owner, Vec3 center, double amount, JsonObject effect, long now) {
        Vec3 goal = destination(owner, center, num(effect, "length", 7.5));
        if (goal == null || !ServerMotion.commitWallBlink(owner, goal, ArenaServer.inputSequence(owner))) return false;
        State s = state(owner, now);
        double radius = num(effect, "radius", 4.8);
        s.crows = new Tempest(now, radius, amount);
        SixHeroVisualEvents.area(owner, "crowstorm", owner.position(), radius, STORM_LENGTH);
        CombatSounds.skillById(owner, CROWS, "impact", owner.position());
        tickCrows(owner, s, now);
        return true;
    }

    static boolean pulseDue(long elapsed, int pulses) {
        return elapsed >= ticks(pulses * STORM_INTERVAL) && elapsed < ticks(STORM_LENGTH);
    }

    private static void tickCrows(ServerPlayer owner, State s, long now) {
        Tempest crows = s.crows;
        if (now - crows.start >= ticks(STORM_LENGTH)) {
            s.crows = null;
            CombatSounds.skillById(owner, CROWS, "end", owner.position());
            return;
        }
        if (!pulseDue(now - crows.start, crows.pulses)) return;
        boolean ambush = crows.pulses++ == 0 && s.unseenUntil.getOrDefault(CROWS, 0L) > now;
        for (LivingEntity target : enemiesInRadius(owner, owner.position(), crows.radius)) {
            UUID key = target.getUUID();
            if (crows.shieldChecked.add(key) && ArenaStatuses.blockSpell(owner, target)) crows.blocked.add(key);
            if (crows.blocked.contains(key)) continue;
            if (!ArenaServer.damage(owner, target, crows.damage, "magic_area_periodic", false, CROWS)) continue;
            s.combat = now;
            if (ambush) fear(owner, target, s, now, 20, true);
        }
        if (crows.pulses > 1) CombatSounds.skillById(owner, CROWS, "loop", owner.position());
    }

    /** Basic attacks already use the 'attack' trigger in the catalog. Count a spell once at release. */
    private static void stormStack(ServerPlayer owner, long now) {
        if (!ArenaStatuses.has(owner, "break_passive"))
            ArenaStatuses.apply(owner, owner, VOLI_STORM, .05, 110, 1, "", 1, true, now);
    }

    private static boolean rush(ServerPlayer owner, long now) {
        State s = state(owner, now);
        stormStack(owner, now);
        s.rushUntil = now + ticks(65);
        ArenaStatuses.apply(owner, owner, VOLI_RUSH, .30, 65, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, owner, SLOW_GUARD, 0, 65, 1, RUSH, 1, false, now);
        return true;
    }

    private static void clearRush(ServerPlayer owner, State state, long now) {
        state.rushUntil = 0;
        ArenaStatuses.remove(owner, VOLI_RUSH);
        ArenaStatuses.releaseLease(owner, RUSH, 0, now);
    }

    static double levelValue(double low, double high, int level) {
        return low + (high - low) * ((Math.clamp(level, 1, 18) - 1) / 17.0);
    }

    private static boolean maul(ServerPlayer owner, LivingEntity victim, double amount, long now) {
        if (!ArenaFields.recipient(owner, victim, "enemy") || !ArenaGeometry.centerInRange(owner, victim, 3.6, false))
            return false;
        boolean wounded = ArenaStatuses.hasFrom(victim, VOLI_WOUND, owner);
        // ArenaSkills.magnitude includes both AD and 3.5% of max health.
        if (!ArenaServer.damage(owner, victim, wounded ? amount * 1.42 : amount, "physical", false, MAUL)) return false;
        if (!alive(owner)) return true;
        stormStack(owner, now);
        if (alive(victim)) ArenaStatuses.apply(owner, victim, VOLI_WOUND, 0, 140, 1,
                MAUL + "/" + owner.getUUID(), 1, false, now);
        if (wounded) {
            double missing = Math.max(0, owner.getMaxHealth() - owner.getHealth());
            ArenaServer.heal(owner, owner, levelValue(22, 79, ArenaServer.level(owner)) + .095 * missing);
            CombatSounds.skillById(owner, MAUL, "impact", victim.position());
        }
        return true;
    }

    private static boolean bolt(ServerPlayer owner, Vec3 at, double amount, double radius, long now) {
        if (at == null || !within(owner.position(), at, 8.51)) return false;
        stormStack(owner, now);
        state(owner, now).bolts.add(new Bolt(at, amount, radius, now + ticks(28)));
        SixHeroVisualEvents.area(owner, "sky_warning", at, radius, 28);
        return true;
    }

    private static void strike(ServerPlayer owner, Bolt bolt, long now) {
        SixHeroVisualEvents.area(owner, "sky_strike", bolt.at, bolt.radius, 12);
        CombatSounds.skillById(owner, SKY, "release", bolt.at);
        CombatSounds.skillById(owner, SKY, "impact", bolt.at);
        if (within(owner.position(), bolt.at, bolt.radius)) {
            double shield = owner.getMaxHealth() * .095 + ArenaServer.stat(owner, "ability_power") * .38;
            ArenaStatuses.shield(owner, owner, shield, 60, "timed", 0, 1, now, SKY);
        }
        for (LivingEntity target : enemiesInRadius(owner, bolt.at, bolt.radius)) {
            if (ArenaStatuses.blockSpell(owner, target)) continue;
            if (ArenaServer.damage(owner, target, bolt.damage + target.getMaxHealth() * .075, "magic", false, SKY)
                    && alive(target)) ArenaStatuses.apply(owner, target, "slow", .34, 34, 1, "", 1, false, now);
        }
    }

    private static boolean leap(ServerPlayer owner, Vec3 at, double damage, JsonObject effect, long now) {
        Vec3 goal = destination(owner, at, num(effect, "length", 6.8));
        if (goal == null) return false;
        State s = state(owner, now);
        Landing landing = new Landing(damage, num(effect, "radius", 5), now + ticks(9));
        if (!ServerMotion.wallFlight(owner, goal, 9, 1.65f, ArenaServer.inputSequence(owner), (to, arrived) -> {
            if (arrived && s.landing == landing && STATES.get(owner) == s)
                land(owner, s, ArenaServer.now(owner));
        })) return false;
        s.landing = landing;
        stormStack(owner, now);
        ArenaStatuses.apply(owner, owner, "cc_immune", 0, 9, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, owner, VOLI_GIANT, .12, 140, 1, "", 1, false, now);
        double shield = 95 + 12 * ArenaServer.level(owner) + owner.getMaxHealth() * .08;
        ArenaStatuses.shield(owner, owner, shield, 140, "timed", 0, 1, now, LEAP);
        return true;
    }

    private static void land(ServerPlayer owner, State s, long now) {
        Landing landing = s.landing;
        s.landing = null;
        Vec3 at = owner.position();
        SixHeroVisualEvents.area(owner, "emp", at, landing.radius, 15);
        CombatSounds.skillById(owner, LEAP, "impact", at);
        var room = MatchRooms.arena(owner);
        if (room != null && room.side(owner) >= 0) {
            // Towers are intentionally immune to ordinary champion statuses and spell damage.
            int other = 1 - room.side(owner);
            for (LivingEntity building : owner.level().getEntitiesOfClass(LivingEntity.class,
                    ArenaGeometry.searchBox(owner, at, at, landing.radius),
                    mob -> MatchUnits.tower(mob) && room.units().side(mob) == other
                            && within(at, mob.position(), landing.radius))) {
                TOWER_EMP.computeIfAbsent(building.getUUID(), ignored -> new HashMap<>())
                        .put(owner.getUUID(), now + ticks(32));
            }
        }
        for (LivingEntity target : enemiesInRadius(owner, at, landing.radius)) {
            ArenaStatuses.breakShield(target, 0);
            if (!hitSurvivor(owner, target, landing.damage, "physical", LEAP)) continue;
            ArenaStatuses.apply(owner, target, "slow", .38, 30, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, target, "disarm", 0, 32, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, target, "silence", 0, 20, 1, "", 1, false, now);
        }
    }

    static boolean empDisabled(LivingEntity tower) {
        Map<UUID, Long> tags = TOWER_EMP.get(tower.getUUID());
        if (tags == null) return false;
        long now = ArenaServer.now(tower);
        tags.values().removeIf(expiry -> expiry <= now);
        if (!tags.isEmpty()) return true;
        TOWER_EMP.remove(tower.getUUID());
        return false;
    }

    static void onDamageDealt(ServerPlayer source, LivingEntity target, double healthDealt,
                              String kind, boolean basic, String skill) {
        if (source == null || target == null || MatchUnits.building(target)) return;
        long now = ArenaServer.now(source);
        String hero = ArenaServer.heroId(source);
        if (TERROR.equals(hero)) {
            State s = state(source, now);
            s.combat = now;
            if (REAP.equals(skill) && s.unseenUntil.getOrDefault(REAP, 0L) > now) {
                fear(source, target, s, now, 18, true);
            }
            return;
        }
        // All secondary damage here is non-basic, including the impact and each arc.
        if (!STORM.equals(hero) || !basic) return;
        State s = state(source, now);
        if (s.rushUntil > now) {
            clearRush(source, s, now);
            if (alive(target)) {
                double damage = levelValue(18, 81, ArenaServer.level(source)) + .32 * ArenaServer.stat(source, "attack_damage");
                if (ArenaServer.riderDamage(source, target, damage, "physical", RUSH)) {
                    if (alive(target)) ArenaStatuses.apply(source, target, "stun", 0, 17, 1, "", 1, false, now);
                    CombatSounds.skillById(source, RUSH, "impact", target.position());
                }
            }
        }
        // This hook precedes skills.trigger("attack"), which grants the current hit's stack.
        if (ArenaStatuses.stacks(source, VOLI_STORM) >= 4 && !ArenaStatuses.has(source, "break_passive"))
            chain(source, target);
    }

    private static void chain(ServerPlayer source, LivingEntity target) {
        Vec3 origin = target.position();
        double damage = 11 + 1.8 * Math.max(1, ArenaServer.level(source)) + .16 * ArenaServer.stat(source, "ability_power");
        List<LivingEntity> pool = new ArrayList<>(enemiesInRadius(source, origin, 4.2));
        pool.remove(target);
        Vec3 from = target.getBoundingBox().getCenter();
        for (int hop = 0; hop < 3 && !pool.isEmpty(); hop++) {
            Vec3 start = from;
            LivingEntity next = pool.stream().filter(TerrorStormRework::alive)
                    .min(Comparator.comparingDouble((LivingEntity mob) -> mob.position().distanceToSqr(start))
                            .thenComparingInt(LivingEntity::getId)).orElse(null);
            if (next == null) break;
            pool.remove(next);
            from = next.getBoundingBox().getCenter();
            if (hop == 0) CombatSounds.heroAt(source, "passive_proc", origin);
            SixHeroVisualEvents.beam(source, "thunder_chain", start, from, 6);
            ArenaServer.riderDamage(source, next, damage, "magic", "relentless_storm");
        }
    }
}
