package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.ClientStatusCounts;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.visual.ExpansionVisualsA.Shot;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Release poses stay at the caster, fields use the resolved shape and secondary hits use server events. */
final class SixHeroVisuals {
    record Colors(int dark, int body, int light) {}
    static final Colors ICE = new Colors(0x27578B, 0x66CBF4, 0xE6FEFF);
    static final Colors MIRE = new Colors(0x372347, 0x92BF31, 0xDBFF73);
    static final Colors SUN = new Colors(0x943E19, 0xF9972D, 0xFFF2A3);
    static final Colors GLASS = new Colors(0x50258B, 0xB486FF, 0xBAFBFF);
    static final Colors SOUL = new Colors(0x123831, 0x4CD88F, 0xCAFF9B);
    static final Colors ARC = new Colors(0x263CA0, 0x50A8FF, 0xE6FAFF);
    private SixHeroVisuals() {}

    static Colors colors(String hero) {
        return switch (hero) {
            case "stray" -> ICE;
            case "bogged" -> MIRE;
            case "parched" -> SUN;
            case "illusioner" -> GLASS;
            case "creeper" -> SOUL;
            case "charged_creeper" -> ARC;
            default -> null;
        };
    }

    static boolean hero(String hero) { return hero != null && colors(hero) != null; }

    static boolean handles(String hero, String id) {
        if (id == null || id.isEmpty() || !hero(hero)) return false;
        return switch (id) {
            case "frost_blight", "pierce_lance", "frost_overcharge", "icicle_hail", "permafrost_chain" -> hero.equals("stray");
            case "bog_venom", "bog_ambush", "mire_flask", "toxic_expunge", "piercing_barrage" -> hero.equals("bogged");
            case "solar_tap", "ricochet_slug", "mirage_strut", "vitrified_rain", "solar_barrage" -> hero.equals("parched");
            case "martial_poise", "pierce_prism", "mirror_sentinel", "phantom_rend", "magic_box_call" -> hero.equals("illusioner");
            case "harmless_effigy", "terrify_hiss", "gunpowder_siphon", "phosphor_reap", "creeper_crowstorm" -> hero.equals("creeper");
            case "relentless_storm", "thundering_smash", "frenzied_maul", "sky_splitter", "stormbringer_leap" -> hero.equals("charged_creeper");
            default -> false;
        };
    }

    static void basic(GpuSkillFx.Geometry g, String hero, long key, Vec3 at, Vec3 dir, double age) {
        Colors c = colors(hero);
        recordSmoothTrail(key, at, c == MIRE ? .028 : c == ICE ? .062 : .046, c.light, c.body, .56, c == SUN ? .12 : .21);
        if (c == GLASS) {
            Vec3 f = flatDir(dir), side = rightOf(f);
            Vec3 rib = side.scale(Math.cos(age * 1.8)).add(UP.scale(Math.sin(age * 1.8)));
            for (int i : new int[]{-1, 1})
                g.line(at.add(rib.scale(i * .1)), at.subtract(f.scale(.43)), .021, tint(c.light, .68));
        } else if (c == SOUL) {
            Vec3 tail = at.subtract(flatDir(dir).scale(.56));
            bolt(g, tail, at, 4, .07, .032, c.body, c.light, .7, age);
        }
    }

