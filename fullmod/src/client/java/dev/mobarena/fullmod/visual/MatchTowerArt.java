package dev.mobarena.fullmod.visual;

import static dev.mobarena.fullmod.visual.MatchStructureMesh.*;

import net.minecraft.world.phys.Vec3;

/** The Moon Court houses a star in a split lantern. The Forge cradles a coal in three open talons. */
final class MatchTowerArt {
    private record Stonework(int base, int face, int edge, int gilt, int gem, int shade, int light) {}
    private static final Stonework MOON = new Stonework(0x22354E, 0x527799, 0xC8E4EF, 0xE8BE75,
            0x38CCFF, 0x174198, 0xDAFAFF);
    private static final Stonework FORGE = new Stonework(0x39212E, 0x80414C, 0xE6A36A, 0xFFD478,
            0xFF533D, 0x9D2430, 0xFFE39B);
    private static final double TAU = Math.PI * 2;

    private MatchTowerArt() {}

    static void build(MatchStructureMesh m, boolean red, boolean near) {
        Stonework c = red ? FORGE : MOON;
        int n = red ? 6 : 8;
        double yaw = (red ? .75 : -.25) * Math.PI, cut = yaw - Math.PI / n;
        band(m, n, cut, .004, 1.37, .17, 1.32, DARK, c.base);
        band(m, n, cut, .17, 1.32, .34, 1.23, STONE, c.face);
        band(m, n, cut, .34, 1.23, .41, 1.22, TRIM, c.gilt);
        band(m, n, cut, .41, 1.22, .57, 1.05, METAL, c.edge);
        band(m, n, cut, .57, 1.05, .86, .85, DARK, c.face);
        band(m, n, cut, .86, .85, 2.20, .73, STONE, c.face);
        band(m, n, cut, 2.20, .73, 2.35, .97, METAL, c.gilt);
        band(m, n, cut, 2.35, .97, 2.54, 1.10, STONE, c.face);
        band(m, n, cut, 2.54, 1.10, 2.64, 1.10, TRIM, c.edge);
        band(m, n, cut, 2.64, 1.10, 2.68, .66, METAL, c.base);
        band(m, n, cut, 2.68, .66, 2.68, 0, RUNE, c.gem);
        band(m, n, cut, 2.68, .44, 2.82, .23, METAL, c.gilt);
        band(m, n, cut, 2.82, .23, 2.85, 0, CRYSTAL, c.light);
        int supports = n / 2;
        for (int i = 0; i < supports; i++) {
            double a = yaw + TAU * i / supports;
            // Vertical sigil recessed between the buttresses.
            plaque(m, a, .76, 1.57, .26, .56, METAL, c.gilt);
            plaque(m, a, .78, 1.57, .205, .48, RUNE, c.gem);
            if (near) {
                plaque(m, a, .805, 1.57, .077, .21, CRYSTAL, c.light);
                Vec3 sill = offset(a, .98, 2.38, 0);
                m.box(sill.x, sill.y, sill.z, .14, .20, .34, a, METAL, c.gilt);
                m.taper(sill.x, sill.z, 2.57, .13, 2.78, 0, 4, a, CRYSTAL, c.gem);
            }
            double support = a + Math.PI / supports;
            Vec3 foot = offset(support, 1.05, .34, 0);
            Vec3 bend = offset(support, .89, .95, 0);
            Vec3 shoulder = offset(support, .77, 2.33, 0);
            m.beam(foot, bend, .395, STONE, c.face);
            m.beam(bend, shoulder, .30, METAL, c.edge);
            if (near) {
                m.beam(bend.add(offset(support, .155, 0, 0)), shoulder.add(offset(support, .155, 0, 0)),
                        .05, CRYSTAL, c.gem);
                m.box(bend.x, bend.y - .08, bend.z, .42, .15, .42, support, TRIM, c.gilt);
            }
            talon(m, c, red, near, support);
        }
        if (near) {
            band(m, n, cut, .83, .88, .91, .88, TRIM, c.edge);
            band(m, n, cut, 2.11, .76, 2.18, .76, CRYSTAL, c.gem);
        }
        // Static inner lens survives the switch to the distant silhouette.
        lens(m, c, 3.4, .49, red ? 5 : 8, yaw);
    }

    private static void band(MatchStructureMesh m, int n, double cut, double y0, double r0,
                             double y1, double r1, int material, int color) {
        m.taper(0, 0, y0, r0, y1, r1, n, cut, material, color);
    }

    private static Vec3 offset(double a, double r, double y, double tangent) {
        return new Vec3(Math.cos(a) * r - Math.sin(a) * tangent, y,
                Math.sin(a) * r + Math.cos(a) * tangent);
    }

    private static void plaque(MatchStructureMesh m, double a, double r, double y, double w, double h,
                               int material, int color) {
        m.quad(offset(a, r, y, -w), offset(a, r - .075 * h, y + h, 0),
                offset(a, r, y, w), offset(a, r + .075 * h, y - h, 0), material, color);
    }

