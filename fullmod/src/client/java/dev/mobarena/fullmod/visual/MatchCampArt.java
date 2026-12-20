package dev.mobarena.fullmod.visual;

import static dev.mobarena.fullmod.visual.MatchStructureMesh.*;
import static dev.mobarena.fullmod.visual.MatchUnitRig.Joint.*;

import net.minecraft.world.phys.Vec3;

/** Neutral camp creatures. Feet at zero, nose along +Z. */
final class MatchCampArt {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final int BONE = 0xF9DBA4, INK = 0x192333;
    private final MatchUnitRig rig;
    private MatchStructureMesh mesh;
    private final double scale;

    private MatchCampArt(MatchUnitRig rig, double scale) {
        this.rig = rig;
        this.mesh = rig.body;
        this.scale = scale;
    }

    private void part(MatchUnitRig.Joint joint, int side, double x, double y, double z) {
        mesh = rig.part(joint, side, x * scale, y * scale, z * scale);
    }

    private static double size(String kind) {
        return switch (kind) {
            case "small_wolf" -> .82 / 1.28;
            case "small_raptor" -> .55;
            case "small_krug" -> .48 / .80;
            default -> 1;
        };
    }

    static double height(String kind) {
        return size(kind) * switch (kind) {
            case "blue" -> 3.06;
            case "red", "krugs", "small_krug" -> 2.15;
            case "wolves", "small_wolf" -> 1.14;
            case "raptors", "small_raptor" -> 1.02;
            case "gromp" -> 1.44;
            case "scuttle" -> .84;
            case "dragon" -> 1.85;
            case "herald" -> 1.98;
            case "baron" -> 2.65;
            default -> 0;
        };
    }

    static void build(MatchStructureMesh m, String kind) {
        build(new MatchUnitRig(m), kind);
    }

    static void build(MatchUnitRig rig, String kind) {
        var art = new MatchCampArt(rig, size(kind));
        switch (kind) {
            case "blue" -> art.tide();
            case "red" -> art.basalt();
            case "wolves", "small_wolf" -> art.wolf();
            case "raptors", "small_raptor" -> art.raptor();
            case "krugs", "small_krug" -> art.boulder();
            case "gromp" -> art.frog();
            case "scuttle" -> art.crab();
            case "dragon" -> art.drake();
            case "herald" -> art.herald();
            case "baron" -> art.deepWyrm();
        }
    }

    private void box(double x, double y, double z, double w, double h, double d, int mat, int color) {
        mesh.box(x*scale, y*scale, z*scale, w*scale, h*scale, d*scale, 0, mat, color);
    }

    private void limb(double x, double y, double z, double a, double b, double c, double w, int color) {
        mesh.beam(new Vec3(x, y, z).scale(scale), new Vec3(a, b, c).scale(scale), w*scale, STONE, color);
    }

    /** Square cut, tapering to a point. Used on crests, tusks, tail tips and pincers. */
    private void spike(double x, double y, double z, double a, double b, double c, double r, int mat, int color) {
        Vec3 base = new Vec3(x, y, z).scale(scale), tip = new Vec3(a, b, c).scale(scale);
        Vec3 axis = tip.subtract(base).normalize();
        Vec3 u = axis.cross(Math.abs(axis.y) > .98 ? EAST : UP).normalize().scale(r*scale);
        Vec3 v = axis.cross(u);
        Vec3 p = base.add(u), q = base.add(v), t = base.subtract(u), k = base.subtract(v);
        mesh.quad(p, q, t, k, mat, color);
        mesh.quad(p, q, tip, tip, mat, color);
        mesh.quad(q, t, tip, tip, mat, color);
        mesh.quad(t, k, tip, tip, mat, color);
        mesh.quad(k, p, tip, tip, mat, color);
    }

