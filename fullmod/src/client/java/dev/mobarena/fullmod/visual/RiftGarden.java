package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.visual.ExpansionVisualsA.Shot;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Mechanical shell petals, chitin, wind vanes and split heartwood. */
final class RiftGarden {
    private static final int INK = 0x251832, LACQUER = 0x8B57BA, LILAC = 0xDEB0FF, GOLD = 0xFFE299;
    private static final int CHITIN = 0x4A236A, BARB = 0xA05BC6, VENOM = 0xFF80D8;
    private static final int BRONZE = 0x945739, COPPER = 0xEDAE73, GALE = 0x59CFCF, MIST = 0xC7FFFA;
    private static final int BARK = 0x554439, WOOD = 0xD7C8AD, SAP = 0xFF883B, EYE = 0xFFDF90;
    private static final double TURN = Math.PI * 2;

    private RiftGarden() {}

    static void gather(Shot s, String hero, Vec3 at, double charge) {
        switch (hero) {
            case "shulker" -> glider(s, at, charge * .88);
            case "endermite" -> jaws(s, at, s.f, (.22 + .2 * charge), charge, s.a);
            case "breeze" -> turbine(s, at, charge * .42);
            case "creaking" -> heart(s, at, s.f, .12 + .17 * charge);
        }
    }

    static void contact(Shot s, String hero, String skill, Vec3 hit) {
        double u = s.rise(5);
        switch (hero) {
            case "shulker" -> {
                boolean ward = skill.equals("passive") || skill.equals("e");
                for (int i = 0; i < 4; ++i) {
                    Vec3 dir = s.dir(.785 + i * Math.PI / 2);
                    Vec3 p = hit.add(dir.scale(ward ? .68 - .18 * u : .24 + .42 * u));
                    shellTile(s, p, dir, .23, ward ? .3 + u : 1.3 - u, s.a);
                }
                if (!ward) s.chips(hit, 4, .85, LACQUER, GOLD);
            }
            case "endermite" -> {
                if (skill.equals("r")) {
                    // The blink can cross behind a target. Seat both jaws on the confirmed target.
                    jaws(s, hit.subtract(s.f.scale(1.08)), s.f, 1.32, 1 - u, s.a);
                    jaws(s, hit.add(s.f.scale(1.08)), s.f.scale(-1), 1.32, 1 - u, s.a);
                    if (u > .6) s.chips(hit, 6, 1, CHITIN, VENOM);
                } else {
                    jaws(s, hit.subtract(s.f.scale(.23)), s.f, .58, 1 - u, s.a);
                    s.chips(hit, 4, .83, CHITIN, VENOM);
                }
            }
            case "breeze" -> {
                for (int i = 0; i < 3; ++i) {
                    Vec3 dir = s.dir(i * TURN / 3);
                    Vec3 p = hit.add(dir.scale(.13 + .21 * u)).add(0, -.32 + u * .44, 0);
                    s.leaf(p, p.add(dir.scale(.4)).add(0, .3, 0), rightOf(dir), .12, GALE, MIST, MIST, s.a);
                }
                s.g.arcRing(hit, UP, .35 + .33 * u, .042, s.age * .34, 3.9, tint(MIST, s.a * .85), 11, 2);
            }
            case "creaking" -> {
                heart(s, hit.add(0, .11 * u, 0), s.f, .28 * (1 - .4 * u));
                s.chips(hit, 4, .73, BARK, SAP);
            }
        }
    }

