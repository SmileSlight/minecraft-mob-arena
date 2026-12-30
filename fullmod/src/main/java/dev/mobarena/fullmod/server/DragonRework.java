package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.engine.EnginePhysics;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.V19SignatureMechanics.endFx;
import static dev.mobarena.fullmod.server.V19SignatureMechanics.findFloorSpot;
import static dev.mobarena.fullmod.server.V19SignatureMechanics.fx;

/** Air and perch share one hero, progression and ultimate clock. Only a committed dive can change the form. */
final class DragonRework {
    private static final String HERO = "ender_dragon", PERCH = "dragon_grounded", MARK = "dragon_crack";
    private static final String READY = "dragon_crystal_ready_v6", GUARD = "dragon_perch_guard_v19";
    private static final String ORB = "dragon_orb", POOL = "dragon_pool", CRYSTAL = "dragon_crystal";
    private static final double ORB_SPEED = 1.05, ORB_RADIUS = .65;
    static final double SPLASH_RADIUS = 1.9, TAKEOFF_RADIUS = 3.3, CRYSTAL_STEP_RADIUS = 1.55;
    private static final double SHATTER_RADIUS = 3.5;
    private static final Vec3 STEP_FOOTPRINT = new Vec3(CRYSTAL_STEP_RADIUS, 0, 0);
    private static final ProjectileRules FIREBALL = new ProjectileRules(true, true, true, true, false, false, 0, 1);
    private static final Map<UUID, State> STATES = new HashMap<>();

    private DragonRework() {}

    private static final class State {
        final ServerPlayer owner;
        final List<Stone> crystals = new ArrayList<>(2);
        final List<Acid> pools = new ArrayList<>(2);
        final List<Flight> orbs = new ArrayList<>();
        long nextClaw, nextShield, nextCrystal;
        PendingDive pendingDive;
        State(ServerPlayer owner) { this.owner = owner; }
    }

    private record PendingDive(String skill, double amount, double radius, Vec3 dir, double reach,
                               long startedAt, long fireAt) {}

    private static final class Stone {
        final Vec3 at;
        final long expires;
        long beamAt, steppedAt = -1;
        Stone(Vec3 at, long now) {
            this.at = at;
            expires = now + ticks(130);
            beamAt = now + ticks(16);
        }
    }

    private static final class Acid {
        final String skill;
        final Vec3 at;
        final double radius, damage;
        final long expires;
        final boolean altar;
        long next, nextLoop;
        Acid(String skill, Vec3 at, double radius, double damage, long now, int duration, boolean altar) {
            this.skill = skill;
            this.at = at;
            this.radius = radius;
            this.damage = damage;
            this.altar = altar;
            this.expires = now + ticks(duration);
            this.next = now + ticks(altar ? 14 : 12);
            this.nextLoop = now + ticks(10);
        }
    }

    /** Hit detection is a moving horizontal sweep at chest height, independent of the descending visual. */
    private record Flight(String skill, Vec3 mouth, Vec3 from, Vec3 to, long launch, int duration,
                          double damage, double radius, int linger) {
        Vec3 sample(long now) { return from.lerp(to, Math.clamp((double)(now - launch) / duration, 0, 1)); }
    }

    static boolean perched(ServerPlayer player) { return ArenaStatuses.stacks(player, PERCH) > 0; }
    static Vec3 mouth(ServerPlayer owner) {
        return new Vec3(owner.getX(), ArenaCombatLayers.surface(owner) + 1.65, owner.getZ());
    }
    static double basicRange(double raw, boolean sky) { return sky ? raw + (7.4 - 3.1) : raw; }
    static double skyAttackDamage(double attack, double ap) { return Math.max(attack, attack * .85 + ap * .32); }
    static double clawDamage(int level, double maxHp, double ap) {
        return 16 + 3 * level + Math.min(140, maxHp * .04) + ap * .20;
    }
    static double splashDamage(double dealt) { return Math.max(10, dealt * .34); }
    static boolean resonates(String id) { return "landed_jaws".equals(id) || "seam".equals(id); }

