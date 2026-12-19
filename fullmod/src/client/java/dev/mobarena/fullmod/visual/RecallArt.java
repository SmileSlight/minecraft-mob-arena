package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.ClientMatchMap;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.client.RecallVisuals;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** A dial around the feet, rising crystal facets, then a separate splash at the fountain.
 * All particles are projected from the snapshot age so cancellation leaves no stray emitters. */
final class RecallArt {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final double TURN = Math.PI * 2;
    private static final int SEA = 0x127ec2, ICE = 0x47defa, LIGHT = 0xd0f9ff, GOLD = 0xffda88;

    private RecallArt() {}

    static void extract(GpuSkillFx.Geometry g, float partial) {
        var visible = RecallVisuals.visible();
        if (visible.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        double age = RecallVisuals.age();
        int pending = visible.size();
        for (var sample : visible) {
            pending--;
            if (g.limit - g.quads.size() < 46) break;
            float channel = sample.channelProgress(age), arrival = sample.arrivalProgress(age);
            if (channel < 0 && arrival < 0) continue;
            var actor = mc.level.getEntity(sample.id());
            Vec3 at;
            if (actor != null) {
                if (!(actor instanceof Player player) || !sample.uuid().equals(player.getStringUUID())
                        || !CombatVisibility.entity(mc, player)) continue;
                at = player.getPosition(partial);
            } else {
                var point = MatchDistantUnits.heroPoint(mc, sample.id());
                if (point == null || !sample.uuid().equals(point.uuid())) continue;
                at = point.feet();
            }
            if (arrival >= 0) {
                at = ClientMatchMap.from(MatchClient.state()).fountain(sample.side());
                if (!CombatVisibility.overviewVisible(mc, at, sample.id())) continue;
            }
            double distance = at.distanceToSqr(g.eye);
            if (distance > 64 * 64) continue;
            boolean detailed = distance < 40 * 40 && g.limit - g.quads.size() >= 176 + 46 * pending;
            draw(g, at.add(0, .073, 0), channel, arrival, detailed, distance < 6);
        }
    }

    static void draw(GpuSkillFx.Geometry g, Vec3 at, float channel, float arrival, boolean detailed, boolean close) {
        boolean landed = arrival >= 0;
        double p = landed ? 1 : channel;
        double lift = ease((p - .78) / .22);
        double open = ease(p * 12);
        double alpha = landed ? 1 - ease(arrival) : .25 + .75 * open;
        double radius = landed ? .52 + 1.40 * (1 - Math.pow(1 - arrival, 3)) : .46 + .92 * open - .36 * lift;
        double height = landed ? 4.5 * alpha : open * (1.05 + 2.25 * p + 2.8 * lift);
        int count = detailed ? 32 : 12;

        // Fixed north origin. The gold tip moves exactly one revolution in the eight-second channel.
        g.ring(at, UP, radius, .085, color(SEA, .66 * alpha), count);
        g.arcRing(at.add(0, .004, 0), UP, radius, .034 + .02 * lift, 0, -TURN * p,
                color(landed ? LIGHT : ICE, .88 * alpha), Math.max(1, (int)Math.ceil(count * p)), 2);
        if (detailed) {
            for (int i = 0; i < 4; i++) {
                double angle = TURN * (i * .25 + p * .42);
                g.arcRing(at, UP, radius * .78, .018, angle, TURN * .18, color(ICE, alpha * .68), 7, 4);
                Vec3 mark = radial(at, radius * .78, angle + TURN * .215);
                Vec3 axis = mark.subtract(at).normalize(), tangent = axis.cross(UP);
                g.surface(mark.add(axis.scale(.16)), mark.add(tangent.scale(.066)),
                        mark.subtract(axis.scale(.15)), mark.subtract(tangent.scale(.066)),
                        color(GOLD, alpha * .85), 1);
            }
        }

        // Hollow, feathered cylinder. Keep the camera inside it unobstructed in first person.
        int sides = detailed ? 20 : 8;
        if (!close) for (int i = 0; i < sides; i++) {
            double a = TURN * i / sides, b = TURN * (i + 1) / sides;
            int base = color(ICE, alpha * (.13 + .12 * lift));
            Vec3 lowA = radial(at, radius * .94, a), lowB = radial(at, radius * .94, b);
            g.surfaceGradient(lowA, lowB, lowB.add(0, height, 0), lowA.add(0, height, 0),
                    base, base, SEA, SEA, 4);
        }
        int motes = detailed ? 20 : 6;
        for (int i = 0; i < motes; i++) {
            double turn = (landed ? arrival : p * 4 + lift) + i * .61803;
            double t = turn - Math.floor(turn);
            double angle = i * 2.4 + turn * 1.33;
            double y = close ? .72 * t : (landed ? 1 - t : t) * height;
            Vec3 start = radial(at, radius * (.78 + .065 * (i % 5)), angle).add(0, y, 0);
            double strength = alpha * Math.sin(Math.PI * t);
            g.line(start, start.add(0, close ? .10 : .13 + .27 * t + .36 * lift, 0),
                    .023 + .011 * (i % 3), color(i % 4 == 0 ? GOLD : LIGHT, strength));
        }
        if (!landed) {
            Vec3 tip = radial(at, radius, TURN * p).add(0, .065, 0);
            crystal(g, tip, .105, .20, alpha, GOLD);
            if (detailed && !close) for (int i = 0; i < 4; i++) {
                double a = TURN * (.25 * i + p * .78);
                double y = open * (.33 + .17 * Math.sin(3 * a) + .56 * p) + lift * 2.65;
                Vec3 center = radial(at, radius * .91, a).add(0, y, 0);
                crystal(g, center, .094, .24 + .10 * lift, alpha, ICE);
            }
        }
    }

    private static Vec3 radial(Vec3 at, double radius, double angle) {
        return at.add(Math.sin(angle) * radius, 0, -Math.cos(angle) * radius);
    }

    private static void crystal(GpuSkillFx.Geometry g, Vec3 center, double width, double height, double alpha, int tint) {
        Vec3 top = center.add(0, height, 0), bottom = center.add(0, -height, 0);
        for (int i = 0; i < 4; i++) {
            Vec3 a = radial(center, width, i * TURN / 4), b = radial(center, width, (i + 1) * TURN / 4);
            int face = color(tint, alpha * (.58 + .12 * i));
            int tip = color(LIGHT, alpha);
            g.surfaceGradient(top, a, b, top, tip, face, face, tip, 4);
            g.surfaceGradient(bottom, a, b, bottom, color(SEA, alpha), face, face, color(SEA, alpha), 1);
        }
    }

    private static double ease(double t) {
        t = Math.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static int color(int rgb, double alpha) {
        return rgb | Math.clamp((int)Math.round(255 * alpha), 0, 255) << 24;
    }
}
