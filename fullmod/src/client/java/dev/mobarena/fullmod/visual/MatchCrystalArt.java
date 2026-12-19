package dev.mobarena.fullmod.visual;

import static dev.mobarena.fullmod.visual.MatchStructureMesh.*;

import net.minecraft.world.phys.Vec3;

/** Local meshes for the two courts of the Shard Basin. No displays, particles or world edits. */
final class MatchCrystalArt {
    private static final double TURN = 2 * Math.PI;
    private static final double CORE_SCALE = 1.31;
    private record Court(boolean red, int dark, int stone, int trim, int gold, int gem, int light,
                         int shadow, int mid, int glint) {}
    private static final Court MOON = new Court(false, 0x34435A, 0x69758C, 0xBAC6D0, 0xEAC680,
            0x23C9FF, 0xCEFFFF, 0x1452D7, 0x227FDC, 0x82F1FF);
    private static final Court FORGE = new Court(true, 0x433941, 0x786D70, 0xCCBDB0, 0xF2BE69,
            0xFF3822, 0xFFD591, 0xBF072E, 0xD52D29, 0xFF913A);

    // Radius, height, radial and tangential half widths. The pale horns curve back towards
    // the centre. The forge instead has thick angular jaws that split into two tusks.
    private record Section(double r, double y, double depth, double width) {}
    private static final Section[] MOON_HORN = {
            new Section(.87, .28, .23, .27), new Section(1.04, .71, .19, .21),
            new Section(1.12, 1.18, .125, .16), new Section(1.06, 1.56, .08, .12),
            new Section(.91, 1.88, .05, .07), new Section(.65, 2.15, 0, 0)
    };
    private static final Section[] JAW = {
            new Section(.90, .28, .23, .32), new Section(1.06, .77, .19, .24),
            new Section(.96, 1.28, .16, .16), new Section(1.24, 1.75, 0, 0)
    };
    private static final Section[] TUSK = {
            new Section(.98, 1.04, .14, .14), new Section(.82, 1.47, .10, .09),
            new Section(.75, 1.98, 0, 0)
    };

    private MatchCrystalArt() {}

    static void build(MatchStructureMesh m, String kind, boolean red, boolean near) {
        Court c = red ? FORGE : MOON;
        if ("fountain".equals(kind)) {
            fountain(m, c, near);
            return;
        }
        boolean core = "nexus".equals(kind);
        double s = core ? CORE_SCALE : 1;
        double facing = red ? 3 * Math.PI / 4 : -Math.PI / 4;
        int n = red ? 9 : 12;
        double start = facing + Math.PI / n;
        m.taper(0, 0, .005, 1.28*s, .21*s, 1.20*s, n, start, DARK, c.dark);
        m.taper(0, 0, .21*s, 1.20*s, .29*s, 1.16*s, n, start, TRIM, c.trim);
        m.taper(0, 0, .29*s, 1.16*s, .48*s, .84*s, n, start, STONE, c.stone);
        m.taper(0, 0, .48*s, .84*s, .48*s, 0, n, start, DARK, c.dark);
        m.taper(0, 0, .49*s, .62*s, .49*s, .45*s, n, start, RUNE, c.gem);
        if (near) {
            m.taper(0, 0, .46*s, .89*s, .52*s, .81*s, n, start, METAL, c.gold);
            m.taper(0, 0, .52*s, .81*s, .48*s, .74*s, n, start, TRIM, c.trim);
            for (int i = 0; i < n; i++) {
                double a = facing + i * TURN / n;
                Vec3 p = at(a, 1.16*s, .10*s, 0);
                m.box(p.x, p.y, p.z, .19*s, .21*s, .14*s, a, METAL, c.stone);
                if (core || (i & 1) == 0)
                    m.box(p.x, .316*s, p.z, .16*s, .018*s, .08*s, a, RUNE, c.glint);
            }
        }
        double bottom = .65*s, top = core ? 4.25 : 2.72;
        m.shard(new Vec3(0, (top + bottom) * .5, 0), core ? .90 : .55,
                (top - bottom) * .5, c.gem, c.shadow, c.light, near);
        if (core) {
            // A castellation frames the longer central crystal and is still readable from overhead.
            for (int i = 0; i < 6; i++) {
                double a = facing + i*TURN/6;
                Vec3 p = at(a, 1.25, 0, 0);
                double h = i % 2 == 0 ? 1.34 : 1.01;
                m.taper(p.x, p.z, .32, .35, h - .12, .24, 5, a, DARK, c.stone);
                m.taper(p.x, p.z, h - .12, .24, h, .27, 5, a, METAL, c.gold);
                m.taper(p.x, p.z, h, .27, h + .08, .15, 5, a, STONE, c.trim);
                m.taper(p.x, p.z, h + .08, .15, h + .08, 0, 5, a, RUNE, c.gem);
                if (near) {
                    Vec3 foot = at(a, 1.57, .33, 0);
                    m.beam(foot, at(a, 1.48, h, 0), .082, METAL, c.gold);
                    jewel(m, p.add(0, h + .23, 0), .085, .16, a, c);
                }
            }
        }
        int arms = core ? (red ? 3 : 2) : 0;
        for (int i = 0; i < arms; i++) {
            double a = facing + (i + .5) * TURN / arms;
            horn(m, c, s, a, red ? JAW : MOON_HORN, near);
            if (red) horn(m, c, s, a, TUSK, near);
            if (near) {
                Vec3 p = at(a, 1.21*s, .74*s, 0);
                jewel(m, p, .11*s, .24*s, a, c);
            }
        }
        // The capital has an extra silhouette distinguishable even at the far LOD.
        if (core) {
            if (red) {
                for (int i = 0; i < 3; i++) {
                    double a = facing + i * TURN / 3;
                    Vec3 p = at(a, .88*s, .44*s, 0);
                    m.taper(p.x, p.z, p.y, .19*s, .74*s, .13*s, 5, a, METAL, c.trim);
                    jewel(m, at(a, .88*s, 1.01*s, 0), .15*s, .38*s, a, c);
                }
            } else {
                orbit(m, s, near);
            }
        }
    }