    static void impact(GpuSkillFx.Geometry g, String hero, Vec3 at, Vec3 heading, double age, double progress,
                       double alpha, boolean basic) {
        var s = new Shot(g, at, flatDir(heading), age, progress, alpha, basic ? .38 : .69);
        var c = colors(hero);
        // ArenaServer sends the victim's bounding-box centre for both skills and basic attacks.
        Vec3 p = at;
        if (c == ARC) claws(s, p, s.r);
        else if (c == SOUL) {
            for (int i = 0; i < 3; ++i) {
                Vec3 a = p.add(s.dir(i * 2.094).scale(.31));
                s.leaf(a, a.add(0, .86 - s.t * .3, 0).add(s.side.scale(.17)), s.side,
                        .14 * (1 - s.t), c.dark, c.body, c.light, s.a);
            }
        } else {
            s.chips(p, basic ? 3 : 6, s.r, c.body, c.light);
            Vec3 core = p.add(0, .22, 0);
            for (int i = 0; i < (basic ? 3 : 5); ++i) {
                Vec3 axis = s.dir(i * 2.4).add(0, i % 2 == 0 ? .65 : -.42, 0);
                Vec3 tip = core.add(axis.scale(s.r * (.24 + .72 * s.rise(3))));
                g.line(core.lerp(tip, s.t), tip, c == SUN ? .04 : .023, tint(c.light, s.a * (1 - s.t)));
            }
        }
    }

    static void action(GpuSkillFx.Geometry g, String hero, String id, int phase, Vec3 at, Vec3 dir,
                       double age, double progress, double alpha) {
        if (phase == Wire.CUE_IMPACT) {
            impact(g, hero, at, dir, age, progress, alpha, false);
            return;
        }
        boolean charging = phase == Wire.CUE_WINDUP;
        var s = new Shot(g, at, flatDir(dir), age, progress, alpha, 1);
        Colors c = colors(hero);
        double u = charging ? s.t : 1 - s.t;
        Vec3 grip = s.point(.62, .24, 1.11);
        switch (id) {
            case "pierce_lance", "permafrost_chain", "frost_overcharge", "frost_blight", "icicle_hail" -> {
                // Ultra-subtle single frost-mote glint at weapon hand (ZERO cheap 3-pronged forks or 4-leaf cones on Stray's body!)
                s.chips(grip, 2, .18, c.body, c.light);
            }
            case "vitrified_rain", "sky_splitter" -> {
                for (int i = -1; i <= 1; ++i) {
                    Vec3 tip = grip.add(s.side.scale(.26 * i)).add(0, .63 + (charging ? u : s.t) * .8, 0);
                    if (c == ARC) bolt(g, grip, tip, 5, .13, .04, c.body, c.light, s.a, age + i);
                    else s.spine(grip, tip, .083, .003, c.dark, c.body, c.light, s.a);
                }
            }
            case "mire_flask", "bog_venom", "bog_ambush", "toxic_expunge", "piercing_barrage" -> {
                // Bogged (#15a): Bespoke mushroom-planter cast cues (Q spore pod, W blowgun thorn-dart, E bouncy cap mist, R radiant crown)
                if (id.equals("bog_ambush")) {
                    mushroom(s, grip, 0.42);
                } else if (id.equals("mire_flask")) {
                    Vec3 muzzle = grip.add(s.f.scale(0.45));
                    g.ring(muzzle, s.f, 0.24 + 0.16 * u, 0.045, tint(MIRE.light, s.a * 0.92), 14);
                    s.spine(grip, muzzle.add(s.f.scale(0.65)), 0.07, 0.004, MIRE.dark, MIRE.body, MIRE.light, s.a);
                } else if (id.equals("toxic_expunge")) {
                    shockRing(g, s.floor.add(0, 0.08, 0), 0.72 + 0.45 * u, 0.09, MIRE.light, 0x8E42E8, s.a * 0.85, 18);
                } else {
                    for (int i = 0; i < 6; ++i) {
                        Vec3 axis = s.dir(i * 1.047 + age * 0.12);
                        Vec3 root = s.floor.add(axis.scale(0.42)).add(0, 0.95, 0);
                        crystal(g, root.add(0, 0.45 * u, 0), 0.09, 0.14, MIRE.light, s.a * 0.88, 2);
                    }
                }
            }
            case "ricochet_slug", "solar_barrage", "solar_tap", "mirage_strut" -> {
                boolean strut = id.equals("mirage_strut");
                for (int i = 0; i < 2; ++i) {
                    Vec3 p = s.point(strut ? -.11 : .75, i == 0 ? .31 : -.31, strut ? .13 : 1.09);
                    Vec3 tip = p.add(s.f.scale(strut ? -.9 : .36 + .43 * u));
                    s.leaf(p, tip, UP, .16, c.dark, c.body, c.light, s.a);
                    s.leaf(p, tip, s.side, .115, c.body, c.light, c.light, s.a);
                    s.chips(p, 3, .42, c.body, c.light);
                    if (id.equals("ricochet_slug")) break;
                }
            }
            case "pierce_prism", "martial_poise", "phantom_rend", "mirror_sentinel", "magic_box_call" -> {
                if (id.equals("magic_box_call")) SixHeroSignatures.box(s, grip, .26 + .18 * u);
                else for (int i = 0; i < 5; ++i) {
                    Vec3 axis = s.dir(i * 1.257 + age * .11);
                    Vec3 a = grip.add(axis.scale(.15 + .48 * (id.equals("phantom_rend") ? 1 - s.t : s.t)));
                    s.leaf(a.add(0, -.29, 0), a.add(0, .42, 0), rightOf(axis), .108, c.dark, c.body, c.light, s.a);
                }
            }
            case "terrify_hiss", "harmless_effigy", "phosphor_reap", "gunpowder_siphon", "creeper_crowstorm" -> {
                boolean hiss = id.equals("terrify_hiss");
                Vec3 p = s.point(.45 + (hiss ? s.t * .72 : 0), 0, 1.18);
                if (hiss) SixHeroSignatures.face(s, p, .46 + .15 * s.t);
                else for (int i = 0; i < 5; ++i) {
                    Vec3 axis = s.dir(i * 1.257 + age * .095);
                    Vec3 foot = s.floor.add(axis.scale(.78 - .28 * u));
                    Vec3 bend = foot.add(rightOf(axis).scale(.4)).add(0, .58, 0);
                    s.leaf(foot, bend, axis, .155, c.dark, c.body, c.light, s.a);
                    s.leaf(bend, p, rightOf(axis), .12, c.dark, c.body, c.light, s.a);
                }
            }
            case "thundering_smash", "relentless_storm", "stormbringer_leap", "frenzied_maul" -> {
                claws(s, grip, .68);
                for (int i = 0; i < 3; ++i)
                    bolt(g, s.floor.add(s.dir(2.094 * i + age * .11).scale(.74)), grip,
                            6, .16, .05, c.body, c.light, s.a, i + Math.floor(age));
            }
        }
    }