    static void syncUltimate(Map<String, Long> cooldowns, String skill) {
        if (!"cloud".equals(skill) && !"perch_cataclysm".equals(skill)) return;
        Long until = cooldowns.get(skill);
        if (until != null) cooldowns.put(skill.equals("cloud") ? "perch_cataclysm" : "cloud", until);
    }
    static void restoreSharedUltimate(Map<String, Long> cooldowns) {
        long until = Math.max(cooldowns.getOrDefault("cloud", 0L), cooldowns.getOrDefault("perch_cataclysm", 0L));
        if (until > 0) {
            cooldowns.put("cloud", until);
            cooldowns.put("perch_cataclysm", until);
        }
    }

    private static int ticks(int legacy) { return EngineClock.legacyTicksToEngine(legacy); }
    private static int remaining(long expires, long now) {
        return Math.max(1, (int)Math.ceil(EngineClock.engineTicksToLegacy(expires - now)));
    }
    private static boolean valid(ServerPlayer owner) {
        return owner.isAlive() && !owner.isRemoved() && !owner.isSpectator() && !owner.hasDisconnected()
                && !MatchParticipant.waiting(owner) && HERO.equals(ArenaServer.heroId(owner));
    }
    private static State state(ServerPlayer owner) {
        var previous = STATES.get(owner.getUUID());
        if (previous != null && previous.owner != owner) clear(previous.owner);
        return STATES.computeIfAbsent(owner.getUUID(), ignored -> new State(owner));
    }
    static void clear(ServerPlayer owner) {
        var state = STATES.get(owner.getUUID());
        if (state == null || state.owner != owner) return;
        STATES.remove(owner.getUUID());
        for (Stone stone : state.crystals) endFx(owner, CRYSTAL, stone.at);
        for (Acid acid : state.pools) endFx(owner, POOL, acid.at);
        for (Flight flight : state.orbs) endFx(owner, ORB, flight.mouth);
    }
    static void reset() {
        for (State state : List.copyOf(STATES.values())) clear(state.owner);
    }
    static int activeCrystalCount(ServerPlayer owner, long now) {
        State state = STATES.get(owner.getUUID());
        if (state == null || state.owner != owner) return 0;
        int count = 0;
        for (Stone stone : state.crystals) if (stone.expires > now) count++;
        return count;
    }

    private static boolean near(Vec3 at, LivingEntity actor, double radius) {
        return actor.position().subtract(at).horizontalDistanceSqr() <= radius * radius + 1e-8
                && ArenaCombatLayers.same(at.y, actor);
    }
    private static List<LivingEntity> enemies(ServerPlayer owner, Vec3 at, double radius) {
        return owner.level().getEntitiesOfClass(LivingEntity.class, ArenaGeometry.searchBox(owner, at, at, radius),
                enemy -> ArenaFields.recipient(owner, enemy, "enemy") && near(at, enemy, radius)
                        && ArenaFields.sight(owner, at.add(0, .8, 0), ArenaGeometry.actorCenter(owner, enemy)));
    }
    private static void mark(ServerPlayer owner, LivingEntity enemy, long now, int duration) {
        if (ArenaFields.recipient(owner, enemy, "enemy"))
            ArenaStatuses.apply(owner, enemy, MARK, 0, duration, 1, "", 1, false, now);
    }
    private static void followup(ServerPlayer owner, LivingEntity enemy, long now) {
        if (ArenaStatuses.stacks(owner, READY) == 0) return;
        var combat = ArenaServer.combat(owner);
        if (combat != null) combat.skills().offensiveHit(enemy, now);
    }
    static double modify(LivingEntity source, LivingEntity target, double amount, boolean periodic, String skill) {
        if (periodic || skill == null || "crystal".equals(skill) || "crystal_followup".equals(skill)
                || !(source instanceof ServerPlayer owner)) return amount;
        State state = STATES.get(owner.getUUID());
        if (state == null || state.owner != owner || state.crystals.isEmpty() || ArenaStatuses.has(owner, "break_passive")) return amount;
        long now = ArenaServer.now(owner);
        for (Stone stone : state.crystals)
            if (stone.expires > now && near(stone.at, owner, 8.5)) return amount * 1.14;
        return amount;
    }