    private static Vec3 at(double angle, double radius, double y, double across) {
        double x = Math.cos(angle), z = Math.sin(angle);
        return new Vec3(radius*x - across*z, y, radius*z + across*x);
    }

    private static Vec3[] section(Section d, double a, double s) {
        return new Vec3[]{at(a, d.r - d.depth, d.y, 0).scale(s),
                at(a, d.r, d.y, d.width).scale(s), at(a, d.r + d.depth, d.y, 0).scale(s),
                at(a, d.r, d.y, -d.width).scale(s)};
    }

    private static void horn(MatchStructureMesh m, Court c, double s, double a, Section[] profile, boolean near) {
        Vec3[] prev = section(profile[0], a, s);
        for (int i = 1; i < profile.length; i++) {
            Vec3[] next = section(profile[i], a, s);
            boolean tip = i == profile.length - 1;
            for (int j = 0; j < 4; j++) {
                int k = (j + 1) % 4;
                boolean inner = j == 0 || k == 0;
                int color = tip ? (inner ? c.gold : c.trim) : (inner ? c.trim : c.stone);
                m.quad(prev[j], prev[k], next[k], next[j], inner || tip ? METAL : STONE, color);
            }
            if (near && !tip) {
                m.beam(prev[2], next[2], .038*s, TRIM, c.gold);
                m.beam(prev[0], next[0], .026*s, RUNE, c.glint);
            }
            prev = next;
        }
    }

    private static void jewel(MatchStructureMesh m, Vec3 p, double r, double h, double yaw, Court c) {
        m.taper(p.x, p.z, p.y, r, p.y - h, 0, 4, yaw, CRYSTAL, c.mid);
        m.taper(p.x, p.z, p.y, r, p.y + h, 0, 4, yaw, CRYSTAL, c.glint);
    }

    private static Vec3 orbitPoint(double a, double r, double s) {
        return at(a, r*s, (1.71 + .61*Math.sin(a - .6))*s, 0);
    }

