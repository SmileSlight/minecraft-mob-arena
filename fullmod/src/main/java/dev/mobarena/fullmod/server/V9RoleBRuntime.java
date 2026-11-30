package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Bounded role-B timelines and direction math; the owning ArenaSkills applies all world effects. */
public final class V9RoleBRuntime {
    public static final String SLIME_BASIC = "slime_bank_shot_knockback_v9";
    private V9RoleBRuntime() {}

    public record Fragment(int stage, Vec3 center, double radius, double multiplier, long landingTick) {}

    /** Five real child impacts share one accepted cast, but keep independent per-circle contacts. */
    public static final class SplitTimeline {
        private final Vec3 center;
        private final JsonObject rule;
        private final double angle;
        private final long landed;
        private final int count;
        private final Map<UUID, Integer> hitStages = new HashMap<>();
        private int emitted;

        public SplitTimeline(Vec3 center, Vec3 direction, JsonObject rule, long landed) {
            this.center = center; this.rule = rule.deepCopy(); this.landed = landed;
            this.count = Math.clamp(integer(rule, "count", 5), 1, 5);
            Vec3 heading = horizontal(direction, new Vec3(0, 0, 1));
            this.angle = Math.atan2(heading.z, heading.x);
        }
        public List<Fragment> poll(long now) {
            List<Fragment> due = new ArrayList<>(5);
            List<Fragment> plans = flightPlans();
            while (emitted < plans.size() && now >= plans.get(emitted).landingTick()) due.add(plans.get(emitted++));
            return List.copyOf(due);
        }
        /** Fixed at the main landing: peers may draw these trajectories, but only the server commits their impacts. */
        public List<Fragment> flightPlans() {
            List<Fragment> plans = new ArrayList<>(5);
            int first = EngineClock.legacyTicksToEngine(Math.clamp(integer(rule, "firstDelayTicks", 5), 1, 40));
            int interval = EngineClock.legacyTicksToEngine(Math.clamp(integer(rule, "intervalTicks", 2), 1, 20));
            double spread = Math.clamp(num(rule, "spreadRadius", 2.4), .1, 8);
            for (int i = 0; i < count; i++) {
                double heading = angle + i * Math.PI * 2 / count;
                Vec3 point = center.add(Math.cos(heading) * spread, 0, Math.sin(heading) * spread);
                plans.add(new Fragment(i + 1, point, Math.clamp(num(rule, "fragmentRadius", 1.7), .1, 8),
                        Math.clamp(num(rule, "fragmentMultiplier", .5), 0, 4), landed + first + (long)i * interval));
            }
            return List.copyOf(plans);
        }
        /** Call only after a real damaging effect succeeds. Repeated effects in one circle do not count twice. */
        public boolean damageSucceeded(int stage, UUID target) {
            if (target == null || stage < 0 || stage > count) return false;
            int prior = hitStages.getOrDefault(target, 0), bit = 1 << stage;
            if ((prior & bit) != 0 || prior == 0 && hitStages.size() >= 64) return false;
            int next = prior | bit;
            hitStages.put(target, next);
            return Integer.bitCount(prior) == 1 && Integer.bitCount(next) == 2;
        }
        public boolean expired(long now) { return now > landed + EngineClock.legacyTicksToEngine(80); }
        public boolean allEmitted() { return emitted >= count; }
    }

    /** Inputs update a pending point. Left/right click or R recast immediately launches hops 2 & 3. */
    public static final class JumpChain {
        private static final int RECAST_WINDOW_TICKS = 60; // 3.0s window to click target for next leap
        private final int count, pause;
        private Vec3 next;
        private int completed;
        private boolean inFlight;
        private long readyAt, expiresAt;

        public JumpChain(Vec3 initial, JsonObject rule, long now) {
            next = initial; count = Math.clamp(integer(rule, "count", 3), 1, 3);
            pause = EngineClock.legacyTicksToEngine(Math.clamp(integer(rule, "landingPauseTicks", 4), 1, 20));
            readyAt = now;
            expiresAt = now + EngineClock.legacyTicksToEngine(RECAST_WINDOW_TICKS);
        }
        public boolean retarget(Vec3 point) {
            if (completed >= count || !finite(point)) return false;
            next = point; return true;
        }
        /** Launch immediately on click/recast once landed (hop 2 & hop 3). */
        public Vec3 launchClick(Vec3 point, long now) {
            if (inFlight || completed >= count || !finite(point)) return null;
            next = null;
            inFlight = true;
            return point;
        }
        public Vec3 poll(Vec3 current, long now) {
            if (inFlight || completed >= count || now < readyAt) return null;
            // Hop 1 launches immediately on cast; hops 2 & 3 wait for explicit player click/recast!
            if (completed == 0) {
                Vec3 destination = next == null ? current : next;
                next = null; inFlight = true;
                return destination;
            }
            if (next != null) {
                Vec3 destination = next;
                next = null; inFlight = true;
                return destination;
            }
            return null;
        }
        public void landed(long now) {
            if (!inFlight || completed >= count) return;
            inFlight = false; completed++; readyAt = now + pause; expiresAt = now + EngineClock.legacyTicksToEngine(RECAST_WINDOW_TICKS);
        }
        public boolean expired(long now) { return !inFlight && completed > 0 && now > expiresAt; }
        public boolean waitingForClick() { return !inFlight && completed > 0 && completed < count; }
        public int stage() { return completed; }
        public boolean done() { return completed >= count; }
    }

    /** An actual pre-contact movement vector wins over look; stationary units use their current facing. */
    public static Vec3 movementDirection(Vec3 movement, Vec3 facing) { return horizontal(movement, facing); }
    public static Vec3 retreatDirection(Vec3 target, Vec3 self) {
        if (!finite(target) || !finite(self)) return Vec3.ZERO;
        Vec3 away = self.subtract(target).multiply(1, 0, 1);
        return away.horizontalDistanceSqr() < 1.0e-8 ? Vec3.ZERO : away.normalize();
    }

    /** Native walking on ordinary ground is 2.1585 blocks/tick per movement-speed attribute unit. */
    public static int approachTicks(double distance, double moveSpeedAttribute, double multiplier) {
        if (!Double.isFinite(distance) || distance <= 0) return 1;
        double speed = Math.max(.01, Double.isFinite(moveSpeedAttribute) ? moveSpeedAttribute : .1)
                * 2.1585 * Math.clamp(multiplier, .1, 4);
        // Callers split paths longer than one native 40-tick motion plan; never accelerate to fit the cap.
        return Math.clamp((int)Math.ceil(distance / speed), 1, 1200);
    }
    private static Vec3 horizontal(Vec3 movement, Vec3 facing) {
        Vec3 delta = finite(movement) ? movement.multiply(1, 0, 1) : Vec3.ZERO;
        if (delta.horizontalDistanceSqr() < .0001)
            delta = finite(facing) ? facing.multiply(1, 0, 1) : Vec3.ZERO;
        return delta.horizontalDistanceSqr() < 1.0e-8 ? new Vec3(0, 0, 1) : delta.normalize();
    }
    private static boolean finite(Vec3 point) {
        return point != null && Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);
    }
}
