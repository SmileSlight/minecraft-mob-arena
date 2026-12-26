package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.engine.EnginePhysics;
import dev.mobarena.fullmod.movement.ArenaLanding;
import dev.mobarena.fullmod.movement.MotionCurve;
import dev.mobarena.fullmod.movement.WallFlight;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Validated, server-owned displacement. Clients receive curve semantics, not a stream of decorative transforms. */
public final class ServerMotion {
    /** Called only for segments actually committed, never on cancellation or a rejected step. */
    @FunctionalInterface
    interface DashStep {
        void moved(Vec3 to, boolean arrived);
    }
    private record Plan(ServerPlayer actor, ServerLevel level, int sequence, int mode, long start,
                        int duration, Vec3 from, Vec3 to, float arc, boolean steering, boolean voluntary,
                        ArenaHitFeedback.MotionOrigin feedback, DashStep step) {}
    private static final Map<UUID, Plan> PLANS = new HashMap<>();
    private static final Map<UUID, Long> STEER_RENEWALS = new HashMap<>();
    private ServerMotion() {}

    // A move sampled before an instant blink can arrive after the combat packet. Do not feed
    // that stale position through the wall a second time. Keep rotation and let the first
    // position at the destination end reconciliation, even before the short timeout.
    record Blink(long expires, Vec3 from, Vec3 to) {
        boolean stale(long tick, Vec3 position) {
            // A short pointer blink has no full block of separation between old and new packets.
            double radiusSq = Math.min(1, from.distanceToSqr(to) * .25);
            return tick < expires && position.distanceToSqr(from) <= radiusSq && position.distanceToSqr(to) > radiusSq;
        }
    }
    private static final Map<ServerPlayer, Blink> BLINKS = new HashMap<>();

    static boolean stalePosition(ServerPlayer player, ServerboundMovePlayerPacket packet) {
        Blink blink = BLINKS.get(player);
        if (blink == null || !packet.hasPosition()) return false;
        Vec3 position = new Vec3(packet.getX(0), packet.getY(0), packet.getZ(0));
        if (blink.stale(player.tickCount, position)) return true;
        BLINKS.remove(player);
        return false;
    }

    public static boolean active(ServerPlayer player) {
        var plan = PLANS.get(player.getUUID());
        return plan != null && plan.actor == player && plan.level == player.level();
    }

    /** Reconcile walking once per transition. An ACK during a dash would discard its prediction. */
    static void pauseChanged(ServerPlayer player, boolean paused) {
        if (player.connection == null || player.hasDisconnected() || player.isRemoved()) return;
        player.connection.resetPosition();
        player.connection.resetFlyingTicks();
        if (!active(player)) {
            correct(player);
            // The position correction zeroes client velocity. Restore e.g. an interrupted jump.
            if (!paused) player.hurtMarked = true;
        }
    }

    public static boolean move(ServerPlayer player, Vec3 to, int duration, float arc, int sequence, boolean blink) {
        return start(player, to, duration, arc, sequence, blink ? Wire.MOTION_BLINK : Wire.MOTION_DASH);
    }

    /** A wall stun must not cancel the knockback that caused it. */
    static boolean ravagerWallSlam(ServerPlayer player, Vec3 to) {
        return start(player, to, 4, .06f, 0, Wire.MOTION_DASH, false, false);
    }

    static Vec3 wallBlinkDestination(ServerPlayer player, Vec3 direction, double reach, java.util.function.Function<Vec3, Vec3> ground) {
        Vec3 origin = player.position();
        var room = MatchRooms.arena(player);
        if (room != null) {
            Vec3 forward = direction.multiply(1, 0, 1).normalize();
            if (forward.lengthSqr() < .0001) return null;
            return ArenaLanding.resolve(player, room.map(), origin, origin.add(forward.scale(reach)), reach,
                    at -> MatchUnits.towerClear(player, at));
        }
        return MotionCurve.wallBlink(reach, distance -> positionFree(player, origin.add(direction.scale(distance))), distance -> {
            Vec3 landing = ground.apply(origin.add(direction.scale(distance)));
            return landing != null && positionFree(player, landing) ? landing : null;
        });
    }

    static boolean commitWallBlink(ServerPlayer player, Vec3 to, int sequence) {
        return start(player, to, 0, 0, sequence, Wire.MOTION_BLINK, false, true, true);
    }

