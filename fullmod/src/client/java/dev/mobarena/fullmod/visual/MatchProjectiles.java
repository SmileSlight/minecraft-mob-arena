package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.client.MatchFog;
import dev.mobarena.fullmod.client.MobaCamera;
import dev.mobarena.fullmod.match.MatchPackets.Flight;
import dev.mobarena.fullmod.match.MatchPackets.Volley;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

/** Short, server-confirmed steps only. No target, predicted destination or independently moving entity. */
public final class MatchProjectiles {
    private static final int TOWER = 0, ARCHER = 1, CANNON = 2;
    // Material V coordinates shared with skill_surface.fsh. Tag 40 is depth-writing metal.
    private static final int METAL = 40, PLASMA = 174, SHELL = 176, FLARE = 178, SPARK = 180, WAKE = 182;
    private static final long STEP = 50_000_000L;
    private static final int MAX_SHOTS = 128;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final LinkedHashMap<Integer, Track> SHOTS = new LinkedHashMap<>();
    private static ClientLevel world;
    private static int room, round;

    private record Palette(int light, int glow, int dark, int metal) {}
    private static final Palette MOON = new Palette(0xDBFAFF, 0x37BFFF, 0x174398, 0x9FBDE6);
    private static final Palette FORGE = new Palette(0xFFF1BD, 0xFF482D, 0x951F30, 0xDB986B);

    private MatchProjectiles() {}

    public static void clear() {
        SHOTS.clear();
        world = null;
    }

    private static boolean active(Minecraft mc) {
        var state = MatchClient.state();
        if (mc.level == null || mc.player == null || !MatchFog.active()
                || !"playing".equals(ClientRoster.string(state, "phase", ""))
                || !state.has("room") || !state.has("round")) {
            clear();
            return false;
        }
        int currentRoom = state.get("room").getAsInt(), currentRound = state.get("round").getAsInt();
        if (world != mc.level || room != currentRoom || round != currentRound) {
            SHOTS.clear();
            world = mc.level;
            room = currentRoom;
            round = currentRound;
        }
        return true;
    }

    private static boolean visible(Minecraft mc, Vec3 point) {
        return MatchFog.visible(point.x, point.z) && (MobaCamera.active()
                ? CombatVisibility.overviewVisible(mc, point) : CombatVisibility.region(mc, point));
    }

    public static void receive(Minecraft mc, Volley volley) {
        if (!active(mc) || room != volley.room() || round != volley.round()) return;
        // A local hero's hit stop must not delay another unit's 20 Hz shot stream.
        long now = MatchClient.visualNanos(System.nanoTime());
        for (Flight step : volley.flights()) {
            if (step.kind() < TOWER || step.kind() > CANNON || step.side() < 0 || step.side() > 1
                    || !Double.isFinite(step.from().distanceToSqr(step.to()))
                    || !visible(mc, step.from()) || !visible(mc, step.to())) {
                SHOTS.remove(step.id());
                continue;
            }
            Track track = SHOTS.get(step.id());
            if (track == null) {
                if (SHOTS.size() >= MAX_SHOTS) SHOTS.pollFirstEntry();
                track = new Track();
                SHOTS.put(step.id(), track);
            }
            track.advance(step, now);
        }
    }

    static final class Track {
        Flight step;
        long start;
        final Vec3[] past = new Vec3[3];

        void advance(Flight next, long now) {
            // A gap in vision must never become a line back into the fog.
            if (step == null || step.hit() || now - start >= 2 * STEP
                    || step.side() != next.side() || step.kind() != next.kind()
                    || step.to().distanceToSqr(next.from()) > 1e-6) {
                java.util.Arrays.fill(past, null);
            } else if (step.from().distanceToSqr(step.to()) > 1e-6) {
                System.arraycopy(past, 0, past, 1, past.length - 1);
                past[0] = step.from();
            }
            step = next;
            start = now;
        }

        Vec3 head(long now) {
            return step.from().lerp(step.to(), Math.clamp((double)(now - start) / STEP, 0, 1));
        }

        double impact(long now) {
            if (!step.hit()) return -1;
            long contact = start + (step.from().distanceToSqr(step.to()) > 1e-6 ? STEP : 0);
            return (double)(now - contact) / (step.kind() == ARCHER ? 115_000_000 : 185_000_000);
        }

        boolean expired(long now) {
            return step.hit() ? impact(now) >= 1 : now - start >= 2 * STEP;
        }

        boolean visibleAt(long now, Predicate<Vec3> sight) {
            return !expired(now) && sight.test(step.from()) && sight.test(step.to()) && sight.test(head(now));
        }
    }