    // Each plate is a beveled lip on a hinge. The gilded lip remains visible as the plate lifts.
    private static void shellTile(Shot s, Vec3 p, Vec3 out, double width, double angle, double alpha) {
        Vec3 tangent = rightOf(out);
        Vec3 normal = UP.scale(Math.cos(angle)).subtract(out.scale(Math.sin(angle)));
        Vec3 along = out.scale(Math.cos(angle)).add(UP.scale(Math.sin(angle)));
        Vec3 c = p.add(along.scale(width * .7));
        fistBox(s.g, c, along, tangent, normal, width * .74, width, width * .2, INK, LACQUER, LILAC, alpha);
        Vec3 trim = c.add(along.scale(width * .74)).add(normal.scale(.22 * width));
        s.g.line(trim.subtract(tangent.scale(width)), trim.add(tangent.scale(width)),
                Math.min(width * .15, .038), tint(GOLD, alpha));
        s.leaf(trim, trim.subtract(along.scale(width * 1.2)), tangent, width * .39, INK, LACQUER, GOLD, alpha);
    }

    private static void glider(Shot s, Vec3 at, double scale) {
        Vec3 x = s.side, y = s.aim.cross(x).normalize();
        crystal(s.g, at, scale * .24, scale * .3, INK, s.a, 0);
        crystal(s.g, at.add(s.aim.scale(.15 * scale)), scale * .19, scale * .19, GOLD, .96 * s.a, 2);
        for (int k = 0; k < 3; k++) {
            double angle = TURN * k / 3 + .49 * s.age;
            Vec3 spoke = x.scale(Math.cos(angle)).add(y.scale(Math.sin(angle)));
            Vec3 wing = s.aim.cross(spoke);
            Vec3 p = at.add(spoke.scale(.22 * scale)).subtract(s.aim.scale(.26 * scale));
            Vec3 q = at.add(spoke.scale(.12 * scale)).add(s.aim.scale(.3 * scale));
            s.leaf(p, q, wing, .19 * scale, LACQUER, LILAC, GOLD, s.a);
            Vec3 prev = p;
            for (int n = 1; n <= 6; n++) {
                double u = n / 6.0;
                Vec3 to = at.subtract(s.aim.scale((.26 + 1.1 * u) * scale))
                        .add(spoke.scale(.23 * scale * Math.cos(3.5 * u)))
                        .subtract(wing.scale(.23 * scale * Math.sin(3.5 * u)));
                s.g.line(prev, to, (.044 - .031 * u) * scale, tint(LILAC, s.a * (1 - u * .93)));
                prev = to;
            }
        }
    }

