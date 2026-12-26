package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.movement.ArenaLanding;
import dev.mobarena.fullmod.movement.MotionCurve;
import dev.mobarena.fullmod.movement.WallFlight;
import dev.mobarena.fullmod.data.SkillValues;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Immediate, short-lived local displacement prediction with server-owned destinations. */
public final class ClientMotion {
    private static final long PREDICTION_TIMEOUT = 1_000_000_000L, CORRECTION_NANOS = 120_000_000L;
    private static final class Plan {
        final int actor, sequence, mode, duration;
        final Vec3 from, to;
        final float arc;
        final long start, until, tickNanos;
        final boolean predicted;
        Plan(int actor, int sequence, int mode, int duration, Vec3 from, Vec3 to, float arc, long start, long until, long tickNanos, boolean predicted) {
            this.actor = actor; this.sequence = sequence; this.mode = mode; this.duration = duration;
            this.from = from; this.to = to; this.arc = arc; this.start = start; this.until = until;
            this.tickNanos = Math.max(1L, tickNanos); this.predicted = predicted;
        }
        Vec3 sample(long now) {
            double phase = duration == 0 ? 1 : (now - start) / (double)(duration * tickNanos);
            return mode == Wire.MOTION_VAULT ? WallFlight.sample(from, to, phase, arc)
                    : MotionCurve.sample(from, to, phase, arc);
        }
    }
    private static Plan local;
    private static final Map<Integer, Plan> REMOTE = new HashMap<>();
    private static Vec3 correction = Vec3.ZERO;
    private static long correctionStart;
    private static int completedSequence;
    private ClientMotion() {}
    public static void init() {}

    // Freeze already accepted dashes in place. Wire.Motion.serverTick still measures packet age
    // on the world's clock, so only the local curve and smoothing clocks use match time.
    private static long now() { return MatchClient.visualNanos(System.nanoTime()); }

    public static void predict(int sequence, int slot) {
        var client = Minecraft.getInstance(); var player = client.player;
        var state = SkeletonClient.state();
        if (!playable(client) || sequence <= 0 || state == null || !state.active() || !ClientControl.allowsCast()
                || ClientControl.locksMove() || driving() || slot < 2 || slot > 5 || SkeletonGuide.rank(state, slot) <= 0) return;
        int cooldown = switch (slot) { case 2 -> state.qCd(); case 3 -> state.wCd(); case 4 -> state.eCd(); default -> state.rCd(); };
        if (cooldown > 0) return;
        String hero = SkeletonClient.hero(), skillId = ClientRoster.skillId(hero, slot, true);
        JsonObject skill = ClientRoster.skill(hero, skillId);
        JsonObject area = ClientRoster.object(skill, "area");
        String anchor = ClientRoster.string(area, "anchor", "fixed");
        // Conditional, target-locked and delayed teleports need server information; do not guess them while aiming.
        if (dev.mobarena.fullmod.data.SkillPresentation.castWindup(skill) > 0
                || !unconditional(ClientRoster.object(skill, "condition")) || ClientRoster.number(skill, "delay", 0) > 0
                || ClientRoster.number(area, "delay", 0) > 0 || area.has("aura") || anchor.equals("lock") || anchor.equals("ground")
                || !skill.has("effects") || !skill.get("effects").isJsonArray()) return;
        double cost = ClientRoster.number(skill, "cost", 0);
        if (state.energy() + .001 < cost) return;
        for (var entry : skill.getAsJsonArray("effects")) {
            JsonObject effect = entry.getAsJsonObject();
            String type = ClientRoster.string(effect, "type", ""), mode = ClientRoster.string(effect, "key", "forward");
            if (!ClientRoster.string(effect, "target", "self").equals("self") || !unconditional(ClientRoster.object(effect, "condition"))) continue;
            if (!type.equals("dash") && !type.equals("recoil") && !type.equals("blink")) continue;
            if (type.equals("blink") && !mode.equals("forward") && !mode.equals("depart")) return;
            // AD/AP-dependent distance cannot be reproduced without an authoritative stat snapshot.
            if (ClientRoster.number(effect, "adRatio", 0) != 0 || ClientRoster.number(effect, "apRatio", 0) != 0) return;
            double amount = ClientRoster.number(effect, "amount", 0)
                    + ClientRoster.number(effect, "perRank", 0) * Math.max(0, SkeletonGuide.rank(state, slot) - 1);
            amount *= SkillValues.movementScale(skill);
            if (!Double.isFinite(amount) || amount <= 0) return;
            Vec3 from = player.position(), direction = player.getLookAngle().multiply(1, 0, 1).normalize();
            if (direction.lengthSqr() < .0001) return;
            if (type.equals("recoil")) direction = direction.scale(-1);
            boolean blink = type.equals("blink");
            int duration = blink ? 0 : EngineClock.legacyTicksToEngine(MotionCurve.DASH_TICKS, client.level);
            float arc = blink ? 0 : impulseArc(effect);
            Vec3 to = blink ? previewBlink(player, direction, amount, ClientRoster.flag(skill, "blinkOverWall"))
                    : type.equals("dash") && MatchClient.playing() ? previewBlink(player, direction, MotionCurve.dashDistance(amount), true)
                    : previewImpulse(player, direction, amount, arc);
            if (to == null) return;
            // Let the server choose the exact crossing height instead of starting a blocked straight dash.
            if (!blink && MatchClient.playing() && !pathFree(player, from, to, arc)) return;
            long now = now();
            long tickNanos = EngineClock.nanosPerTick(client.level);
            local = new Plan(player.getId(), sequence, type.equals("blink") ? Wire.MOTION_BLINK : Wire.MOTION_DASH,
                    duration, from, to, arc, now - (duration == 0 ? 0 : 8_000_000L), now + PREDICTION_TIMEOUT, tickNanos, true);
            PlayerActions.predictMobility(hero, skillId, sequence);
            player.setDeltaMovement(Vec3.ZERO);
            advance(player);
            return;
        }
    }