    static void extract(GpuSkillFx.Geometry g) {
        if (SHOTS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (!active(mc)) return;
        long now = MatchClient.visualNanos(System.nanoTime());
        Predicate<Vec3> sight = p -> visible(mc, p);
        var tracks = new ArrayList<Track>();
        var it = SHOTS.values().iterator();
        while (it.hasNext()) {
            Track t = it.next();
            if (!t.visibleAt(now, sight)) {
                it.remove();
                continue;
            }
            if (t.step.to().distanceToSqr(g.eye) < 96 * 96) tracks.add(t);
        }
        tracks.sort(Comparator.comparingInt((Track t) -> t.step.kind() == TOWER ? 0 : 1)
                .thenComparingDouble(t -> t.step.to().distanceToSqr(g.eye)));
        int remaining = tracks.size();
        for (Track t : tracks) {
            int available = g.limit - g.quads.size();
            if (available < 4) break;
            boolean detailed = available >= 21 * remaining-- && t.step.to().distanceToSqr(g.eye) < 54 * 54;
            draw(g, t, now, detailed, sight);
        }
    }

    static void draw(GpuSkillFx.Geometry g, Track t, long now, boolean detailed, Predicate<Vec3> sight) {
        Flight step = t.step;
        Vec3 head = t.head(now);
        Palette c = step.side() == 0 ? MOON : FORGE;
        Vec3 delta = step.to().subtract(step.from());
        boolean moving = delta.lengthSqr() > 1e-6;
        double impact = t.impact(now);
        if (impact >= 0) {
            burst(g, head, step.kind(), c, impact, step.id(), detailed);
            return;
        }
        boolean arrow = step.kind() == ARCHER, tower = step.kind() == TOWER;
        double age = (double)(now - t.start) / STEP;
        double fade = step.hit() ? 1 : Math.clamp(2 - age, 0, 1);
        if (moving) {
            trail(g, t, head, tower ? .29 : arrow ? .14 : .21,
                    tower ? 3.05 : arrow ? 2.22 : 2.6, c.glow, fade, sight);
        }
        if (arrow) {
            // The release frame has no heading yet. Show the nock flash, never a guessed aim.
            if (moving) arrow(g, head, delta.normalize(), c, fade, detailed, sight);
            else disk(g, head, .24, FLARE, c.glow, fade);
            return;
        }
        double radius = tower ? .335 : .27;
        disk(g, head, radius * 1.75, tower ? PLASMA : SHELL, c.glow, fade);
        if (!moving) {
            disk(g, head, (tower ? .96 : .51) * (.7 + .3 * Math.min(1, age)), FLARE, c.light, .78 * fade);
        } else if (tower && detailed) {
            // Two swept filaments wrap the moving core in the local flight plane.
            Vec3 dir = delta.normalize(), side = perpendicular(dir), up = dir.cross(side);
            double phase = (now % 1_000_000_000L) * (Math.PI * 4e-9) + step.id();
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 prev = head.add(dir.scale(.315));
                double last = 0;
                for (int i = 1; i <= 8 && g.quads.size() < g.limit; i++) {
                    double t1 = i / 8.0, angle = phase + t1 * 2.5;
                    Vec3 radial = side.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
                    double arc = Math.sin(Math.PI * t1);
                    Vec3 next = head.add(dir.scale(.315 - 1.31 * t1 * t1)).add(radial.scale(sign * .42 * arc));
                    streak(g, prev, next, .035, .035, color(c.light, last * fade), color(c.light, arc * fade));
                    last = arc;
                    prev = next;
                }
            }
        }
    }

    private static void trail(GpuSkillFx.Geometry g, Track t, Vec3 head, double width, double length,
                              int tint, double fade, Predicate<Vec3> sight) {
        Vec3 near = head;
        double covered = 0;
        for (int i = -1; i < t.past.length && covered < length && g.quads.size() < g.limit; i++) {
            Vec3 far = i < 0 ? t.step.from() : t.past[i];
            if (far == null) break;
            double distance = near.distanceTo(far);
            if (distance < .001) continue;
            if (distance > length - covered) {
                far = near.lerp(far, (length - covered) / distance);
                distance = length - covered;
            }
            if (!sight.test(far) || !sight.test(near.lerp(far, .5))) {
                java.util.Arrays.fill(t.past, Math.max(0, i), t.past.length, null);
                break;
            }
            // U measures distance along the entire wake. Constant-width geometry avoids a kink
            // at the diagonal of each quad; the shader tapers the continuous strand instead.
            float a = (float)(1 - covered / length), b = (float)(1 - (covered + distance) / length);
            boolean last = i + 1 == t.past.length || t.past[i + 1] == null;
            int start = color(tint, a * fade), end = color(tint, last ? 0 : b * fade);
            Vec3 span = far.subtract(near).cross(g.eye.subtract(near)).normalize().scale(width);
            g.quads.add(new GpuSkillFx.Quad(g.vertex(near.subtract(span), a, WAKE, start),
                    g.vertex(far.subtract(span), b, WAKE, end), g.vertex(far.add(span), b, WAKE + 1, end),
                    g.vertex(near.add(span), a, WAKE + 1, start)));
            covered += distance;
            near = far;
        }
    }

    private static void streak(GpuSkillFx.Geometry g, Vec3 near, Vec3 far, double startWidth, double endWidth,
                               int start, int end) {
        Vec3 span = far.subtract(near).cross(g.eye.subtract(near)).normalize();
        Vec3 left = span.scale(startWidth), right = span.scale(endWidth);
        quad(g, near.subtract(left), far.subtract(right), far.add(right), near.add(left), SPARK, start, end);
    }

