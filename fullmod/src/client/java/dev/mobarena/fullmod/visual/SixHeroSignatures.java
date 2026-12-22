package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.visual.ExpansionVisualsA.Shot;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;
import static dev.mobarena.fullmod.visual.SixHeroVisuals.*;

/** Confirmed hits, relays, travelling actors and delayed releases for the six hero rework. */
final class SixHeroSignatures {
    private SixHeroSignatures() {}

    static boolean beam(String id) {
        return switch (id) {
            case "visual:v20_frost_chain", "visual:v20_toxic_dart", "visual:v20_ricochet",
                    "visual:v20_prism_transfer", "visual:v20_box_throw", "visual:v20_solar_wave",
                    "visual:v20_thunder_chain", "visual:v20_siphon" -> true;
            default -> false;
        };
    }
    static boolean persistent(String id) {
        return switch (id) {
            case "visual:v20_effigy", "visual:v20_crowstorm", "visual:v20_sky_warning" -> true;
            default -> false;
        };
    }
    static boolean handles(String id) {
        return switch (id) {
            case "visual:v20_frost_pop", "visual:v20_toxic_pop", "visual:v20_phantom_rend",
                    "visual:v20_box_burst", "visual:v20_mirror_sentinel", "visual:v20_sky_strike",
                    "visual:v20_emp", "visual:v20_mirror_hop", "visual:v20_sun_cast", "visual:v20_prism_cast" -> true;
            default -> beam(id) || persistent(id);
        };
    }