    /** Only server-owned tunnel or allied objective endpoints may cross long distances. */
    static boolean tunnel(ServerPlayer player, Vec3 to) {
        if (MatchRooms.paused(player) || !ArenaStatuses.canDash(player) || player.isPassenger()
                || player.isChangingDimension() || !player.isAlive() || player.isSpectator()
                || !canPlace(player, to) || player.level().noCollision(player,
                player.getBoundingBox().move(to.subtract(player.position())).move(0, -.12, 0))) return false;
        cancel(player, false);
        commitBlink(player, to, 0);
        return true;
    }

    /** A resolved allied anchor may be across the map. Do not raise ordinary dash limits. */
    static boolean unleashedTeleport(ServerPlayer player, Vec3 landing, DashStep step) {
        var room = MatchRooms.arena(player);
        if (room == null || !ArenaStatuses.canDash(player) || !room.map().inside(landing)
                || !canPlace(player, landing)) return false;
        int duration = Math.clamp((int) Math.ceil(player.position().distanceTo(landing) / 6), 10, 40);
        return start(player, landing, duration, WallFlight.MAP_RISE + .1f, 0,
                Wire.MOTION_VAULT, false, true, false, step, true);
    }

    static boolean canPlace(ServerPlayer player, Vec3 to) {
        return to != null && MotionCurve.finite(to) && positionFree(player, to) && MatchUnits.towerClear(player, to);
    }

    private static void commitBlink(ServerPlayer player, Vec3 to, int sequence) {
        Vec3 from = player.position();
        commit(player, to);
        if (!(player instanceof MatchBot) && from.distanceToSqr(to) > .0025)
            BLINKS.put(player, new Blink(player.tickCount + EngineClock.msToTicks(250), from, to));
        broadcast(player, packet(player, sequence, Wire.MOTION_BLINK, 0, from, to, 0));
        ServerControl.reanchor(player);
    }

    static Vec3 rearPoint(ServerPlayer player, Vec3 target, Vec3 facing) {
        var room = MatchRooms.arena(player);
        return room == null ? null : ArenaLanding.behind(player, room.map(), target, facing,
                end -> pathFree(player, player.position(), end, 0));
    }

    /** Voluntary, untargeted dashes only. Charges, knockbacks and recoils retain their swept collisions. */
    static boolean arenaDash(ServerPlayer player, Vec3 direction, double range, int ticks, float arc, DashStep step) {
        var room = MatchRooms.arena(player);
        Vec3 forward = direction.multiply(1, 0, 1).normalize();
        if (room == null || forward.lengthSqr() < .0001) return false;
        Vec3 from = player.position();
        Vec3 end = ArenaLanding.resolve(player, room.map(), from, from.add(forward.scale(range)), range,
                at -> MatchUnits.towerClear(player, at));
        return end != null && wallFlight(player, end, ticks, arc, ArenaServer.inputSequence(player), step);
    }

    /** A vault preserves the skill's flight duration and validates both vertical legs. */
    static boolean wallFlight(ServerPlayer player, Vec3 to, int ticks, float arc) {
        return wallFlight(player, to, ticks, arc, ArenaServer.inputSequence(player), null);
    }

    static boolean wallFlight(ServerPlayer player, Vec3 to, int ticks, float arc, int sequence, DashStep step) {
        if (to == null || !positionFree(player, to) || !MatchUnits.towerClear(player, to)) return false;
        if (start(player, to, ticks, arc, sequence, Wire.MOTION_DASH, false, true, false, step)) return true;
        // Try the lowest safe route. Never bypass ceilings or the arena's collision bounds.
        int limit = MatchRooms.arena(player) == null ? WallFlight.MAX_RISE : WallFlight.MAP_RISE;
        int minimum = reachesOnGround(player, player.position(), to) ? 1 : ArenaLanding.TOWER_RISE;
        for (int rise = minimum; rise <= limit; rise++) {
            if (start(player, to, ticks, rise + .1f, sequence, Wire.MOTION_VAULT, false, true, false, step)) return true;
        }
        return false;
    }