    static void claws(Shot s, Vec3 p, double reach) {
        for (int i = -1; i <= 1; ++i) {
            Vec3 root = p.add(s.side.scale(i * .17)).add(0, .49 - s.t * .34, 0);
            Vec3 tip = root.add(s.f.scale(reach * .44)).add(s.side.scale(.24)).add(0, -reach, 0);
            s.leaf(root, tip, s.side, .072, ARC.dark, ARC.body, ARC.light, s.a);
            bolt(s.g, root, tip, 5, .054, .022, ARC.body, ARC.light, s.a, i + Math.floor(s.age));
        }
    }

    static void mushroom(Shot s, Vec3 p, double h) {
        Vec3 stem = p.add(0, h * .66, 0), brim = p.add(0, h * .55, 0);
        s.spine(p, stem, .125 * h, .075 * h, 0x663958, 0xD6B881, MIRE.light, s.a);
        s.spine(brim, brim.add(0, h * .12, 0), h * .29, h * .49, MIRE.dark, 0x7C458D, MIRE.light, s.a);
        s.spine(brim.add(0, h * .12, 0), p.add(0, h, 0), h * .49, .08 * h, MIRE.dark, MIRE.body, MIRE.light, s.a);
    }

    static void field(GpuSkillFx.Geometry g, String id, JsonObject area, Vec3 at, Vec3 dir,
                      double age, float alpha, boolean tail) {
        field(g, id, area, at, dir, null, 0F, age, alpha, tail);
    }

