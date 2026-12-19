package dev.mobarena.fullmod.visual;

import static dev.mobarena.fullmod.visual.MatchStructureMesh.*;

import dev.mobarena.fullmod.match.StructureProfile;
import net.minecraft.world.phys.Vec3;

/** A narrow keep with an overhanging crenellated crown and suspended signal crystal. */
final class MatchTowerArt {
    static final double LENS = StructureProfile.TOWER_LENS, BAR = StructureProfile.TOWER.barY();
    private record Stonework(int base, int face, int edge, int gilt, int gem, int shade, int light,
                             int velvet, int fold) {}
    private static final Stonework MOON = new Stonework(0x34435A, 0x69758C, 0xBAC6D0, 0xEAC680,
            0x23C9FF, 0x1452D7, 0xCEFFFF, 0x1A6AC0, 0x163879);
    private static final Stonework FORGE = new Stonework(0x433941, 0x786D70, 0xCCBDB0, 0xF2BE69,
            0xFF3822, 0xBF072E, 0xFFD591, 0xBF2735, 0x76152C);
    private static final double TAU = 2 * Math.PI;
    private MatchTowerArt() {}

    static void build(MatchStructureMesh m, boolean red, boolean near) {
        Stonework c = red ? FORGE : MOON;
        double facing = (red ? .75 : -.25) * Math.PI;
        // Broad low stairs leave a shadow gap under the pilasters and between the pennants.
        band(m, .004, 1.37, .19, 1.37, DARK, c.face);
        band(m, .19, 1.37, .28, 1.29, STONE, c.edge);
        band(m, .28, 1.29, .28, 1.11, STONE, c.face);
        band(m, .28, 1.11, .49, 1.03, DARK, c.face);
        band(m, .49, 1.03, .55, .99, METAL, c.gilt);
        band(m, .55, .99, .63, .68, STONE, c.edge);
        band(m, .63, .68, 3.09, .64, DARK, c.face);
        band(m, 3.09, .64, 3.23, .86, METAL, c.base);
        band(m, 3.23, .86, 3.55, 1.14, STONE, c.face);
        band(m, 3.55, 1.14, 3.63, 1.20, TRIM, c.gilt);
        band(m, 3.63, 1.20, 3.88, 1.20, DARK, c.edge);
        band(m, 3.88, 1.20, 3.97, 1.15, STONE, c.edge);
        band(m, 3.97, 1.15, 3.97, .87, METAL, c.face);
        band(m, 3.97, .87, 3.97, .77, TRIM, c.gilt);
        band(m, 3.97, .77, 3.97, 0, DARK, c.base);
        for (int i = 0; i < 4; i++) {
            double a = facing + i * TAU / 4;
            double pier = a + Math.PI / 4;
            block(m, pier, .69, .55, .38, .31, .37, STONE, c.face);
            block(m, pier, .68, .86, .265, 2.36, .29, STONE, c.face);
            block(m, pier, .81, .88, .09, 2.26, .14, METAL, c.base);
            block(m, pier, .74, 2.98, .45, .26, .43, STONE, c.edge);
            if (near) {
                block(m, pier, .73, .80, .41, .10, .41, METAL, c.gilt);
                block(m, pier, .86, 1.01, .038, 1.93, .041, METAL, c.gilt);
                for (int j = 0; j < 3; j++)
                    block(m, pier, .69, 1.26 + j * .56, .29, .048, .32, DARK, c.base);
            }
            // Central standard and two long narrow pendants, separated from the stone shaft.
            banner(m, c, near, a, .76, .36, 3.23, .90);
            banner(m, c, near, pier, 1.16, .13, 3.42, 1.20);
            battlement(m, c, near, pier, true);
            battlement(m, c, near, a, false);
        }
        // A dark stem and broad cup deliberately separate the coloured shard from the roof.
        band(m, 3.97, .54, 4.12, .45, STONE, c.face);
        band(m, 4.12, .45, 4.21, .33, METAL, c.gilt);
        band(m, 4.21, .33, 4.43, .17, DARK, c.face);
        band(m, 4.43, .17, 4.77, .16, METAL, c.base);
        band(m, 4.77, .16, 5.01, .39, STONE, c.face);
        band(m, 5.01, .39, 5.09, .41, TRIM, c.gilt);
        band(m, 5.09, .41, 5.09, 0, RUNE, c.gem);
        if (near) for (int i = 0; i < 4; i++) {
            double a = facing + TAU * i / 4;
            Vec3 foot = offset(a, .35, 5.06, 0);
            m.taper(foot.x, foot.z, 5.07, .085, 5.29, 0, 4, a, METAL, c.gilt);
            m.beam(offset(a, .17, 4.34, 0), offset(a, .17, 4.82, 0), .038, CRYSTAL, c.gem);
        }
    }

    private static void band(MatchStructureMesh m, double y0, double r0, double y1, double r1,
                             int material, int color) {
        m.taper(0, 0, y0, r0, y1, r1, 8, Math.PI / 8, material, color);
    }

    private static Vec3 offset(double a, double r, double y, double tangent) {
        return new Vec3(Math.cos(a) * r - Math.sin(a) * tangent, y,
                Math.sin(a) * r + Math.cos(a) * tangent);
    }

    private static void block(MatchStructureMesh m, double a, double r, double y, double d, double h,
                              double w, int material, int color) {
        Vec3 p = offset(a, r, y, 0);
        m.box(p.x, p.y, p.z, d, h, w, a, material, color);
    }