    /** Immediately clears a player out of a freshly spawned temporary wall and gives a light outward impulse. */
    static boolean nudgeOutOfWall(ServerPlayer player, Vec3 to, Vec3 pushDir) {
        if (MatchRooms.paused(player) || !player.isAlive() || player.isSpectator() || player.isPassenger() || player.isChangingDimension()
                || !MotionCurve.finite(to) || !positionFree(player, to)
                || !reachesOnGround(player, player.position(), to) || !MatchUnits.towerClear(player, to)) return false;
        Vec3 from = player.position();
        cancel(player, false);
        commit(player, to);
        broadcast(player, packet(player, 0, Wire.MOTION_BLINK, 0, from, to, 0));
        ServerControl.reanchor(player);
        if (pushDir != null && pushDir.horizontalDistanceSqr() > 1.0e-6) {
            Vec3 flat = pushDir.multiply(1, 0, 1).normalize();
            player.setDeltaMovement(flat.scale(EngineClock.perLegacyTickToEngine(0.18))
                    .add(0, EnginePhysics.scaleJumpPower(player.level(), 0.06F), 0));
            player.hurtMarked = true;
        }
        return true;
    }

    static Vec3 landingPoint(ServerPlayer player, Vec3 pick, float arc) {
        var room = MatchRooms.arena(player);
        if (room != null) return ArenaLanding.resolve(player, room.map(), player.position(), pick, 32,
                at -> MatchUnits.towerClear(player, at));
        return dev.mobarena.fullmod.movement.LandingPath.resolve(player, pick,
                end -> pathFree(player, player.position(), end, arc));
    }

    static Vec3 travel(ServerPlayer player, Vec3 direction, double distance, int ticks, float arc) {
        return travel(player, direction, distance, ticks, arc, false, null);
    }

    static Vec3 travel(ServerPlayer player, Vec3 direction, double distance, int ticks, float arc, DashStep step) {
        return travel(player, direction, distance, ticks, arc, false, step);
    }

    /** Aim checks can try multiple directions. They must never start or cancel a movement plan. */
    static Vec3 previewTravel(ServerPlayer player, Vec3 direction, double distance, float arc) {
        return travel(player, direction, distance, 0, arc, true, null);
    }

    private static Vec3 travel(ServerPlayer player, Vec3 direction, double distance, int ticks, float arc, boolean preview, DashStep step) {
        Vec3 from = player.position();
        Vec3 heading = direction.multiply(1, 0, 1).normalize();
        if (heading.lengthSqr() < .0001) return null;
        for (double reach = distance; reach >= .5; reach -= .5) {
            Vec3 guess = from.add(heading.scale(reach));
            if (!player.level().hasChunkAt(BlockPos.containing(guess))) continue;
            var ground = ArenaFields.clip(player, guess.add(0, 1.1, 0), guess.add(0, -1.1, 0));
            if (ground.getType() == net.minecraft.world.phys.HitResult.Type.MISS
                    || ground.getDirection() != net.minecraft.core.Direction.UP) continue;
            Vec3 destination = new Vec3(guess.x, ground.getLocation().y, guess.z);
            if (preview ? pathFree(player, from, destination, Math.clamp(arc, 0, 16))
                    : start(player, destination, ticks, arc, ArenaServer.inputSequence(player), Wire.MOTION_DASH, false, true, false, step))
                return destination;
        }
        return null;
    }

    public static boolean impulse(ServerPlayer player, Vec3 direction, double power, int sequence) {
        return impulse(player, direction, power, sequence, true);
    }

    /** A pad supplies external displacement; it never borrows a voluntary dash input sequence. */
    static Vec3 padBounce(ServerPlayer player, Vec3 direction, double distance, int ticks, float arc) {
        if (!MotionCurve.finite(direction) || !Double.isFinite(distance) || distance<=0) return null;
        Vec3 from=player.position(), heading=direction.multiply(1,0,1).normalize();
        if (heading.lengthSqr()<.0001 || !ArenaStatuses.canDisplace(player)) return null;
        for (double reach=Math.min(distance,32); reach>=.5; reach-=.5) {
            Vec3 guess=from.add(heading.scale(reach));
            if (!player.level().hasChunkAt(BlockPos.containing(guess))) continue;
            var ground=ArenaFields.clip(player,guess.add(0,1.1,0),guess.add(0,-1.1,0));
            if (ground.getType()==net.minecraft.world.phys.HitResult.Type.MISS
                    || ground.getDirection()!=net.minecraft.core.Direction.UP) continue;
            Vec3 to=new Vec3(guess.x,ground.getLocation().y,guess.z);
            if (start(player,to,ticks,arc,0,Wire.MOTION_LAUNCH,false,false)) return to;
        }
        return null;
    }
    public static boolean impulse(ServerPlayer player, Vec3 direction, double power, int sequence, boolean voluntary) {
        return impulse(player, direction, power, sequence, voluntary, MotionCurve.DASH_ARC);
    }