    static void shell(Shot s, String skill) {
        if (skill.equals("q")) {
            glider(s, s.at, Math.clamp(s.r * 2, .65, 1.2));
            return;
        }
        double u = s.rise(5);
        switch (skill) {
            case "w" -> {
                // Closed low plates separate on the knock-up frame, exposing the column of light.
                for (int k = 0; k < 6 && !s.full(); k++) {
                    Vec3 ray = s.dir(k * TURN / 6);
                    Vec3 hinge = s.floor.add(ray.scale(s.r * .65)).add(0, .05 + .24 * u * s.decay, 0);
                    shellTile(s, hinge, ray.scale(-1), s.r * .24, (.08 + u * 1.24) * s.decay,
                            s.a * (s.warn ? .4 + .34 * s.t : 1));
                    if (s.warn) continue;
                    Vec3 root = s.floor.add(ray.scale(.26 * s.r));
                    Vec3 top = root.add(0, (.54 + 1.53 * u) * s.decay, 0);
                    s.g.line(root, top, .072, tint(LILAC, s.a * .65));
                    s.leaf(top.add(0, -.34, 0), top, rightOf(ray), .14, LACQUER, GOLD, GOLD, s.a);
                }
                crystal(s.g, s.floor.add(0, .24 + 1.17 * u, 0), .23, .22 + .36 * u, GOLD, s.a, 2);
            }
            case "e" -> {
                // A travelling set of scales conveys distribution; recipients have real shield surfaces.
                for (int i = 0; i < 9 && !s.full(); ++i) {
                    Vec3 d = s.dir(i * TURN / 9);
                    double v = easeOut((s.age - (i % 3) * .5) / 6);
                    Vec3 p = s.floor.add(d.scale(s.r * (.17 + .64 * v))).add(0, .17 + .68 * Math.sin(v * 2.2), 0);
                    shellTile(s, p, d, .47 * s.decay, .57 + v * .56, s.a);
                    Vec3 tail = p.subtract(d.scale(.53 + v * .66)).add(0, -.26, 0);
                    s.leaf(tail, p, rightOf(d), .15, INK, LACQUER, GOLD, s.a * .73);
                    s.g.line(p, tail, .029, tint(GOLD, s.a * .8));
                }
            }
            case "r" -> {
                double pull = s.warn ? .12 * s.t : .12 + .88 * s.rise(7);
                Vec3 core = s.floor.add(0, .22 + .76 * pull, 0);
                crystal(s.g, core, .36 + .25 * pull, .44 + .25 * pull, INK, s.a, 0);
                s.g.ring(core, s.f.add(0, .44, 0), .52 + .33 * pull, .068, tint(GOLD, s.a), 18);
                for (int i = 0; i < 8 && !s.full(); ++i) {
                    double angle = TURN * i / 8;
                    Vec3 d = s.dir(angle);
                    Vec3 p = s.floor.add(d.scale(s.r * (.86 - .47 * pull))).add(0, .09 + .53 * pull, 0);
                    shellTile(s, p, d, .3, .36 + pull * .87, s.a);
                    Vec3 last = s.floor.add(d.scale(s.r * .99));
                    for (int j = 1; j <= 7; j++) {
                        double v = j / 7.0;
                        Vec3 q = s.floor.add(s.dir(angle + v * v * (1.55 + pull)).scale(s.r * (.99 - .87 * v)))
                                .add(0, v * v * (.21 + .69 * pull), 0);
                        s.g.line(last, q, .025 + .073 * pull * v, tint((i & 1) == 0 ? LILAC : LACQUER,
                                s.a * (s.warn ? .34 : .89)));
                        last = q;
                    }
                }
            }
        }
    }