    static void hit(ServerPlayer owner, LivingEntity target, double healthDealt, String kind, boolean basic, String skill) {
        if (healthDealt <= 0 || owner == null || !HERO.equals(ArenaServer.heroId(owner))
                || ArenaStatuses.has(owner, "break_passive") || !ArenaServer.hostilePair(owner, target)) return;
        long now = ArenaServer.now(owner);
        if (basic) {
            mark(owner, target, now, 80);
            // The projectile keeps its launch form even if E landed before it arrived.
            if ("magic".equals(kind)) {
                fx(owner, "dragon_splash", target.position(), new Vec3(SPLASH_RADIUS, 0, 0), 8);
                for (LivingEntity other : enemies(owner, target.position(), SPLASH_RADIUS)) {
                    if (other != target && ArenaServer.damage(owner, other, splashDamage(healthDealt), "magic_area", false, "crystal"))
                        mark(owner, other, now, 80);
                }
            } else if (perched(owner)) {
                State state = state(owner);
                if (state.nextClaw > now) return;
                state.nextClaw = now + ticks(16);
                int level = Math.max(1, ArenaServer.level(owner));
                double damage = clawDamage(level, target.getMaxHealth(), ArenaServer.stat(owner, "ability_power"));
                if (ArenaFields.recipient(owner, target, "enemy"))
                    ArenaServer.damage(owner, target, damage, "magic", false, "crystal");
                ArenaServer.heal(owner, owner, 16 + level * 3);
            }
            return;
        }
        if (!"magic".equals(kind) || !resonates(skill) || !perched(owner)) return;
        var state = STATES.get(owner.getUUID());
        if (state == null || state.owner != owner) return;
        for (int i = 0; i < state.crystals.size(); i++) {
            Stone stone = state.crystals.get(i);
            if (stone.expires <= now || !near(stone.at, target, 3.6)) continue;
            state.crystals.remove(i);
            endFx(owner, CRYSTAL, stone.at);
            fx(owner, "dragon_shatter", stone.at, new Vec3(SHATTER_RADIUS, 0, 0), 16);
            CombatSounds.heroAt(owner, "passive_proc", stone.at);
            double burst = 58 + ArenaServer.level(owner) * 10 + ArenaServer.stat(owner, "ability_power") * .42;
            for (LivingEntity enemy : enemies(owner, stone.at, SHATTER_RADIUS)) {
                if (!ArenaStatuses.blockSpell(owner, enemy))
                    ArenaServer.damage(owner, enemy, burst, "magic_area", false, "crystal", false, stone.at);
            }
            break;
        }
    }

    static Vec3 direction(Vec3 from, Vec3 to, Vec3 fallback) {
        Vec3 flat = to == null ? Vec3.ZERO : to.subtract(from).multiply(1, 0, 1);
        if (flat.horizontalDistanceSqr() < .0001) flat = fallback.multiply(1, 0, 1);
        return flat.horizontalDistanceSqr() < .0001 ? new Vec3(0, 0, 1) : flat.normalize();
    }
    static double travelDistance(Vec3 from, Vec3 to, double limit) {
        return to == null ? limit : Math.min(limit, to.subtract(from).horizontalDistance());
    }
    static int flightTicks(double distance) {
        return Math.max(1, (int)Math.ceil(distance / EngineClock.perLegacyTickToEngine(ORB_SPEED)));
    }
    static boolean castDragonFireballPool(ServerPlayer owner, String skill, JsonObject effect,
                                          double amount, Vec3 center, long now) {
        if (perched(owner)) return false;
        double reach = Math.clamp(num(effect, "length", 9.5), 5, 13);
        Vec3 mouth = mouth(owner);
        Vec3 base = mouth.add(0, -1.65, 0);
        Vec3 dir = direction(base, center, owner.getLookAngle());
        double distance = travelDistance(base, center, reach);
        Vec3 ground = base.add(dir.scale(distance));
        if (center != null && Math.abs(center.y - ground.y) <= 1.5) ground = new Vec3(ground.x, center.y, ground.z);
        int duration = flightTicks(distance);
        Flight orb = new Flight(skill, mouth, base.add(0, 1, 0), ground.add(0, 1, 0), now, duration,
                Math.max(30, amount), Math.clamp(num(effect, "radius", 1.6), 1.0, 4.5),
                Math.clamp(integer(effect, "duration", 60), 30, 100));
        State state = state(owner);
        if (state.orbs.size() >= 8) endFx(owner, ORB, state.orbs.removeFirst().mouth);
        state.orbs.add(orb);
        // Flight.sample interpolates in engine ticks. Rounding up to whole legacy ticks
        // makes the projectile lag behind the impact on short casts.
        ArenaServer.fx(owner, "visual:v19_" + ORB, mouth, ground.add(0, .15, 0).subtract(mouth), duration);
        return true;
    }

