package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.visual.ExpansionVisualsA.Shot;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Ivory traps, spirit blades, double-sided mirrors and potions. Summons and decoys use their own renderer. */
final class Hexwork {
    private static final double TURN = Math.PI * 2;
    private static final int JADE = 0x19594C, RUNE = 0x80EDC5, IVORY = 0xEED5A4, GOLD = 0xFFBD56;
    private static final int NIGHT = 0x252341, WING = 0x6389C8, ICE = 0xBAF7FF, BLADE = 0xED4759;
    private static final int IRIS = 0x7C4FB7, GLASS = 0x9FEFF8, GILT = 0xFFD187;
    private static final int IRON = 0x31293A, MALT = 0xA9784C, POISON = 0x92DB62, HEAL = 0xFF85B7;
    private static final int GLOW = 0xDBFFAC, PETAL = 0xFFE0D9, STEM_GLASS = 0x84ABAC;

    private Hexwork() {}

    static void gather(Shot s, String hero, String skill, Vec3 at, double charge) {
        switch (hero) {
            case "evoker" -> {
                for (int sign = -1; sign <= 1; sign += 2)
                    tooth(s, at.add(s.side.scale(.29 * sign)), s.side.scale(-sign), .29 + .21 * charge, charge);
            }
            case "vex" -> wing(s, at, s.f, .21 + .33 * charge, true);
            case "illusioner" -> mirror(s, at, s.f, .16 + .26 * charge, .13 * s.age, s.a);
            case "witch" -> bottle(s, at, .28 + charge * .38, -.5 * charge,
                    skill.equals("w") ? HEAL : skill.equals("r") ? POISON : GLASS);
        }
    }

    static void contact(Shot s, String hero, String skill, Vec3 hit) {
        boolean passive = skill.equals("passive");
        double u = s.rise(5);
        switch (hero) {
            case "evoker" -> {
                for (int i = 0; i < 3; i++) {
                    Vec3 d = s.dir(i * TURN / 3);
                    Vec3 p = hit.add(d.scale(.43 - u * .13)).add(0, -.22, 0);
                    tooth(s, p, d.scale(-1), .43, u);
                }
            }
            case "vex" -> {
                if (skill.equals("r")) {
                    for (int sign = -1; sign <= 1; sign += 2) {
                        Vec3 tilt = s.side.scale(.83 * sign);
                        Vec3 a = hit.add(tilt).add(0, .71, 0);
                        Vec3 b = hit.subtract(tilt).add(0, -.7, 0);
                        s.leaf(a, a.lerp(b, .32 + .68 * u), s.f, .27, NIGHT, BLADE, ICE, s.a);
                        s.leaf(a, a.lerp(b, .32 + .68 * u), s.side.scale(sign), .27, NIGHT, BLADE, ICE, s.a);
                        s.g.line(a, b, .056, tint(BLADE, s.a));
                    }
                } else {
                    s.leaf(hit.subtract(s.side.scale(.44)).add(0, .42, 0), hit.add(s.side.scale(.44)).add(0, -.43, 0),
                            s.side, .22, NIGHT, BLADE, ICE, s.a);
                }
                s.chips(hit, passive ? 4 : 6, .8, WING, ICE);
            }
            case "illusioner" -> {
                if (passive) mirror(s, hit, s.f, .48 - .23 * u, u, s.a);
                else s.chips(hit, 7, 1.02, IRIS, GLASS);
            }
            case "witch" -> {
                if (passive) bottle(s, hit.add(0, .28 * u, 0), .58, -.44, true);
                else {
                    boolean rose = skill.equals("w");
                    s.chips(hit, 6, .83, rose ? HEAL : GLASS, rose ? PETAL : ICE);
                }
            }
        }
    }

    private static void tooth(Shot s, Vec3 root, Vec3 dir, double h, double snap) {
        Vec3 knuckle = root.add(0, .56 * h, 0).subtract(dir.scale(.12 * h));
        Vec3 tip = root.add(0, (1.2 - snap * .38) * h, 0).add(dir.scale(h * (.06 + .51 * snap)));
        s.spine(root, knuckle, h * .184, h * .134, JADE, MALT, RUNE, s.a);
        s.spine(knuckle, tip, h * .153, 0, MALT, IVORY, GOLD, s.a);
        s.g.line(root, tip, .026, tint(RUNE, .68 * s.a));
    }