    private void tide() {
        int shell = 0x40678B, deep = 0x223854, glow = 0x62E7FF;
        box(0, .67, 0, .89, .54, .62, DARK, deep);
        box(0, 1.15, 0, 1.21, 1.04, .82, STONE, shell);
        box(0, 2.13, .1, .73, .68, .63, DARK, deep);
        box(0, 2.4, .43, .57, .105, .06, RUNE, glow);
        spike(0, 2.68, .1, 0, 3.06, .05, .30, CRYSTAL, 0x30BDFF);
        spike(0, 1.73, .43, 0, 2.12, .43, .27, CRYSTAL, glow);
        spike(0, 1.73, .43, 0, 1.29, .43, .27, CRYSTAL, 0x2185D1);
        for (int s = -1; s <= 1; s += 2) {
            part(LEG, s, .31*s, .72, .08);
            box(.31*s, 0, .08, .44, .79, .65, STONE, shell);
            box(.31*s, .49, .08, .48, .085, .69, METAL, BONE);
            part(ARM, s, .79*s, 2.02, 0);
            box(.79*s, 1.69, 0, .62, .62, .87, STONE, 0x68A2B8);
            spike(.79*s, 2.25, 0, 1.1*s, 2.91, -.21, .29, CRYSTAL, 0x38C6FC);
            limb(.80*s, 2.03, 0, .95*s, .88, .22, .38, deep);
            box(.95*s, .53, .25, .57, .65, .67, METAL, shell);
            box(.95*s, 1.15, .25, .60, .10, .71, RUNE, glow);
        }
    }

    private void basalt() {
        int stone = 0x733937, ember = 0xFF6934;
        box(0, .66, -.22, 1.34, 1.00, 1.63, DARK, 0x492C34);
        box(0, 1.51, -.10, 1.09, .29, 1.31, STONE, stone);
        for (int i = 0; i < 3; i++)
            spike(0, 1.71, .27 - .43*i, 0, 2.15 - .08*i, -.18 - .43*i, .24, CRYSTAL, ember);
        part(HEAD, 0, 0, 1.26, .46);
        var head = mesh;
        box(0, .85, .73, 1.14, .86, .78, STONE, 0xAC4935);
        box(0, .69, 1.14, .86, .51, .43, DARK, stone);
        for (int s = -1; s <= 1; s += 2) {
            part(HIND, s, .49*s, .81, -.67);
            box(.49*s, 0, -.67, .43, .88, .43, STONE, stone);
            part(LEG, s, .54*s, 1.12, .39);
            box(.54*s, 0, .39, .47, 1.26, .51, STONE, stone);
            box(.54*s, .52, .39, .49, .09, .53, RUNE, ember);
            mesh = head;
            box(.36*s, 1.31, 1.12, .25, .115, .065, RUNE, 0xFFDA50);
            limb(.45*s, 1.40, .87, .98*s, 1.66, 1.04, .25, 0xD79A67);
            spike(.94*s, 1.61, 1.03, 1.02*s, 2.07, 1.34, .19, TRIM, BONE);
            spike(.33*s, .8, 1.23, .42*s, 1.23, 1.57, .13, TRIM, BONE);
        }
    }

    private void wolf() {
        box(0, .34, -.07, .48, .42, 1.02, STONE, 0x697A91);
        box(0, .48, .34, .60, .43, .54, STONE, 0x415170);
        part(HEAD, 0, 0, .68, .39);
        var head = mesh;
        box(0, .59, .64, .53, .38, .42, STONE, 0x919BB4);
        box(0, .53, .90, .32, .22, .34, TRIM, 0xCED8DB);
        box(0, .69, 1.04, .19, .10, .08, DARK, INK);
        part(TAIL, 0, 0, .59, -.49);
        limb(0, .59, -.49, .05, .34, -.98, .21, 0x415170);
        spike(.05, .34, -.98, .26, .54, -1.28, .15, STONE, 0xBBCBD5);
        for (int s = -1; s <= 1; s += 2) {
            part(LEG, s, .17*s, .48, .32);
            box(.17*s, 0, .32, .17, .56, .21, DARK, 0x4C5C74);
            part(HIND, s, .17*s, .45, -.46);
            box(.17*s, 0, -.46, .18, .51, .24, STONE, 0x536885);
            mesh = head;
            box(.16*s, .78, .85, .09, .07, .04, RUNE, 0xFFCC59);
            spike(.16*s, .87, .55, .25*s, 1.14, .46, .14, STONE, 0x415170);
            spike(.21*s, .66, .50, .40*s, .44, .30, .135, TRIM, 0xB8C9CB);
        }
    }

