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
                    "visual:v20_thunder_chain", "visual:v20_siphon", "visual:v20_hiss" -> true;
            default -> false;
        };
    }
    static boolean persistent(String id) {
        return switch (id) {
            case "visual:v20_effigy", "visual:v20_crowstorm", "visual:v20_sky_warning",
                    "visual:v20_siphon_ring", "visual:v20_frost_chain_zone" -> true;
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
                // Parched Q (#16a): Superheated spinning solar-glass slug + incandescent prism halo ending EXACTLY at live server head!
                var c = id.endsWith("sun_cast") ? SUN : GLASS;
                Vec3 dir = data.normalize();
                Vec3 head = at.lerp(end, t);
                Vec3 tail = at.lerp(end, Math.max(0, t - .24));
                if (c == SUN) {
                    spear(g, tail, head, 0.95, 0x8A320C, 0xFF941E, 0xFFF6A8, 0xFFFFFF, a);
                    if (tail.distanceTo(head) > 0.28) {
                        g.ring(head.subtract(dir.scale(0.24)), dir, 0.26, 0.045, tint(0xFFE678, a * 0.92), 14);
                        crystal(g, head.subtract(dir.scale(0.18)), 0.14, 0.18, 0xFFFCE0, a, 2);
                    }
                } else {
                    g.line(tail, head, .071, tint(c.body(), .49 * a));
                    g.line(tail, head, .024, tint(c.light(), a));
                    missile(s, head, dir, c, .185);
                }
            }
            case "visual:v20_frost_chain" -> {
                // Thrown 3D glacial war-spear embedded in victim (end), with 3D ice-crystal chain tethered strictly to the spear's TAIL pommel!
                SixHeroVisuals.drawStraySpearWithTailChain3D(g, at, end, s.f, s.side, a, ICE);
                s.chips(end, 4, .54, ICE.body(), ICE.light());
            }
            case "visual:v20_toxic_dart", "visual:v20_ricochet", "visual:v20_prism_transfer" -> {
                var c = id.endsWith("dart") ? MIRE : id.endsWith("ricochet") ? SUN : GLASS;
                if (c == SUN) {
                    // Parched Q Refracted Solar-Glass Crit Beam (#16a): blazing plasma beam + shattering lens-flare crystal!
                    lolPlasmaLaser(g, at, end, 0.22 * (1 - 0.3 * t), age, 0xFF8C1E, 0xFFFFD8, a, true);
                    crystal(g, at, 0.28 * (1 - 0.4 * t), 0.44 * (1 - 0.4 * t), 0xFFF6B0, a, 2);
                    s.chips(at, 6, .75, c.body(), c.light());
                } else {
                    g.line(at, end, .025, tint(c.light(), .56 * a));
                    g.line(at, end, .092, tint(c.body(), .37 * a));
                    Vec3 head = at.lerp(end, unit(t * 2.25));
                    if (t < .53) missile(s, head, data.normalize(), c, c == GLASS ? .134 : .091);
                }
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
            case "visual:v20_hiss" -> {
                // Creeper Q: expanding spectral dread screech waves + terrifying face flash on target!
                Vec3 dir = s.f;
                for (int w = 0; w < 3; w++) {
                    double frac = unit(t * 1.45 - w * 0.22);
                    Vec3 pos = at.lerp(end, frac);
                    double rad = 0.28 + frac * 0.52;
                    g.ring(pos, dir, rad, 0.068, tint(SOUL.light(), a * (1.0 - frac * 0.45)), 16);
                    g.ring(pos, dir, rad * 0.72, 0.042, tint(0x163820, a * 0.75), 14);
                }
                g.line(at, end, 0.085, tint(SOUL.body(), a * 0.55));
                face(s, end.add(0, 0.35, 0), 0.56 * (0.6 + 0.4 * u));
                shockRing(g, end.add(0, -0.5, 0), 1.45 * u, 0.095, SOUL.light(), 0x10281A, a * 0.85, 22);
            }
            case "visual:v20_siphon_ring" -> {
                // Creeper W: persistent dark-emerald draining boundary & ground shadow swirls
                double pulse = 0.78 + 0.22 * Math.sin(age * 0.32);
                shockRing(g, s.floor.add(0, 0.05, 0), s.r, 0.09, SOUL.light(), 0x0C2216, a * 0.75 * pulse, 36);
                g.ring(s.floor.add(0, 0.08, 0), UP, s.r * (1.0 - ((age * 0.055) % 1.0)), 0.065,
                        tint(SOUL.body(), a * 0.62), 28);
                for (int i = 0; i < 6; i++) {
                    double ang = i * Math.TAU / 6.0 - age * 0.14;
                    Vec3 rim = s.floor.add(Math.cos(ang) * s.r * 0.92, 0.25, Math.sin(ang) * s.r * 0.92);
                    Vec3 inward = s.floor.add(Math.cos(ang + 0.45) * s.r * 0.45, 0.42, Math.sin(ang + 0.45) * s.r * 0.45);
                    g.line(rim, inward, 0.055, tint(0x1A5A32, a * 0.58));
                }
            }
            case "visual:v20_siphon" -> {
                // Source is the victim. Vivid emerald-phosphor drain orbs flow into the caster!
                Vec3 last = at;
                for (int i = 1; i <= 11; ++i) {
                    double v = i / 11d;
                    Vec3 p = at.lerp(end, v).add(0, -.31 * Math.sin(v * Math.PI), 0);
                    double flash = unit(1 - 4 * Math.abs(t - v));
                    g.line(last, p, .078 + flash * .072, tint(SOUL.body(), .85 * a));
                    g.line(last, p, .028 + flash * .038, tint(SOUL.light(), a));
                    last = p;
                }
                Vec3 orb = at.lerp(end, unit(t * 1.15)).add(0, -0.28 * Math.sin(unit(t * 1.15) * Math.PI), 0);
                crystal(g, orb, 0.14, 0.18, SOUL.light(), a * 0.92, 2);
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
                // Creeper R (#5a): Heavy swirling dark-emerald & pitch-black rolling nightmare fog/mist curtains + phosphor ribbons + articulated 3D crows!
                double r = Math.max(2.0, s.r);
                // 1. Dark rolling ground-hugging abyssal green-black fog disc + double perimeter mist walls
                SculptedVfxProps.capDisc(g, s.floor, 18, 0.03, r * 0.96, age * 0.05, 0x050C08, 0x10301C, a * 0.72, 0);
                SculptedVfxProps.frustumBand(g, s.floor, 16, 0.04, r * 0.94, 2.05, r * 0.96, age * 0.07, 0x06120B, 0x1B5430, a * 0.42, 2);
                SculptedVfxProps.frustumBand(g, s.floor, 14, 0.12, r * 0.66, 1.65, r * 0.78, -age * 0.09, 0x081C12, 0x267A44, a * 0.34, 2);
                shockRing(g, s.floor.add(0, 0.06, 0), r, 0.18, 0x248A48, 0x050B08, a * 0.90, 36);
                // 2. 6 wide billowing translucent swirling dark-green/black fog curtains sweeping through the storm!
                for (int band = 0; band < 6 && !s.full(); band++) {
                    double baseAng = band * Math.TAU / 6.0 + age * (0.14 + (band % 3) * 0.04);
                    double bh = 0.18 + (band % 3) * 0.48;
                    double br = r * (0.36 + (band % 3) * 0.24);
                    Vec3 prev = null;
                    for (int k = 0; k <= 6; k++) {
                        double f = k / 6.0;
                        double ang = baseAng + f * 1.75;
                        Vec3 cur = s.floor.add(Math.cos(ang) * br, bh + 0.18 * Math.sin(age * 0.24 + k + band), Math.sin(ang) * br);
                        if (prev != null) {
                            double fade = Math.sin(f * Math.PI);
                            int lowCol = (band % 2 == 0) ? 0x07140E : 0x103620;
                            g.surfaceGradient(prev, cur, cur.add(0, 0.85, 0), prev.add(0, 0.85, 0),
                                    tint(lowCol, a * 0.64 * fade), tint(lowCol, a * 0.64 * fade),
                                    tint(0x28844A, 0.0), tint(0x28844A, 0.0), 2);
                        }
                        prev = cur;
                    }
                }
                // 3. Dense hovering dark-green & obsidian shadow-smoke puffs rising inside the radius
                for (int m = 0; m < 10 && !s.full(); m++) {
                    double ang = m * Math.TAU / 10.0 + age * (0.065 + 0.015 * (m % 3));
                    double puffR = 0.56 + 0.16 * (m % 3);
                    double mr = Math.max(0.4, (r - puffR - 0.14) * (0.32 + 0.64 * ((m * 0.37) % 1.0)));
                    double my = 0.45 + 0.48 * Math.sin(age * 0.16 + m * 1.4);
                    Vec3 mp = s.floor.add(Math.cos(ang) * mr, my, Math.sin(ang) * mr);
                    roundSmokePuff3D(g, mp, puffR, puffR * 0.72, 0x08100C, 0x164E2A, a * 0.72);
                }
                // 4. Swirling helical emerald-black storm ribbons
                for (int ribbon = 0; ribbon < 3 && !s.full(); ribbon++) {
                    double baseAng = ribbon * Math.TAU / 3.0 + age * 0.22;
                    Vec3 prev = null;
                    for (int k = 0; k <= 8; k++) {
                        double frac = k / 8.0;
                        double ang = baseAng + frac * 2.4;
                        double rad = (r - 0.18) * (0.40 + 0.56 * frac);
                        Vec3 cur = s.floor.add(Math.cos(ang) * rad, 0.25 + frac * 1.75, Math.sin(ang) * rad);
                        if (prev != null) {
                            g.line(prev, cur, 0.12 * (1.0 - frac * 0.35), tint(0x0B1E14, a * 0.78));
                            g.line(prev, cur, 0.05, tint(SOUL.light(), a * 0.82));
                        }
                        prev = cur;
                    }
                }
                // 5. Sculpted articulated 3D flapping shadow-crows with phosphor-emerald trails (#8b)!
                for (int i = 0; i < 9 && !s.full(); ++i) {
                    Vec3 axis = s.dir(2.4 * i + age * (.102 + .011 * (i % 3)));
                    Vec3 p = s.floor.add(axis.scale((r - 0.62) * (.42 + .24 * (i % 3))))
                            .add(0, .82 + .54 * Math.sin(i + age * .16), 0);
                    Vec3 flight = rightOf(axis);
                    SculptedVfxProps.sculptedSpectralCrow(g, p, flight, axis, age * 0.88 + i * 1.35, a);
                    g.line(p.subtract(flight.scale(0.28)), p.subtract(flight.scale(.86)), .052, tint(SOUL.body(), .68 * a));
                }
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
