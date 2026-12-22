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
            case "pierce_lance", "permafrost_chain", "frost_overcharge", "frost_blight" -> {
                Vec3 tip = grip.add(s.f.scale(.34 + .78 * u));
                s.spine(grip.add(s.f.scale(-.58)), tip, .056 + .08 * u, .004, c.dark, c.body, c.light, s.a);
                for (int i = 0; i < 4; ++i) {
                    Vec3 rib = s.side.scale(Math.cos(i * 1.571 + age * .18)).add(UP.scale(Math.sin(i * 1.571 + age * .18)));
                    s.leaf(grip.add(rib.scale(.38 - .18 * u)), tip, rib, .12 + .05 * u, c.dark, c.body, c.light, s.a);
                }
            }
            case "icicle_hail", "vitrified_rain", "sky_splitter" -> {
                for (int i = -1; i <= 1; ++i) {
                    Vec3 tip = grip.add(s.side.scale(.26 * i)).add(0, .63 + (charging ? u : s.t) * .8, 0);
                    if (c == ARC) bolt(g, grip, tip, 5, .13, .04, c.body, c.light, s.a, age + i);
                    else s.spine(grip, tip, .083, .003, c.dark, c.body, c.light, s.a);
                }
            }
            case "mire_flask", "bog_venom", "bog_ambush", "toxic_expunge", "piercing_barrage" -> {
                boolean hide = id.equals("bog_ambush"), pull = id.equals("toxic_expunge");
                Vec3 p = hide ? s.floor : grip;
                for (int i = 0; i < 6; ++i) {
                    Vec3 axis = s.dir(i * 1.047);
                    Vec3 root = p.add(axis.scale(hide ? .67 : .23));
                    Vec3 tip = root.add(axis.scale(pull ? .85 * (1 - s.t) : .3))
                            .add(0, hide ? 1.55 * (1 - s.t) : .35, 0);
                    if (id.equals("piercing_barrage")) tip = root.add(s.f.scale(.85 + .36 * u));
                    s.leaf(root, tip, rightOf(axis), hide ? .26 : .089, c.dark, c.body, c.light, s.a);
                }
                if (id.equals("mire_flask")) mushroom(s, grip, .34);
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
        double delay = ClientRoster.number(area, "delay", 0);
        double length = Math.max(1, ClientRoster.number(area, "duration", 1) - delay);
        boolean warn = age < delay;
        double t = warn ? age / delay : (age - delay) / length;
        var s = new Shot(g, area, at.add(0, .046, 0), at, flatDir(dir), dir, age - delay, t, alpha, warn, tail);
        switch (id) {
            case "pierce_lance", "permafrost_chain" -> {
                Colors c = ICE;
                boolean chain = id.equals("permafrost_chain");
                double width = Math.clamp(ClientRoster.number(area, "radius", s.half), .09, .69);
                boolean mobile = "projectile".equals(ClientRoster.string(area, "anchor", ""));
                Vec3 root = mobile ? at : s.point(0, 0, .91);
                Vec3 tip = mobile ? at : root.add(s.f.scale(s.len));
                if (!mobile) {
                    double a = s.a * unit((1 - s.t) * 3);
                    s.g.line(root, tip, .035, tint(c.light, .76 * a));
                    s.g.line(root, tip, .151, tint(c.body, .32 * a));
                    if (chain) chain(s, root, tip, a);
                }
                if (!tail) {
                    Vec3 head = mobile ? tip : root.lerp(tip, easeOut(Math.min(1, s.age / (chain ? 5 : 3))));
                    missile(s, head, s.f, c, width * (chain ? .65 : .48));
                }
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
                for (int i = 0; i < (c == MIRE ? 6 : 12) && !s.full(); ++i) {
                    Vec3 axis = s.dir(i * 2.39996);
                    Vec3 foot = s.floor.add(axis.scale(s.r * (.27 + .58 * (i % 5) / 4)));
                    if (c == MIRE) {
                        mushroom(s, foot, (.45 + .19 * Math.sin(1.42 * i + s.age * .14)) * (.55 + .45 * s.rise(7)));
                        double floatAge = (s.age / 18 + i * .21) % 1;
                        if (!tail) crystal(g, foot.add(0, .32 + floatAge * .74, 0), .094, .15, c.light,
                                s.a * Math.sin(floatAge * Math.PI), 0);
                    } else {
                        double h = (c == ICE ? .44 : .18) * (.6 + pulse);
                        s.spine(foot, foot.add(axis.scale(.14)).add(0, h, 0), .127, .003, c.dark, c.body, c.light, s.a);
                        if (tail) continue;
                        double fly = (s.age / (c == ICE ? 9 : 6) + i * .165) % 1;
                        Vec3 p = foot.add(0, (1 - fly) * 2.8, 0).add(axis.scale(.38 * (1 - fly)));
                        Vec3 top = p.add(0, .59, 0).add(axis.scale(.08));
                        s.spine(top, p, c == ICE ? .082 : .034, .003, c.dark, c.body, c.light,
                                s.a * unit(fly * 5));
                    }
                }
            }
            case "phosphor_reap" -> {
                double x = s.len * .5, z = s.half;
                Vec3 prev = s.point(x, 0, 0);
                for (int i = 1; i <= 36; ++i) {
                    Vec3 p = s.point(x * Math.cos(i * Math.PI / 18), z * Math.sin(i * Math.PI / 18), 0);
                    s.g.line(prev, p, .046, tint(SOUL.body, s.a * (warn ? .59 : .37)));
                    prev = p;
                }
                if (warn) return;
                for (int j = 0; j < 11; ++j) {
                    double a = unit(s.t * 1.32 - j * .035) * Math.PI - Math.PI / 2;
                    Vec3 p = s.point(x * Math.cos(a), z * Math.sin(a), .45);
                    Vec3 q = s.point((x - .66) * Math.cos(a) - .44, (z - .46) * Math.sin(a), .73);
                    s.leaf(q, p, s.side, .29, SOUL.dark, SOUL.body, SOUL.light, s.a * (1 - j * .064));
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
            case "stray_overcharge_v20" -> crown(s, 1.35, 3, ICE);
            case "parched_strut_v20", "parched_as_v20", "stray_tempo_v20", "bogged_ambush_as_v20", "bogged_barrage_v20" -> {
                Colors c = id.startsWith("parched") ? SUN : id.startsWith("stray") ? ICE : MIRE;
                for (int i = -1; i <= 1; i += 2) {
                    Vec3 a = s.point(.09, i * .34, .18);
                    s.leaf(a, a.add(s.f.scale(-.62 - .16 * Math.sin(age * .56))).add(0, .18, 0),
                            UP, .061, c.dark, c.body, c.light, s.a);
                }
            }
            case "creeper_lurk_v20" -> {
                for (int i = 0; i < 3; ++i) {
                    Vec3 axis = s.dir(i * 2.094);
                    Vec3 a = p.add(axis.scale(.38)).add(0, .76, 0);
                    s.leaf(a, a.add(axis.scale(.18)).add(0, -.44, 0), rightOf(axis), .13,
                            SOUL.dark, 0x657D45, SOUL.body, s.a);
                }
            }
        }
    }
}