    static boolean impulse(ServerPlayer player, Vec3 direction, double power, int sequence, boolean voluntary, float arc) {
        return impulse(player, direction, power, sequence, voluntary, arc, null);
    }

    static boolean impulse(ServerPlayer player, Vec3 direction, double power, int sequence, boolean voluntary,
                           float arc, DashStep step) {
        if (!MotionCurve.finite(direction) || direction.lengthSqr() < .0001 || !Double.isFinite(power) || power <= 0) return false;
        Vec3 from = player.position(), dir = direction.multiply(1, 0, 1).normalize();
        if (dir.lengthSqr() < .0001) return false;
        double distance = MotionCurve.dashDistance(power);
        for (double scale = 1; scale >= .1; scale -= .1) {
            if (start(player, from.add(dir.scale(distance * scale)), MotionCurve.DASH_TICKS,
                    arc, voluntary ? sequence : 0, Wire.MOTION_DASH, false, voluntary, false, step)) return true;
        }
        return false;
    }

    public static boolean launch(ServerPlayer player, double power, int requestedTicks) {
        if (!Double.isFinite(power) || power <= 0) return false;
        double velocity = Math.clamp(power, .12, 1.6);
        int duration = Math.clamp((int)Math.round(velocity / .04), 4, 40);
        float arc = (float)(velocity * duration / 4);
        for (float scale = 1; scale >= .125f; scale *= .5f) if (start(player, player.position(),
                Math.max(4, (int)(duration * Math.sqrt(scale))), arc * scale, 0, Wire.MOTION_LAUNCH)) return true;
        return false;
    }

    /** One arc for both axes. A separate launch would overwrite the initial pull plan. */
    static boolean silverfishUpheaval(ServerPlayer player, Vec3 offset, double power, int ticks) {
        float arc = (float)Math.clamp(power * ticks / 4, 0, 3);
        for (float height = 1; height >= .125f; height *= .5f) {
            for (float reach = 1; reach > 0; reach -= .25f) {
                if (start(player, player.position().add(offset.scale(reach)), ticks, arc * height, 0, Wire.MOTION_LAUNCH))
                    return true;
            }
        }
        return launch(player, power, ticks);
    }

    /** Collision-checked friendly rescue pull without applying any hostile control status. */
    static boolean rescuePull(ServerPlayer source, net.minecraft.world.entity.LivingEntity ally, Vec3 destination, int requestedTicks) {
        if (source == null || ally == null || source.level() != ally.level() || !ally.isAlive()
                || MatchRooms.paused(source) || MatchRooms.paused(ally)
                || !MotionCurve.finite(destination) || ArenaStatuses.has(ally, "invulnerable")
                || ArenaStatuses.has(ally, "suppression") || ArenaStatuses.has(ally, "grab")
                || ally.position().distanceToSqr(destination) > 32 * 32) return false;
        int duration = Math.clamp(requestedTicks, 1, 20);
        if (ally instanceof ServerPlayer player) {
            Vec3 from = player.position(), offset = destination.subtract(from);
            float arc = offset.horizontalDistanceSqr() > 1.0 ? 0.22f : 0f;
            for (double scale = 1.0; scale >= 0.05; scale -= 0.05) {
                if (start(player, from.add(offset.scale(scale)), duration, arc, 0, Wire.MOTION_DASH, false, false)) return true;
            }
            return false;
        }
        Vec3 from = ally.position();
        Vec3 offset = destination.subtract(from).multiply(1, 0, 1);
        double dist = offset.length();
        if (dist < 0.05) return false;
        Vec3 dir = offset.scale(1.0 / dist);
        var wallClip = ArenaFields.clip(source, from.add(0, 0.5, 0), destination.add(0, 0.5, 0));
        Vec3 safeDest = wallClip.getType() != net.minecraft.world.phys.HitResult.Type.MISS
                ? wallClip.getLocation().subtract(dir.scale(0.45)) : destination;
        var lane = MatchUnits.laneMotion(source, ally);
        if (lane != null) {
            Vec3 pull = safeDest.subtract(from).multiply(1, 0, 1);
            return ArenaStatuses.canDisplace(ally) && pull.dot(dir) > .05
                    && lane.travel(pull, duration, pull.lengthSqr() > 1 ? .22 : 0);
        }
        double safeDist = safeDest.subtract(from).horizontalDistance();
        Vec3 step = dir.scale(Math.min(1.45, Math.max(0.38, safeDist * 0.24)))
                .add(0, EnginePhysics.scaleJumpPower(ally.level(), 0.22F), 0);
        ally.setDeltaMovement(step);
        ally.hurtMarked = true;
        return true;
    }

