package dev.mobarena.fullmod.visual;

import static dev.mobarena.fullmod.visual.MatchStructureMesh.*;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Deterministic decay of a broken tower. All fragments are local render geometry. */
final class MatchTowerFall {
    private static final double IMPACT = .68;
    private MatchTowerFall() {}

    record Pose(double angle, double tilt, double sink, double crush) {
        boolean visible() { return crush < 1; }
        void apply(PoseStack poses) {
            poses.translate(0, -sink, 0);
            poses.scale(1, (float)(1 - .80 * crush), 1);
            poses.mulPose(new Quaternionf().rotationAxis((float)tilt,
                    (float)Math.sin(angle), 0, (float)-Math.cos(angle)));
        }
    }

    private static double ease(double t) {
        t = Math.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static Vec3 polar(double angle, double distance, double y) {
        return new Vec3(Math.cos(angle) * distance, y, Math.sin(angle) * distance);
    }

    static Pose animate(MatchStructureMesh m, boolean red, boolean near, double age, int id) {
        int gem = red ? 0xff5937 : 0x42cffc, glow = red ? 0xffda8e : 0xb3f7ff;
        int stone = red ? 0x786D70 : 0x69758C, dark = red ? 0x433941 : 0x34435A;
        double yaw = (red ? -.25 : .75) * Math.PI + Math.sin(id * 4.11) * .67;
        double lean = Math.clamp((age - .10) / (IMPACT - .10), 0, 1);
        double tilt = 1.33 * lean * lean + .020 * Math.sin(age * 59) * (1 - lean);
        double crush = ease((age - IMPACT) / .31);
        var pose = new Pose(yaw, tilt, .21 * lean + .58 * crush, crush);

        // A flash inside the breaking lens, followed by independent spinning crystal splinters.
        if (age < .47) {
            Vec3 core = polar(yaw, Math.sin(tilt) * MatchTowerArt.LENS, MatchTowerArt.LENS * Math.cos(tilt) - pose.sink);
            double flash = Math.sin(Math.PI * age / .47);
            puff(m, core, .85 + flash * .8, glow, 210 * flash);
            for (int i = 0; i < (near ? 7 : 4); i++) {
                double a = yaw + i * 2.4;
                m.beam(core, core.add(polar(a, flash * (1 + .55 * Math.cos(i)), flash * Math.sin(i * 1.7))),
                        .045 * flash, CRYSTAL, glow);
            }
        }
        if (age > .13 && age < 1.45) {
            for (int i = 0; i < (near ? 18 : 9); i++) {
                double a = yaw + i * 2.39996, life = (age - .13) / (.92 + .33 * Math.cos(i * 1.22));
                if (life >= 1) continue;
                double length = (.29 + .14 * Math.sin(i * 1.7)) * (1 - ease((life - .65) / .35));
                double spin = a + life * 9;
                Vec3 point = polar(a, life * (2.7 + Math.cos(4 * a)),
                        .10 + (MatchTowerArt.LENS - .10) * (1 - life * life) + 2.6 * life * (1 - life));
                Vec3 tip = polar(a, Math.cos(spin) * length, Math.sin(spin) * length);
                m.beam(point.subtract(tip), point.add(tip), length * .42, CRYSTAL, i % 3 == 0 ? glow : gem);
                if (near) puff(m, point, length * 1.4, gem, 130 * (1 - life));
            }
        }

        // Broken stone settles at the foot and at the impact site. The last pieces sink away.
        double settle = age - IMPACT;
        if (settle > -.14) {
            for (int i = 0; i < (near ? 28 : 14); i++) {
                double a = yaw + i * 2.39996;
                double t = settle + .14 - .036 * (i % 6);
                if (t < 0) continue;
                double flight = Math.min(1, t / (.49 + .11 * Math.sin(3 * a)));
                double fade = ease((t - 1.04 - .04 * (i % 5)) / .5);
                if (fade >= 1) continue;
                double size = .24 + .09 * (i % 5);
                double y = 4 * flight * (1 - flight) * (.43 + .21 * (i % 4)) - fade * size;
                Vec3 center = polar(yaw, i % 3 == 0 ? .16 : 3.83, y)
                        .add(polar(a, .42 + (1.71 + .45 * Math.cos(5 * a)) * (2 * flight - flight * flight), 0));
                m.box(center.x, center.y, center.z, size * 1.24, size * .81, size,
                        a + 4 * flight, i % 7 == 1 ? TRIM : STONE, i % 7 == 1 ? 0xdcb36a : i % 2 == 0 ? dark : stone);
            }
        }
        if (settle > 0) {
            for (int i = 0; i < (near ? 15 : 8); i++) {
                double a = yaw + 2.39996 * i;
                double life = (settle - .037 * (i % 6)) / (1.5 - .07 * (i % 4));
                if (life <= 0 || life >= 1) continue;
                Vec3 point = polar(yaw, i % 3 == 0 ? .25 : 3.61, .23 + life * (1.2 + .36 * (i % 4)))
                        .add(polar(a, .4 + 2.2 * Math.sqrt(life), 0));
                double alpha = 156 * Math.sin(Math.PI * Math.pow(life, .61));
                puff(m, point, .48 + 1.38 * life, i % 2 == 0 ? 0xb6a593 : 0x796e65, alpha);
            }
        }
        return pose;
    }

    private static void puff(MatchStructureMesh m, Vec3 p, double r, int color, double alpha) {
        if (alpha < 1) return;
        int tint = ((int)alpha << 24) | color;
        m.quad(p.add(-r, 0, -r), p.add(-r, 0, r), p.add(r, 0, r), p.add(r, 0, -r), GLOW, tint);
        m.quad(p.add(-r, -r, 0), p.add(-r, r, 0), p.add(r, r, 0), p.add(r, -r, 0), GLOW, tint);
        m.quad(p.add(0, -r, -r), p.add(0, r, -r), p.add(0, r, r), p.add(0, -r, r), GLOW, tint);
    }
}