    static void draw(GpuSkillFx.Geometry g, String id, Vec3 at, Vec3 data, double age, double t, double a) {
        boolean segment = beam(id) || SignatureVisuals.travels(id) || id.equals("visual:v20_mirror_hop");
        var s = new Shot(g, at, segment ? flatDir(data) : new Vec3(0, 0, 1), age, t, a,
                segment ? data.length() : data.x);
        Vec3 end = at.add(data);
        double u = easeOut(t);
        switch (id) {
            case "visual:v20_sun_cast", "visual:v20_prism_cast" -> {
                var c = id.endsWith("sun_cast") ? SUN : GLASS;
                Vec3 head = at.lerp(end, t);
                Vec3 tail = at.lerp(end, Math.max(0, t - .22));
                g.line(tail, head, .071, tint(c.body(), .49 * a));
                g.line(tail, head, .024, tint(c.light(), a));
                missile(s, head, data.normalize(), c, c == GLASS ? .185 : .112);
            }
            case "visual:v20_frost_chain" -> {
                chain(s, at, end, a);
                g.line(at, end, .06, tint(ICE.light(), a * .69));
                s.chips(end, 4, .64, ICE.body(), ICE.light());
            }
            case "visual:v20_toxic_dart", "visual:v20_ricochet", "visual:v20_prism_transfer" -> {
                var c = id.endsWith("dart") ? MIRE : id.endsWith("ricochet") ? SUN : GLASS;
                g.line(at, end, .025, tint(c.light(), .56 * a));
                g.line(at, end, .092, tint(c.body(), .37 * a));
                Vec3 head = at.lerp(end, unit(t * 2.25));
                if (t < .53) missile(s, head, data.normalize(), c, c == GLASS ? .134 : .091);
                if (c == SUN) s.chips(at, 5, .55, c.body(), c.light());
            }
            case "visual:v20_solar_wave" -> {
                // Each packet is a single server-confirmed wave, with the original fixed firing bearing.
                double half = Math.toRadians(19);
                Vec3 offset = at.add(0, data.y == 0 ? .86 : 0, 0);
                for (int i = -3; i <= 3 && !s.full(); ++i) {
                    Vec3 dir = s.dir(half * i / 3);
                    Vec3 head = offset.add(dir.scale(s.r * unit(1.32 * t + .034 * (i & 1))));
                    Vec3 tail = head.subtract(dir.scale(Math.min(head.distanceTo(offset), 1.19)));
                    g.line(tail, head, .061, tint(SUN.body(), a * .83));
                    g.line(tail, head, .024, tint(SUN.light(), a));
                    missile(s, head, dir, SUN, .10);
                }
                shockArc(g, s.floor, s.f, s.side, s.r, half, .046, SUN.light(), SUN.body(), .56 * a, 15);
            }
            case "visual:v20_siphon" -> {
                // Source is the victim. Light pulses flow into the caster along a curved fuse.
                Vec3 last = at;
                for (int i = 1; i <= 11; ++i) {
                    double v = i / 11d;
                    Vec3 p = at.lerp(end, v).add(0, -.31 * Math.sin(v * Math.PI), 0);
                    double flash = unit(1 - 4 * Math.abs(t - v));
                    g.line(last, p, .057 + flash * .061, tint(SOUL.body(), .73 * a));
                    g.line(last, p, .018 + flash * .031, tint(SOUL.light(), a));
                    last = p;
                }
            }
            case "visual:v20_thunder_chain" -> {
                bolt(g, at, end, 10, .25, .087, ARC.dark(), ARC.light(), a, Math.floor(age * 1.3));
                bolt(g, at, end, 7, .12, .039, ARC.body(), ARC.light(), a, Math.floor(age) + 4);
            }
            case "visual:v20_box_throw" -> {
                Vec3 head = at.lerp(end, t).add(0, Math.sin(t * Math.PI) * .9, 0);
                box(s, head, .42);
                g.line(head, head.subtract(data.scale(.22)), .094, tint(GLASS.body(), .81 * a));
            }
            case "visual:v20_mirror_hop" -> {
                // The afterimage stays at the take-off point even if a wall shortens the dash.
                Vec3 collar = s.point(.02, 0, 1.36);
                double fade = a * (1 - t) * .74;
                crystal(g, collar.add(0, .22, 0), .197, .42, GLASS.body(), fade, 1);
                s.spine(s.point(-.04, 0, .65), collar, .22, .29, GLASS.dark(), GLASS.body(), GLASS.light(), fade);
                for (int i = -2; i <= 2; ++i) {
                    Vec3 hem = s.point(-.43 - t * .28, i * .21, .16 + .19 * t);
                    Vec3 shoulder = collar.add(s.side.scale(i * .12));
                    s.leaf(shoulder, hem, s.side, .122, GLASS.dark(), GLASS.body(), GLASS.light(), fade);
                    g.line(hem, hem.add(s.f.scale(.47 + .44 * u)), .031, tint(GLASS.light(), fade));
                }
            }
            case "visual:v20_mirror_sentinel" -> {
                Vec3 floor = at.lerp(end, t).add(0, .07, 0);
                Vec3 core = floor.add(0, 1.05 + .09 * Math.sin(age * .51), 0);
                crystal(g, core, .28, .6, GLASS.body(), .8 * a, 0);
                for (int sign : new int[]{-1, 1}) {
                    Vec3 wing = core.add(s.side.scale(sign * .62)).add(0, .36 * Math.sin(age * .56), 0);
                    s.leaf(core, wing, UP, .18, GLASS.dark(), GLASS.body(), GLASS.light(), .81 * a);
                    s.leaf(wing, wing.subtract(s.f.scale(.65)), UP, .12, GLASS.body(), GLASS.light(), GLASS.light(), .62 * a);
                }
                g.ring(floor, UP, 1.2, .038, tint(GLASS.light(), .56 * a), 26);
                g.ring(floor, UP, 3, .026, tint(GLASS.body(), .24 * a), 32);
                g.line(core, floor, .038, tint(GLASS.body(), .72 * a));
            }
            case "visual:v20_frost_pop", "visual:v20_toxic_pop", "visual:v20_phantom_rend", "visual:v20_box_burst" -> {
                var c = id.endsWith("frost_pop") ? ICE : id.endsWith("toxic_pop") ? MIRE : GLASS;
                for (int i = 0; i < 8 && !s.full(); ++i) {
                    Vec3 axis = s.dir(i * Math.PI / 4);
                    Vec3 root = s.floor.add(axis.scale(s.r * .61 * u)).add(0, c == GLASS ? .79 : .06, 0);
                    Vec3 tip = root.add(axis.scale(.39 * s.r)).add(0, .32 + .73 * (1 - t), 0);
                    s.leaf(root, tip, rightOf(axis), .16, c.dark(), c.body(), c.light(), a);
                }
                if (c == MIRE) mushroom(s, s.floor, 1.24 * (1 - t));
                if (c == ICE) iceSpire(g, s.floor, .23, 1.45 * (1 - t), age, a);
                if (!id.endsWith("phantom_rend"))
                    shockRing(g, s.floor, s.r * u, .084, c.light(), c.body(), a * .82, 24);
                s.chips(at, 6, s.r, c.body(), c.light());
            }
            case "visual:v20_effigy" -> {
                // The actual lookalike is already a summon with the owner's costume.
                for (int i = 0; i < 4; ++i) {
                    Vec3 root = s.floor.add(s.dir(1.571 * i).scale(.39));
                    s.leaf(root, root.add(0, .15 + .048 * Math.sin(age * .23 + i), 0).add(s.dir(i).scale(.125)),
                            s.side, .057, SOUL.dark(), 0x677846, SOUL.body(), a * .62);
                }
            }
            case "visual:v20_crowstorm" -> {
                for (int i = 0; i < 11 && !s.full(); ++i) {
                    Vec3 axis = s.dir(2.4 * i + age * (.092 + .009 * (i % 3)));
                    Vec3 p = s.floor.add(axis.scale(s.r * (.47 + .23 * (i % 3))))
                            .add(0, .55 + .41 * Math.sin(i + age * .14), 0);
                    Vec3 flight = rightOf(axis);
                    s.leaf(p.subtract(flight.scale(.31)), p.add(flight.scale(.22)), axis, .13,
                            SOUL.dark(), 0x171F30, SOUL.light(), a);
                    for (int k = -1; k <= 1; k += 2) {
                        Vec3 tip = p.add(axis.scale(k * .46)).add(0, .27 * Math.sin(age * .8 + i), 0);
                        s.leaf(p, tip, flight, .148, SOUL.dark(), 0x151E25, SOUL.body(), a);
                    }
                    g.line(p, p.subtract(flight.scale(.55)), .052, tint(SOUL.body(), .51 * a));
                }
                g.ring(s.floor, UP, s.r, .043, tint(SOUL.body(), .52 * a), 44);
            }
            case "visual:v20_sky_warning" -> {
                g.ring(s.floor, UP, s.r, .051, tint(ARC.light(), a * .84), 44);
                g.ring(s.floor, UP, s.r * (1 - t), .066, tint(ARC.body(), a), 34);
                for (int i = 0; i < 4; ++i) {
                    Vec3 p = s.floor.add(s.dir(i * 1.571).scale(s.r));
                    bolt(g, p, p.add(0, .23 + .91 * t, 0), 5, .13, .043, ARC.dark(), ARC.body(), a, i + Math.floor(age));
                }
            }
            case "visual:v20_sky_strike", "visual:v20_emp" -> {
                boolean emp = id.endsWith("emp");
                if (!emp) bolt(g, s.floor.add(0, 8, 0), s.floor, 12, .54, .22, ARC.body(), ARC.light(), a, Math.floor(age));
                shockRing(g, s.floor, s.r * easeOut(unit(t * 2)), .113, ARC.light(), ARC.body(), a, 36);
                for (int i = 0; i < 7; ++i) {
                    Vec3 axis = s.dir(i * .8976);
                    Vec3 p = s.floor.add(axis.scale(s.r));
                    Vec3 top = p.add(0, emp ? .79 : .41, 0);
                    bolt(g, s.floor.add(0, .08, 0), p, 6, .19, .046, ARC.body(), ARC.light(), a, Math.floor(age) + i);
                    if (emp) s.spine(p, top, .142, .003, ARC.dark(), ARC.body(), ARC.light(), a);
                }
                s.chips(s.floor, 7, s.r * .7, ARC.body(), ARC.light());
            }
        }
    }