    /** Immediate zero-lag server+client position and velocity sync for mounted charge skewered players. */
    static void commitCarried(ServerPlayer player, Vec3 to, Vec3 velocity) {
        if (player == null || MatchRooms.paused(player) || !player.isAlive() || !MotionCurve.finite(to)) return;
        Vec3 from = player.position();
        cancel(player, false);
        player.setPos(to);
        player.setDeltaMovement(velocity);
        player.hurtMarked = true;
        player.setOnGround(!player.level().noCollision(player, player.getBoundingBox().move(0, -0.02, 0)));
        player.fallDistance = 0;
        player.connection.resetPosition();
        player.connection.resetFlyingTicks();
        player.level().getChunkSource().move(player);
        broadcast(player, packet(player, 0, Wire.MOTION_BLINK, 0, from, to, 0));
    }

    /** One collision-checked forced pull; its control lease also drives non-player bodies. */
    static boolean grab(ServerPlayer source, net.minecraft.world.entity.LivingEntity target, Vec3 destination, int requestedTicks) {
        return grab(source, target, destination, requestedTicks, 0);
    }
    static boolean grab(ServerPlayer source, net.minecraft.world.entity.LivingEntity target, Vec3 destination,
                        int requestedTicks, float arc) {
        if (source == null || target == null || source.level() != target.level() || !target.isAlive()
                || MatchRooms.paused(source) || MatchRooms.paused(target)
                || !MotionCurve.finite(destination) || !ArenaStatuses.canDisplace(target)
                || target.position().distanceToSqr(destination) > 32 * 32) return false;
        int duration = Math.clamp(requestedTicks, 1, 40);
        if (!ArenaStatuses.apply(source, target, "grab", 0, duration, 1, "", 1, false,
                ArenaServer.now(target), destination)) return false;
        if (!(target instanceof ServerPlayer player)) return true;
        Vec3 from = player.position(), offset = destination.subtract(from);
        // A wall can shorten a chain pull, never permit tunnelling through it.
        for (double scale = 1; scale >= .025; scale -= .025) {
            Vec3 to = from.add(offset.scale(scale));
            if (arc > 0 && start(player, to, duration, (float)(arc * scale), 0, Wire.MOTION_DASH, false, false)) return true;
            if (start(player, to, duration, 0, 0, Wire.MOTION_DASH, false, false)) return true;
        }
        return true; // The grab is still a real control effect when terrain blocks every displacement.
    }

    /** Fear/charm/taunt renew intent each tick, but send one bounded plan at most every six ticks. */
    public static boolean steer(ServerPlayer player, Vec3 direction, double speed) {
        if (MatchRooms.paused(player) || !MotionCurve.finite(direction) || direction.lengthSqr() < .0001 || !Double.isFinite(speed) || speed <= 0) return false;
        long now = ArenaServer.now(player);
        var existing = PLANS.get(player.getUUID());
        if (existing != null && (existing.actor != player || !existing.steering)) return false;
        STEER_RENEWALS.put(player.getUUID(), now);
        if (existing != null && now - existing.start < EngineClock.legacyTicksToEngine(MotionCurve.DASH_TICKS)) return true;
        Vec3 from = player.position(), dir = direction.multiply(1, 0, 1).normalize();
        if (dir.lengthSqr() < .0001) return false;
        double distance = Math.clamp(speed, 0, .5) * MotionCurve.DASH_TICKS;
        Vec3 to = MatchUnits.clipTowers(player, from, from.add(dir.scale(distance)));
        if (to.subtract(from).horizontalDistanceSqr() < 1e-10) return false;
        float arc = 0;
        if (!player.onGround()) {
            double ticks = MotionCurve.DASH_TICKS;
            to = to.add(0, Math.min(0, player.getDeltaMovement().y) * ticks - .04 * ticks * ticks, 0);
            arc = (float)(.04 * ticks * ticks / 4);
        }
        return start(player, to, MotionCurve.DASH_TICKS, arc, 0, Wire.MOTION_DASH, true);
    }