    private void raptor() {
        int plum = 0x7F3345;
        box(0, .29, -.11, .61, .43, .77, STONE, plum);
        part(HEAD, 0, 0, .62, .22);
        var head = mesh;
        box(0, .48, .37, .49, .35, .44, STONE, 0xD16D36);
        spike(0, .61, .54, 0, .42, .90, .19, TRIM, 0xF5BA55);
        spike(0, .73, .39, 0, 1.02, -.08, .19, RUNE, 0xFF7052);
        for (int s = -1; s <= 1; s += 2) {
            part(LEG, s, .17*s, .32, .07);
            box(.17*s, 0, .07, .12, .38, .18, METAL, 0xEAAD5F);
            spike(.17*s, .09, .1, .24*s, .03, .39, .08, TRIM, BONE);
            mesh = head;
            box(.17*s, .66, .59, .09, .085, .03, RUNE, 0xFFDF6B);
            part(WING, s, .25*s, .55, .11);
            limb(.25*s, .55, .11, .47*s, .64, -.17, .22, 0xB0393F);
            for (int i = 0; i < 3; i++) {
                spike(.38*s, .57, -.14, (.78 - .19*i)*s, .36 + i*.12, -.39 - i*.23,
                        .155, STONE, i == 0 ? 0xE98943 : plum);
            }
        }
    }

    private void boulder() {
        int rock = 0x857364, moss = 0x9DAB59;
        box(0, .49, 0, 1.14, .96, .85, STONE, rock);
        box(0, 1.30, .07, .85, .64, .72, STONE, 0xB39F80);
        box(0, 1.89, .04, .72, .14, .62, DARK, moss);
        box(0, 1.54, .44, .72, .13, .08, DARK, 0x332B2D);
        spike(-.13, 1.97, -.02, -.3, 2.15, -.05, .16, STONE, moss);
        for (int s = -1; s <= 1; s += 2) {
            part(LEG, s, .27*s, .50, .02);
            box(.27*s, 0, .02, .44, .53, .67, DARK, 0x5B5051);
            part(ARM, s, .66*s, 1.36, 0);
            box(.66*s, 1.03, 0, .55, .60, .78, STONE, 0x917C63);
            box(.66*s, 1.58, -.05, .5, .10, .61, STONE, moss);
            limb(.70*s, 1.15, .03, .85*s, .59, .32, .35, 0x584447);
            box(.84*s, .24, .33, .52, .55, .55, STONE, 0xB7A182);
            mesh = rig.body;
            box(.18*s, 1.56, .49, .17, .075, .04, RUNE, 0xFDD572);
        }
    }

    private void frog() {
        int skin = 0x65784A, belly = 0xE9C689;
        box(0, .16, -.14, 1.22, .83, 1.27, STONE, skin);
        box(0, .21, .41, 1.04, .57, .56, TRIM, belly);
        box(0, .61, .34, 1.43, .51, .88, STONE, 0x92A55B);
        box(0, .55, .73, 1.25, .08, .11, DARK, 0x492E35);
        for (int s = -1; s <= 1; s += 2) {
            part(HIND, s, .68*s, .45, -.46);
            box(.68*s, .08, -.46, .56, .62, .81, STONE, 0x82954F);
            box(.76*s, 0, -.13, .38, .14, .81, METAL, 0xB9A765);
            part(LEG, s, .53*s, .71, .27);
            limb(.53*s, .71, .27, .7*s, .12, .56, .21, skin);
            box(.72*s, 0, .66, .39, .13, .49, TRIM, belly);
            mesh = rig.body;
            box(.46*s, 1.04, .45, .41, .40, .45, STONE, skin);
            box(.46*s, 1.13, .67, .32, .23, .07, RUNE, 0xFFBF4F);
            box(.46*s, 1.20, .71, .22, .09, .04, DARK, INK);
            box(.31*s, .96, -.34, .28, .18, .32, STONE, 0xB9BF6D);
        }
    }

