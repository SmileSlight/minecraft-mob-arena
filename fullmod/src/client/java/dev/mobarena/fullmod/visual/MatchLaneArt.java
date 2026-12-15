package dev.mobarena.fullmod.visual;

import static dev.mobarena.fullmod.visual.MatchStructureMesh.*;
import static dev.mobarena.fullmod.visual.MatchUnitRig.Joint.*;

import net.minecraft.world.phys.Vec3;

/** Lane infantry. Local +Z is forward and the highest point is the tip of the crest. */
final class MatchLaneArt {
    private record Colors(int iron, int coat, int shade, int trim, int bright, int eye) {}
    private static final Colors MOON = new Colors(0x20364F, 0x34A7FF, 0x174198, 0xE8BE75, 0xC8E4EF, 0xDAFAFF);
    private static final Colors FORGE = new Colors(0x39212E, 0xED4337, 0x96202E, 0xFFD478, 0xE6A36A, 0xFFE39B);
    private final MatchUnitRig rig;
    private MatchStructureMesh m, mainHand, offHand;
    private final Colors c;
    private final double h;

    private MatchLaneArt(MatchUnitRig rig, boolean red, double height) {
        this.rig = rig;
        m = rig.body;
        c = red ? FORGE : MOON;
        h = height;
    }

    // Match the scaled husk, skeleton, pillager and large husk when the actual entity starts tracking.
    static double height(String kind) {
        return switch (kind) {
            case "back" -> 1.21;
            case "cannon" -> 1.72;
            case "super" -> 2.20;
            default -> 1.33;
        };
    }

    static void build(MatchStructureMesh m, String kind, boolean red) {
        build(new MatchUnitRig(m), kind, red);
    }

    static void build(MatchUnitRig rig, String kind, boolean red) {
        var art = new MatchLaneArt(rig, red, height(kind));
        art.uniform(kind.equals("cannon") || kind.equals("super"), kind.equals("back"));
        switch (kind) {
            case "back" -> art.archer();
            case "cannon" -> art.siege();
            case "super" -> art.guardian();
            default -> art.vanguard();
        }
    }

    private Vec3 at(double x, double y, double z) {
        return new Vec3(x * h, y * h, z * h);
    }

    private void block(double x, double y, double z, double w, double height, double d, int material, int color) {
        m.box(x * h, y * h, z * h, w * h, height * h, d * h, 0, material, color);
    }

    private void badge(double x, double y, double z, double w, double r, int material, int color) {
        m.quad(at(x - w, y, z), at(x, y - r, z), at(x + w, y, z), at(x, y + r, z), material, color);
    }

    private void uniform(boolean heavy, boolean hood) {
        double width = heavy ? .34 : hood ? .245 : .285;
        for (int s = -1; s <= 1; s += 2) {
            m = rig.part(LEG, s, s * .079 * h, .308 * h, 0);
            block(s * .079, 0, s * .043, .126, .335, .148, DARK, c.iron);
            block(s * .079, 0, .039 + s * .043, .133, .078, .201, METAL, c.shade);
            m = rig.part(ARM, s, s * width * .64 * h, .58 * h, .02 * h);
            if (s < 0) mainHand = m;
            else offHand = m;
            block(s * width * .64, .41, .048, heavy ? .126 : .096, .215, .137, METAL, c.shade);
            if (heavy) block(s * .208, .563, 0, .163, .132, .232, TRIM, c.bright);
        }
        m = rig.body;
        block(0, .285, 0, width, .37, .216, METAL, c.coat);
        // Split mantle visible from above and behind, including when waves run away from the camera.
        for (int s = -1; s <= 1; s += 2) {
            m.quad(at(0, .64, -.113), at(s * .136, .64, -.113),
                    at(s * .176, .205, -.191), at(0, .283, -.191), METAL, s < 0 ? c.shade : c.coat);
        }
        badge(0, .521, .11, .077, .106, TRIM, c.trim);
        badge(0, .521, .112, .041, .063, CRYSTAL, c.eye);
        block(0, .648, .016, .303, .242, .281, METAL, heavy ? c.bright : c.coat);
        block(0, .711, .159, .232, .08, .017, DARK, c.iron);
        for (int s = -1; s <= 1; s += 2)
            badge(s * .057, .755, .169, .037, .022, CRYSTAL, c.eye);
        if (hood) {
            m.taper(0, .016 * h, .881 * h, .226 * h, .98 * h, .032 * h, 4, Math.PI / 4, METAL, c.shade);
            block(0, .976, .016, .055, .024, .055, TRIM, c.trim);
            m.beam(at(0, .895, .155), at(0, .985, .016), .016 * h, TRIM, c.trim);
        } else {
            block(0, .885, -.021, heavy ? .115 : .072, .115, .234, TRIM, heavy ? c.coat : c.trim);
        }
    }

