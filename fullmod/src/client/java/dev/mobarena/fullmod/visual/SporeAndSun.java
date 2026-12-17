package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.visual.ExpansionVisualsA.Shot;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Two different arrow silhouettes. Bog spores propagate through branching hyphae, sun shafts pierce brass irises. */
final class SporeAndSun {
    private static final int ROOT = 0x383126, STEM = 0xBCB77D, MOSS = 0x537639, LIME = 0xB7E561;
    private static final int CAP = 0x5E356E, VIOLET = 0xDCA2FF, SPORE = 0xECFFB2;
    private static final int ASH = 0x342235, RUST = 0x94442C, OCHRE = 0xE8B24F, SUN = 0xFFF1AD;
    private static final double TURN = Math.PI * 2;

    private SporeAndSun() {}

    static void gather(Shot s, String hero, Vec3 at, double charge) {
        boolean bog = hero.equals("bogged");
        arrow(s, at, s.f, .28 + charge * .42, bog, s.a);
        if (bog) {
            for (int i = -1; i <= 1; i++) {
                Vec3 d = s.dir(i * .9);
                s.leaf(at, at.add(d.scale(.26 * charge)).add(0, .26, 0), rightOf(d), .09, MOSS, LIME, SPORE, s.a);
            }
        } else iris(s, at, s.f, .12 + .24 * charge, .17 * s.age, false, s.a);
    }

    static void contact(Shot s, String hero, String skill, Vec3 hit) {
        if (hero.equals("bogged")) {
            for (int i = 0; i < 3; ++i) {
                Vec3 d = s.dir(i * TURN / 3);
                Vec3 sprout = hit.add(d.scale(.26 + .24 * s.rise(4)));
                s.spine(sprout, sprout.add(0, .32, 0), .056, .035, ROOT, MOSS, LIME, s.a);
                crystal(s.g, sprout.add(0, .35, 0), .1, .086, i == 1 ? LIME : VIOLET, s.a, 2);
            }
            if (!skill.equals("passive")) s.chips(hit, 5, .9, MOSS, SPORE);
        } else {
            iris(s, hit, s.f.add(0, .63, 0).normalize(), .31 + .16 * s.rise(4), .12 * s.age,
                    skill.equals("r"), s.a);
            if (!skill.equals("passive")) s.chips(hit, 6, .81, RUST, SUN);
        }
    }