    private static boolean unconditional(JsonObject condition) {
        if (condition.isEmpty()) return true;
        String type = ClientRoster.string(condition, "type", "always");
        if (!condition.has("children")) return type.equals("always") || type.equals("all");
        if (!condition.get("children").isJsonArray()) return false;
        if (type.equals("always")) return condition.getAsJsonArray("children").isEmpty();
        if (!type.equals("all")) return false;
        for (var child : condition.getAsJsonArray("children"))
            if (!child.isJsonObject() || !unconditional(child.getAsJsonObject())) return false;
        return true;
    }

    public static float impulseArc(JsonObject effect) {
        return effect.has("verticalLift") ? (float) Math.clamp(ClientRoster.number(effect, "verticalLift", 0), 0, 1.5)
                * MotionCurve.DASH_TICKS / 4 : MotionCurve.DASH_ARC;
    }

    /** Both the private guide and prediction use the same wall clearance and destination rules. */
    /** Retreat and parasite release search back toward the caster in fixed steps, never past the cursor. */
    public static Vec3 previewStageMovement(Player player, Vec3 heading, double signedDistance) {
        int steps = signedDistance < 0 ? 8 : 7;
        Vec3 from = player.position();
        for (int i = steps; i > 0; i--) {
            Vec3 guess = from.add(heading.scale(signedDistance * i / steps));
            if (!player.level().hasChunkAt(BlockPos.containing(guess))) continue;
            var floor = player.level().clip(new ClipContext(guess.add(0, 1.4, 0), guess.add(0, -2.6, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (floor.getType() == HitResult.Type.MISS || floor.getDirection() != Direction.UP) continue;
            Vec3 point = new Vec3(guess.x, floor.getLocation().y + .02, guess.z);
            if (positionFree(player, point) && ClientTowers.clear(player, point)) return point;
        }
        return null;
    }

    public static Vec3 previewBlink(Player player, Vec3 heading, double amount, boolean crossWall) {
        Vec3 from = player.position();
        if (crossWall && MatchClient.playing()) {
            Vec3 forward = heading.multiply(1, 0, 1).normalize();
            if (forward.lengthSqr() < .0001) return null;
            return ArenaLanding.resolve(player, ClientMatchMap.from(MatchClient.state()), from,
                    from.add(forward.scale(amount)), amount, at -> ClientTowers.clear(player, at));
        }
        if (crossWall) return MotionCurve.wallBlink(amount,
                reach -> positionFree(player, from.add(heading.scale(reach))), reach -> {
                    Vec3 ground = floor(player, from.add(heading.scale(reach)));
                    return ground != null && positionFree(player, ground) ? ground : null;
                });
        for (double distance = Math.min(32, amount); distance >= 1; distance -= .5) {
            Vec3 guess = from.add(heading.scale(distance));
            if (!player.level().hasChunkAt(BlockPos.containing(guess))
                    || !sight(player, from.add(0, .9, 0), guess.add(0, .9, 0))) continue;
            Vec3 floor = floor(player, guess);
            if (floor != null && ClientTowers.clear(player, floor) && terrainFree(player, from, floor, 0)) return floor;
        }
        return null;
    }

    public static Vec3 previewImpulse(Player player, Vec3 direction, double power, float arc) {
        Vec3 from = player.position();
        double distance = MotionCurve.dashDistance(power);
        for (double scale = 1; scale >= .1; scale -= .1) {
            Vec3 candidate = from.add(direction.scale(distance * scale));
            if (pathFree(player, from, candidate, arc)) return candidate;
        }
        return null;
    }

    public static Vec3 previewDash(Player player, Vec3 direction, double distance, float arc) {
        return MatchClient.playing() ? previewBlink(player, direction, distance, true)
                : ClientArenaGeometry.previewTravel(player, direction, distance, arc);
    }

    public static Vec3 previewRear(Player player, Vec3 target, Vec3 facing) {
        return MatchClient.playing() ? ArenaLanding.behind(player, ClientMatchMap.from(MatchClient.state()),
                target, facing, end -> pathFree(player, player.position(), end, 0)) : target.subtract(facing.scale(1.5));
    }

    public static boolean canLand(Player player, Vec3 destination, float arc, boolean vault) {
        Vec3 from = player.position();
        if (destination == null || !positionFree(player, destination) || !ClientTowers.clear(player, destination)) return false;
        if (pathFree(player, from, destination, arc)) return true;
        if (!vault) return false;
        int maxRise = MatchClient.playing() ? WallFlight.MAP_RISE : WallFlight.MAX_RISE;
        int minimum = reachesOnGround(player, from, destination) ? 1 : ArenaLanding.TOWER_RISE;
        for (int rise = minimum; rise <= maxRise; rise++)
            if (WallFlight.clear(from, destination, rise + .1f, from, destination,
                    (start, end) -> terrainFree(player, start, end, 0))) return true;
        return false;
    }

    private static boolean sight(Player player, Vec3 from, Vec3 to) {
        return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }
    private static Vec3 floor(Player player, Vec3 guess) {
        var hit = player.level().clip(new ClipContext(guess.add(0, 1.1, 0), guess.add(0, -2.1, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() != HitResult.Type.MISS && hit.getDirection() == Direction.UP ? new Vec3(guess.x, hit.getLocation().y + .001, guess.z) : null;
    }
    private static boolean positionFree(Player player, Vec3 point) {
        if (!MotionCurve.finite(point)) return false;
        BlockPos feet = BlockPos.containing(point);
        var box = player.getBoundingBox().move(point.subtract(player.position()));
        for (int x = ((int)Math.floor(box.minX)) >> 4; x <= ((int)Math.floor(box.maxX)) >> 4; x++)
            for (int z = ((int)Math.floor(box.minZ)) >> 4; z <= ((int)Math.floor(box.maxZ)) >> 4; z++)
                if (!player.level().hasChunk(x, z)) return false;
        return player.level().hasChunkAt(feet) && player.level().getWorldBorder().isWithinBounds(box)
                && point.y >= player.level().getMinY() && point.y + player.getBbHeight() < player.level().getMaxY()
                && player.level().noCollision(player, box);
    }
    static boolean reachesOnGround(Player player, Vec3 from, Vec3 to) {
        return ArenaLanding.reaches(ClientTowers.clip(player, from, to), to);
    }
    private static boolean pathFree(Player player, Vec3 from, Vec3 to, float arc) {
        return reachesOnGround(player, from, to) && terrainFree(player, from, to, arc);
    }
    private static boolean terrainFree(Player player, Vec3 from, Vec3 to, float arc) {
        int samples = Math.clamp((int)Math.ceil((from.distanceTo(to) + arc * 2) / .25), 1, 256);
        for (int index = 1; index <= samples; index++) if (!positionFree(player,
                MotionCurve.sample(from, to, index / (double)samples, arc))) return false;
        return true;
    }

    public static void receive(Wire.Motion motion) {
        var client = Minecraft.getInstance(); var player = client.player;
        if (client.level == null || player == null) return;
        Vec3 from = new Vec3(motion.x(), motion.y(), motion.z()), to = new Vec3(motion.tx(), motion.ty(), motion.tz());
        long tickNanos = EngineClock.nanosPerTick(client.level);
        int maxDuration = 40 * EngineClock.scale(client.level);
        if (!MotionCurve.finite(from) || !MotionCurve.finite(to) || !Float.isFinite(motion.arc())
                || motion.duration() < 0 || motion.duration() > maxDuration || motion.arc() < 0 || motion.arc() > 16) return;
        long now = now();
        boolean start = motion.mode() == Wire.MOTION_DASH || motion.mode() == Wire.MOTION_LAUNCH
                || motion.mode() == Wire.MOTION_VAULT;
        if (motion.actor() != player.getId()) {
            if (start) {
                long age = Math.clamp(client.level.getGameTime() - motion.serverTick(), 0, motion.duration()) * tickNanos;
                REMOTE.put(motion.actor(), new Plan(motion.actor(), motion.sequence(), motion.mode(), motion.duration(), from, to,
                        motion.arc(), now - age, now + motion.duration() * tickNanos + 250_000_000L, tickNanos, false));
            } else REMOTE.remove(motion.actor());
            return;
        }
        if (motion.sequence() > 0 && motion.sequence() <= completedSequence) return;
        boolean matching = local != null && local.sequence == motion.sequence();
        if (motion.sequence() > 0 && local != null && !matching) {
            if (local.sequence > 0 && motion.sequence() < local.sequence) return;
            // A newly accepted movement may replace an old dash; an unrelated skill acknowledgement may not.
            if (!start && motion.mode() != Wire.MOTION_BLINK) return;
        }
        if (start) {
            Vec3 before = player.position();
            if (local != null && !matching) PlayerActions.rejectMobility(local.sequence);
            long began = matching && local.predicted ? local.start : now;
            local = new Plan(player.getId(), motion.sequence(), motion.mode(), Math.max(1, motion.duration()), from, to,
                    motion.arc(), began, now + motion.duration() * tickNanos + PREDICTION_TIMEOUT, tickNanos, false);
            Vec3 confirmed = local.sample(now);
            if (positionFree(player, confirmed)) { player.setPos(confirmed); smooth(before.subtract(confirmed)); }
            else { PlayerActions.rejectMobility(motion.sequence()); local = null; player.setDeltaMovement(Vec3.ZERO); }
        } else if (motion.mode() == Wire.MOTION_BLINK || motion.mode() == Wire.MOTION_ACK
                || motion.mode() == Wire.MOTION_REJECT || motion.mode() == Wire.MOTION_CANCEL) {
            if (motion.mode() == Wire.MOTION_REJECT || motion.mode() == Wire.MOTION_CANCEL) {
                SkeletonClient.clearPendingActionFacing();
            }
            // A normal non-mobility skill acknowledgement must not rewind ordinary walking.
            if (matching || motion.sequence() == 0 || motion.mode() == Wire.MOTION_BLINK) {
                if (local != null && (motion.mode() == Wire.MOTION_REJECT || motion.mode() == Wire.MOTION_CANCEL
                        || !matching)) PlayerActions.rejectMobility(local.sequence);
                Vec3 before = player.position(); local = null;
                player.setPos(to); player.setDeltaMovement(Vec3.ZERO); player.fallDistance = 0;
                smooth(before.subtract(to));
            }
            if (motion.sequence() > 0 && (matching || motion.mode() == Wire.MOTION_BLINK)) completedSequence = motion.sequence();
        }
    }

    private static void smooth(Vec3 difference) {
        correction = difference.lengthSqr() <= 16 ? difference : Vec3.ZERO;
        correctionStart = now();
    }

    public static void advance(LocalPlayer player) {
        if (local == null || local.actor != player.getId() || MatchClient.paused()) return;
        long now = now();
        if (now >= local.until) {
            Vec3 before = player.position(), fallback = local.predicted ? local.from : local.to;
            PlayerActions.rejectMobility(local.sequence);
            local = null;
            if (positionFree(player, fallback)) { player.setPos(fallback); smooth(before.subtract(fallback)); }
            player.setDeltaMovement(Vec3.ZERO);
            return;
        }
        Vec3 desired = local.sample(now);
        if (!(local.mode == Wire.MOTION_BLINK ? positionFree(player, desired)
                : local.mode == Wire.MOTION_VAULT ? WallFlight.clear(local.from, local.to, local.arc,
                player.position(), desired, (a, b) -> terrainFree(player, a, b, 0))
                : pathFree(player, player.position(), desired, 0))) {
            PlayerActions.rejectMobility(local.sequence);
            if (local.predicted) {
                Vec3 fallback = local.from;
                if (positionFree(player, fallback)) player.setPos(fallback);
            }
            local = null; player.setDeltaMovement(Vec3.ZERO); correction = Vec3.ZERO; return;
        }
        player.setPos(desired); player.setDeltaMovement(Vec3.ZERO); player.fallDistance = 0;
        player.setOnGround(!player.level().noCollision(player, player.getBoundingBox().move(0, -.02, 0)));
    }

    public static boolean driving() {
        var player = Minecraft.getInstance().player;
        return player != null && local != null && local.actor == player.getId() && now() < local.until;
    }

    public static boolean motionActive(int actor) {
        var player = Minecraft.getInstance().player;
        Plan plan = player != null && player.getId() == actor ? local : REMOTE.get(actor);
        return plan != null && now() < plan.until;
    }

    public static boolean sendRotationOnly(LocalPlayer player) {
        if (!driving()) return false;
        player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(), player.onGround(), player.horizontalCollision));
        return true;
    }

    public static void tick() {
        var client = Minecraft.getInstance();
        if (client.player == null || client.level == null || !client.player.isAlive() || client.player.isSpectator()) { clear(); return; }
        if (local != null) advance(client.player);
        long now = now(); REMOTE.values().removeIf(plan -> plan.until <= now || client.level.getEntity(plan.actor) == null);
    }

    private static boolean playable(Minecraft client) {
        return client.player != null && client.level != null && client.player.isAlive() && !client.player.isSpectator()
                && client.screen == null && client.getOverlay() == null && client.isWindowActive();
    }

    public static Vec3 visualOffset(int actor) {
        var client = Minecraft.getInstance();
        if (client.level == null || client.player == null || !client.player.isAlive() || client.player.isSpectator()
                || client.screen != null || client.getOverlay() != null || !client.isWindowActive()) return Vec3.ZERO;
        long now = now(); float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var entity = client.level.getEntity(actor);
        if (entity == null || !entity.isAlive() || entity.isInvisible() && actor != client.player.getId()) return Vec3.ZERO;
        Plan plan = actor == client.player.getId() ? local : REMOTE.get(actor);
        Vec3 offset = plan == null ? Vec3.ZERO : plan.sample(now).subtract(entity.getPosition(partial));
        if (offset.lengthSqr() > 16) offset = Vec3.ZERO;
        if (actor == client.player.getId() && now - correctionStart < CORRECTION_NANOS) {
            double remaining = 1 - Math.clamp((now - correctionStart) / (double)CORRECTION_NANOS, 0, 1);
            offset = offset.add(correction.scale(remaining * remaining));
        }
        return offset;
    }
    public static Vec3 cameraOffset() {
        var client = Minecraft.getInstance();
        return client.player == null ? Vec3.ZERO : visualOffset(client.player.getId());
    }
    static void untrack(int actor) { REMOTE.remove(actor); }
    public static void clear() {
        if (local != null) PlayerActions.rejectMobility(local.sequence);
        local = null; REMOTE.clear(); correction = Vec3.ZERO; correctionStart = 0; completedSequence = 0;
    }
}