    private static void orbit(MatchStructureMesh m, double s, boolean near) {
        int n = near ? 32 : 16;
        for (int i = 0; i < n; i++) {
            double a = i*TURN/n, b = (i + 1)*TURN/n;
            Vec3 p = orbitPoint(a, 1.21, s), q = orbitPoint(b, 1.21, s);
            m.quad(p, q, orbitPoint(b, 1.14, s), orbitPoint(a, 1.14, s), TRIM, MOON.gold);
            m.quad(p, q, q.add(0, -.045*s, 0), p.add(0, -.045*s, 0), METAL, MOON.trim);
            if (near && i % 8 == 0) jewel(m, p, .08*s, .17*s, a, MOON);
        }
    }

    // The glass centre, the forward exit to the lanes and the rear merchant are all open.
    // The two pouring spouts sit over the white perimeter tiles, off both approach axes.
    private static void fountain(MatchStructureMesh m, Court c, boolean near) {
        int n = near ? 48 : 24;
        double forward = c.red ? 3*Math.PI/4 : -Math.PI/4;
        // Twelve engraved radial stations and four larger compass marks frame the healing basin.
        for (int i = 0; i < 12; i++) {
            double a = forward + i * TURN / 12;
            double extent = i % 3 == 0 ? .52 : .32;
            Vec3 left = at(a, 4.38, .055, -.25), right = at(a, 4.38, .055, .25);
            m.quad(left, at(a, 4.38 + extent, .055, 0), right, at(a, 4.38 - extent, .055, 0), METAL, c.gold);
            m.quad(at(a, 4.38, .067, -.16), at(a, 4.38 + extent*.74, .067, 0),
                    at(a, 4.38, .067, .16), at(a, 4.38 - extent*.74, .067, 0), RUNE, c.gem);
        }
        m.taper(0, 0, .013, 3.55, .013, 4.53, n, forward, DARK, c.dark);
        m.taper(0, 0, .026, 3.74, .026, 4.33, n, forward, WATER, c.gem);
        m.taper(0, 0, .036, 4.33, .036, 4.46, n, forward, METAL, c.gold);
        m.taper(0, 0, .036, 3.59, .036, 3.74, n, forward, TRIM, c.trim);
        if (near) {
            m.taper(0, 0, .022, 1.36, .022, 1.43, 24, forward, TRIM, c.gold);
            for (int i = 0; i < 8; i++) {
                double a = forward + i*TURN/8;
                double r = (i & 1) == 0 ? 3.32 : 2.34;
                Vec3 p = at(a, 1.42, .035, .19), q = at(a, 1.42, .035, -.19);
                Vec3 outer = at(a, r, .035, 0), inner = at(a, .62, .035, 0);
                m.quad(inner, p, outer, outer, TRIM, c.trim);
                m.quad(inner, q, outer, outer, RUNE, c.glint);
            }
        }
        for (int i = -1; i <= 1; i += 2) {
            double a = forward + i*TURN*.30;
            Vec3 p = at(a, 5.9, 0, 0);
            int sides = c.red ? 5 : 8;
            m.taper(p.x, p.z, .005, .75, .3, .65, sides, a, DARK, c.dark);
            m.taper(p.x, p.z, .3, .65, .39, .61, sides, a, TRIM, c.trim);
            m.taper(p.x, p.z, .39, .61, 1.02, .39, sides, a, STONE, c.stone);
            m.taper(p.x, p.z, 1.02, .39, 1.16, .58, sides, a, METAL, c.gold);
            m.taper(p.x, p.z, 1.16, .58, 1.16, 0, sides, a, DARK, c.dark);
            // Forked bronze spouts support a glowing stone above the water, outside the exit lanes.
            m.taper(p.x, p.z, 1.16, .46, 1.26, .35, sides, a, METAL, c.trim);
            m.taper(p.x, p.z, 1.26, .35, 1.26, 0, sides, a, RUNE, c.gem);
            m.shard(p.add(0, 2.20, 0), .39, .80, c.gem, c.shadow, c.light, near);
            for (int j = -1; j <= 1; j += 2) {
                Vec3 foot = at(a, 5.94, .85, j*.34);
                Vec3 shoulder = at(a, 6.06, 1.69, j*.59);
                Vec3 end = at(a, 6.10, 2.28, j*.58);
                m.beam(foot, shoulder, .22, STONE, c.stone);
                m.beam(shoulder, end, .16, METAL, c.trim);
                m.taper(end.x, end.z, end.y, .14, end.y + .42, 0, 4, a, METAL, c.gold);
                if (near) {
                    m.beam(foot.add(at(a, -.12, 0, 0)), shoulder.add(at(a, -.12, 0, 0)), .042, METAL, c.gold);
                    m.beam(shoulder.add(at(a, -.09, 0, 0)), end.add(at(a, -.09, 0, 0)), .032, CRYSTAL, c.glint);
                }
            }
            int steps = near ? 10 : 4;
            Vec3 prev = stream(a, 0), w = at(a, 0, 0, .14);
            for (int j = 1; j <= steps; j++) {
                Vec3 next = stream(a, (double)j/steps);
                m.quad(prev.add(w), prev.subtract(w), next.subtract(w), next.add(w), WATER, c.glint);
                m.quad(prev.add(w), next.add(w), next.add(0, -.12, 0), prev.add(0, -.12, 0), WATER, c.mid);
                m.quad(prev.subtract(w), next.subtract(w), next.add(0, -.12, 0), prev.add(0, -.12, 0), WATER, c.gem);
                prev = next;
            }
        }
    }

