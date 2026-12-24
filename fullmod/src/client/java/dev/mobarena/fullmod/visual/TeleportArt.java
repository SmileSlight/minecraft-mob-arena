package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.client.MatchFog;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** A compact arrival circle and a descending beam on the actual Teleport destination. */
final class TeleportArt {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int SIMPLE = 48, FULL = 128;
    private static final Palette ALLY = new Palette(0x167dff, 0x37dfff, 0xc6faff);
    private static final Palette ENEMY = new Palette(0xfb1736, 0xff503f, 0xffdfc0);
    private static JsonObject source;
    private static List<Sample> samples = List.of();
    private static double received;

    private TeleportArt() {}
    private record Palette(int glow, int edge, int core) {}
    record Sample(int id, String kind, boolean ally, Vec3 foot, int remaining, int total) {
        double progress(double age) {
            if (age >= remaining) return -1;
            return 1 - (remaining - Math.max(0, age)) / total;
        }
    }

    static void clear() {
        source = null;
        samples = List.of();
    }

    // Only live rows received by this viewer carry channel timing. Never scan landmarks or hidden entities.
    static List<Sample> read(JsonObject state) {
        int side = (int) ClientRoster.number(state, "side", -1);
        var fog = ClientRoster.object(state, "fog");
        if (side < 0 || side > 1 || !fog.has("mask") || !state.has("groundY")) return List.of();
        double ground = ClientRoster.number(state, "groundY", 0);
        var next = new ArrayList<Sample>();
        collect(next, ClientRoster.object(state, "units"), "points", false, side, ground);
        collect(next, fog, "wards", true, side, ground);
        return next;
    }

    private static void collect(List<Sample> result, JsonObject parent, String field, boolean ward,
                                int viewer, double ground) {
        var rows = parent.getAsJsonArray(field);
        if (rows == null) return;
        for (var entry : rows) {
            if (!entry.isJsonObject()) continue;
            var row = entry.getAsJsonObject();
            if (!row.has("tpRemaining")) continue;
            int id = (int) ClientRoster.number(row, "id", -1);
            int left = (int) ClientRoster.number(row, "tpRemaining", 0);
            int total = (int) ClientRoster.number(row, "tpTotal", 0);
            if (id < 0 || left <= 0 || total < left || total > 1200) continue;
            String kind = ward ? "ward" : ClientRoster.string(row, "k", "");
            int side = (int) ClientRoster.number(row, "side", -1);
            if (ward) {
                if (!row.has("ally") || ClientRoster.number(row, "hp", 0) <= 0) continue;
            } else if (side < 0 || side > 1 || ClientRoster.flag(row, "herald")
                    || !kind.equals("minion") && !kind.equals("tower")) continue;
            double x = ClientRoster.number(row, "x", Double.NaN), z = ClientRoster.number(row, "z", Double.NaN);
            if (!Double.isFinite(x + z + ground)) continue;
            result.add(new Sample(id, kind, ward ? ClientRoster.flag(row, "ally") : side == viewer,
                    new Vec3(x, ground, z), left, total));
        }
    }