    public static void stopSteering(ServerPlayer player) {
        var plan = PLANS.get(player.getUUID());
        if (plan != null && plan.actor != player) return;
        if (plan != null && plan.steering) cancel(player);
        STEER_RENEWALS.remove(player.getUUID());
    }

    /** Roots interrupt commanded movement, not gravity or a server-authorized physical knockback. */
    public static void interruptControl(ServerPlayer player) {
        var plan = PLANS.get(player.getUUID());
        if (plan != null && (plan.voluntary || plan.steering)) cancel(player);
    }

    private static boolean start(ServerPlayer player, Vec3 to, int duration, float arc, int sequence, int mode) {
        return start(player, to, duration, arc, sequence, mode, false);
    }
    private static boolean start(ServerPlayer player, Vec3 to, int duration, float arc, int sequence, int mode, boolean steering) {
        return start(player, to, duration, arc, sequence, mode, steering,
                !steering && (mode == Wire.MOTION_DASH || mode == Wire.MOTION_BLINK));
    }
    private static boolean start(ServerPlayer player, Vec3 to, int duration, float arc, int sequence, int mode, boolean steering, boolean voluntary) {
        return start(player, to, duration, arc, sequence, mode, steering, voluntary, false);
    }
    private static boolean start(ServerPlayer player, Vec3 to, int duration, float arc, int sequence, int mode, boolean steering,
                                 boolean voluntary, boolean endpointOnly) {
        return start(player, to, duration, arc, sequence, mode, steering, voluntary, endpointOnly, null);
    }
    private static boolean start(ServerPlayer player, Vec3 to, int duration, float arc, int sequence, int mode, boolean steering,
                                 boolean voluntary, boolean endpointOnly, DashStep step) {
        return start(player, to, duration, arc, sequence, mode, steering, voluntary, endpointOnly, step, false);
    }
    private static boolean start(ServerPlayer player, Vec3 to, int duration, float arc, int sequence, int mode, boolean steering,
                                 boolean voluntary, boolean endpointOnly, DashStep step, boolean alliedFlight) {
        if (MatchRooms.paused(player) || !player.isAlive() || player.isSpectator() || player.isPassenger() || player.isChangingDimension()
                || !MotionCurve.finite(to) || !Float.isFinite(arc)
                || !alliedFlight && player.position().distanceToSqr(to) > 32 * 32) return false;
        Vec3 from = player.position();
        duration = mode == Wire.MOTION_BLINK ? 0 : EngineClock.legacyTicksToEngine(Math.clamp(duration, 1, 40));
        arc = Math.clamp(arc, 0, 16);
        if (!MatchUnits.towerClear(player, to)) return false;
        if (mode == Wire.MOTION_VAULT) {
            // Only wallFlight can issue a vault; it already chose enough clearance for the tower.
            if (!WallFlight.clear(from, to, arc, from, to, (a, b) -> terrainFree(player, a, b, 0))) return false;
        } else if (mode == Wire.MOTION_BLINK) {
            if (endpointOnly ? !positionFree(player, to) : !terrainFree(player, from, to, arc)) return false;
        } else if (!pathFree(player, from, to, arc)) return false;
        if (voluntary && !steering && from.distanceToSqr(to) > .0025) {
            if (EngineV2Mechanics.interceptDash(player, from, to, true)) return false;
            Gear g = SeasonGear.get(player);
            if (g != null) g.runes.dash(g);
        }
        cancel(player, false);
        if (mode == Wire.MOTION_BLINK) {
            commitBlink(player, to, sequence);
            return true;
        }
        long now = ArenaServer.now(player);
        var plan = new Plan(player, player.level(), sequence, mode, now, duration, from, to, arc, steering, voluntary,
                ArenaHitFeedback.motionOrigin(player), step);
        PLANS.put(player.getUUID(), plan);
        if (steering) STEER_RENEWALS.put(player.getUUID(), now);
        player.setDeltaMovement(Vec3.ZERO);
        broadcast(player, packet(player, sequence, mode, duration, from, to, arc));
        return true;
    }