    private static Vec3 stream(double a, double f) {
        return at(a, 5.62 - 1.58*f, 1.26 + .52*f - 1.74*f*f, 0);
    }

    static void animate(MatchStructureMesh m, String kind, boolean red, double t, double hp) {
        Court c = red ? FORGE : MOON;
        if ("fountain".equals(kind)) {
            double forward = red ? 3*Math.PI/4 : -Math.PI/4;
            for (int i = -1; i <= 1; i += 2) {
                double a = forward + i*TURN*.30;
                Vec3 p = stream(a, 1);
                double f = (t*1.6 + .25*i + 1) % 1;
                m.taper(p.x, p.z, .06, .09 + .25*f, .06, .05 + .27*f, 10, a, RUNE, c.light);
                halo(m, p, .6, c.gem, 125);
                halo(m, at(a, 5.90, 2.23, 0), .92, c.gem, (int)(86 + 29*Math.cos(t*2.4)));
                for (int j = 0; j < 3; j++) {
                    double u = (f + j/3.0) % 1;
                    Vec3 d = stream(a, u).add(at(a, 0, .075, .10*(j - 1)));
                    jewel(m, d, .04, .06, a, c);
                }
            }
            return;
        }
        boolean core = "nexus".equals(kind);
        double s = core ? CORE_SCALE : 1;
        double pulse = .5 + .5*Math.sin(t*2.5);
        halo(m, new Vec3(0, .58*s, 0), .90*s, c.gem, (int)(95 + 75*pulse));
        halo(m, new Vec3(0, core ? 3.92 : 2.52, 0), (.5 + .08*pulse)*s, c.glint, (int)(70 + 70*hp));
        int count = core ? 7 : 4;
        for (int i = 0; i < count; i++) {
            double a = i*TURN/count + (red ? -.45 : .65)*t;
            double f = (t*(red ? .78 : .45) + i*.38197) % 1;
            double size = (.035 + .018*hp)*s*Math.sin(Math.PI*f);
            if (size < .002) continue;
            Vec3 p;
            if (!red && core) p = orbitPoint(a, 1.20, s);
            else p = at(a, (.69 + .15*Math.sin(3*a))*s, (.61 + (core ? 2.43 : 1.81)*f)*s, 0);
            jewel(m, p, size, size*(red ? 2.8 : 1.8), a, c);
            halo(m, p, 4*size, c.glint, 145);
        }
    }

    private static void halo(MatchStructureMesh m, Vec3 p, double r, int color, int alpha) {
        int tint = color | (alpha << 24);
        m.quad(p.add(-r, 0, -r), p.add(r, 0, -r), p.add(r, 0, r), p.add(-r, 0, r), GLOW, tint);
        m.quad(p.add(0, -r, -r), p.add(0, -r, r), p.add(0, r, r), p.add(0, r, -r), GLOW, tint);
    }
}