    private static void arrow(GpuSkillFx.Geometry g, Vec3 tip, Vec3 direction, Palette c,
                              double fade, boolean detailed, Predicate<Vec3> sight) {
        Vec3 side = perpendicular(direction), up = direction.cross(side);
        Vec3 tail = tip.subtract(direction.scale(1.04));
        if (!sight.test(tail)) {
            disk(g, tip, .18, FLARE, c.glow, fade);
            return;
        }
        Vec3 collar = tip.subtract(direction.scale(.30));
        Vec3 wing = tip.subtract(direction.scale(.36));
        if (detailed) {
            // A beveled steel broadhead, four-sided shaft and contrasting swept fletching.
            Vec3[] rim = {side.scale(.147), up.scale(.147), side.scale(-.147), up.scale(-.147)};
            int[] shades = {c.light, c.metal, c.dark, c.glow};
            for (int i = 0; i < 4; i++) {
                Vec3 a = rim[i], b = rim[(i + 1) % 4];
                int shade = color(shades[i], fade);
                quad(g, tip, wing.add(a), wing.add(b), tip, METAL, color(c.light, fade), shade);
                a = a.normalize().scale(.041);
                b = b.normalize().scale(.041);
                quad(g, collar.add(a), tail.add(a), tail.add(b), collar.add(b),
                        METAL, shade, color(i == 0 ? c.light : c.dark, fade));
            }
            for (int i = 0; i < 3; i++) {
                double angle = i * Math.PI * 2 / 3;
                Vec3 fin = side.scale(.107 * Math.cos(angle)).add(up.scale(.107 * Math.sin(angle)));
                g.surfaceGradient(tail, tail.add(fin).subtract(direction.scale(.075)),
                        tail.add(fin).add(direction.scale(.128)), tail.add(direction.scale(.30)),
                        color(c.dark, fade), color(c.glow, fade), color(c.light, fade), color(c.metal, fade), 2);
            }
        } else {
            Vec3 edge = direction.cross(g.eye.subtract(tip)).normalize().scale(.135);
            int steel = color(c.light, fade);
            quad(g, tip, wing.add(edge), collar, wing.subtract(edge), METAL, steel, color(c.metal, fade));
            streak(g, tail, collar, .048, .048, steel, steel);
        }
        streak(g, collar.add(up.scale(.041)), tail.add(up.scale(.041)), .028, .02,
                color(c.light, fade), color(c.glow, fade));
        disk(g, collar, .22, FLARE, c.glow, .85 * fade);
    }

    private static void burst(GpuSkillFx.Geometry g, Vec3 center, int kind, Palette c,
                              double progress, int id, boolean detailed) {
        double left = 1 - progress, spread = 1 - left * left;
        double size = kind == TOWER ? 1.14 : kind == CANNON ? .87 : .47;
        disk(g, center, size * (.52 + .56 * spread), FLARE, c.glow, left);
        int sparks = detailed ? (kind == ARCHER ? 4 : 9) : 3;
        for (int i = 0; i < sparks && g.quads.size() < g.limit; i++) {
            double angle = i * Math.PI * 2 / sparks + id * .37;
            Vec3 ray = new Vec3(Math.cos(angle), (i % 3) * .54 - .32, Math.sin(angle)).normalize();
            double radius = size * (.12 + (.51 + .096 * (i % 4)) * spread);
            Vec3 end = center.add(ray.scale(radius)).add(0, -.22 * progress * progress, 0);
            streak(g, end.subtract(ray.scale(size * .44 * left)), end, .015, .032 + .025 * size * left,
                    color(c.glow, left * .22), color((i & 1) == 0 ? c.light : c.glow, left));
        }
    }

    private static Vec3 perpendicular(Vec3 axis) {
        return (Math.abs(axis.y) > .96 ? EAST : UP).cross(axis).normalize();
    }

    private static void disk(GpuSkillFx.Geometry g, Vec3 at, double radius, int material, int rgb, double opacity) {
        if (g.quads.size() >= g.limit || g.eye.distanceToSqr(at) < .001) return;
        Vec3 facing = g.eye.subtract(at).normalize(), right = perpendicular(facing).scale(radius);
        Vec3 up = facing.cross(right);
        int argb = color(rgb, opacity);
        quad(g, at.subtract(right).subtract(up), at.add(right).subtract(up),
                at.add(right).add(up), at.subtract(right).add(up), material, argb, argb);
    }

    private static void quad(GpuSkillFx.Geometry g, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                             int material, int start, int end) {
        if (g.quads.size() >= g.limit) return;
        g.quads.add(new GpuSkillFx.Quad(g.vertex(a, 0, material, start), g.vertex(b, 1, material, end),
                g.vertex(c, 1, material + 1, end), g.vertex(d, 0, material + 1, start)));
    }

    private static int color(int rgb, double opacity) {
        return Math.clamp((int)Math.round(255 * opacity), 0, 255) << 24 | rgb;
    }
}