    private static void talon(MatchStructureMesh m, Stonework c, boolean red, boolean near, double a) {
        // Pointed, inward folded silver petals vs. splayed ember-stoking claws.
        Vec3[] lower = cut(a, .85, 2.54, .24, .29);
        Vec3[] elbow = cut(a, red ? .77 : .94, 3.05, .16, .215);
        Vec3[] shoulder = cut(a, red ? 1.04 : .90, 3.55, .13, .138);
        Vec3 tip = offset(a, red ? 1.10 : .62, red ? 3.94 : 3.92, red ? .16 : 0);
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) % 4;
            m.quad(lower[i], lower[next], elbow[next], elbow[i], STONE, c.face);
            m.quad(elbow[i], elbow[next], shoulder[next], shoulder[i], METAL, i < 2 ? c.edge : c.face);
            m.quad(shoulder[i], shoulder[next], tip, tip, METAL, i < 2 ? c.gilt : c.edge);
        }
        if (!near) return;
        m.beam(lower[2], elbow[2], .044, TRIM, c.gilt);
        m.beam(elbow[2], shoulder[2], .046, CRYSTAL, c.gem);
        m.beam(shoulder[2], tip, .024, CRYSTAL, c.light);
    }

    private static Vec3[] cut(double a, double r, double y, double depth, double width) {
        return new Vec3[]{offset(a, r - depth, y, 0), offset(a, r, y, width),
                offset(a, r + depth, y, 0), offset(a, r, y, -width)};
    }

    private static void lens(MatchStructureMesh m, Stonework c, double y, double size, int n, double yaw) {
        for (int i = 0; i < n; i++) {
            Vec3 a = offset(yaw + TAU * i / n, size, y, 0);
            Vec3 b = offset(yaw + TAU * (i + 1) / n, size, y, 0);
            Vec3 bottom = new Vec3(0, y - size * 1.06, 0), top = new Vec3(0, y + size * 1.08, 0);
            m.quad(bottom, a, b, b, CRYSTAL, i % 2 == 0 ? c.gem : c.shade);
            m.quad(a, top, top, b, CRYSTAL, i % 3 == 0 ? c.light : c.gem);
        }
    }

    static void animate(MatchStructureMesh m, boolean red, double seconds, double health, boolean aggro, double look) {
        Stonework c = red ? FORGE : MOON;
        double phase = (red ? -1 : 1) * seconds;
        double pulse = .5 + .5 * Math.cos(seconds * (aggro ? 9 : 2.6));
        double y = 3.40 + .044 * pulse;
        int glint = aggro ? 0xFFD273 : c.light;
        int alpha = (int) ((aggro ? 215 : 110) * (.72 + .28 * pulse));
        int tint = (alpha << 24) | (aggro ? 0xFF592B : c.gem);
        double r = aggro ? 1.28 : 1;
        m.quad(new Vec3(-r, y, -r), new Vec3(-r, y, r), new Vec3(r, y, r), new Vec3(r, y, -r), GLOW, tint);
        m.quad(new Vec3(0, y-r, -r), new Vec3(0, y+r, -r), new Vec3(0, y+r, r), new Vec3(0, y-r, r), GLOW, tint);
        int count = red ? 3 : 4;
        for (int i = 0; i < count; i++) {
            double a = phase * .83 + i * TAU / count;
            double h = y + .17 * Math.sin(phase + 2 * a);
            double dist = .59 + .025 * pulse;
            Vec3 front = offset(a, dist, h, 0);
            Vec3 tip = offset(a + .32, dist, h + .046, 0);
            m.quad(front, tip, tip.add(0, .06, 0), front.add(0, .06, 0), CRYSTAL, glint);
            Vec3 root = offset(a, dist, h + .03, 0);
            m.taper(root.x, root.z, root.y, .063, root.y + .13, 0, 4, a, CRYSTAL, c.gem);
            m.taper(root.x, root.z, root.y, .063, root.y - .095, 0, 4, a, METAL, c.gilt);
        }
        if (aggro) {
            // Only this tower's current victim sees the focused three-piece aperture.
            Vec3 tip = offset(look, 1.39 + pulse * .12, 3.29, 0);
            m.beam(offset(look, .47, 3.40, -.22), tip, .067, CRYSTAL, glint);
            m.beam(offset(look, .47, 3.40, .22), tip, .067, CRYSTAL, glint);
            m.beam(offset(look, .55, 3.59, 0), tip, .05, CRYSTAL, 0xFF7252);
        }
        if (health < .5) {
            double a = red ? -.78 : .78;
            int scars = health < .22 ? 3 : 1;
            for (int i = 0; i < scars; i++, a += 2.09) {
                Vec3 fissure = offset(a, .85, 1.7, .03);
                m.beam(offset(a, .79, 2.18, -.21), fissure, .042, CRYSTAL, 0xF67943);
                m.beam(fissure, offset(a, .90, 1.33, -.07), .032, CRYSTAL, 0xFFB85C);
            }
        }
    }
}