    private void crab() {
        int shell = 0x358283, edge = 0x6AD1AC;
        mesh.taper(0, 0, .19, .46, .48, .67, 8, 0, DARK, 0x184557);
        mesh.taper(0, 0, .48, .67, .72, .4, 8, 0, STONE, shell);
        mesh.taper(0, 0, .72, .4, .84, 0, 8, 0, METAL, edge);
        for (int s = -1; s <= 1; s += 2) {
            for (int i = -1; i <= 1; i++) {
                part(i == 0 ? LEG : HIND, s, .40*s, .38, .24*i);
                limb(.40*s, .38, .24*i, .74*s, .45, .37*i, .105, edge);
                spike(.74*s, .45, .37*i, .91*s, 0, .45*i, .085, STONE, shell);
            }
            mesh = rig.body;
            box(.20*s, .44, .54, .15, .24, .14, DARK, INK);
            box(.20*s, .58, .61, .11, .09, .06, RUNE, 0xBEFF79);
            limb(.36*s, .31, .29, .65*s, .44, .71, .19, shell);
            spike(.67*s, .44, .68, .83*s, .55, 1.06, .19, TRIM, edge);
            spike(.61*s, .44, .67, .49*s, .51, .99, .12, TRIM, BONE);
        }
    }

    private void drake() {
        int hide = 0x297574, bone = 0xE9B35E;
        box(0, .47, -.11, 1.08, .79, 1.81, STONE, hide);
        part(HEAD, 0, 0, .72, .49);
        var head = mesh;
        limb(0, .72, .49, 0, 1.31, 1.22, .58, 0x429C89);
        box(0, 1.07, 1.38, .78, .53, .73, STONE, hide);
        box(0, .99, 1.83, .59, .33, .63, METAL, 0x629E8B);
        part(TAIL, 0, 0, .83, -.86);
        limb(0, .83, -.86, .29, .66, -1.85, .44, hide);
        spike(.29, .66, -1.85, -.21, .31, -2.73, .31, METAL, bone);
        for (int s = -1; s <= 1; s += 2) {
            part(HIND, s, .41*s, .68, -.5);
            box(.41*s, 0, -.5, .33, .73, .52, DARK, hide);
            part(LEG, s, .41*s, .64, .47);
            box(.41*s, 0, .47, .28, .70, .41, DARK, hide);
            mesh = head;
            box(.32*s, 1.31, 1.68, .17, .10, .19, RUNE, 0xFAFF72);
            spike(.26*s, 1.48, 1.25, .57*s, 1.85, .64, .17, TRIM, bone);
            spike(.25*s, 1.13, 1.89, .29*s, .82, 1.96, .07, TRIM, BONE);
            part(WING, s, .35*s, 1.02, .35);
            Vec3 root = new Vec3(.35*s, 1.02, .35), joint = new Vec3(1.43*s, 1.73, .31);
            mesh.beam(root, joint, .21, METAL, bone);
            Vec3 prev = new Vec3(.43*s, .84, -.78);
            for (int i = 0; i < 4; i++) {
                Vec3 tip = new Vec3((1.08 + i*.66)*s, .74 + .17*i, -1.85 + i*.39);
                mesh.quad(joint, prev, tip, tip, STONE, (i & 1) == 0 ? 0x87D3BE : 0x50B4AB);
                mesh.beam(joint, tip, i == 3 ? .14 : .07, TRIM, bone);
                prev = tip;
            }
            mesh.quad(root, joint, new Vec3(.43*s, .84, -.78), root, STONE, 0x55A497);
        }
    }