    private static boolean advance(State state, Flight flight, long now) {
        if (now <= flight.launch) return false;
        ServerPlayer owner = state.owner;
        Vec3 from = flight.sample(now - 1), to = flight.sample(now);
        if (!owner.level().hasChunkAt(BlockPos.containing(to))) return true;
        var clip = ArenaFields.clip(owner, from, to);
        boolean wall = clip.getType() != HitResult.Type.MISS;
        if (wall) to = ArenaGeometry.beforeWall(from, clip.getLocation());
        var hits = FIREBALL.sweep(owner, from, to, ORB_RADIUS, flight.from.y - 1, false);
        if (!hits.isEmpty()) {
            LivingEntity direct = hits.getFirst();
            to = ArenaGeometry.contact(owner, direct, from, to, ORB_RADIUS);
            if (ArenaStatuses.interceptProjectile(owner, direct, from)) return true;
        } else if (!wall && now < flight.launch + flight.duration) return false;
        Vec3 impact = findFloorSpot(owner, to.add(0, -1, 0), to.add(0, -1, 0));
        CombatSounds.skillById(owner, flight.skill, "impact", impact);
        for (LivingEntity enemy : enemies(owner, impact, flight.radius)) {
            if (ArenaStatuses.blockSpell(owner, enemy)
                    || !ArenaServer.damage(owner, enemy, flight.damage, "magic_area", false, flight.skill, false, from)) continue;
            mark(owner, enemy, now, 90);
            ArenaStatuses.apply(owner, enemy, "mr_break", 16, 70, 1, "", 1, false, now);
            followup(owner, enemy, now);
        }
        if (STATES.get(owner.getUUID()) == state)
            pool(state, new Acid(flight.skill, impact, flight.radius, Math.max(12, flight.damage * .24),
                    now, flight.linger, false), now);
        return true;
    }

    static double diveMaxDistance(int rank) {
        int r = Math.clamp(rank, 1, 5);
        return 5.2 + (r - 1) * 1.3; // 5.2 / 6.5 / 7.8 / 9.1 / 10.4 (2.0x at Rank 5!)
    }

    static double takeoffMaxDistance(int rank) {
        int r = Math.clamp(rank, 1, 5);
        return 3.6 + (r - 1) * 0.45; // 3.6 / 4.05 / 4.50 / 4.95 / 5.40 (1.5x at Rank 5!)
    }

    static JsonObject ownerProgressSnapshot(ServerPlayer owner, long now) {
        if (!HERO.equals(ArenaServer.heroId(owner))) return null;
        State st = STATES.get(owner.getUUID());
        if (st != null && st.pendingDive != null && now < st.pendingDive.fireAt) {
            var value = new JsonObject();
            value.addProperty("kind", "channel");
            value.addProperty("skill", st.pendingDive.skill);
            value.addProperty("serial", 9231);
            value.addProperty("startedTick", st.pendingDive.startedAt);
            value.addProperty("endTick", st.pendingDive.fireAt);
            value.addProperty("serverTick", now);
            return value;
        }
        return null;
    }

    static boolean castDragonFormShift(ServerPlayer owner, String skill, JsonObject effect,
                                       double amount, Vec3 center, long now) {
        if (!ArenaStatuses.canDash(owner)) return false;
        State state = state(owner);
        int eRank = Math.clamp(ArenaServer.rank(owner, 3), 1, 5);
        boolean takeoff = perched(owner);
        Vec3 start = owner.position(), dir = direction(start, center, owner.getLookAngle());
        double radius = Math.clamp(num(effect, "radius", 3.6), 2.4, 4.8);
        if (takeoff) {
            state.pendingDive = null;
            double reach = takeoffMaxDistance(eRank);
            float arc = .51f;
            if (reach >= .1) {
                if (MatchRooms.arena(owner) != null) {
                    ServerMotion.arenaDash(owner, dir, reach, MotionCurve.DASH_TICKS, arc, null);
                } else {
                    Vec3 end = ServerMotion.previewTravel(owner, dir, reach, arc);
                    if (end != null) ServerMotion.wallFlight(owner, end, MotionCurve.DASH_TICKS,
                            arc, ArenaServer.inputSequence(owner), null);
                }
            }
            takeoff(state, skill, amount, start, dir, now);
            return true;
        }
        // Flying Form Skill 3: Rank-scaled up to 2.0x (10.4m), gated by an 11-tick (0.55s) interruptible pre-dive channel!
        double max = diveMaxDistance(eRank);
        double reach = travelDistance(start, center, max);
        int channelTicks = ticks(11);
        state.pendingDive = new PendingDive(skill, amount, radius, dir, reach, now, now + channelTicks);
        ServerControl.update(owner, dev.mobarena.fullmod.Wire.CONTROL_MOVE
                | dev.mobarena.fullmod.Wire.CONTROL_ATTACK | dev.mobarena.fullmod.Wire.CONTROL_CAST, channelTicks);
        Vec3 warnSpot = findFloorSpot(owner, start.add(dir.scale(reach)), start);
        fx(owner, "dragon_roar", warnSpot, new Vec3(radius * 0.72, 0, 0), 11);
        CombatSounds.skillById(owner, skill, "windup", start);
        return true;
    }