    static void box(Shot s, Vec3 p, double radius) {
        Vec3 last = p.add(s.dir(s.age * .31).scale(radius));
        for (int i = 1; i <= 4; ++i) {
            Vec3 next = p.add(s.dir(s.age * .31 + i * Math.PI / 2).scale(radius));
            Vec3 a = last.add(0, -radius, 0), b = next.add(0, -radius, 0);
            Vec3 c = next.add(0, radius, 0), d = last.add(0, radius, 0);
            s.g.surface(a, b, c, d, tint(0x130D30, s.a * .85), 0);
            s.g.line(a, b, .048, tint(GLASS.body(), s.a));
            s.g.line(a, d, .038, tint(GLASS.light(), s.a));
            s.g.line(c, d, .048, tint(GLASS.body(), s.a));
            s.g.line(a, c, .022, tint(GLASS.light(), s.a));
            last = next;
        }
    }

    static void face(Shot s, Vec3 p, double r) {
        Vec3 middle = p.add(s.f.scale(.15));
        for (int i = -1; i <= 1; i += 2) {
            Vec3 cheek = p.add(s.side.scale(i * r));
            Vec3 eye = middle.add(s.side.scale(i * r * .15));
            s.leaf(eye, cheek.add(0, .14, 0), UP, .11, SOUL.body(), SOUL.light(), SOUL.light(), s.a);
            s.spine(cheek, middle.add(0, -.59, 0), .147, .015, SOUL.dark(), SOUL.body(), SOUL.light(), s.a);
        }
    }
}