    private static boolean positionFree(ServerPlayer player, Vec3 point) {
        if (!MotionCurve.finite(point)) return false;
        BlockPos feet = BlockPos.containing(point);
        var box = player.getBoundingBox().move(point.subtract(player.position()));
        for (int x = ((int)Math.floor(box.minX)) >> 4; x <= ((int)Math.floor(box.maxX)) >> 4; x++)
            for (int z = ((int)Math.floor(box.minZ)) >> 4; z <= ((int)Math.floor(box.maxZ)) >> 4; z++)
                if (!player.level().hasChunk(x, z)) return false;
        return point.y >= player.level().getMinY() && point.y + player.getBbHeight() < player.level().getMaxY()
                && player.level().hasChunkAt(feet) && player.level().getWorldBorder().isWithinBounds(box)
                && player.level().noCollision(player, box);
    }

    private static boolean reachesOnGround(ServerPlayer player, Vec3 from, Vec3 to) {
        return ArenaLanding.reaches(MatchUnits.clipTowers(player, from, to), to);
    }

    private static boolean pathFree(ServerPlayer player, Vec3 from, Vec3 to, float arc) {
        return reachesOnGround(player, from, to) && terrainFree(player, from, to, arc);
    }

    private static boolean terrainFree(ServerPlayer player, Vec3 from, Vec3 to, float arc) {
        int samples = Math.clamp((int)Math.ceil((from.distanceTo(to) + arc * 2) / .25), 1, 256);
        for (int index = 1; index <= samples; index++) {
            if (!positionFree(player, MotionCurve.sample(from, to, index / (double)samples, arc))) return false;
        }
        return true;
    }

    private static void commit(ServerPlayer player, Vec3 position) {
        player.setPos(position);
        player.setDeltaMovement(Vec3.ZERO);
        player.setOnGround(!player.level().noCollision(player, player.getBoundingBox().move(0, -.02, 0)));
        player.fallDistance = 0;
        player.connection.resetPosition();
        player.connection.resetFlyingTicks();
        player.level().getChunkSource().move(player);
    }

    /** Only a live, already displaced path stopping against a real horizontal block is an impact. */
    private static boolean horizontalBlockCollision(Plan plan, Vec3 desired) {
        ServerPlayer player = plan.actor;
        if (plan.steering || plan.mode != Wire.MOTION_DASH
                || player.position().subtract(plan.from).horizontalDistanceSqr() < .0025) return false;
        Vec3 step = desired.subtract(player.position());
        if (step.horizontalDistanceSqr() < .0001) return false;
        int samples = Math.clamp((int)Math.ceil(step.length() / .25), 1, 128);
        for (int i = 1; i <= samples; i++) {
            Vec3 at = step.scale(i / (double)samples), before = step.scale((i - 1) / (double)samples);
            // Use the actual curve height. A ceiling/floor obstruction is not a horizontal wall impact.
            var verticalOnly = player.getBoundingBox().move(before.x, at.y, before.z);
            if (player.level().getBlockCollisions(player, verticalOnly).iterator().hasNext()) continue;
            var box = player.getBoundingBox().move(at);
            if (player.level().getBlockCollisions(player, box).iterator().hasNext()) return true;
        }
        return false;
    }

    public static void tick(MinecraftServer server) {
        if (!BLINKS.isEmpty()) BLINKS.entrySet().removeIf(e ->
                e.getKey().tickCount >= e.getValue().expires || e.getKey().isRemoved() || e.getKey().hasDisconnected());
        for (var plan : List.copyOf(PLANS.values())) {
            var player = plan.actor;
            if (PLANS.get(player.getUUID()) != plan) continue;
            if (player.hasDisconnected() || player.isRemoved() || !player.isAlive() || player.isSpectator() || player.isPassenger()
                    || player.level() != plan.level || MatchRooms.actor(server, player.getUUID()) != player) {
                cancel(player); continue;
            }
            if (MatchRooms.paused(player)) continue;
            long now = ArenaServer.now(player);
            if (plan.steering && STEER_RENEWALS.getOrDefault(player.getUUID(), -1L) < now - EngineClock.scale()) {
                cancel(player); continue;
            }
            long elapsed = Math.max(0, now - plan.start);
            double phase = elapsed / (double)plan.duration;
            boolean flying = plan.mode == Wire.MOTION_VAULT;
            Vec3 desired = flying ? WallFlight.sample(plan.from, plan.to, phase, plan.arc)
                    : MotionCurve.sample(plan.from, plan.to, phase, plan.arc);
            if (!(flying ? WallFlight.clear(plan.from, plan.to, plan.arc, player.position(), desired,
                    (a, b) -> terrainFree(player, a, b, 0)) : pathFree(player, player.position(), desired, 0))) {
                if (horizontalBlockCollision(plan, desired)) ArenaHitFeedback.wallSlam(plan.feedback, player);
                cancel(player); continue;
            }
            commit(player, desired);
            if (elapsed >= plan.duration) {
                PLANS.remove(player.getUUID());
                STEER_RENEWALS.remove(player.getUUID());
                ServerControl.reanchor(player);
                broadcast(player, packet(player, plan.sequence, Wire.MOTION_ACK, 0, desired, desired, 0));
            }
            if (plan.step != null && elapsed > 0 && (elapsed % EngineClock.scale() == 0 || elapsed >= plan.duration))
                plan.step.moved(desired, elapsed >= plan.duration);
        }
    }