    private static void executeCommittedDive(State state, PendingDive dive, long now) {
        ServerPlayer owner = state.owner;
        if (!valid(owner) || perched(owner) || !ArenaStatuses.canDash(owner)) return;
        Vec3 start = owner.position();
        Vec3 dir = dive.dir;
        double reach = dive.reach;
        double radius = dive.radius;
        double amount = dive.amount;
        String skill = dive.skill;
        float arc = .54f;
        ServerMotion.DashStep step = (position, landed) -> {
            if (landed && valid(owner) && STATES.get(owner.getUUID()) == state && !perched(owner))
                land(state, skill, amount, radius, position, dir, ArenaServer.now(owner));
        };
        boolean moved = false;
        if (reach >= .1) {
            if (MatchRooms.arena(owner) != null) {
                moved = ServerMotion.arenaDash(owner, dir, reach, MotionCurve.DASH_TICKS, arc, step);
            } else {
                Vec3 end = ServerMotion.previewTravel(owner, dir, reach, arc);
                if (end != null) moved = ServerMotion.wallFlight(owner, end, MotionCurve.DASH_TICKS,
                        arc, ArenaServer.inputSequence(owner), step);
            }
        }
        if (!moved) land(state, skill, amount, radius, start, dir, now);
    }

    private static void land(State state, String skill, double amount, double radius, Vec3 at, Vec3 dir, long now) {
        ServerPlayer owner = state.owner;
        if (!ArenaStatuses.apply(owner, owner, PERCH, 0, 72000, 1, "", 1, false, now)) return;
        CombatSounds.skillById(owner, skill, "impact", at);
        if (now >= state.nextShield) {
            double strength = Math.max(80, amount * 1.15 + owner.getMaxHealth() * .07);
            if (ArenaStatuses.shield(owner, owner, strength, 60, "timed", 0, 1, now, skill,
                    "", "universal", "replace", false, false)) state.nextShield = now + ticks(140);
        }
        for (LivingEntity enemy : enemies(owner, at, radius)) {
            boolean cracked = ArenaStatuses.stacks(enemy, MARK) > 0;
            if (ArenaStatuses.blockSpell(owner, enemy)
                    || !ArenaServer.damage(owner, enemy, Math.max(28, amount), "magic_area", false, skill)) continue;
            if (cracked && ArenaStatuses.canDisplace(enemy))
                ArenaStatuses.apply(owner, enemy, "airborne", 0, 11, 1, "", 1, false, now);
            mark(owner, enemy, now, 85);
        }
        finishShift(state, at, dir, false, radius, now);
    }

    private static void takeoff(State state, String skill, double amount, Vec3 at, Vec3 dir, long now) {
        ServerPlayer owner = state.owner;
        ArenaStatuses.remove(owner, PERCH);
        CombatSounds.skillById(owner, skill, "impact", at);
        ArenaStatuses.clearSlows(owner);
        for (LivingEntity enemy : enemies(owner, at, TAKEOFF_RADIUS)) {
            if (ArenaStatuses.blockSpell(owner, enemy)
                    || !ArenaServer.damage(owner, enemy, Math.max(24, amount * .82), "magic_area", false, skill)) continue;
            mark(owner, enemy, now, 85);
            if (!ArenaFields.recipient(owner, enemy, "enemy") || !ArenaStatuses.canDisplace(enemy)) continue;
            Vec3 away = direction(at, enemy.position(), dir);
            if (enemy instanceof ServerPlayer player) ServerMotion.impulse(player, away, .68, 0, false);
            else {
                var lane = MatchUnits.laneMotion(owner, enemy);
                if (lane != null) lane.impulse(away, .68, MotionCurve.DASH_ARC);
                else {
                    enemy.setDeltaMovement(away.scale(EngineClock.perLegacyTickToEngine(.68))
                            .add(0, EnginePhysics.scaleJumpPower(enemy.level(), .18f), 0));
                    enemy.hurtMarked = true;
                }
            }
        }
        ArenaStatuses.apply(owner, owner, "haste", .32, 36, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, owner, "void_phase_v18", 0, 36, 1, "", 1, false, now);
        finishShift(state, at, dir, true, TAKEOFF_RADIUS, now);
    }