    private static void arrow(Shot s, Vec3 center, Vec3 axis, double scale, boolean bog, double alpha) {
        Vec3 f = axis.scale(scale);
        Vec3 x = rightOf(flatDir(axis));
        Vec3 y = axis.cross(x).normalize();
        Vec3 head = center.add(f.scale(.42));
        Vec3 nock = center.subtract(f.scale(.68));
        int low = bog ? ROOT : ASH, mid = bog ? STEM : OCHRE, edge = bog ? LIME : SUN;
        s.spine(nock, center, .052 * scale, .039 * scale, low, mid, edge, alpha);
        s.leaf(center.subtract(f.scale(.13)), head, x, .18 * scale, low, mid, edge, alpha);
        s.leaf(center.subtract(f.scale(.13)), head, y, .11 * scale, low, mid, edge, alpha);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 quill = nock.add(x.scale(sign * .15 * scale));
            s.leaf(nock.add(f.scale(.38)), quill, y, .075 * scale, low, bog ? MOSS : RUST, edge, alpha);
            if (bog) {
                Vec3 barb = center.subtract(f.scale(.19)).add(x.scale(sign * .18 * scale));
                s.spine(head.lerp(center, .7), barb, .063 * scale, .01, MOSS, LIME, SPORE, alpha);
                crystal(s.g, barb, .067 * scale, .08 * scale, VIOLET, alpha, 2);
            } else {
                Vec3 wing = center.add(x.scale(.16 * sign * scale));
                s.g.line(wing, nock.add(x.scale(sign * .06 * scale)), .021 * scale, tint(OCHRE, alpha));
            }
        }
        s.g.line(nock, nock.subtract(f.scale(.76)), scale * .041, tint(edge, alpha * .62));
    }

    private static void volley(Shot s, boolean bog) {
        int count = bog ? 5 : 7;
        double t = s.rise(bog ? 3.5 : 4.2);
        for (int i = 0; i < count && !s.full(); i++) {
            double angle = s.fan * (.92 * (2.0 * i / (count - 1) - 1));
            Vec3 d = s.dir(angle);
            Vec3 release = s.floor.add(0, 1, 0);
            Vec3 p = release.add(d.scale((s.len - .4) * (.18 + .82 * t))).add(0, (i % 2 - .5) * .18 - .25 * t, 0);
            arrow(s, p, d, .72, bog, s.a * s.decay);
            s.g.line(release, p, .069, tint(bog ? MOSS : RUST, .6 * s.a * s.decay));
            s.g.line(release, p, .022, tint(bog ? LIME : SUN, s.a));
        }
        shockArc(s.g, s.floor.add(0, .26 + .51 * (1 - t), 0), s.f, s.side, (.22 + .74 * t) * s.len,
                s.fan, .18, bog ? SPORE : SUN, bog ? LIME : OCHRE, s.a * .82, 18);
    }

    static void marsh(Shot s, String skill) {
        switch (skill) {
            case "q" -> {
                arrow(s, s.at, s.aim, 1.31, true, s.a);
                for (int k = 0; k < 5; k++) {
                    double angle = k * 2.39 + s.age * .31;
                    Vec3 p = s.at.subtract(s.aim.scale(.24 + k * .29)).add(s.side.scale(.25 * Math.sin(angle)))
                            .add(0, .21 * Math.cos(angle), 0);
                    crystal(s.g, p, .075, .085, k % 2 == 0 ? LIME : VIOLET, s.a * (1 - .12 * k), 2);
                }
            }
            case "e" -> volley(s, true);
            case "w", "r" -> {
                boolean crown = skill.equals("r");
                int count = crown ? 7 : 5;
                double pulse = crown || s.tail || s.warn ? 0 : Math.exp(-.35 * (s.age % 10));
                for (int i = 0; i < count && !s.full(); ++i) {
                    Vec3 d = s.dir(i * TURN / count);
                    Vec3 side = rightOf(d);
                    Vec3 node = s.floor.add(d.scale(s.r * (.57 + (i % 2) * .18)));
                    Vec3 bend = s.floor.lerp(node, .56).add(side.scale(.29));
                    Vec3 branch = bend.add(side.scale(.55)).add(d.scale(.38));
                    s.g.line(s.floor, bend, .077, tint(MOSS, s.a));
                    s.g.line(bend, node, .064, tint(MOSS, s.a));
                    s.g.line(bend, branch, .035, tint(LIME, s.a));
                    s.g.line(s.floor.add(0, .02, 0), bend, .028, tint(LIME, s.a));
                    s.g.line(bend, node, .026, tint(LIME, s.a));
                    if (s.warn) {
                        crystal(s.g, node.add(0, .11, 0), .11 + .08 * s.t, .11, VIOLET, s.a * .76, 0);
                        continue;
                    }
                    double grow = (.25 + .75 * s.rise(2.5 + .5 * (i % 3))) * s.decay;
                    double h = (crown ? .86 + .23 * (i % 3) : .52 + .14 * (i % 3)) * grow;
                    mushroom(s, node, d, h, .38 + .13 * (i % 2), pulse);
                    Vec3 spore = node.add(0, h + .21, 0).add(side.scale(.17 * Math.sin(.42 * s.age + i)));
                    double drift = crown ? s.rise(8) : s.tail ? 1 : (s.age % 10) * .1;
                    Vec3 puff = spore.add(d.scale(.32 * drift)).add(0, .72 * drift, 0);
                    crystal(s.g, puff, .065, .096, SPORE, s.a * .88 * s.decay, 2);
                }
                if (!s.warn && crown) {
                    mushroom(s, s.floor, s.f, (.5 + 1.58 * s.rise(4)) * s.decay, .88, .2);
                    s.chips(s.floor.add(0, .67, 0), 8, s.r * .9, MOSS, SPORE);
                }
            }
        }
    }

    /** Crooked stem, radial gills, two-tone cap and flecks at the crown. */
    private static void mushroom(Shot s, Vec3 root, Vec3 lean, double h, double size, double pulse) {
        if (h < .07) return;
        Vec3 cap = root.add(lean.scale(.15 * h)).add(0, h, 0);
        double radius = size * Math.min(1, h * 3) * (1 + .18 * pulse);
        s.spine(root, cap, radius * .36, radius * .23, ROOT, STEM, LIME, s.a);
        Vec3 peak = cap.add(0, .75 * radius, 0);
        for (int i = 0; i < 7 && !s.full(); i++) {
            Vec3 dir = s.dir(TURN * i / 7);
            Vec3 next = s.dir(TURN * (i + 1) / 7);
            Vec3 x = cap.add(dir.scale(radius)), y = cap.add(next.scale(radius));
            Vec3 a = cap.add(dir.scale(.54 * radius)).add(0, .58 * radius, 0);
            Vec3 b = cap.add(next.scale(.54 * radius)).add(0, .58 * radius, 0);
            s.g.surface(x, y, b, a, tint((i & 1) == 0 ? CAP : 0x925690, s.a), 0);
            s.g.surface(a, b, peak, peak, tint(VIOLET, .9 * s.a), 0);
            s.g.line(x, y, .021, tint(LIME, s.a * (.75 + .25 * pulse)));
            if ((i & 1) == 0) s.g.line(a, a.lerp(x, .33), .036, tint(SPORE, s.a));
        }
    }

    static void dune(Shot s, String skill) {
        switch (skill) {
            case "q" -> {
                arrow(s, s.at, s.aim, 1.48, false, s.a);
                iris(s, s.at.subtract(s.aim.scale(.53)), s.aim, s.r * .86, .26 * s.age, false, s.a);
            }
            case "w" -> volley(s, false);
            case "e" -> {
                double u = s.rise(5);
                Vec3 crest = s.point(.22, 0, 1.3);
                // Raised sun over the bow shoulder. The universal shield surface is drawn separately.
                for (int i = 0; i < 5; ++i) {
                    Vec3 d = s.dir((i - 2) * .57);
                    Vec3 p = crest.add(d.scale(.76));
                    Vec3 top = p.add(0, (.36 + .43 * u) * (1 - .15 * Math.abs(i - 2)), 0);
                    s.leaf(p.add(0, -.46, 0), top, rightOf(d), .22, RUST, OCHRE, SUN, s.a);
                    s.g.line(top, top.add(0, .22, 0), .026, tint(SUN, s.a));
                }
            }
            case "r" -> {
                Vec3 from = s.point(0, 0, .96), to = from.add(s.f.scale(s.len));
                double u = s.rise(3);
                // Forecast converging sights, then a single full-length line impact. No travelling hit delay.
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 rail = s.side.scale(sign * s.half * (s.warn ? 1 - .55 * s.t : .48));
                    s.g.line(from.add(rail), to.add(rail), s.warn ? .024 : .064, tint(OCHRE, s.a * .82));
                }
                iris(s, from.lerp(to, .11), s.f, s.half * (.46 + .49 * (s.warn ? s.t : 1)),
                        s.age * .084, true, s.a);
                if (s.warn) return;
                double core = (.18 + .35 * (1 - u)) * s.decay;
                s.g.line(from, to, core * 1.4, tint(RUST, s.a * .76));
                s.g.line(from, to, core, tint(OCHRE, s.a));
                s.g.line(from, to, core * .47, tint(SUN, s.a));
                for (int i = 1; i <= 5; i++) {
                    Vec3 node = from.lerp(to, .18 * i);
                    for (int sign = -1; sign <= 1; sign += 2) {
                        Vec3 p = node.add(s.side.scale(.21 * sign));
                        Vec3 edge = node.subtract(s.f.scale(.77)).add(s.side.scale(sign * s.half * (.56 + .38 * u)));
                        s.leaf(p, edge, UP, .17, ASH, OCHRE, SUN, s.a * s.decay);
                    }
                }
                arrow(s, to.subtract(s.f.scale(.83)), s.f, 1.9, false, s.a * s.decay);
            }
        }
    }

    private static void iris(Shot s, Vec3 at, Vec3 normal, double radius, double angle, boolean eclipse, double alpha) {
        Vec3 x = normal.cross(UP);
        x = x.lengthSqr() < 1e-6 ? s.side : x.normalize();
        Vec3 y = normal.cross(x);
        int count = eclipse ? 12 : 6;
        for (int i = 0; i < count && !s.full(); ++i) {
            Vec3 d = sweep(x, y, angle + TURN * i / count);
            Vec3 next = sweep(x, y, angle + TURN * (i + 1) / count);
            Vec3 lip = at.add(d.scale(radius * .64)), corner = at.add(next.scale(radius * .64));
            Vec3 tip = at.add(d.scale(radius));
            s.g.surface(lip, corner, tip, tip, tint((i & 1) == 0 ? RUST : OCHRE, alpha), 0);
            s.g.line(lip, corner, .03, tint(SUN, alpha));
            if (eclipse) s.g.surface(lip, corner, at, at, tint(ASH, alpha * .94), 0);
        }
    }
}
