package dev.mobarena.fullmod.visual;

import static dev.mobarena.fullmod.visual.MatchStructureMesh.*;

import net.minecraft.world.phys.Vec3;

/** Local meshes for the two courts of the Shard Basin. No displays, particles or world edits. */
final class MatchCrystalArt {
    private static final double TURN = 2 * Math.PI;
    private static final double CORE_SCALE = 1.31;
    private record Court(boolean red, int dark, int stone, int trim, int gold, int gem, int light,
                         int shadow, int mid, int glint) {}
    private static final Court MOON = new Court(false, 0x22354E, 0x527799, 0xC8E4EF, 0xE8BE75,
            0x38CCFF, 0xDAFAFF, 0x174198, 0x227FDC, 0x82F1FF);
    private static final Court FORGE = new Court(true, 0x39212E, 0x80414C, 0xE6A36A, 0xFFD478,
            0xFF533D, 0xFFE39B, 0x871B37, 0xD52D29, 0xFF913A);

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
        prism(m, c, s, near);
        int arms = red ? 3 : 2;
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

    /** Opposing cuts keep the centre readable when the camera looks steeply down. */
    private static void prism(MatchStructureMesh m, Court c, double s, boolean near) {
        int n = c.red ? 5 : 8;
        Vec3 low = new Vec3(0, .67*s, 0);
        Vec3 tip = c.red ? new Vec3(.13*s, 2.58*s, -.1*s) : new Vec3(0, 2.58*s, 0);
        for (int i = 0; i < n; i++) {
            double a = (i + .125)*TURN/n, b = (i + 1.125)*TURN/n;
            Vec3 p = at(a, .57*s, 1.26*s, 0), q = at(b, .57*s, 1.26*s, 0);
            Vec3 r = shoulder(c, s, i), u = shoulder(c, s, (i + 1) % n);
            int side = i % 3 == 0 ? c.shadow : i % 3 == 1 ? c.mid : c.gem;
            m.quad(low, q, p, p, CRYSTAL, (i & 1) == 0 ? c.mid : c.shadow);
            m.quad(p, q, r, r, CRYSTAL, side);
            m.quad(q, u, r, r, CRYSTAL, (i & 1) == 0 ? c.gem : c.mid);
            m.quad(r, u, tip, tip, CRYSTAL, i % 3 == 0 ? c.light : (i & 1) == 0 ? c.gem : c.glint);
            if (!near) continue;
            if (c.red) {
                // A hot seam along a real facet edge, thinning towards the summit.
                Vec3 fork = q.lerp(r, .64);
                m.beam(q, fork, .028*s, RUNE, c.glint);
                m.beam(fork, r, .015*s, RUNE, c.light);
                m.beam(q, low.lerp(q, .48), .018*s, RUNE, c.glint);
            } else if ((i & 1) == 0) {
                m.beam(p, r, .017*s, RUNE, c.glint);
                m.beam(r, tip, .012*s, RUNE, c.light);
            }
        }
    }

    private static Vec3 shoulder(Court c, double s, int i) {
        if (c.red) return at((i + .34)*TURN/5, .41*s, ((i & 1) == 0 ? 1.85 : 2.19)*s, 0);
        return at((i + .125)*TURN/8, .44*s, 2.08*s, 0);
    }

    private static void jewel(MatchStructureMesh m, Vec3 p, double r, double h, double yaw, Court c) {
        m.taper(p.x, p.z, p.y, r, p.y - h, 0, 4, yaw, CRYSTAL, c.mid);
        m.taper(p.x, p.z, p.y, r, p.y + h, 0, 4, yaw, CRYSTAL, c.glint);
    }

    private static Vec3 orbitPoint(double a, double r, double s) {
        return at(a, r*s, (1.5 + .53*Math.sin(a - .6))*s, 0);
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
            jewel(m, p.add(0, 1.52, 0), .31, .57, a, c);
            if (near) {
                for (int j = -1; j <= 1; j += 2) {
                    Vec3 foot = at(a, 5.86, 1.15, j*.43);
                    m.beam(foot, at(a, 6.02, 1.86, j*(c.red ? .65 : .32)), .12, METAL, c.trim);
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
        halo(m, new Vec3(0, 2.48*s, 0), (.5 + .08*pulse)*s, c.glint, (int)(70 + 70*hp));
        int count = core ? 7 : 4;
        for (int i = 0; i < count; i++) {
            double a = i*TURN/count + (red ? -.45 : .65)*t;
            double f = (t*(red ? .78 : .45) + i*.38197) % 1;
            double size = (.035 + .018*hp)*s*Math.sin(Math.PI*f);
            if (size < .002) continue;
            Vec3 p;
            if (!red && core) p = orbitPoint(a, 1.20, s);
            else p = at(a, (.69 + .15*Math.sin(3*a))*s, (.61 + 1.81*f)*s, 0);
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