    /** Unit horizontal heading is preserved for the wing pose. Its length carries the actual impact radius. */
    static Vec3 shiftPayload(Vec3 dir, boolean takeoff, double radius) {
        return new Vec3(dir.x * radius, takeoff ? 1 : 0, dir.z * radius);
    }

    private static void finishShift(State state, Vec3 at, Vec3 dir, boolean takeoff, double radius, long now) {
        ServerPlayer owner = state.owner;
        if (!valid(owner) || STATES.get(owner.getUUID()) != state) return;
        // The impact of E must not consume the next-hit proc it just armed.
        ArenaStatuses.apply(owner, owner, READY, 0, 80, 1, "", 1, false, now);
        if (now >= state.nextCrystal && !ArenaStatuses.has(owner, "break_passive")) {
            state.nextCrystal = now + ticks(160);
            stone(state, takeoff ? at : at.add(-dir.z * 2.2, 0, dir.x * 2.2), now);
        }
        fx(owner, "dragon_shift", at, shiftPayload(dir, takeoff, radius), 14);
        ServerHeroHover.refresh(owner);
        ArenaServer.sync(owner);
    }

    static boolean castDragonPerchCataclysm(ServerPlayer owner, String skill, JsonObject effect,
                                            double amount, long now) {
        if (!perched(owner)) return false;
        State state = state(owner);
        Vec3 at = owner.position();
        double radius = Math.clamp(num(effect, "radius", 4.8), 3.5, 6.2);
        CombatSounds.skillById(owner, skill, "impact", at);
        // The immediate blast extends farther than the subsequent altar pool.
        fx(owner, "dragon_roar", at, new Vec3(radius, 0, 0), 10);
        ArenaStatuses.apply(owner, owner, "cc_immune", 0, 12, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, owner, GUARD, .28, 70, 1, "", 1, false, now);
        for (LivingEntity enemy : enemies(owner, at, radius)) {
            if (ArenaStatuses.blockSpell(owner, enemy)
                    || !ArenaServer.damage(owner, enemy, Math.max(80, amount), "magic_area", false, skill)) continue;
            mark(owner, enemy, now, 100);
            ArenaStatuses.apply(owner, enemy, "duelist_focus_v18", 0, 75, 1, "", 1, false, now);
            if (ArenaStatuses.canDisplace(enemy))
                ArenaStatuses.apply(owner, enemy, "airborne", 0, 15, 1, "", 1, false, now);
            followup(owner, enemy, now);
        }
        if (!valid(owner) || STATES.get(owner.getUUID()) != state) return true;
        Vec3 forward = direction(at, null, owner.getLookAngle());
        Vec3 side = new Vec3(-forward.z, 0, forward.x).scale(2.8);
        stone(state, at.add(side), now);
        stone(state, at.subtract(side), now);
        pool(state, new Acid(skill, at, 4.2, Math.max(18, amount * .18), now, 70, true), now);
        return true;
    }

    private static void stone(State state, Vec3 requested, long now) {
        var owner = state.owner;
        Vec3 point = findFloorSpot(owner, requested, null);
        if (point == null || !MatchUnits.towerClear(owner, point)) {
            point = findFloorSpot(owner, owner.position().lerp(requested, .5), owner.position());
        }
        if (state.crystals.size() >= 4) endFx(owner, CRYSTAL, state.crystals.removeFirst().at);
        state.crystals.add(new Stone(point, now));
        fx(owner, CRYSTAL, point, STEP_FOOTPRINT, 130);
        CombatSounds.heroAt(owner, "passive_proc", point);
    }
    private static void pool(State state, Acid acid, long now) {
        if (state.pools.size() >= 2) endFx(state.owner, POOL, state.pools.removeFirst().at);
        state.pools.add(acid);
        showPool(state.owner, acid, now);
    }
    private static void showPool(ServerPlayer owner, Acid pool, long now) {
        fx(owner, POOL, pool.at, new Vec3(pool.radius, pool.altar ? 1 : 0, 0), remaining(pool.expires, now));
    }

