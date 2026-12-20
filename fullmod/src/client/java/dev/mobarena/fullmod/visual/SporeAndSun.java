package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.client.ClientRoster;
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

    static void gather(Shot s, String hero, String skill, Vec3 at, double charge) {
        boolean bog = hero.equals("bogged");
        if (bog && !skill.equals("q")) {
            // Only the caster's hand is visible during placement. The trap itself is private.
            boolean snap = skill.equals("e");
            if (skill.equals("w")) mushroom(s, at.add(0, -.19, 0), s.f, .19 + .15 * charge, .21, charge);
            for (int i = 0; i < 4 && !s.full(); i++) {
                Vec3 d = s.dir(i * TURN / 4 + s.age * .15);
                double span = snap ? .11 + .36 * (1 - charge) : .14 + .15 * charge;
                Vec3 p = at.add(d.scale(span)).add(0, (snap ? -.11 : .24) * charge, 0);
                s.spine(at, p, .045, .014, ROOT, MOSS, LIME, s.a);
                crystal(s.g, p, .051, .063, snap ? SPORE : VIOLET, s.a, 2);
            }
            return;
        }
        if (!bog && skill.equals("w")) {
            iris(s, at, s.f, .14 + .27 * charge, .17 * s.age, false, s.a);
            crystal(s.g, at, .071, .111, SUN, s.a, 2);
            return;
        }
        if (!bog && skill.equals("e")) {
            // The sand ejects from the boots before the body recoils.
            s.chips(s.floor.add(0, .12, 0), 8, .88 * charge, RUST, OCHRE);
            return;
        }
        arrow(s, at, s.f, .28 + charge * .42, bog, s.a);
        if (bog) {
            for (int i = -1; i <= 1; i++) {
                Vec3 d = s.dir(i * .9);
                s.leaf(at, at.add(d.scale(.26 * charge)).add(0, .26, 0), rightOf(d), .09, MOSS, LIME, SPORE, s.a);
            }
        } else iris(s, at, s.f, .12 + .24 * charge, .17 * s.age, skill.equals("r"), s.a);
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

    /** World-space fields come exclusively from the server, so hidden traps stay private. */
    static void signature(Shot s, String id, Vec3 data) {
        if (s.full() || s.a < .01 || s.t >= 1) return;
        switch (id) {
            case "spore" -> {
                double armed = unit(s.age / 12);
                mushroom(s, s.floor, s.f, .49 * (.22 + .78 * easeOut(armed)), .37, 1 - armed);
                for (int i = 0; i < 6 && !s.full(); i++) {
                    Vec3 tip = s.floor.add(s.dir(i * TURN / 6).scale(s.r));
                    s.g.line(tip, tip.lerp(s.floor, .105), .026, tint(armed < 1 ? VIOLET : LIME, .62 * s.a));
                }
                if (armed < 1) s.g.arcRing(s.floor, UP, s.r - .025, .025, 0, TURN * armed,
                        tint(VIOLET, s.a * .64), 20, 2);
                else crystal(s.g, s.floor.add(0, .86 + .035 * Math.sin(s.age * .22), 0),
                        .046, .071, SPORE, .87 * s.a, 2);
            }
            case "spore_blast" -> {
                double t = s.rise(5);
                shockRing(s.g, s.floor, s.r - .04, .096, SPORE, CAP, s.a * (1 - s.t), 22);
                s.chips(s.floor.add(0, .45, 0), 10, s.r * .85, CAP, VIOLET);
                for (int i = 0; i < 9 && !s.full(); i++) {
                    Vec3 d = s.dir(i * TURN / 9);
                    Vec3 end = s.floor.add(d.scale(t * s.r * .9)).add(0, .45 + .7 * s.t + .19 * (i % 3), 0);
                    s.leaf(s.floor, end, rightOf(d), .4 * t, MOSS, LIME, SPORE, s.a * .44);
                    crystal(s.g, end, .13, .19, i % 2 == 0 ? LIME : VIOLET, s.a, 2);
                }
            }
            case "expunge" -> {
                int stacks = Math.clamp((int)Math.round(data.x), 1, 4);
                double t = s.rise(4);
                // One ruptured cap per consumed layer. Only full poison closes the root cage.
                for (int i = 0; i < stacks && !s.full(); i++) {
                    Vec3 d = s.dir(i * TURN / stacks);
                    Vec3 pod = s.at.add(d.scale(.24 + t * .63)).add(0, .12 + .17 * (i % 2), 0);
                    s.spine(s.at, pod, .076, .03, ROOT, MOSS, SPORE, s.a);
                    crystal(s.g, pod, .15 * (1.2 - s.t), .15, VIOLET, s.a, 2);
                    if (stacks == 4) {
                        Vec3 foot = s.at.add(d.scale(.47)).add(0, -.77, 0);
                        Vec3 knee = foot.add(rightOf(d).scale(.34)).add(0, .35, 0);
                        s.spine(foot, knee, .12, .093, ROOT, MOSS, LIME, s.a);
                        s.spine(knee, s.at.add(rightOf(d).scale(.29)).add(0, .12, 0),
                                .084, .015, MOSS, LIME, SPORE, s.a);
                    }
                }
                s.chips(s.at, 2 + stacks, 1.1, CAP, SPORE);
            }
            case "miasma" -> {
                double pulse = Math.exp(-.28 * (s.age % 15));
                // Swirling, low translucent vapour leaves silhouettes and projectiles readable.
                for (int i = 0; i < 24 && !s.full(); i++) {
                    Vec3 d = s.dir(i * TURN / 24 + .013 * s.age);
                    Vec3 next = s.dir((i + 1) * TURN / 24 + .013 * s.age);
                    Vec3 rim = s.floor.add(d.scale(s.r)), end = s.floor.add(next.scale(s.r));
                    s.g.surface(s.floor, rim, end, s.floor, tint(i % 2 == 0 ? MOSS : CAP, s.a * (.17 + .13 * pulse)), 1);
                    s.g.line(rim, end, .042, tint(LIME, s.a * (.56 + .36 * pulse)));
                    Vec3 high = rim.lerp(s.floor, .24).add(0, .36 + .29 * Math.sin(.13 * s.age + .7854 * i), 0);
                    Vec3 highNext = end.lerp(s.floor, .24).add(0, .36 + .29 * Math.sin(.13 * s.age + .7854 * (i + 1)), 0);
                    s.g.surface(rim, end, highNext, high, tint(VIOLET, s.a * (.22 + .19 * pulse)), 2);
                    if (i % 3 == 0) {
                        double rise = (s.age * .043 + i * .27) % 1;
                        Vec3 puff = high.lerp(s.floor, .13 + .55 * rise).add(0, 1.25 * rise, 0);
                        crystal(s.g, puff, .073, .105, SPORE, s.a * Math.sin(Math.PI * rise), 2);
                    }
                }
                for (int i = 0; i < 3 && !s.full(); i++) {
                    Vec3 d = s.dir(i * TURN / 3);
                    mushroom(s, s.floor.add(d.scale(s.r * .78)), d, .46 + .13 * pulse, .35, pulse);
                }
            }
            case "lens", "flare" -> {
                boolean flare = id.equals("flare");
                double t = s.rise(4);
                Vec3 focus = s.floor.add(0, .72 + .41 * t + .065 * Math.cos(.16 * s.age), 0);
                Vec3 normal = s.f.add(0, 1.1, 0).normalize();
                iris(s, focus, normal, .72 + (flare ? .42 * t : 0), s.age * (flare ? .15 : .022), false, s.a);
                crystal(s.g, focus, .22, .29, SUN, s.a * .89, 2);
                for (int i = 0; i < 6 && !s.full(); i++) {
                    double angle = i * TURN / 6;
                    Vec3 beamEnd = s.floor.add(s.dir(angle).scale(s.r));
                    s.g.arcRing(s.floor, UP, s.r - .04, .04, angle, TURN / 6 * (flare ? 1 : .71),
                            tint(OCHRE, s.a * (flare ? .95 : .54)), 5, 2);
                    if (flare) {
                        s.g.line(focus, beamEnd, .12 * (1.1 - s.t), tint(RUST, s.a * .84));
                        s.g.line(focus, beamEnd, .051, tint(SUN, s.a));
                        s.leaf(focus, beamEnd, rightOf(s.dir(angle)), .36, OCHRE, SUN, SUN, s.a * .46);
                    } else if ((i & 1) == 0) {
                        Vec3 base = s.floor.lerp(beamEnd, .21);
                        s.spine(base, focus, .12, .047, ASH, RUST, OCHRE, s.a);
                        s.g.line(base, beamEnd, .022, tint(OCHRE, s.a * .45));
                    }
                }
                if (flare) s.chips(focus, 10, s.r * .72, RUST, SUN);
            }
            case "shatter" -> {
                // Single-target freeze has no area payload. Break the shell around the victim's chest.
                double burst = easeOut((s.age - 2) / 5);
                for (int i = 0; i < 8 && !s.full(); i++) {
                    Vec3 d = s.dir(i * TURN / 8);
                    Vec3 p = s.at.add(d.scale(.31 + burst * .59)).add(0, -.48 + .22 * (i % 3) - s.t * s.t * .42, 0);
                    Vec3 tip = p.add(d.scale(burst * .27)).add(0, (1.1 + .19 * (i % 2)) * (1 - .67 * burst), 0);
                    s.spine(p, tip, .18 - .09 * burst, .015, 0x165282, 0x61BDFA, 0xE2FAFF, s.a);
                    crystal(s.g, tip, .065, .095, 0xEAFFFF, s.a, 2);
                }
                s.chips(s.at, 9, .85, 0x317ACA, 0xABF3FF);
            }
        }
    }

    static void marsh(Shot s, String skill, JsonObject area) {
        switch (skill) {
            case "q" -> {
                double length = ClientRoster.number(area, "endLength", 3.2);
                double angle = Math.toRadians(ClientRoster.number(area, "endAngle", 75) * .5);
                Vec3 split = s.point(s.len, 0, .045);
                for (int i = -1; i <= 1; i += 2) {
                    Vec3 rail = s.side.scale(i * s.half);
                    s.g.line(s.floor.add(rail), split.add(rail), .032, tint(LIME, .62 * s.a));
                    s.g.line(split, split.add(s.dir(i * angle).scale(length)), .037, tint(LIME, .78 * s.a));
                }
                shockArc(s.g, split, s.f, s.side, length - .045, angle, .09, SPORE, MOSS, s.a * .84, 14);
                if (s.warn) return;
                Vec3 stem = s.point(0, 0, 1), hub = split.add(0, .78, 0);
                s.g.line(stem, hub, .116, tint(CAP, .85 * s.a));
                s.g.line(stem, hub, .042, tint(SPORE, s.a));
                arrow(s, hub.subtract(s.f.scale(.42)), s.f, 1, true, s.a * s.decay);
                for (int i = -3; i <= 3 && !s.full(); ++i) {
                    Vec3 d = s.dir(i * angle / 3);
                    Vec3 end = hub.add(d.scale(length * (.9 + .045 * (i & 1)))).add(0, .13 * (i % 2), 0);
                    s.leaf(hub, end, rightOf(d), .14, MOSS, LIME, SPORE, s.a * s.decay);
                    crystal(s.g, end, .096, .12, (i & 1) == 0 ? SPORE : VIOLET, s.a, 2);
                }
            }
            // The short-lived ground marker must not disclose a hidden mushroom to other clients.
            // Only the private spore signature above is allowed to show it.
            case "w" -> { }
            case "e", "r" -> {
                Vec3 palm = s.point(.51, 0, 1.06);
                double snap = 1 - s.rise(6);
                for (int i = 0; i < 4 && !s.full(); i++) {
                    Vec3 dir = s.dir(i * TURN / 4 + s.age * .19);
                    Vec3 p = palm.add(dir.scale(.15 + .35 * snap)).add(0, skill.equals("r") ? .45 : .14, 0);
                    s.leaf(palm, p, rightOf(dir), .09, ROOT, MOSS, LIME, s.a);
                    crystal(s.g, p, .08, .1, skill.equals("r") ? VIOLET : SPORE, s.a, 2);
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
                // The resolved charged field is instantaneous. Its arrow tip stops at the clamped endpoint.
                Vec3 from = s.point(0, 0, .93), to = s.point(s.len, 0, .93);
                double charge = unit((s.len - 7.5) / 9);
                double scale = .88 + .46 * charge;
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 rail = s.side.scale(sign * s.half);
                    s.g.line(from.add(rail), to.add(rail), .022, tint(OCHRE, .7 * s.a));
                }
                s.g.line(from, to, (.096 + charge * .064) * s.decay, tint(RUST, .83 * s.a));
                s.g.line(from, to, (.032 + charge * .041) * s.decay, tint(SUN, .95 * s.a));
                iris(s, from.lerp(to, .17), s.f, s.half, .2 * s.age, false, s.a * s.decay);
                arrow(s, to.subtract(s.f.scale(.42 * scale)), s.f, scale, false, s.a * s.decay);
                if (charge > .1) iris(s, from.lerp(to, .74), s.f, charge * s.half, -.2 * s.age, false, s.a * s.decay);
            }
            case "w" -> {
                // A small lens opening precedes the persistent world-space beacon.
                Vec3 palm = s.floor.add(0, .93, 0);
                iris(s, palm, s.f, .28 + .22 * s.rise(5), s.age * .18, false, s.a);
                crystal(s.g, palm, .08, .18, SUN, s.a, 2);
            }
            case "e" -> {
                // Quicksand stays at takeoff as the archer recoils. Sloped facets spiral into the sink.
                double lift = 1 - s.rise(6);
                for (int i = 0; i < 20 && !s.full(); i++) {
                    double angle = i * TURN / 20 + .035 * s.age;
                    Vec3 d = s.dir(angle), next = s.dir(angle + TURN / 20);
                    Vec3 p = s.floor.add(d.scale(s.r)), q = s.floor.add(next.scale(s.r));
                    Vec3 low = s.floor.add(s.dir(angle + .48).scale(s.r * .36)).add(0, .035, 0);
                    Vec3 high = s.floor.add(s.dir(angle + .48 + TURN / 20).scale(s.r * .36)).add(0, .035, 0);
                    s.g.surface(p, q, high, low, tint((i & 1) == 0 ? RUST : OCHRE, s.a * .53), 0);
                    s.g.surface(low, high, s.floor, s.floor, tint(ASH, s.a * .64), 0);
                    s.g.line(p, q, .036, tint(SUN, s.a));
                    if ((i & 1) == 0) {
                        Vec3 jet = low.lerp(p, .71).add(0, (.32 + .25 * (i % 3)) * (.24 + lift), 0);
                        s.leaf(low, jet, rightOf(d), .19 * s.decay, RUST, OCHRE, SUN, s.a);
                    }
                }
                s.chips(s.floor.add(0, .21, 0), 10, s.r * .77, RUST, SUN);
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