    static void extract(GpuSkillFx.Geometry g, double now, float partial) {
        if (!MatchFog.active()) {
            if (source != null) clear();
            return;
        }
        if (source != MatchClient.state()) {
            source = MatchClient.state();
            samples = read(source);
            received = now;
        }
        if (samples.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        int pending = samples.size();
        for (var sample : samples) {
            pending--;
            double p = sample.progress(now - received);
            if (p < 0) continue;
            Vec3 at = sample.kind.equals("minion") ? MatchDistantUnits.minionFeet(mc, sample.id, partial) : sample.foot;
            if (at == null || at.distanceToSqr(g.eye) > 64 * 64) continue;
            if (!sample.ally && !CombatVisibility.overviewVisible(mc, at, sample.id)) continue;
            int available = g.limit - g.quads.size();
            if (available < SIMPLE) break;
            draw(g, at.add(0, .085, 0), sample.kind, sample.ally, p,
                    available >= FULL + pending * SIMPLE && at.distanceToSqr(g.eye) < 44 * 44);
        }
    }

    static void draw(GpuSkillFx.Geometry g, Vec3 at, String kind, boolean ally, double p, boolean detailed) {
        Palette hue = ally ? ALLY : ENEMY;
        boolean tower = kind.equals("tower");
        double opening = Math.min(1, p * 14);
        double focus = Math.clamp((p - .8) * 5, 0, 1);
        double radius = (tower ? 1.64 : kind.equals("ward") ? .74 : .97) * (.90 + .1 * opening);
        double height = (tower ? 11.6 : 6.5) + focus;
        double power = .72 + .17 * opening + .11 * focus;
        int segments = detailed ? 32 : 12;
        g.ring(at, UP, radius, .13, tint(hue.glow, .62 * power), segments);
        g.arcRing(at.add(0, .009, 0), UP, radius, .041, 0, Math.TAU,
                tint(hue.edge, .95 * power), segments, 4);
        if (detailed) g.arcRing(at.add(0, .016, 0), UP, radius, .022, 0, -Math.TAU * p,
                tint(hue.core, .97), Math.max(1, (int)Math.ceil(28 * p)), 4);

        // Keep the shaft visible above the tower's crown. Fade the edges and the tip to transparent.
        Vec3 across = UP.cross(g.eye.subtract(at));
        across = across.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : across.normalize();
        double width = (tower ? .68 : .43) * (.85 + .15 * opening + .36 * focus);
        Vec3 foot = at.add(0, tower ? 5.55 : .04, 0);
        Vec3 top = at.add(0, height, 0);
        beam(g, foot, top, across.scale(width), hue.glow, .52 * power);
        beam(g, foot, top, across.scale(width * .48), hue.edge, .76 * power);
        beam(g, foot, top, across.scale(width * .14), hue.core, power);

        // Descending slivers trace the target's silhouette, leaving the centre readable.
        int rays = detailed ? 14 : 7;
        for (int i = 0; i < rays; i++) {
            double phase = p * (3 + i % 3) + i * .618034;
            double t = phase - Math.floor(phase);
            double angle = i * 2.4 + p * Math.TAU;
            double size = radius * (.70 + .22 * t) * (1 - .18 * focus);
            Vec3 pos = at.add(Math.cos(angle) * size, (1 - t) * height * .65, Math.sin(angle) * size);
            g.line(pos, pos.add(0, .28 + .65 * t, 0), .021 + .012 * focus,
                    tint(i % 3 == 1 ? hue.core : hue.edge, .9 * Math.sin(t * Math.PI)));
        }
        if (detailed) for (int i = 0; i < 4; i++) {
            double a = (i + .5) * Math.PI / 2;
            Vec3 n = new Vec3(Math.cos(a), 0, Math.sin(a)), tangent = n.cross(UP).scale(.06);
            Vec3 mark = at.add(n.scale(radius + .12 + .11 * (1 - p)));
            g.surface(mark.add(n.scale(.105)), mark.add(tangent), mark.subtract(n.scale(.14)),
                    mark.subtract(tangent), tint(hue.edge, .95), 4);
        }
    }

    private static void beam(GpuSkillFx.Geometry g, Vec3 base, Vec3 top, Vec3 side, int rgb, double alpha) {
        Vec3 mid = base.lerp(top, .58);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 offset = side.scale(sign);
            g.surfaceGradient(base, base.add(offset), mid.add(offset), mid,
                    tint(rgb, alpha), rgb, rgb, tint(rgb, .86 * alpha), 4);
            g.surfaceGradient(mid, mid.add(offset), top.add(offset.scale(.65)), top,
                    tint(rgb, .86 * alpha), rgb, rgb, rgb, 4);
        }
    }

    private static int tint(int rgb, double alpha) {
        return rgb | Math.clamp((int)Math.round(alpha * 255), 0, 255) << 24;
    }
}