    static void field(GpuSkillFx.Geometry g, String id, JsonObject area, Vec3 at, Vec3 dir,
                      Entity actor, float partial, double age, float alpha, boolean tail) {
        double delay = ClientRoster.number(area, "delay", 0);
        double length = Math.max(1, ClientRoster.number(area, "duration", 1) - delay);
        boolean warn = age < delay;
        double t = warn ? age / delay : (age - delay) / length;
        var s = new Shot(g, area, at.add(0, .046, 0), at, flatDir(dir), dir, age - delay, t, alpha, warn, tail);
        switch (id) {
            case "pierce_lance" -> {
                // HeroRecipeVfx (vfx/recipes/stray.json) renders the main locked glacial beam; only propel a 3D ice-lance head along it!
                if (!tail) {
                    Colors c = ICE;
                    double width = Math.clamp(ClientRoster.number(area, "radius", s.half), .09, .69);
                    boolean mobile = "projectile".equals(ClientRoster.string(area, "anchor", ""));
                    Vec3 root = mobile ? at : s.point(0, 0, .91);
                    Vec3 tip = mobile ? at : root.add(s.f.scale(s.len));
                    Vec3 head = mobile ? tip : root.lerp(tip, easeOut(Math.min(1, s.age / 3.0)));
                    missile(s, head, s.f, c, width * .52);
                }
            }
            case "permafrost_chain" -> {
                // Stray R: Thrown 3D Glacial War-Spear leading in front, with the 3D frost-crystal chain attached STRICTLY
                // to the REAR TAIL / POMMEL of the spear shaft back to Stray's right throwing hand (NEVER a left-arm hook!)
                Colors c = ICE;
                boolean mobile = "projectile".equals(ClientRoster.string(area, "anchor", ""));
                Vec3 handOrigin = null;
                if (actor != null) {
                    handOrigin = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                            actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.RIGHT_HAND, partial);
                    if (handOrigin == null) {
                        handOrigin = actor.getPosition(partial).add(s.side.scale(-0.32)).add(0, 1.08, 0);
                    }
                }
                if (handOrigin == null) handOrigin = s.point(0.28, -0.28, 1.02);
                Vec3 fixedRoot = s.point(0, 0, .95);
                Vec3 maxTip = fixedRoot.add(s.f.scale(s.len));
                double flyFrac = mobile ? 1.0 : easeOut(Math.min(1.0, Math.max(0.08, s.age / 4.8)));
                Vec3 spearTip = mobile ? at.add(0, .95, 0) : fixedRoot.lerp(maxTip, flyFrac);
                double fadeA = s.a * (tail ? unit((1 - s.t) * 2.5) : 1.0);
                drawStraySpearWithTailChain3D(g, handOrigin, spearTip, s.f, s.side, fadeA, c);
            }
            case "icicle_hail", "vitrified_rain", "mire_flask" -> {
                Colors c = id.equals("icicle_hail") ? ICE : id.equals("mire_flask") ? MIRE : SUN;
                double interval = Math.max(1, ClientRoster.number(area, "every", 20));
                double pulse = tail ? 0 : 1 - unit((s.age % interval) / 6.5);
                if (warn) {
                    s.g.ring(s.floor, UP, s.r, .052, tint(c.body, .78 * alpha), 40);
                    s.g.ring(s.floor, UP, s.r * (.95 - .8 * s.t), .036, tint(c.light, .65 * alpha), 32);
                    if (c == MIRE) mushroom(s, s.floor.add(0, (1 - s.t) * 2.3, 0), .68);
                    return;
                }
                // A fresh wave of hail and glass sand lands on each damage beat. Stop spawning on expiry.
                pool(s, c, pulse);
                if (c == ICE) {
                    // Glacial frost-field outer shimmer rim + rotating inner cryo ring (strictly inside s.r)
                    shockRing(g, s.floor.add(0, .06, 0), Math.max(.1, s.r - .07), .14, c.light, c.body, s.a * (.72 + .24 * pulse), 36);
                    shockRing(g, s.floor.add(0, .07, 0), s.r * .56, .09, 0xF2FDFF, c.light, s.a * (.55 + .25 * pulse), 28);
                    // Dense sky-falling angled 3D icicle lances + impact shatter rings + frozen glacial floor spires!
                    double maxFoot = Math.max(.2, s.r - .62);
                    for (int i = 0; i < 18 && !s.full(); ++i) {
                        Vec3 axis = s.dir(i * 2.39996 + (i % 3) * .17);
                        Vec3 foot = s.floor.add(axis.scale(maxFoot * (.16 + .78 * ((i * 7) % 11) / 10.0)));
                        double h = .48 + .32 * (i % 3) / 2.0 + .22 * pulse;
                        s.spine(foot, foot.add(axis.scale(.14)).add(0, h, 0), .125, .004, c.dark, c.body, c.light, s.a * .92);
                        if (tail) continue;
                        double fly = (s.age / 7.5 + i * .137) % 1;
                        Vec3 windOff = s.side.scale(.20 * (1 - fly)).add(axis.scale(.10 * (1 - fly)));
                        Vec3 tipPos = foot.add(0, (1 - fly) * 4.4, 0).add(windOff);
                        Vec3 tailPos = tipPos.add(0, .86, 0).add(s.side.scale(.08)).add(axis.scale(.04));
                        double fa = s.a * unit(fly * 6.0);
                        s.spine(tailPos, tipPos, .088, .003, c.dark, c.body, 0xF4FEFF, fa);
                        s.g.line(tailPos.add(0, .38, 0), tipPos, .026, tint(0xE8FCFF, fa * .72));
                        if (fly > .82) {
                            double burst = (fly - .82) / .18;
                            shockRing(g, foot.add(0, .08, 0), .12 + .34 * burst, .065, 0xF4FEFF, c.body, s.a * (1 - burst) * .88, 12);
                        }
                    }
                    return;
                }
                for (int i = 0; i < (c == MIRE ? 6 : 12) && !s.full(); ++i) {
                    Vec3 axis = s.dir(i * 2.39996);
                    Vec3 foot = s.floor.add(axis.scale(s.r * (.27 + .58 * (i % 5) / 4)));
                    if (c == MIRE) {
                        mushroom(s, foot, (.45 + .19 * Math.sin(1.42 * i + s.age * .14)) * (.55 + .45 * s.rise(7)));
                        double floatAge = (s.age / 18 + i * .21) % 1;
                        if (!tail) crystal(g, foot.add(0, .32 + floatAge * .74, 0), .094, .15, c.light,
                                s.a * Math.sin(floatAge * Math.PI), 0);
                    } else {
                        double h = .18 * (.6 + pulse);
                        s.spine(foot, foot.add(axis.scale(.14)).add(0, h, 0), .127, .003, c.dark, c.body, c.light, s.a);
                        if (tail) continue;
                        double fly = (s.age / 6 + i * .165) % 1;
                        Vec3 p = foot.add(0, (1 - fly) * 2.8, 0).add(axis.scale(.38 * (1 - fly)));
                        Vec3 top = p.add(0, .59, 0).add(axis.scale(.08));
                        s.spine(top, p, .034, .003, c.dark, c.body, c.light,
                                s.a * unit(fly * 5));
                    }
                }
            }
            case "phosphor_reap" -> {
                double x = s.len * .5, z = s.half;
                Vec3 prev = s.point(x, 0, 0);
                for (int i = 1; i <= 36; ++i) {
                    Vec3 p = s.point(x * Math.cos(i * Math.PI / 18), z * Math.sin(i * Math.PI / 18), 0);
                    s.g.line(prev, p, .046, tint(SOUL.body, s.a * (warn ? .68 : .52)));
                    prev = p;
                }
                // Highlight inner silence core band distinctly!
                shockRing(s.g, s.floor.add(0, 0.08, 0), Math.min(x, z) * 0.48, 0.075, SOUL.light, 0x0B2418, s.a * (warn ? 0.65 : 0.85), 24);
                if (warn) return;
                // Sweeping glowing phosphor scythe blade ribbon cleanly bounded inside ellipse!
                shockArc(s.g, s.floor.add(0, 0.55, 0), s.f, s.side, Math.min(x, z) * 0.84, 1.35, 0.24,
                        SOUL.light, SOUL.body, s.a * 0.94, 24);
                for (int j = 0; j < 11; ++j) {
                    double a = unit(s.t * 1.32 - j * .035) * Math.PI - Math.PI / 2;
                    Vec3 p = s.point(x * Math.cos(a), z * Math.sin(a), .48);
                    Vec3 q = s.point((x - .72) * Math.cos(a) - .44, (z - .52) * Math.sin(a), .78);
                    s.leaf(q, p, s.side, .34, 0x081810, SOUL.body, SOUL.light, s.a * (1 - j * .064));
                }
            }
            // Wave directions, patrol route, delayed sky impact and their end times are server events.
            default -> {}
        }
    }

    static void pool(Shot s, Colors c, double pulse) {
        Vec3 p = s.floor.add(s.f.scale(s.r));
        for (int i = 1; i <= 32 && !s.full(); ++i) {
            Vec3 q = s.floor.add(s.dir(i * Math.PI / 16).scale(s.r));
            s.g.surfaceGradient(s.floor, p, q, s.floor,
                    tint(c.dark, s.a * .12), tint(c.body, s.a * (.2 + .19 * pulse)),
                    tint(c.body, s.a * (.2 + .19 * pulse)), tint(c.dark, s.a * .12), 0);
            s.g.line(p, q, .041, tint(c.light, s.a * (.48 + .35 * pulse)));
            p = q;
        }
    }

    static void missile(Shot s, Vec3 head, Vec3 f, Colors c, double width) {
        Vec3 stock = head.subtract(f.scale(width * 4.8));
        s.spine(stock, head, width * .66, .004, c.dark, c.body, c.light, s.a);
        Vec3 keel = c == GLASS ? s.side.scale(Math.sin(s.age)).add(UP.scale(Math.cos(s.age))) : s.side;
        s.leaf(stock, head, keel, width, c.body, c.light, c.light, s.a);
        if (c == ICE) s.leaf(stock, head, UP, width, c.dark, c.body, c.light, s.a);
    }

    static void chain(Shot s, Vec3 a, Vec3 b, double alpha) {
        int n = Math.clamp((int)(b.distanceTo(a) / .41), 2, 26);
        for (int i = 0; i < n && !s.full(); ++i) {
            Vec3 p = a.lerp(b, (double)i / n), q = a.lerp(b, (i + 1d) / n);
            Vec3 c = p.lerp(q, .5), axis = (i % 2 == 0 ? s.side : UP).scale(.118);
            Vec3 high = c.add(axis), low = c.subtract(axis);
            s.g.line(p, high, .058, tint(ICE.body, alpha));
            s.g.line(high, q, .04, tint(ICE.light, alpha));
            s.g.line(q, low, .058, tint(ICE.body, alpha));
            s.g.line(low, p, .039, tint(ICE.light, alpha));
        }
    }

    static boolean status(String id) {
        return switch (id) {
            case "stray_blight_v20", "bogged_venom_v20", "illusion_spear_v20", "volicreeper_wound_v20",
                    "volicreeper_storm_v20", "volicreeper_rush_v20", "volicreeper_stormform_v20",
                    "stray_overcharge_v20", "stray_tempo_v20", "creeper_lurk_v20", "bogged_barrage_v20",
                    "bogged_ambush_as_v20", "parched_as_v20", "parched_strut_v20" -> true;
            default -> false;
        };
    }

    // Never infer third-party stacks from target health or the public status lease.
    static void marks(GpuSkillFx.Geometry g, Minecraft client, long now, float partial) {
        if (client.level == null || client.player == null) return;
        SkinEffects.clear();
        int limit = Math.min(g.limit, g.quads.size() + 420);
        for (int id : ClientStatusCounts.privateEntities()) {
            if (g.quads.size() >= limit) break;
            if (!(client.level.getEntity(id) instanceof LivingEntity actor) || actor.isSpectator() || !actor.isAlive()
                    || actor.position().distanceToSqr(g.eye) > 48 * 48 || !CombatVisibility.feedback(client, actor)) continue;
            int frost = ClientStatusCounts.privateCount(id, "stray_blight_v20");
            int venom = ClientStatusCounts.privateCount(id, "bogged_venom_v20");
            int spears = ClientStatusCounts.privateCount(id, "illusion_spear_v20");
            if (frost + venom + spears <= 0) continue;
            var s = new Shot(g, actor.getPosition(partial), flatDir(actor.getViewVector(partial)), now / 50_000_000d, 0, .88, .43);
            if (frost > 0) crown(s, actor.getBbHeight(), frost, ICE);
            if (venom > 0) crown(s, actor.getBbHeight(), venom, MIRE);
            if (spears > 0) crown(s, actor.getBbHeight(), spears, GLASS);
        }
    }

    static void crown(Shot s, double h, int stacks, Colors c) {
        boolean full = c == MIRE && stacks >= 5;
        Vec3 p = s.at.add(0, full ? h + .19 : h * .69, 0);
        if (full) mushroom(s, p, .51);
        int n = Math.min(stacks, c == ICE ? 3 : c == MIRE ? 5 : 8);
        for (int i = 0; i < n; ++i) {
            Vec3 axis = s.dir(2 * Math.PI * i / n);
            Vec3 root = p.add(axis.scale(full ? .12 : .26));
            Vec3 tip = root.add(axis.scale(.24)).add(0, full ? .31 + .048 * Math.sin(s.age * .25 + i) : .23, 0);
            s.leaf(root, tip, rightOf(axis), full ? .103 : .067, c.dark, c.body, c.light, s.a);
            if (full) s.g.line(root, tip, .043, tint(MIRE.light, .91));
        }
    }

    static void buff(GpuSkillFx.Geometry g, Entity actor, String id, double age, double fade, float partial) {
        Vec3 p = actor.getPosition(partial);
        var s = new Shot(g, p, flatDir(actor.getViewVector(partial)), age, 0, .76 * fade, .55);
        switch (id) {
            case "volicreeper_storm_v20", "volicreeper_stormform_v20", "volicreeper_rush_v20" -> {
                boolean giant = id.equals("volicreeper_stormform_v20");
                if (id.equals("volicreeper_storm_v20") && ClientStatusCounts.count(actor.getId(), id) < 5) return;
                for (int i = -1; i <= 1; i += 2) {
                    Vec3 a = s.point(-.28, i * (giant ? .71 : .49), .19);
                    Vec3 b = s.point(.13, i * (giant ? .68 : .42), giant ? 1.85 : 1.43);
                    bolt(g, a, b, 7, .18, giant ? .065 : .034, ARC.body, ARC.light, s.a, i + Math.floor(age * .7));
                }
            }
            case "volicreeper_wound_v20" -> claws(s, p.add(0, actor.getBbHeight() * .7, 0), .38);
            case "stray_overcharge_v20" -> {
                // Stray W 5s Frost-Evolution Weapon Sheen: sleek frost crystal glint strictly along Stray's ice spearhead (NO cheap torso cones or foot circle!)
                Vec3 tip = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.WEAPON_TIP, partial);
                Vec3 base = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.WEAPON_BASE, partial);
                if (tip == null) tip = s.point(.68, -.32, 1.18);
                if (base == null) base = tip.subtract(s.f.scale(.85));
                double pulse = .82 + .18 * Math.sin(age * .34);
                g.line(base.lerp(tip, .35), tip, .052, tint(ICE.body, s.a * .78 * pulse));
                g.line(base.lerp(tip, .55), tip, .024, tint(0xF2FEFF, s.a * .95));
                crystal(g, tip, .085 * pulse, .14 * pulse, 0xE6FDFF, s.a * .88, 2);
            }
            case "parched_strut_v20", "parched_as_v20", "stray_tempo_v20", "bogged_ambush_as_v20", "bogged_barrage_v20" -> {
                Colors c = id.startsWith("parched") ? SUN : id.startsWith("stray") ? ICE : MIRE;
                for (int i = -1; i <= 1; i += 2) {
                    Vec3 a = s.point(.09, i * .34, .18);
                    s.leaf(a, a.add(s.f.scale(-.62 - .16 * Math.sin(age * .56))).add(0, .18, 0),
                            UP, .061, c.dark, c.body, c.light, s.a);
                }
            }
            // Entry and exit are driven by actual changes in the status, not lease refreshes.
            case "creeper_lurk_v20" -> { }
        }
    }

    /**
     * Renders Stray's R (永冻锁链) as a sculpted 3D Glacial War-Spear flying ahead, with a 3D interlocking
     * ice-crystal chain tethered strictly to the REAR POMMEL / TAIL of the spear back to Stray's throwing hand!
     */
    static void drawStraySpearWithTailChain3D(GpuSkillFx.Geometry g, Vec3 handOrigin, Vec3 spearTip,
                                              Vec3 fallbackFwd, Vec3 fallbackSide, double alpha, Colors c) {
        if (alpha < 0.02 || g.quads.size() + 32 >= g.limit) return;
        Vec3 delta = spearTip.subtract(handOrigin);
        double totalDist = delta.length();
        Vec3 dir = totalDist > 1e-4 ? delta.scale(1.0 / totalDist)
                : (fallbackFwd.lengthSqr() > 1e-4 ? fallbackFwd.normalize() : new Vec3(0, 0, 1));
        Vec3 side = rightOf(dir);
        if (side.lengthSqr() < 1e-4) side = fallbackSide;

        // Spear body length (1.52m full spear; scales smoothly down only right as it leaves the hand!)
        double spearLen = Math.min(1.52, Math.max(0.42, totalDist * 0.68));
        Vec3 spearButt = spearTip.subtract(dir.scale(spearLen));
        Vec3 collar = spearTip.subtract(dir.scale(spearLen * 0.36));

        // 1. Sculpted 3D Glacial War-Spear (diamond ice spearhead + twin frost barbs + faceted cyan shaft + tail pommel ring)
        spear(g, spearButt, spearTip, 1.35, c.dark, c.body, c.light, 0xFFFFFF, alpha * 0.98);
        for (int sgn : new int[]{-1, 1}) {
            Vec3 barbOut = collar.add(side.scale(sgn * 0.24)).add(dir.scale(0.08));
            Vec3 barbBack = collar.subtract(dir.scale(0.22)).add(side.scale(sgn * 0.30));
            g.line(collar.add(dir.scale(0.22)), barbOut, 0.048, tint(c.light, alpha * 0.95));
            g.line(barbOut, barbBack, 0.036, tint(c.body, alpha * 0.90));
        }
        // Glowing frost pommel ring at the tail end of the spear where the chain attaches!
        g.ring(spearButt, dir, 0.11, 0.032, tint(0xF0FEFF, alpha * 0.96), 10);

        // 2. 3D Interlocking Frost-Crystal Chain from Stray's throwing hand STRICTLY to the spear's tail butt!
        double chainDist = handOrigin.distanceTo(spearButt);
        if (chainDist > 0.14) {
            metalChain3D(g, handOrigin, spearButt, 0.26, 0.035, 0x0B2D48, 0x4CD6FF, 0xF2FDFF, alpha * 0.96, false);
        }
    }
}