    private static Wire.Motion packet(ServerPlayer player, int sequence, int mode, int duration, Vec3 from, Vec3 to, float arc) {
        // The client measures packet age against vanilla gameTime, independent of the room clock.
        return new Wire.Motion(player.getId(), sequence, mode, player.level().getGameTime(), duration,
                from.x, from.y, from.z, to.x, to.y, to.z, arc);
    }
    private static void broadcast(ServerPlayer player, Wire.Motion motion) {
        if (ServerPlayNetworking.canSend(player, Wire.Motion.TYPE)) ServerPlayNetworking.send(player, motion);
        Vec3 destination = new Vec3(motion.tx(), motion.ty(), motion.tz());
        for (var watcher : PlayerLookup.tracking(player)) if (watcher != player
                && MatchVision.allowEffect(watcher, player.getId(), destination)
                && ServerPlayNetworking.canSend(watcher, Wire.Motion.TYPE))
            ServerPlayNetworking.send(watcher, motion);
    }

    public static void reject(ServerPlayer player, int sequence) {
        if (sequence <= 0) return;
        if (ServerPlayNetworking.canSend(player, Wire.Motion.TYPE)) ServerPlayNetworking.send(player,
                packet(player, sequence, Wire.MOTION_REJECT, 0, player.position(), player.position(), 0));
    }
    public static void finishInput(ServerPlayer player, int sequence, boolean accepted) {
        if (sequence <= 0) return;
        var plan = PLANS.get(player.getUUID());
        if (plan != null && plan.actor == player && plan.sequence == sequence) return;
        if (ServerPlayNetworking.canSend(player, Wire.Motion.TYPE)) ServerPlayNetworking.send(player,
                packet(player, sequence, accepted ? Wire.MOTION_ACK : Wire.MOTION_REJECT, 0, player.position(), player.position(), 0));
    }
    public static void correct(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, Wire.Motion.TYPE)) ServerPlayNetworking.send(player,
                packet(player, 0, Wire.MOTION_ACK, 0, player.position(), player.position(), 0));
    }
    public static void cancel(ServerPlayer player) { cancel(player, true); }
    private static void cancel(ServerPlayer player, boolean notify) {
        BLINKS.remove(player);
        // A respawn or reused bot seat may already have started another body's motion.
        var plan = PLANS.get(player.getUUID());
        if (plan != null && plan.actor != player) return;
        PLANS.remove(player.getUUID());
        STEER_RENEWALS.remove(player.getUUID());
        if (plan == null) return;
        // A stun can end a jump directly above a tower. Stop at the near rim before gravity resumes.
        if (notify && plan.mode == Wire.MOTION_VAULT && player.level() == plan.level && player.isAlive()
                && !player.isRemoved() && !player.hasDisconnected() && !MatchUnits.towerClear(player, player.position())) {
            Vec3 rim = MatchUnits.clipTowers(player, plan.from, player.position());
            if (MatchUnits.towerClear(player, rim) && positionFree(player, rim)) commit(player, rim);
            else if (MatchUnits.towerClear(player, plan.from) && positionFree(player, plan.from)) commit(player, plan.from);
        }
        player.setDeltaMovement(Vec3.ZERO);
        ServerControl.reanchor(player);
        if (notify && !player.hasDisconnected()) broadcast(player,
                packet(player, plan.sequence, Wire.MOTION_CANCEL, 0, player.position(), player.position(), 0));
    }
    public static void clear() { for (var plan : List.copyOf(PLANS.values())) cancel(plan.actor); PLANS.clear(); STEER_RENEWALS.clear(); BLINKS.clear(); }
}