    static void choir(Shot s, String skill) {
        double snap = s.rise(3.2), lift = (.26 + .74 * s.rise(1.9)) * s.decay;
        switch (skill) {
            case "q" -> {
                for (int i = 0; i < 8 && !s.full(); i++) {
                    double k = (i + .5) / 8;
                    Vec3 p = s.point(k * s.len, 0, .02);
                    Vec3 arm = s.side.scale(s.half * .74);
                    s.g.line(p.subtract(arm), p.add(arm), .052, tint(RUNE, .74 * s.a));
                    for (int sign = -1; sign <= 1; sign += 2) {
                        Vec3 base = p.add(arm.scale(sign));
                        if (s.warn) {
                            s.leaf(base, base.add(0, .12 + .23 * s.t, 0).subtract(arm.scale(sign * .31)), s.f,
                                    .105, JADE, IVORY, GOLD, s.a);
                        } else {
                            tooth(s, base, s.side.scale(-sign), (.97 + .18 * (i % 2)) * lift,
                                    easeOut((s.age - .77 * k) / 2.8));
                        }
                    }
                }
            }
            case "w" -> {
                // Only the summoning flashes use this local animation. The two minions move independently.
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 at = s.point(.03, sign * .44 * s.r, .25 + lift * .62);
                    Vec3 normal = s.dir(sign * .37);
                    Vec3 tangent = rightOf(normal);
                    s.g.line(at.add(0, -.52, 0), at.add(0, .68, 0), .09, tint(RUNE, s.a));
                    s.leaf(at.add(0, -.52, 0), at.add(0, .68, 0), tangent,
                            .12 + .19 * lift, JADE, WING, IVORY, s.a);
                    if (!s.warn) wing(s, at, normal, .76 * lift, false);
                }
            }
            case "e" -> {
                double band = s.r - s.inner;
                int count = 12;
                // Light the floor under both rows of teeth, including the caster's feet.
                if (s.inner == 0) {
                    double intensity = s.a * (s.warn ? .5 + .35 * s.t : s.decay);
                    int core = tint(RUNE, intensity * .29), rim = tint(JADE, intensity * .14);
                    Vec3 prev = s.floor.add(s.dir(0).scale(s.r));
                    for (int i = 1; i <= count * 2 && !s.full(); ++i) {
                        Vec3 next = s.floor.add(s.dir(i * TURN / (count * 2)).scale(s.r));
                        s.g.surfaceGradient(s.floor, prev, next, s.floor, core, rim, rim, core, 2);
                        prev = next;
                    }
                }
                for (int i = 0; i < count && !s.full(); ++i) {
                    Vec3 d = s.dir(i * TURN / count);
                    Vec3 outer = s.floor.add(d.scale(s.r - band * .19));
                    Vec3 inner = s.floor.add(d.scale(s.inner + band * .19));
                    s.g.line(outer, inner, .045, tint(GOLD, s.a * (s.warn ? .51 : .78)));
                    if (s.warn) {
                        s.leaf(outer, outer.lerp(inner, .12 + .34 * s.t), rightOf(d), .14, JADE, IVORY, GOLD, s.a);
                        s.leaf(inner, inner.lerp(outer, .12 + .34 * s.t), rightOf(d), .14, JADE, IVORY, GOLD, s.a);
                    } else {
                        double h = Math.min(band * .54, 1.08) * lift;
                        tooth(s, outer, d.scale(-1), h, snap);
                        tooth(s, inner, d, h * .77, snap);
                    }
                }
            }
            case "r" -> {
                int count = 12;
                for (int i = 0; i < count && !s.full(); ++i) {
                    Vec3 d = s.dir(i * TURN / count);
                    Vec3 base = s.floor.add(d.scale(s.r * (.88 - .27 * snap)));
                    Vec3 outer = s.floor.add(d.scale(s.r * .94));
                    s.g.line(outer, s.floor.add(d.scale(s.r * .21)), .044, tint(RUNE, s.a * (s.warn ? .48 : .83)));
                    if (s.warn) {
                        s.leaf(outer, outer.subtract(d.scale(.24 + .56 * s.t)), rightOf(d), .17, JADE, IVORY, GOLD, s.a);
                    } else {
                        double h = lift * (1.66 + .32 * (i % 2));
                        tooth(s, base, d.scale(-1), h, snap);
                        Vec3 other = s.dir((i + .5) * TURN / count);
                        tooth(s, s.floor.add(other.scale(s.r * .89)), other.scale(-1), .73 * lift, snap);
                    }
                }
                if (!s.warn) s.chips(s.floor.add(0, .32, 0), 7, 1.5, MALT, IVORY);
            }
        }
    }

    private static void wing(Shot s, Vec3 root, Vec3 normal, double size, boolean crimson) {
        Vec3 side = rightOf(normal);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 joint = root.add(side.scale(.37 * size * sign));
            for (int k = 0; k < 4; k++) {
                double spread = (.93 - k * .14) * size;
                Vec3 end = joint.add(side.scale(sign * spread)).add(0, (.83 - k * .39) * size, 0)
                        .subtract(normal.scale((.53 + .09 * k) * size));
                s.leaf(joint, end, UP, .185 * size, NIGHT, k == 0 && crimson ? BLADE : WING, ICE, s.a * .88);
            }
        }
    }

    static void wraith(Shot s, String skill, boolean spentPhase) {
        double u = s.rise(4);
        switch (skill) {
            case "q" -> {
                Vec3 p = s.point(0, 0, .95);
                for (int k = -1; k <= 1; k += 2) {
                    Vec3 socket = p.add(s.side.scale(.52 * k));
                    Vec3 root = socket.add(s.side.scale(.28 * k)).subtract(s.f.scale(.71));
                    Vec3 tip = p.add(s.f.scale(s.r * .95)).add(0, .14 * k, 0);
                    s.leaf(root, tip, UP, .2, NIGHT, BLADE, ICE, s.a);
                    s.g.line(root, root.subtract(s.f.scale(1.58)), .06, tint(WING, s.a * .74));
                }
                wing(s, p, s.f, s.r * .74 * s.decay, true);
            }
            case "w" -> {
                Vec3 p = s.point(-.22, 0, 1.1);
                wing(s, p, s.f, .84 * (.65 + .45 * Math.sin(Math.PI * s.t)), false);
                for (int i = 0; i < 5; ++i) {
                    Vec3 d = s.dir(i * TURN / 5);
                    Vec3 plume = p.add(d.scale(.58 + .37 * u)).add(0, u * .56 - .52, 0);
                    s.leaf(plume, plume.add(0, .53, 0).subtract(s.f.scale(.28)), rightOf(d),
                            .094, NIGHT, WING, ICE, s.a);
                }
            }
            case "e" -> {
                // The footprint heading has already rotated the X. Unempowered strikes still hit all four arms.
                for (int i = 0; i < 4 && !s.full(); i++) {
                    Vec3 dir = s.dir(i * Math.PI / 2), across = rightOf(dir);
                    Vec3 root = s.floor.add(0, s.warn ? .035 : .18 + .29 * u * s.decay, 0);
                    Vec3 tip = root.add(dir.scale(s.len));
                    double opacity = s.a * (s.warn ? .26 + .4 * s.t : 1);
                    s.g.line(root, tip, s.warn ? .025 : .058, tint(ICE, opacity));
                    double reach = s.warn ? .11 + .82 * s.t : .8 + .2 * u;
                    Vec3 blade = root.lerp(tip, reach).add(0, s.warn ? 0 : .14 * (i % 2), 0);
                    s.leaf(root, blade, across, s.half * .67, NIGHT, WING, ICE, opacity);
                    if (s.warn) continue;
                    s.leaf(root, blade, UP, .19 * s.decay, WING, ICE, ICE, s.a);
                    if (spentPhase) {
                        Vec3 lifted = root.add(0, .12 + .42 * s.decay, 0);
                        s.leaf(lifted, blade, across, .27 * s.decay, NIGHT, BLADE, ICE, s.a);
                        for (int j = 1; j <= 4; ++j) {
                            Vec3 joint = lifted.lerp(blade, .17 * j);
                            Vec3 plume = joint.subtract(dir.scale(.32)).add(across.scale(.35)).add(0, .43 * s.decay, 0);
                            s.leaf(joint, plume, across, .13, WING, BLADE, ICE, s.a * s.decay);
                        }
                    }
                }
            }
            case "r" -> wing(s, s.point(-.15, 0, 1), s.f, .76 + .49 * u, true);
        }
    }

    private static void mirror(Shot s, Vec3 p, Vec3 face, double scale, double spin, double alpha) {
        Vec3 axis = rightOf(face);
        Vec3 side = sweep(axis, UP, spin), up = sweep(UP, axis, -spin);
        Vec3 top = p.add(up.scale(scale)), foot = p.subtract(up.scale(scale));
        Vec3 l = p.subtract(side.scale(.62 * scale)), r = p.add(side.scale(.62 * scale));
        Vec3 crest = p.add(face.scale(.16 * scale));
        s.g.surfaceGradient(top, r, foot, crest, tint(IRIS, alpha), tint(NIGHT, alpha),
                tint(GLASS, alpha * .67), tint(GLASS, alpha), 0);
        s.g.surfaceGradient(top, crest, foot, l, tint(GLASS, alpha), tint(IRIS, alpha),
                tint(IRIS, alpha * .8), tint(NIGHT, alpha), 0);
        double trim = Math.clamp(.06 * scale, .012, .042);
        s.g.line(top, r, trim, tint(GILT, alpha));
        s.g.line(top, l, trim, tint(GILT, alpha));
        s.g.line(foot, r, trim, tint(GILT, alpha));
        s.g.line(foot, l, trim, tint(GILT, alpha));
        s.g.line(l.lerp(top, .42), r.lerp(foot, .03), .03, tint(GLASS, alpha * .84));
    }

    static void mirage(Shot s, String skill) {
        double u = s.rise(4);
        switch (skill) {
            case "w" -> {
                for (int k = -1; k <= 1; k += 2)
                    mirror(s, s.point(0, k * (.35 + .43 * u), 1.1), s.dir(k * .66), .84, k * u * .51, s.a);
                mirrorShards(s.g, s.point(.04, 0, .99), s.age, s.a * .57);
            }
            case "e" -> {
                // Charm belongs to the departure point. The destination's mirror is a real decoy.
                double r = 2.8 * (.24 + .76 * u);
                for (int i = 0; i < 9 && !s.full(); i++) {
                    Vec3 dir = s.dir(TURN * i / 9);
                    Vec3 node = s.floor.add(dir.scale(r - .19)).add(0, .53, 0);
                    mirror(s, node, dir.scale(-1), .42, .33 * Math.sin(i + s.age * .17), s.a);
                    Vec3 tip = s.floor.add(dir.scale(r * (.94 - .62 * u))).add(0, .82, 0);
                    s.leaf(node, tip, rightOf(dir), .14, IRIS, 0xEB8ACF, 0xFFCEDC, s.a);
                }
            }
            case "r", "q" -> {
                // The caster's hand charge is independent of the number and position of real mirrors.
                Vec3 hand = s.point(.63, 0, 1.17);
                for (int i = 0; i < 3; ++i) {
                    Vec3 dir = s.dir(TURN * i / 3 + s.age * .16);
                    mirror(s, hand.add(dir.scale(.42 - .23 * u)), dir, .27, .21 * s.age, s.a);
                }
            }
        }
    }

    static void signature(Shot s, String id, Vec3 data) {
        if (id.equals("mirror_army")) {
            double rise = s.rise(5);
            Vec3 apex = s.floor.add(0, .98 + .37 * (1 - rise), 0);
            // This short summoning seal vanishes while the actual decoys continue to fight.
            for (int i = 0; i < 3; ++i) {
                Vec3 ray = s.dir(Math.PI / 2 - i * TURN / 3);
                Vec3 next = s.dir(Math.PI / 2 - (i + 1) * TURN / 3);
                double r = Math.min(s.r, 3.4) * (.37 + .63 * rise);
                Vec3 foot = s.floor.add(ray.scale(r)), corner = s.floor.add(next.scale(r));
                s.g.line(foot, corner, .049, tint(IRIS, .83 * s.a));
                s.g.line(foot, corner, .019, tint(GLASS, s.a));
                s.g.surfaceGradient(s.floor, foot, corner, s.floor, tint(IRIS, 0), tint(0x713DD0, s.a * .22),
                        tint(0x9BDFFF, .19 * s.a), tint(IRIS, 0), 2);
                Vec3 face = foot.add(0, .34 + .56 * rise, 0);
                mirror(s, face, ray.scale(-1), .37 + .42 * rise, .63 * (1 - rise), s.a);
                s.leaf(face, apex, UP, .11, IRIS, GLASS, GILT, s.a);
            }
            s.chips(apex, 9, s.r * .61, IRIS, GLASS);
            return;
        }
        double length = data.length();
        if (length < .02) return;
        Vec3 aim = data.normalize();
        boolean bolt = id.equals("mirror_bolt");
        double reach = bolt ? easeOut(s.t * 1.25) : 1;
        Vec3 tip = s.at.add(data.scale(reach));
        Vec3 origin = bolt ? tip.subtract(aim.scale(Math.min(length * reach, 1.35))) : s.at;
        double scale = Math.min(1, length) * (bolt ? .56 : 1);
        Vec3 neck = tip.subtract(aim.scale(Math.min(.63 * scale, .65 * reach * length)));
        // All rays use the server's own clipped endpoints. Short legs keep their facets within the segment.
        Vec3 inset = origin.lerp(neck, .1);
        s.spine(inset, neck, .054 * scale, .083 * scale, NIGHT, IRIS, GILT, s.a);
        s.g.line(origin, tip, .103 * scale, tint(IRIS, s.a * .51));
        s.g.line(origin, tip, .032 * scale, tint(GLASS, s.a));
        Vec3 point = tip.lerp(neck, .05);
        s.leaf(neck, point, s.side, .24 * scale, IRIS, GLASS, GILT, s.a);
        s.leaf(neck, point, aim.cross(s.side), .17 * scale, IRIS, GLASS, GILT, s.a);
        if (bolt) return;
        for (int k = -1; k <= 1; k += 2) {
            Vec3 edge = s.side.scale(k * .65);
            s.g.surfaceGradient(origin, origin.add(edge), tip.add(edge), tip,
                    tint(IRIS, s.a * .28), tint(GLASS, 0), tint(GLASS, .017 * s.a), tint(IRIS, s.a * .37), 2);
            Vec3 node = origin.lerp(neck, .45).add(s.side.scale(.32 * scale * k))
                    .add(aim.cross(s.side).scale(Math.cos(s.age * .43) * .13 * scale * k));
            s.g.line(inset, node, .032 * scale, tint(GLASS, .76 * s.a));
            s.g.line(node, neck, .032 * scale, tint(IRIS, s.a));
            if (length > 2) mirror(s, node, s.f, .17 * scale, k * (.57 + .18 * s.age), s.a);
        }
    }

    /** A tilted blown-glass bottle with a stopper, shoulder, and colored liquid. */
    private static void bottle(Shot s, Vec3 p, double size, double tilt, boolean rose) {
        bottle(s, p, size, tilt, rose ? HEAL : POISON);
    }

    static void bottle(Shot s, Vec3 p, double size, double tilt, int tincture) {
        Vec3 up = sweep(UP, s.side, tilt);
        Vec3 side = sweep(s.side, UP, -tilt);
        int glint = tincture == HEAL ? PETAL : tincture == POISON ? GLOW : ICE;
        Vec3 base = p.subtract(up.scale(.28 * size));
        Vec3 shoulder = p.add(up.scale(.25 * size));
        Vec3 lip = p.add(up.scale(.54 * size));
        s.spine(shoulder, lip, size * .16, size * .143, IRON, STEM_GLASS, GLASS, s.a);
        s.spine(lip, lip.add(up.scale(.15 * size)), size * .16, size * .18, IRON, MALT, GILT, s.a);
        crystal(s.g, p, .31 * size, .38 * size, tincture, s.a, 0);
        for (int i = 0; i < 6; ++i) {
            Vec3 a = sweep(s.f, side, i * TURN / 6).scale(.31 * size);
            Vec3 b = sweep(s.f, side, (i + 1) * TURN / 6).scale(.31 * size);
            s.g.surface(base.add(a), base.add(b), shoulder.add(b), shoulder.add(a), tint(ICE, s.a * .27), 0);
            s.g.line(base.add(a), shoulder.add(a), .022, tint(ICE, s.a * .58));
            s.g.line(shoulder.add(a), shoulder.add(b), .025, tint(glint, s.a));
        }
    }

    private static void nightshade(Shot s, double u) {
        // A scalloped, spreading puddle with an irregular rim and little rising bubbles.
        Vec3 last = null;
        for (int i = 0; i <= 24 && !s.full(); i++) {
            double angle = TURN * i / 24;
            Vec3 dir = s.dir(angle);
            double r = s.r * (.79 + .11 * Math.cos(7 * angle) + .06 * Math.cos(4 * angle)) * (.32 + .68 * u);
            Vec3 node = s.floor.add(dir.scale(r));
            if (last != null) {
                s.g.surfaceGradient(s.floor, last, node, s.floor, tint(JADE, s.a * .41), tint(POISON, s.a * .26),
                        tint(POISON, s.a * .45), tint(JADE, s.a * .4), 0);
                s.g.line(node, last, .032, tint(GLOW, s.a * .73));
            }
            if (i % 3 == 1) {
                double height = .13 + .49 * Math.sin(s.age * .26 + .45 * i + 1.07);
                Vec3 p = s.floor.lerp(node, i % 2 == 0 ? .78 : .52).add(0, .16 + .64 * Math.abs(height), 0);
                crystal(s.g, p, .125, .133, POISON, s.a, 0);
                s.g.ring(p, s.f.add(0, .81, 0), .14, .014, tint(GLOW, s.a * .74), 8);
            }
            last = node;
        }
    }

    private static void rose(Shot s, double u) {
        for (int row = 0; row < 2; row++) {
            double radius = s.r * (.91 - row * .39) * (.31 + .69 * u);
            for (int i = 0; i < 6 && !s.full(); ++i) {
                Vec3 dir = s.dir((i + row * .5) * TURN / 6);
                Vec3 side = rightOf(dir);
                Vec3 stem = s.floor.add(dir.scale(.12)).add(0, .12 * row, 0);
                Vec3 tip = stem.add(dir.scale(radius)).add(0, (.41 + .24 * row) * s.decay, 0);
                Vec3 a = tip.subtract(dir.scale(radius * .23)).add(side.scale(radius * .36));
                Vec3 b = tip.subtract(dir.scale(radius * .23)).subtract(side.scale(radius * .36));
                Vec3 fold = stem.lerp(tip, .66).add(0, -.14, 0);
                s.g.surface(stem, a, tip, fold, tint(0xAB4578, .54 * s.a), 0);
                s.g.surface(fold, tip, b, stem, tint(HEAL, .68 * s.a), 0);
                s.g.line(a, tip, .028, tint(PETAL, s.a));
                s.g.line(b, tip, .028, tint(PETAL, s.a));
            }
        }
        Vec3 bud = s.floor.add(0, .24 + .84 * u, 0);
        fistBox(s.g, bud, s.f, s.side, UP, .24, .08, .082, 0xAB4578, HEAL, PETAL, s.a);
        fistBox(s.g, bud, s.f, s.side, UP, .08, .24, .084, 0xAB4578, HEAL, PETAL, s.a);
    }

    static void splash(Shot s, String kind) {
        double u = s.rise(4);
        if (kind.equals("visual:v19_brew_acid")) nightshade(s, u);
        else if (kind.equals("visual:v19_brew_nectar")) rose(s, u);
        else for (int i = 0; i < 6 && !s.full(); i++) {
            Vec3 d = s.dir(TURN * i / 6);
            Vec3 end = s.floor.add(d.scale(s.r * (.23 + .73 * u)));
            Vec3 fork = s.floor.lerp(end, .57);
            s.g.line(s.floor, end, .078, tint(0x4181D7, s.a));
            s.g.line(s.floor, end, .035, tint(ICE, s.a));
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 tip = fork.add(s.dir(TURN * i / 6 + .83 * sign).scale(s.r * .32 * u));
                s.leaf(fork, tip, rightOf(d), .099, WING, GLASS, ICE, s.a);
            }
            s.spine(s.floor.lerp(end, .83), end.add(0, .84 * u * (1 - s.t) + .15, 0),
                    .16, 0, WING, GLASS, ICE, s.a);
        }
    }

    private static void kettle(Shot s, double u) {
        // Two liquids entwine above a single shared field. Only a live pulse can renew the glow.
        double pulse = s.tail ? 0 : Math.exp(-.23 * (s.age % 20));
        Vec3 pot = s.floor.add(0, .12, 0);
        s.spine(pot, pot.add(0, .48, 0), .34, .53, IRON, 0x59465C, GILT, s.a);
        s.g.ring(pot.add(0, .49, 0), UP, .51, .043, tint(GILT, s.a), 12);
        crystal(s.g, pot.add(0, .61, 0), .29, .09 + .27 * pulse, HEAL, s.a, 2);
        for (int j = 0; j < 2; j++) {
            int liquid = j == 0 ? POISON : HEAL, lit = j == 0 ? GLOW : PETAL;
            Vec3 last = pot.add(0, .54, 0), edge = last;
            for (int i = 1; i <= 23 && !s.full(); ++i) {
                double v = i / 23d;
                Vec3 d = s.dir(.072 * s.age + Math.PI * j + 6.47 * v);
                Vec3 p = s.floor.add(d.scale(s.r * v * (.7 + .22 * u)))
                        .add(0, .08 + .56 * (1 - v) + .19 * pulse, 0);
                Vec3 lip = p.subtract(d.scale(.36)).add(0, -.08, 0);
                s.g.surfaceGradient(last, p, lip, edge, tint(liquid, s.a * .65), tint(liquid, s.a * .68),
                        tint(liquid, s.a * .05), tint(liquid, s.a * .05), 2);
                s.g.line(last, p, .036, tint(lit, s.a * .85));
                if (i % 4 == 0) {
                    Vec3 particle = p.add(0, .3 + .15 * Math.sin(i + s.age * .23) + .34 * pulse, 0);
                    if (j == 0) crystal(s.g, particle, .091, .124, POISON, s.a, 0);
                    else s.leaf(p, particle, rightOf(d), .15, 0xAB4578, HEAL, PETAL, s.a);
                }
                last = p;
                edge = lip;
            }
        }
    }

    static void brew(Shot s, String skill) {
        if (skill.equals("e")) {
            double shift = ease(s.age / 6) * TURN / 3;
            for (int i = 0; i < 3; ++i) {
                Vec3 v = s.dir(i * TURN / 3 + shift);
                Vec3 pos = s.floor.add(v.scale(.78)).add(0, 1.22 + .17 * v.dot(s.f), 0);
                bottle(s, pos, .54, Math.sin(s.age * .67 + i) * .48,
                        i == 0 ? POISON : i == 1 ? 0x6BCBFF : HEAL);
            }
            return;
        }
        boolean dual = skill.equals("r");
        boolean heals = skill.equals("w");
        if (s.warn) {
            // The potion descends entirely inside the chosen footprint. A hidden thrower isn't exposed.
            double h = .46 + 2.28 * (1 - s.t * s.t);
            if (dual) {
                bottle(s, s.point(.05, -.49, h), .94, -s.t * 3.7, true);
                bottle(s, s.point(.05, .49, h), .94, s.t * 3.7, false);
            } else bottle(s, s.floor.add(0, h, 0), 1, s.t * 4.1, heals ? HEAL : GLASS);
            return;
        }
        double u = s.rise(4);
        switch (skill) {
            // The server identifies the active brew and actual splash radius at impact.
            case "q" -> crystal(s.g, s.floor.add(0, .17, 0), .22 * (1 - u), .19, GLASS, s.a * (1 - u), 0);
            case "w" -> rose(s, u);
            case "r" -> kettle(s, u);
        }
        if (!dual) s.chips(s.floor.add(0, .15, 0), 6, 1.32, STEM_GLASS, ICE);
    }
}