    /** Kite shield and a short bright blade. */
    private void vanguard() {
        m = offHand;
        block(.187, .304, .166, .255, .343, .069, TRIM, c.trim);
        badge(.187, .478, .202, .126, .196, METAL, c.shade);
        badge(.187, .478, .204, .058, .103, RUNE, c.eye);
        m = mainHand;
        m.beam(at(-.19, .429, .098), at(-.298, .765, .356), .067 * h, METAL, c.bright);
        block(-.208, .502, .149, .182, .045, .065, TRIM, c.trim);
    }

    /** The recurved silhouette stays readable in the thin side view. */
    private void archer() {
        m = offHand;
        Vec3 hand = at(.202, .485, .273);
        m.beam(at(.158, .493, .066), hand, .069 * h, METAL, c.shade);
        Vec3 upper = at(.245, .853, .138), lower = at(.16, .135, .138);
        m.beam(lower, hand, .047 * h, TRIM, c.trim);
        m.beam(hand, upper, .047 * h, TRIM, c.trim);
        // The tips are stationary relative to the bow. Each half of the string uses
        // its tip as a pivot so that its centre can be drawn towards the archer.
        for (int s = -1; s <= 1; s += 2) {
            Vec3 tip = s > 0 ? upper : lower;
            m = rig.part(STRING, s, tip.x, tip.y, tip.z);
            m.beam(tip, at(.202, .494, .131), .012 * h, CRYSTAL, c.eye);
        }
        m = rig.body;
        m.beam(at(-.075, .385, -.163), at(-.199, .789, -.163), .092 * h, DARK, c.iron);
    }

    /** Broad horizontal limbs distinguish the siege bolt from the vertical archers. */
    private void siege() {
        m = rig.part(SIEGE, 0, 0, .48 * h, .115 * h);
        block(0, .426, .247, .139, .121, .484, DARK, c.iron);
        block(0, .537, .269, .053, .038, .487, CRYSTAL, c.eye);
        block(0, .409, .445, .187, .164, .078, TRIM, c.trim);
        for (int s = -1; s <= 1; s += 2) {
            m.beam(at(0, .495, .38), at(s * .32, .495, .194), .066 * h, METAL, c.bright);
            m.quad(at(s * .32, .51, .194), at(0, .54, .132),
                    at(0, .549, .132), at(s * .32, .519, .194), CRYSTAL, c.eye);
        }
    }

    /** Massive gauntlet and a split, gem-set axe head. */
    private void guardian() {
        m = offHand;
        block(.22, .317, .118, .173, .201, .197, METAL, c.bright);
        badge(.22, .416, .22, .074, .09, RUNE, c.coat);
        m = mainHand;
        m.beam(at(-.198, .212, .107), at(-.327, .89, .212), .052 * h, TRIM, c.trim);
        for (int s = -1; s <= 1; s += 2) {
            double z = .199 + s * .123;
            block(-.302, .684, z, .076, .17, .166, METAL, c.bright);
            block(-.302, .648, z + s * .092, .043, .24, .037, CRYSTAL, c.eye);
        }
    }
}