    static void tick(ServerPlayer owner, long now) {
        State state = STATES.get(owner.getUUID());
        if (state == null || state.owner != owner || MatchRooms.paused(owner)) return;
        if (!valid(owner)) { clear(owner); return; }
        if (state.pendingDive != null) {
            if (perched(owner) || !ArenaStatuses.canCast(owner) || !ArenaStatuses.canDash(owner)) {
                state.pendingDive = null;
                ServerControl.update(owner, 0, 0);
            } else if (now >= state.pendingDive.fireAt) {
                PendingDive ready = state.pendingDive;
                state.pendingDive = null;
                ServerControl.update(owner, 0, 0);
                executeCommittedDive(state, ready, now);
            }
        }
        boolean refresh = Math.floorMod(now + owner.getId(), ticks(10)) == 0;
        if (!state.orbs.isEmpty()) {
            for (Flight flight : List.copyOf(state.orbs)) {
                if (advance(state, flight, now)) {
                    state.orbs.remove(flight);
                    endFx(owner, ORB, flight.mouth);
                }
                if (STATES.get(owner.getUUID()) != state) return;
            }
        }
        int linked = 0;
        for (var iterator = state.crystals.iterator(); iterator.hasNext();) {
            Stone stone = iterator.next();
            boolean expired = now >= stone.expires;
            boolean stepped = !expired && !enemies(owner, stone.at, CRYSTAL_STEP_RADIUS).isEmpty();
            if (stepped && stone.steppedAt < 0) stone.steppedAt = now;
            else if (!stepped) stone.steppedAt = -1;
            if (expired || stepped && now - stone.steppedAt >= ticks(20)) {
                iterator.remove();
                endFx(owner, CRYSTAL, stone.at);
                if (!expired) fx(owner, "dragon_fizzle", stone.at, Vec3.ZERO, 10);
                continue;
            }
            if (refresh) fx(owner, CRYSTAL, stone.at, STEP_FOOTPRINT, remaining(stone.expires, now));
            if (now < stone.beamAt || !near(stone.at, owner, 8.5) || ArenaStatuses.has(owner, "break_passive")) continue;
            linked++;
            stone.beamAt = now + ticks(20);
            Vec3 start = stone.at.add(0, 1.2, 0);
            fx(owner, "dragon_beam", start, owner.position().add(0, 1.2, 0).subtract(start), 10);
        }
        if (linked > 0) {
            double heal = 18 + 3.2 * Math.max(1, ArenaServer.level(owner)) + ArenaServer.stat(owner, "ability_power") * .14;
            ArenaServer.heal(owner, owner, heal * linked);
            ArenaServer.resource(owner, 5 * linked);
        }
        if (state.pools.isEmpty()) return;
        for (Acid acid : List.copyOf(state.pools)) {
            if (now >= acid.expires) {
                state.pools.remove(acid);
                endFx(owner, POOL, acid.at);
                if (!acid.altar) CombatSounds.skillById(owner, acid.skill, "end", acid.at);
                continue;
            }
            // The 920 ms acid bed follows the pool, not the caster or the 600 ms damage pulses.
            if (!acid.altar && now >= acid.nextLoop && acid.expires - now >= ticks(10)) {
                acid.nextLoop = now + ticks(17);
                CombatSounds.skillById(owner, acid.skill, "loop", acid.at);
            }
            if (refresh) showPool(owner, acid, now);
            if (now < acid.next) continue;
            acid.next = now + ticks(12);
            for (LivingEntity enemy : enemies(owner, acid.at, acid.radius)) {
                if (!ArenaServer.damage(owner, enemy, acid.damage, "magic_area_periodic", false, acid.skill, false, acid.at)) continue;
                mark(owner, enemy, now, 70);
                ArenaStatuses.apply(owner, enemy, "mr_break", 16, 50, 1, "", 1, false, now);
                ArenaStatuses.apply(owner, enemy, "slow", .24, 20, 1, "", 1, false, now);
            }
            if (STATES.get(owner.getUUID()) != state) return;
        }
    }
}