    /** A low, six-legged battering ram. Its dorsal amber lens stays visible in the overhead camera. */
    private void herald() {
        int shell = 0x514080, ridge = 0x997CC4, carapace = 0x2F234D, seam = 0x67EFD4;
        double back = -.27;
        mesh.taper(0, back, .28, 0, .64, .91, 10, 0, DARK, carapace);
        mesh.taper(0, back, .64, .91, 1.01, 1.10, 10, 0, METAL, shell);
        mesh.taper(0, back, 1.01, 1.10, 1.09, 1.12, 10, 0, RUNE, seam);
        mesh.taper(0, back, 1.09, 1.12, 1.53, .85, 10, 0, STONE, shell);
        mesh.taper(0, back, 1.53, .85, 1.71, .57, 10, 0, TRIM, ridge);
        mesh.taper(0, back, 1.71, .57, 1.76, .45, 10, 0, DARK, carapace);
        mesh.taper(0, back, 1.76, .45, 1.9, .28, 10, 0, CRYSTAL, 0xFF963E);
        mesh.taper(0, back, 1.9, .28, 1.95, 0, 10, 0, RUNE, 0xFFED8D);
        box(0, 1.89, back, .12, .09, .46, DARK, 0x211333);
        box(.083, 1.95, back + .09, .088, .023, .076, CRYSTAL, 0xFFFCDF);
        for (int s = -1; s <= 1; s += 2) {
            for (int i = -1; i <= 1; i++) {
                double x = (1.55 - .17 * Math.abs(i)) * s, z = back + .93*i;
                mesh = rig.body;
                spike(.84*s, 1.29, back + .43*i, x, 1.59, z - .38, .23, METAL, ridge);
                part(i == 0 ? LEG : HIND, s, .62*s, .73, back + .45*i);
                limb(.62*s, .73, back + .45*i, x, .89, z, .27, carapace);
                box(x, .72, z, .36, .35, .36, METAL, shell);
                box(x, .91, z, .37, .066, .37, RUNE, seam);
                spike(x, .85, z, x + .24*s, 0, z + .21*i, .22, TRIM, ridge);
            }
        }
        part(HEAD, 0, 0, .94, .59);
        box(0, .55, .93, 1.21, .74, .94, STONE, carapace);
        box(0, 1.10, 1.01, 1.32, .32, .81, METAL, shell);
        spike(0, 1.24, 1.14, 0, 1.67, 2.12, .36, TRIM, BONE);
        var head = mesh;
        for (int s = -1; s <= 1; s += 2) {
            mesh = head;
            box(.38*s, .96, 1.4, .31, .11, .06, RUNE, seam);
            spike(.51*s, 1.26, .96, .86*s, 1.71, 1.27, .20, METAL, ridge);
            part(ARM, s, .51*s, .69, 1.01);
            limb(.51*s, .69, 1.01, .81*s, .52, 1.52, .24, shell);
            spike(.81*s, .52, 1.52, .36*s, .76, 1.99, .21, TRIM, BONE);
        }
    }

    private void deepWyrm() {
        int hide = 0x432E64, crest = 0xA977D8, glow = 0xF66DFF;
        mesh.taper(0, -.31, 0, 1.29, .74, 1.03, 9, 0, DARK, hide);
        mesh.taper(0, -.31, .74, 1.03, 1.49, .67, 9, 0, STONE, 0x664688);
        limb(0, .93, -.30, 0, 1.85, .54, 1.2, hide);
        box(0, 1.42, .77, 1.58, .82, 1.12, STONE, 0x5C437D);
        box(0, 1.62, 1.43, 1.22, .43, .94, METAL, hide);
        part(JAW, 0, 0, 1.29, .91);
        box(0, 1.02, 1.41, 1.21, .26, .91, STONE, crest);
        mesh = rig.body;
        box(0, 1.24, 1.26, .98, .40, .32, RUNE, 0xD041A4);
        spike(0, 2.07, .72, 0, 2.65, -.37, .37, CRYSTAL, crest);
        for (int s = -1; s <= 1; s += 2) {
            spike(.57*s, 1.91, .55, 1.52*s, 2.62, -.84, .43, TRIM, crest);
            spike(.68*s, 1.66, .77, 1.88*s, 1.96, .17, .35, CRYSTAL, 0x9E4ACC);
            for (int i = 0; i < 3; i++) {
                box((.62 - i*.13)*s, 1.96 - i*.1, 1.34 + i*.19, .16, .12, .11, RUNE, glow);
                spike(.55*s, 1.69, 1.34 + i*.21, .49*s, 1.33 - .07*i, 1.42 + i*.21,
                        .12, TRIM, BONE);
                double x = (1.95 - .14*i)*s, z = -1.52 + i*1.13;
                limb(.64*s, .50, -.36, x, .35, z, .32, hide);
                spike(x, .35, z, x + .24*s, 1.15 + .28*i, z + .78, .28, METAL, crest);
                spike(x + .18*s, .88 + .24*i, z + .55, x - .27*s, 1.12 + .28*i, z + 1,
                        .12, CRYSTAL, glow);
            }
        }
    }
}