    private static void jaws(Shot s, Vec3 hinge, Vec3 dir, double size, double open, double alpha) {
        Vec3 right = rightOf(dir);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 foot = hinge.add(right.scale(sign * .2 * size));
            Vec3 hook = hinge.add(dir.scale(.41 * size)).add(right.scale(sign * (.41 + .28 * open) * size))
                    .add(0, .12 * size, 0);
            Vec3 tip = hinge.add(dir.scale(size)).add(right.scale(sign * (.03 + .53 * open) * size));
            s.spine(foot, hook, size * .13, size * .18, CHITIN, BARB, VENOM, alpha);
            s.spine(hook, tip, size * .18, 0, INK, BARB, VENOM, alpha);
            s.leaf(hook, tip.lerp(hinge, .27), UP, .093 * size, CHITIN, LILAC, VENOM, alpha);
        }
    }

    static void mite(Shot s, String skill) {
        double u = s.rise(5);
        switch (skill) {
            case "q" -> {
                double close = s.warn ? 0 : u;
                double size = s.len * (.6 + .32 * close) * Math.min(1, s.fan / .7);
                jaws(s, s.point(.12, 0, .49), s.f, size, 1 - close, s.a);
                if (!s.warn) shockArc(s.g, s.floor, s.f, s.side, .4 + u * (s.len - .52), s.fan,
                        .24, LILAC, VENOM, s.a * s.decay, 16);
            }
            case "w" -> {
                // A short shed carapace closes around the last visible position, never a tracer to stealth.
                Vec3 iris = s.floor.add(0, .28, 0);
                s.leaf(iris.subtract(s.side.scale(.62)), iris.add(s.side.scale(.62)), s.f, .39 * (1 - u),
                        INK, CHITIN, VENOM, s.a);
                for (int i = 0; i < 5; ++i) {
                    Vec3 d = s.dir(TURN * i / 5);
                    Vec3 p = s.floor.add(d.scale(.26 + .54 * u));
                    s.leaf(p, p.add(d.scale(.22)).add(0, .9 - .82 * u, 0), rightOf(d),
                            .18, CHITIN, BARB, VENOM, s.a);
                    s.spine(p, p.add(d.scale(.28)).add(0, .18, 0), .105, .014, INK, BARB, LILAC, s.a);
                }
            }
            case "e" -> {
                // One needle per server-confirmed bounce. The endpoints already include flight height.
                Vec3 end = s.at.add(s.aim.scale(s.len));
                double scale = Math.min(1, s.len * 1.65) * (.36 + .64 * s.decay);
                Vec3 collar = end.subtract(s.aim.scale(.48 * scale));
                s.spine(s.at, collar, .028 * scale, .067 * scale, INK, CHITIN, VENOM, s.a);
                s.spine(collar, end, .156 * scale, 0, BARB, LILAC, VENOM, s.a);
                s.g.line(s.at, end, .029 * scale, tint(VENOM, s.a));
                int nodes = Math.clamp((int)(s.len / .88), 1, 10);
                for (int sign : new int[]{-1, 1}) {
                    Vec3 last = s.at;
                    for (int j = 1; j <= nodes && !s.full(); j++) {
                        double t = j / (double) nodes;
                        double width = Math.sin(Math.PI * t) * s.half * .49 * scale;
                        Vec3 p = s.at.lerp(end, t).add(s.side.scale(sign * width))
                                .add(0, sign * width * Math.sin(s.age * .55 + j), 0);
                        s.g.line(last, p, .026 * scale, tint(LILAC, s.a * .76));
                        if (j < nodes) {
                            Vec3 tip = p.add(s.side.scale(sign * scale * .16))
                                    .subtract(s.aim.scale(.21 * scale));
                            s.leaf(p, tip, UP, .082 * scale, CHITIN, BARB, VENOM, s.a);
                        }
                        last = p;
                    }
                }
            }
            case "r" -> s.chips(s.point(0, 0, .41), 8, .83, CHITIN, VENOM);
        }
    }

    private static void turbine(Shot s, Vec3 at, double r) {
        crystal(s.g, at, .34 * r, .34 * r, COPPER, s.a, 0);
        for (int i = 0; i < 3; i++) {
            double a = .64 * s.age + i * TURN / 3;
            Vec3 d = s.side.scale(Math.cos(a)).add(s.aim.cross(s.side).scale(Math.sin(a)));
            Vec3 edge = d.cross(s.aim).normalize();
            Vec3 p = at.add(d.scale(.82 * r)).add(edge.scale(.41 * r));
            s.leaf(at, p, edge, r * .33, BRONZE, COPPER, MIST, s.a);
            s.g.line(p, p.subtract(s.aim.scale(1.6 * r)), .063, tint(GALE, s.a * .81));
        }
    }

    static void wind(Shot s, String skill, boolean returning) {
        double u = s.rise(5);
        switch (skill) {
            case "q" -> {
                turbine(s, s.at, s.r);
                for (int k = 0; k < 2; ++k) {
                    // Two curved cutting edges, with a brighter copper spine on the return leg.
                    Vec3 previous = s.at;
                    for (int j = 1; j <= 7 && !s.full(); j++) {
                        double t = j / 7d;
                        Vec3 dir = s.dir(.64 * s.age + k * Math.PI - t * .93);
                        Vec3 p = s.at.add(dir.scale(t * s.r)).add(0, .09 * Math.sin(t * Math.PI), 0);
                        Vec3 edge = dir.yRot(.95f).scale((.035 + .14 * Math.sin(t * Math.PI)) * s.r);
                        s.g.surface(previous, p, p.add(edge), previous.add(edge), tint(returning ? COPPER : GALE, s.a), 0);
                        s.g.line(previous, p, .037, tint(MIST, s.a));
                        previous = p;
                    }
                    s.g.line(previous, previous.subtract(s.aim.scale(1.4 * s.r)), .048,
                            tint(returning ? COPPER : MIST, s.a * .76));
                }
            }
            case "w" -> {
                for (int j = 0; j < 7 && !s.full(); ++j) {
                    Vec3 dir = s.dir(j * TURN / 7);
                    Vec3 p = s.floor.add(dir.scale(s.r * (.19 + .75 * u))).add(0, .31 + .4 * u, 0);
                    s.leaf(p.subtract(dir.scale(.56)), p, rightOf(dir), .24, BRONZE, COPPER, MIST, s.a);
                    slashRibbon(s.g, s.floor.add(0, .22 + u * .57, 0), dir, rightOf(dir),
                            s.r * (.18 + .77 * u), .29, -.48, .43, .15, GALE, MIST, s.a, 7);
                }
            }
            case "e" -> {
                // The emitter is the current moving field, never its projected destination.
                Vec3 p = s.floor.add(0, 1, 0);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 side = s.side.scale(sign);
                    Vec3 end = p.add(side.scale(s.r * .95)).subtract(s.f.scale(.8));
                    s.leaf(p.add(s.f.scale(.62)), end, UP, .22, BRONZE, COPPER, MIST, s.a);
                    s.g.line(end, end.subtract(s.f.scale(1.5)), .09, tint(GALE, s.a * .76));
                }
                slashRibbon(s.g, p, s.f, s.side, .95 * s.r, .23, -1.48, 1.48, .21, GALE, MIST, s.a, 16);
            }
            case "r" -> {
                // Three tapered ribbons. Their vertical motion only starts on release.
                for (int k = 0; k < 3 && !s.full(); k++) {
                    Vec3 prev = null, edge = null;
                    for (int j = 0; j <= 18; ++j) {
                        double v = j / 18d;
                        double angle = k * TURN / 3 + .23 * s.age + v * 6.75;
                        Vec3 d = s.dir(angle);
                        double width = .10 + .43 * u * Math.sin(Math.PI * v);
                        Vec3 p = s.floor.add(d.scale(s.r * (.25 + .64 * v * v)))
                                .add(0, (.09 + 2.7 * u * s.decay) * v, 0);
                        Vec3 q = p.subtract(d.scale(width)).add(0, width * .73, 0);
                        if (prev != null) {
                            s.g.surfaceGradient(prev, p, q, edge, tint(GALE, s.a * .08), tint(GALE, s.a * .14),
                                    tint(MIST, s.a * .6), tint(MIST, s.a * .55), 2);
                            s.g.line(edge, q, .035, tint(MIST, s.a * .8));
                        }
                        if (j % 6 == 4) {
                            Vec3 fin = p.add(rightOf(d).scale(.61)).add(0, .29, 0);
                            s.leaf(p, fin, d, .22, BRONZE, COPPER, MIST, s.a);
                            if (!s.warn) {
                                Vec3 loose = p.add(0, .81 * u, 0).subtract(d.scale(.56));
                                s.spine(loose, loose.add(d.scale(.25)).add(0, .21, 0),
                                        .11, .076, BRONZE, COPPER, MIST, s.a);
                            }
                        }
                        prev = p;
                        edge = q;
                    }
                }
            }
        }
    }

    private static void heart(Shot s, Vec3 p, Vec3 look, double scale) {
        crystal(s.g, p, scale, scale * 1.2, BARK, s.a, 0);
        for (int i = -1; i <= 1; ++i) {
            Vec3 seed = p.add(rightOf(look).scale(i * scale * .61)).add(0, i == 0 ? .1 * scale : .41 * scale, 0);
            s.leaf(seed.add(0, -.62 * scale, 0), seed.add(0, .59 * scale, 0), rightOf(look),
                    scale * .34, SAP, EYE, EYE, s.a);
        }
    }

    private static void root(Shot s, Vec3 p, Vec3 d, double scale, double lean) {
        Vec3 bend = p.add(0, scale * .44, 0).add(d.scale(-.22 * scale));
        Vec3 crown = p.add(0, scale * .91, 0).add(d.scale(lean * scale));
        Vec3 end = crown.add(rightOf(d).scale(.14 * scale)).add(0, .22 * scale, 0);
        double radius = Math.clamp(.16 * scale, .07, .23);
        s.spine(p, bend, radius, radius * .68, BARK, WOOD, SAP, s.a);
        s.spine(bend, crown, radius * .78, radius * .44, BARK, WOOD, EYE, s.a);
        s.spine(crown, end, radius * .55, 0, BARK, WOOD, SAP, s.a);
        s.leaf(bend, bend.add(rightOf(d).scale(.42 * scale)).add(0, .28 * scale, 0), d,
                radius * .61, BARK, WOOD, SAP, s.a);
    }

    static void thorn(Shot s, String skill) {
        double u = s.rise(4) * s.decay;
        switch (skill) {
            case "q" -> {
                Vec3 last = s.floor;
                for (int i = 1; i <= 7 && !s.full(); ++i) {
                    double frac = i / 7d;
                    Vec3 p = s.point(s.len * frac, s.half * ((i & 1) == 1 ? .55 : -.55), .025);
                    s.spine(last, p, .155, .093, BARK, WOOD, SAP, s.a);
                    if (!s.warn) root(s, p, s.f, (.75 + .63 * frac) * s.rise(1 + frac * 3) * s.decay, -.18);
                    last = p;
                }
            }
            case "e" -> {
                for (int k = -2; k <= 2; ++k) {
                    Vec3 ray = s.dir(k * .51);
                    Vec3 p = s.floor.add(ray.scale(.77 * s.r));
                    root(s, p, ray, (.44 + u) * (1 - .15 * Math.abs(k)), .16);
                    Vec3 socket = p.add(0, .46, 0);
                    s.g.line(socket, socket.subtract(s.f.scale(1.12)), .051, tint(SAP, s.a * .87));
                }
            }
            case "w", "r" -> {
                boolean fear = skill.equals("r");
                int count = fear ? 9 : 7;
                for (int i = 0; i < count && !s.full(); ++i) {
                    Vec3 d = s.dir(i * TURN / count);
                    Vec3 p = s.floor.add(d.scale(s.r * (.71 + .12 * (i % 2))));
                    Vec3 vein = s.floor.add(d.scale(.38));
                    Vec3 fork = vein.lerp(p, .64).add(rightOf(d).scale(i % 2 == 0 ? .35 : -.22));
                    s.g.line(vein, fork, .103, tint(BARK, s.a * .81));
                    s.g.line(fork, p, .075, tint(BARK, s.a * .81));
                    s.g.line(vein.add(0, .026, 0), fork.add(0, .026, 0), .036, tint(SAP, s.a));
                    s.g.line(fork.add(0, .026, 0), p.add(0, .026, 0), .032, tint(SAP, s.a));
                    if (fear) {
                        Vec3 forkEnd = fork.add(rightOf(d).scale(.52)).add(d.scale(.48));
                        s.spine(fork, forkEnd, .091, .026, BARK, WOOD, SAP, s.a);
                    }
                    if (s.warn) {
                        heart(s, p.add(0, .15, 0), d, .12 + .1 * s.t);
                    } else {
                        double h = (.18 + u * (fear ? 1.56 : .72)) * (.83 + .12 * (i % 3));
                        root(s, p, d, h, fear ? -.25 : .12);
                        if (fear) {
                            Vec3 mask = p.add(0, h * .73, 0).subtract(d.scale(.31 * h));
                            heart(s, mask, d, .36);
                            for (int sign = -1; sign <= 1; sign += 2) {
                                Vec3 side = rightOf(d).scale(sign * .55);
                                s.leaf(mask, mask.add(side).add(0, .58, 0), d, .18, BARK, WOOD, EYE, s.a);
                            }
                        }
                    }
                }
            }
        }
    }
}