    private static void battlement(MatchStructureMesh m, Stonework c, boolean near, double a, boolean tall) {
        double h = tall ? .47 : .26, w = tall ? .56 : .44;
        block(m, a, .99, 3.89, .40, h, w, STONE, c.face);
        block(m, a, .99, 3.89 + h, .46, .085, w + .045, METAL, c.edge);
        block(m, a, 1.12, 3.20, .27, .55, w * .69, DARK, c.face);
        if (tall) {
            block(m, a, 1.24, 3.32, .08, .84, .15, METAL, c.base);
            if (near) {
                block(m, a, 1.28, 3.48, .045, .67, .05, METAL, c.gilt);
                block(m, a, 1.17, 3.15, .28, .12, .35, TRIM, c.gilt);
                Vec3 spire = offset(a, .99, 0, 0);
                m.taper(spire.x, spire.z, 4.445, .23, 4.63, 0, 4, a, METAL, c.gilt);
            }
        }
        if (near) {
            double r = tall ? 1.303 : 1.264;
            m.quad(offset(a, r, 3.93, -.104), offset(a, r, 4.06, 0), offset(a, r, 3.93, .104),
                    offset(a, r, 3.80, 0), CRYSTAL, c.gem);
        }
    }

    private static void banner(MatchStructureMesh m, Stonework c, boolean near, double a,
                               double r, double w, double top, double bottom) {
        Vec3 left = offset(a, r, top, -w), right = offset(a, r, top, w);
        Vec3 lo = offset(a, r + .055, bottom + w, -w), ro = offset(a, r + .055, bottom + w, w);
        Vec3 apex = offset(a, r + .108, bottom, 0), mid = offset(a, r + .046, top, 0);
        m.quad(left, mid, apex, lo, METAL, c.velvet);
        m.quad(mid, right, ro, apex, METAL, c.fold);
        m.beam(left.add(offset(a, 0, 0, -.08)), right.add(offset(a, 0, 0, .08)), .084, METAL, c.gilt);
        if (!near) return;
        // Thin hems follow the ribbon folds down to the chevron tip.
        Vec3 f = offset(a, .012, 0, 0);
        Vec3 inset = offset(a, 0, 0, .023);
        m.quad(left.add(f), lo.add(f), lo.add(f).add(inset), left.add(f).add(inset), METAL, c.gilt);
        m.quad(right.add(f), ro.add(f), ro.add(f).subtract(inset), right.add(f).subtract(inset), METAL, c.gilt);
        m.quad(lo.add(f), apex.add(f), apex.add(f).add(0, .06, 0), lo.add(f).add(0, .06, 0), METAL, c.gilt);
        m.quad(ro.add(f), apex.add(f), apex.add(f).add(0, .06, 0), ro.add(f).add(0, .06, 0), METAL, c.gilt);
        if (w > .2) {
            double y = top - .80;
            m.quad(offset(a, r+.078, y, -.21), offset(a, r+.078, y+.45, 0),
                    offset(a, r+.078, y, .21), offset(a, r+.098, y-.45, 0), RUNE, c.gilt);
        }
    }

    static void lens(MatchStructureMesh m, boolean red, boolean near) {
        Stonework c = red ? FORGE : MOON;
        m.shard(Vec3.ZERO, .355, .74, c.gem, c.shade, c.light, near);
    }

    static void animate(MatchStructureMesh m, boolean red, double seconds, double health, boolean aggro, double look) {
        Stonework c = red ? FORGE : MOON;
        double phase = (red ? -1 : 1) * seconds;
        double pulse = .5 + .5 * Math.cos(seconds * (aggro ? 9 : 2.6));
        int glint = aggro ? 0xFFD273 : c.light;
        int alpha = (int) ((aggro ? 195 : 105) * (.72 + .28 * pulse));
        int tint = (alpha << 24) | (aggro ? 0xFF592B : c.gem);
        double r = aggro ? 1.25 : .88;
        Vec3 p = new Vec3(0, LENS, 0);
        m.quad(p.add(-r, 0, -r), p.add(-r, 0, r), p.add(r, 0, r), p.add(r, 0, -r), GLOW, tint);
        m.quad(p.add(0, -r, -r), p.add(0, r, -r), p.add(0, r, r), p.add(0, -r, r), GLOW, tint);
        m.quad(p.add(-r, -r, 0), p.add(-r, r, 0), p.add(r, r, 0), p.add(r, -r, 0), GLOW, tint);
        for (int i = 0; i < 6; i++) {
            double a = phase * .83 + i * TAU / 6;
            double life = (seconds*.64 + i*.38197) % 1;
            Vec3 root = offset(a, .30 + .16 * Math.sin(life*Math.PI), LENS - .80 + 1.60 * life, 0);
            double w = .028 * Math.sin(life * Math.PI);
            m.taper(root.x, root.z, root.y, w, root.y + 2*w, 0, 4, a, CRYSTAL, glint);
            m.taper(root.x, root.z, root.y, w, root.y - 3*w, 0, 4, a, CRYSTAL, c.gem);
        }
        if (aggro) {
            Vec3 tip = offset(look, 1.05 + pulse * .12, LENS - .40, 0);
            m.beam(offset(look, .26, LENS, -.22), tip, .046, CRYSTAL, glint);
            m.beam(offset(look, .26, LENS, .22), tip, .046, CRYSTAL, glint);
            m.beam(offset(look, .32, LENS + .21, 0), tip, .035, CRYSTAL, 0xFF7252);
        }
        if (health < .5) {
            int scars = health < .22 ? 3 : 1;
            for (int i = 0; i < scars; i++) {
                double a = i * Math.PI * .5;
                Vec3 fissure = offset(a, 1.29, 3.74, .04);
                m.beam(offset(a, 1.22, 4.19, -.18), fissure, .048, CRYSTAL, 0xF67943);
                m.beam(fissure, offset(a, 1.32, 3.31, -.07), .034, CRYSTAL, 0xFFB85C);
            }
        }
    }
}
