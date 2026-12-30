package dev.mobarena.fullmod.vfx.presets;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientMotion;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** ArenaSkills.MotionPulse has no Wire.Region. Only an accepted dash following its cast
 * can draw a strip, including when the sweep finds no victim. */
public final class RosterPaths {
    private record Cast(String hero, String skill, int serial, Spec spec, double until) {}
    private static final Map<Integer, Cast> PENDING = new HashMap<>();
    private static final Map<Integer, Sweep> ACTIVE = new HashMap<>();
    private RosterPaths() {}

    record Spec(float radius, double tail) {}
    static Spec spec(JsonObject skill) {
        if (skill == null || skill.has("area") || skill.has("travel") || !skill.has("motionEffect")
                || !skill.has("effects")) return null;
        var path = ClientRoster.object(skill, "motionEffect");
        if (!"path".equals(ClientRoster.string(path, "anchor", ""))) return null;
        float radius = (float) ClientRoster.number(path, "radius", 0);
        if (!(radius > 0 && Float.isFinite(radius))) return null;
        for (var raw : skill.getAsJsonArray("effects")) {
            JsonObject e = raw.getAsJsonObject();
            if ("dash".equals(ClientRoster.string(e, "type", "")) && "self".equals(ClientRoster.string(e, "target", "self")))
                return new Spec(radius, ClientRoster.number(path, "tail", 10) / EngineClock.LEGACY_TPS);
        }
        return null;
    }

    static final class Sweep {
        final String hero, skill;
        final Spec spec;
        final int sequence;
        final Vec3 origin, direction;
        final double limit, born, expires;
        double distance, stopped = Double.NaN;
        boolean settled;

        Sweep(String hero, String skill, Spec spec, int sequence, Vec3 from, Vec3 to, double now, double duration) {
            this.hero = hero;
            this.skill = skill;
            this.spec = spec;
            this.sequence = sequence;
            origin = from;
            Vec3 horizontal = to.subtract(from).multiply(1, 0, 1);
            direction = horizontal.normalize();
            limit = horizontal.length();
            born = now;
            expires = now + duration;
        }

        void sample(Vec3 feet, double now, boolean terminal) {
            if (settled || !terminal && Double.isFinite(stopped)) return;
            double travelled = Math.clamp(feet.subtract(origin).dot(direction), 0, limit);
            // Ignore render interpolation going backwards, except for a final server correction.
            distance = terminal ? travelled : Math.max(travelled, distance);
            settled = terminal;
            // Late ACKs correct the endpoint but cannot restart the dissolve.
            if (terminal || now >= expires) stopped = Math.min(now, expires);
        }

        CombatFootprint strip() {
            return distance <= 1e-6 ? null : new CombatFootprint("line", origin, direction, spec.radius,
                    (float)distance, 360, 0);
        }
    }

    private static double now() { return MatchClient.visualNanos(System.nanoTime()) * 1e-9; }

    public static void cue(Wire.Cue cue, String hero, String skill) {
        if (cue.phase() == Wire.CUE_CANCEL) {
            var cast = PENDING.get(cue.actor());
            if (cast != null && cast.serial == cue.serial()) PENDING.remove(cue.actor());
            return;
        }
        if (cue.phase() != Wire.CUE_CAST || (cue.flags() & Wire.CUE_TERMINAL) != 0) return;
        PENDING.remove(cue.actor());
        Spec path = spec(ClientRoster.skill(hero, skill));
        if (path != null) PENDING.put(cue.actor(), new Cast(hero, skill, cue.serial(), path, now() + .12));
    }

    /** The server sends CUE_CAST immediately before it attempts movement. An intercepted
     * dash never sends a motion start, and an ordinary local prediction cannot enter here. */
    public static void motion(Wire.Motion packet) {
        int id = packet.actor();
        if (PENDING.isEmpty() && ACTIVE.isEmpty()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Vec3 end = new Vec3(packet.tx(), packet.ty(), packet.tz());
        if (!MotionCurve.finite(end)) return;
        double now = now();
        Sweep previous = ACTIVE.get(id);
        if (packet.mode() == Wire.MOTION_ACK || packet.mode() == Wire.MOTION_CANCEL || packet.mode() == Wire.MOTION_REJECT) {
            PENDING.remove(id);
            if (previous != null && previous.sequence == packet.sequence()) previous.sample(end, now, true);
            return;
        }
        Vec3 start = new Vec3(packet.x(), packet.y(), packet.z());
        if (!MotionCurve.finite(start)) return;
        if (previous != null) previous.sample(start, now, true);
        Cast cast = PENDING.remove(id);
        if (cast == null || cast.until < now || packet.duration() <= 0
                || packet.mode() != Wire.MOTION_DASH && packet.mode() != Wire.MOTION_VAULT) return;
        ACTIVE.put(id, new Sweep(cast.hero, cast.skill, cast.spec, packet.sequence(), start, end, now,
                EngineClock.ticksToSeconds(packet.duration(), level)));
    }

    public static void frame(ClientLevel level, float partial) {
        if (PENDING.isEmpty() && ACTIVE.isEmpty()) return;
        double now = now();
        PENDING.values().removeIf(cast -> cast.until < now);
        Minecraft mc = Minecraft.getInstance();
        for (var it = ACTIVE.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            int id = entry.getKey();
            Sweep s = entry.getValue();
            if (!(level.getEntity(id) instanceof LivingEntity actor) || !CombatVisibility.entity(mc, actor)
                    || !CombatVisibility.region(mc, s.origin)) { it.remove(); continue; }
            if (!Double.isFinite(s.stopped)) {
                Vec3 feet = actor.getPosition(partial).add(ClientMotion.visualOffset(id));
                s.sample(feet, now, false);
            }
            double end = Double.isFinite(s.stopped) ? s.stopped : s.expires;
            double remaining = end + Math.max(s.spec.tail, RosterVfx.timing().collapse()) - now;
            if (remaining <= 0) { it.remove(); continue; }
            CombatFootprint strip = s.strip();
            if (strip == null || !CombatVisibility.region(mc, s.origin.add(s.direction.scale(s.distance)))) continue;
            RosterVfx.field(s.hero, s.skill, id, strip, now - s.born, remaining, true, true);
        }
    }

    public static void clear() { PENDING.clear(); ACTIVE.clear(); }
    public static void endActor(int actor) { PENDING.remove(actor); ACTIVE.remove(actor); }
}
