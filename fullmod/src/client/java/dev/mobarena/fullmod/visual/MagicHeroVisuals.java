package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.PlayerActions;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/**
 * Material and motion accents for the flying and soft-body families. All timing comes from
 * the active cue or sampled region. Nothing here owns a projectile, target or gameplay timer.
 */
final class MagicHeroVisuals {
    private static final double TWO_PI = Math.PI * 2;
    private final GpuSkillFx.Geometry g;
    private final HeroMotionFx.Frame frame;
    private final Vec3 base, forward, side;
    private final boolean warning, impact, tail, missile;
    private final double age, progress, alpha;
    private final String skill;

    private MagicHeroVisuals(GpuSkillFx.Geometry g, HeroMotionFx.Frame frame) {
        this.g = g;
        this.frame = frame;
        skill = frame.skill();
        progress = unit(frame.progress());
        warning = frame.stage().equals("windup") || frame.stage().equals("warning");
        impact = frame.stage().equals("impact");
        tail = frame.stage().equals("residue");
        missile = frame.stage().equals("projectile");
        // Residues provide local tail age. Continue a one-tick blast without replaying its first frame.
        double activeTicks = tail ? Math.max(1, number("duration", 1) - number("delay", 0)) : 0;
        age = Math.max(0, frame.age()) + activeTicks;
        forward = SkillShapeGeometry.footprintHeading(frame.area(), flatDir(frame.heading()));
        side = rightOf(forward);
        // Windups may already carry the feet position. Only project elevated region origins down.
        double height = tail || frame.stage().equals("warning") || frame.stage().equals("field")
                ? number("originHeight", 0) : 0;
        base = frame.at().add(0, .065 - height, 0);
        alpha = unit(frame.alpha()) * (warning ? .28 + .54 * ease(progress) : tail ? .66 : .87);
    }

    static void draw(GpuSkillFx.Geometry g, HeroMotionFx.Frame f) {
        MagicHeroVisuals art = new MagicHeroVisuals(g, f);
        switch (f.hero()) {
            case "ender_dragon" -> art.dragon();
            case "wither" -> art.wither();
            case "phantom" -> art.phantom();
            case "blaze" -> art.blaze();
            case "ghast" -> art.ghast();
            case "bee" -> art.bee();
            case "slime" -> art.slime();
            case "magma_cube" -> art.magma();
            case "creeper", "charged_creeper" -> art.powder(f.hero().equals("charged_creeper"));
            case "guardian", "elder_guardian" -> art.prism(f.hero().equals("elder_guardian"));
        }
    }

    private double number(String key, double fallback) {
        return ClientRoster.number(frame.area(), key, fallback);
    }

    /** Caster accents stop at loss of vision. Expiring fields only use the last public footprint. */
    private Vec3 socket(String name) {
        if (tail || impact || frame.actor() == null) return null;
        var actor = frame.actor();
        Vec3 posed = PlayerActions.castOrigin(actor.getId(), frame.hero(), skill, name,
                actor.getPosition(frame.partial()), frame.partial());
        if (posed != null) return posed;
        return frame.socket(switch (name) {
            case "mouth" -> RigSocketRegistry.MOUTH;
            case "eye" -> RigSocketRegistry.HEAD;
            default -> RigSocketRegistry.CHEST;
        });
    }

    private Vec3 outward(double radians) {
        return sweep(forward, side, radians);
    }

    private static double cycle(double position) {
        return position - Math.floor(position);
    }

    /** Folded, tapered, four-face solid. A slim, separate seam catches the light on the raised ridge. */
    private void vane(Vec3 from, Vec3 to, Vec3 width, int shade, int face, int seam, double opacity) {
        if (opacity < .014 || g.quads.size() + 5 > g.limit) return;
        Vec3 axis = to.subtract(from);
        Vec3 normal = axis.cross(width);
        if (normal.lengthSqr() < 1e-9) return;
        Vec3 mid = from.lerp(to, .41);
        Vec3 rise = normal.normalize().scale(width.length() * .48);
        Vec3 left = mid.subtract(width), right = mid.add(width);
        Vec3 ridge = mid.add(rise), underside = mid.subtract(rise);
        int back = tint(shade, opacity * .88), midTint = tint(face, opacity);
        g.surfaceGradient(from, left, to, ridge, back, midTint, midTint, midTint, 0);
        g.surfaceGradient(from, ridge, to, right, back, midTint, midTint, back, 0);
        g.surface(from, right, to, underside, back, 0);
        g.surface(from, underside, to, left, midTint, 0);
        g.line(ridge, to, width.length() * .115, tint(seam, opacity * .87));
    }

    /** A curved translucent streak with a pointed, transparent tail. */
    private void streamer(Vec3 start, Vec3 bend, Vec3 end, Vec3 wide, int hue, int glint, double opacity) {
        if (opacity < .014) return;
        Vec3 last = start, lastWidth = wide.scale(.14);
        int lastColor = tint(hue, 0);
        for (int i = 1; i <= 5 && g.quads.size() < g.limit; i++) {
            double t = i / 5.0;
            Vec3 next = start.lerp(bend, t).lerp(bend.lerp(end, t), t);
            Vec3 half = wide.scale(.05 + .95 * Math.sin(t * Math.PI));
            int color = tint(i > 3 ? glint : hue, opacity * t);
            g.surfaceGradient(last.subtract(lastWidth), last.add(lastWidth), next.add(half), next.subtract(half),
                    lastColor, lastColor, color, color, 1);
            if (i >= 3) g.line(last, next, wide.length() * .085, tint(glint, opacity * .72));
            last = next;
            lastWidth = half;
            lastColor = color;
        }
    }

    private void dragon() {
        int scale = 0x342143, crystal = 0x9652BB, edge = 0xF2C9FF;
        if (impact || skill.equals("crystal_followup")) {
            if (skill.equals("landed_jaws")) {
                double close = easeOut(age / 3);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 tooth = base.add(side.scale(sign * (.51 - close * .39)));
                    Vec3 nick = tooth.add(forward.scale(.42)).add(0, .05, 0);
                    streamer(tooth.add(0, .57, 0), tooth.add(0, .1, 0), nick,
                            side.scale(.073), crystal, edge, alpha);
                }
                return;
            }
            // A split crystal bursts along the incoming vector, away from the point of contact.
            fractures(4, .88, .69, scale, crystal, edge);
            return;
        }
        switch (skill) {
            case "breath" -> {
                Vec3 mouth = socket("mouth");
                if (mouth == null) return;
                for (int sign = -1; sign <= 1; sign += 2) {
                    double wave = Math.sin(age * .56 + sign);
                    Vec3 flank = side.scale(sign * (.29 + .08 * wave));
                    Vec3 lip = mouth.add(forward.scale(.08));
                    Vec3 plume = mouth.add(forward.scale(1.25 + .27 * wave)).add(flank).add(0, -.24, 0);
                    Vec3 bend = lip.add(flank.scale(1.8)).add(0, .18, 0);
                    if (warning) streamer(bend.subtract(forward.scale(.55)), bend, lip, UP.scale(.11), crystal, edge, alpha);
                    else streamer(plume, bend, lip, UP.scale(.14), crystal, edge, alpha);
                }
            }
            case "landed_jaws" -> {
                double close = warning ? .1 * progress : easeOut(age / 3);
                double length = number("length", 4);
                for (int i = 0; i < 3; i++) {
                    double d = length * (.36 + i * .19);
                    for (int sign = -1; sign <= 1; sign += 2) {
                        Vec3 gum = base.add(forward.scale(d)).add(side.scale(sign * d * (.44 - .24 * close)))
                                .add(0, .65 + .6 * (1 - close), 0);
                        vane(gum, gum.add(0, -.36 - .12 * i, 0).subtract(side.scale(.17 * sign)),
                                forward.scale(.14), 0x68526D, 0xD0BADA, edge, alpha);
                    }
                }
            }
            case "glide", "sweep", "seam" -> {
                Vec3 chest = socket("body");
                if (chest == null) return;
                boolean mantle = skill.equals("glide");
                double fold = warning ? 1 - progress : ease(age / 7);
                for (int sign = -1; sign <= 1; sign += 2) {
                    for (int i = 0; i < 4; i++) {
                        Vec3 shoulder = chest.add(side.scale(sign * (.42 + i * .33)));
                        Vec3 tip = shoulder.add(side.scale(sign * (.47 + .6 * fold)))
                                .subtract(forward.scale(.53 + .18 * i + (mantle ? 0 : .65 * fold)))
                                .add(0, mantle ? .22 + .6 * fold : .2 - .24 * fold, 0);
                        vane(shoulder, tip, forward.scale(.19), scale, crystal, edge, alpha * (.86 - .11 * i));
                    }
                }
            }
            case "cloud" -> {
                // A row of broken shelves follows the fissure. No collision or blocks are created.
                double len = number("length", 13), width = number("radius", .7);
                for (int i = 0; i < 9; i++) {
                    double t = (i + .4) / 9;
                    double grow = warning ? ease((progress - t * .68) * 3) * .35 : tail ? 1 - progress
                            : .82 + .18 * Math.sin(age * .28 - i * 1.1);
                    int sign = i % 2 == 0 ? 1 : -1;
                    Vec3 p = base.add(forward.scale(len * t)).add(side.scale(width * .58 * sign));
                    vane(p, p.add(side.scale(sign * .21)).add(0, (.35 + .23 * (i % 3)) * grow, 0),
                            forward.scale(.28), scale, 0x6E4C86, edge, alpha * grow);
                }
            }
        }
    }

    private void wither() {
        int charred = 0x302735, bone = 0x847C87, soul = skill.equals("chorus_skull") ? 0x83ECF3 : 0xCEABF4;
        if (impact) {
            // Fragments hang briefly before their wisps are pulled back above the victim.
            double lift = ease(progress);
            for (int i = 0; i < 3; i++) {
                Vec3 normal = outward(i * TWO_PI / 3 + age * .092);
                Vec3 rib = base.add(normal.scale(.18 + .31 * Math.sin(Math.PI * lift))).add(0, .17 + lift * .85, 0);
                Vec3 tip = rib.subtract(normal.scale(.16)).add(0, .24, 0);
                vane(rib, tip, rightOf(normal).scale(.077), charred, bone, soul, alpha);
                streamer(base, rib.add(normal.scale(.4)), tip, rightOf(normal).scale(.083),
                        0x5C426B, soul, alpha * .83);
            }
            return;
        }
        switch (skill) {
            case "skull", "chorus_skull" -> {
                Vec3 head = missile ? frame.at() : socket("mouth");
                if (head == null || !missile && !warning) return;
                for (int i = 0; i < 3; i++) {
                    double roll = i * TWO_PI / 3 + age * .27;
                    Vec3 arm = side.scale(Math.cos(roll)).add(UP.scale(Math.sin(roll)));
                    Vec3 flank = head.add(arm.scale(.21 + (warning ? .28 * (1 - progress) : 0)));
                    Vec3 end = flank.subtract(forward.scale(missile ? .91 : .31));
                    streamer(end, flank.add(arm.scale(.24)), head, arm.scale(.09), bone, soul, alpha);
                }
            }
            case "ward", "brand" -> {
                Vec3 chest = skill.equals("ward") ? socket("core") : base.add(0, .97, 0);
                if (chest == null) return;
                double grip = warning ? 1 - .4 * progress : .55 + .25 * easeOut(age / 4);
                for (int sign = -1; sign <= 1; sign += 2) {
                    for (int i = 0; i < 3; i++) {
                        Vec3 flange = chest.add(0, .44 - i * .31, 0).add(side.scale(sign * (.68 + .17 * grip)));
                        Vec3 tooth = flange.add(forward.scale(.4 + .21 * grip))
                                .subtract(side.scale(sign * (.24 + .08 * i))).add(0, -.17, 0);
                        vane(flange, tooth, UP.scale(.13), charred, bone, soul, alpha);
                    }
                }
            }
            case "storm" -> {
                if (!warning) {
                    fractures(6, number("radius", 4) * .75, 1.27, charred, bone, soul);
                    return;
                }
                Vec3 chest = socket("core");
                if (chest == null) return;
                // Three streams sing independently, then converge as the choir expires.
                for (int i = -1; i <= 1; i++) {
                    double phase = cycle(age / 19 + i * .31);
                    Vec3 head = chest.add(side.scale(i * (.96 - .36 * Math.pow(progress, 5)))).add(0, i == 0 ? .56 : .31, 0);
                    Vec3 ash = head.add(side.scale(.25 * Math.sin(phase * Math.PI * 2))).add(0, -1.38, 0);
                    streamer(ash, ash.lerp(head, .58).subtract(forward.scale(.35)), head,
                            side.scale(.11), 0x78647D, soul, alpha * (.62 + .28 * Math.sin(phase * Math.PI)));
                }
            }
        }
    }

    private void phantom() {
        int dusk = 0x243157, veil = 0x6D8BC1, jade = 0xABF1BC;
        if (impact && !skill.equals("bank") && !skill.equals("nightfall")) {
            fractures(4, .86, .45, dusk, veil, jade);
            return;
        }
        if (skill.equals("bank") || skill.equals("nightfall")) {
            // Thin folded sleeping moths below the falling dust, fading as their wings touch.
            double radius = impact || skill.equals("nightfall") ? .66 : number("radius", 2.3);
            for (int i = 0; i < 4; i++) {
                Vec3 drift = outward(i * 2.4 + frame.serial() * .29);
                double t = warning ? progress : impact ? 1 - progress * .6 : 1;
                Vec3 body = base.add(drift.scale(radius * (.3 + .12 * i)))
                        .add(0, .23 + (1 - t) * (1.15 + .15 * i), 0);
                double flap = Math.sin(age * .53 + i * .76);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 tip = body.add(rightOf(drift).scale(.21 * sign)).add(0, .12 * flap, 0);
                    vane(body, tip, drift.scale(.11), dusk, veil, 0xFFF3BE, alpha * .91);
                }
            }
            return;
        }
        Vec3 body = socket("body");
        if (body == null) return;
        if (skill.equals("flyby")) {
            // DefaultCostumes owns the two escorts. Shed pinions behind their outer wings.
            double reach = number("radius", 2.5);
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 wing = body.add(side.scale(sign * (reach - .16))).subtract(forward.scale(1.45));
                for (int i = 0; i < 3; i++) {
                    double t = cycle(age / 9 + i / 3.0);
                    Vec3 pinion = wing.subtract(forward.scale(t * 1.18))
                            .add(side.scale(-sign * (.12 + .22 * t))).add(0, .14 * Math.sin(age * .55 - t), 0);
                    Vec3 tip = pinion.subtract(forward.scale(.4 - .2 * t)).add(0, -.16 * t, 0);
                    vane(pinion, tip, side.scale(.065), dusk, veil, jade, alpha * Math.sin(Math.PI * t));
                }
            }
        } else if (skill.equals("climb") || skill.equals("dive")) {
            double stroke = Math.sin(age * .45);
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 tip = body.add(side.scale(sign * .88)).add(0, .24 * stroke, 0);
                Vec3 back = tip.subtract(forward.scale(1.2)).add(0, skill.equals("dive") ? .58 : -.18, 0);
                streamer(back, back.lerp(tip, .44).add(side.scale(sign * .25)), tip, UP.scale(.14), veil, jade, alpha);
            }
        }
    }

    private void blaze() {
        int shell = 0x6B3316, rod = 0xCF762A, hot = 0xFFE597;
        if (impact && !skill.equals("updraft")) {
            double thrust = easeOut((age + .3) / 6);
            for (int i = -1; i <= 1; i++) {
                Vec3 origin = base.add(side.scale(.18 * i));
                Vec3 end = origin.add(forward.scale(.34 + .29 * thrust)).add(0, .27 + .55 * thrust, 0);
                streamer(origin, origin.lerp(end, .55).add(side.scale(.28 * i)), end, side.scale(.088),
                        0xD65110, hot, alpha * (1 - .55 * thrust));
            }
            return;
        }
        if (skill.equals("updraft")) {
            double spread = easeOut((age + .75) / 7) * (impact ? .67 : number("radius", 3));
            for (int i = 0; i < 4; i++) {
                Vec3 jet = outward(i * Math.PI / 2 + .33);
                Vec3 vent = base.add(jet.scale(.38)).add(0, .48, 0);
                Vec3 crest = base.add(jet.scale(spread)).add(0, .39 + .15 * (i % 2), 0);
                streamer(vent, crest.add(0, -.32, 0), crest.add(0, .53, 0), rightOf(jet).scale(.21),
                        0x819BA6, 0xD9F4F8, alpha * .75);
            }
            return;
        }
        Vec3 core = socket("core");
        if (core == null) return;
        if (skill.equals("salvo") || skill.equals("furnace")) {
            // Three fired clay fins open around the flame aperture with each wave.
            boolean fan = skill.equals("furnace");
            double aperture = warning ? .52 - .26 * progress : .42 + .08 * Math.cos(age * (fan ? .4 : .84));
            for (int i = 0; i < 3; i++) {
                double theta = TWO_PI * i / 3 + age * .08;
                Vec3 spoke = side.scale(Math.cos(theta)).add(UP.scale(Math.sin(theta)));
                Vec3 rim = core.add(spoke.scale(aperture)).add(forward.scale(.26));
                Vec3 tip = rim.add(forward.scale(fan ? .93 : .61)).add(spoke.scale(fan ? .17 : -.1));
                vane(rim, tip, forward.cross(spoke).scale(.14), shell, rod, hot, alpha);
                streamer(core, tip.add(spoke.scale(.18)), tip.add(forward.scale(.36)),
                        spoke.scale(.09), rod, hot, alpha * .85);
            }
        } else if (skill.equals("stoke") || skill.equals("cage") || skill.equals("heat_indicator_v6")) {
            for (int i = 0; i < 5; i++) {
                Vec3 outward = outward(TWO_PI * i / 5 + age * .16);
                Vec3 point = core.add(outward.scale(.9 - .27 * easeOut(age / 6)));
                fistBox(g, point, outward, rightOf(outward), UP, .067, .099, .48, shell, rod, hot, alpha);
                Vec3 seam = point.add(outward.scale(.073));
                g.line(seam.add(0, -.4, 0), seam.add(0, .4, 0), .019, tint(hot, alpha));
            }
        }
    }

    private void ghast() {
        boolean cold = skill.equals("feint") || skill.equals("updraft");
        int coal = cold ? 0x30516D : 0x6A2833;
        int tear = cold ? 0x7BBFCF : 0xF06B39;
        int glint = cold ? 0xD7FBFF : 0xFFE3AC;
        if (impact) {
            if (!cold) {
                fractures(5, 1.15, .76, coal, tear, glint);
                return;
            }
            double t = easeOut(progress);
            for (int i = 0; i < 4; i++) {
                Vec3 offset = outward(i * 2.4 + frame.serial());
                Vec3 cinder = base.add(offset.scale(.22 + .41 * t)).add(0, .19 + .45 * t, 0);
                Vec3 tip = cinder.add(0, .27, 0).subtract(offset.scale(.25));
                streamer(base, cinder, tip, rightOf(offset).scale(.11), tear, glint, alpha);
            }
            return;
        }
        if (missile) {
            // Break the smooth glowing orb silhouette with short, tumbling cinders in its wake.
            for (int i = 0; i < 5; i++) {
                double phase = cycle(age / 7.5 + i * .21);
                double angle = age * .17 + i * 2.4;
                Vec3 normal = side.scale(Math.cos(angle)).add(UP.scale(Math.sin(angle)));
                Vec3 p = frame.at().add(normal.scale(.57 + .24 * phase)).subtract(forward.scale(.12 + 1.15 * phase));
                vane(p, p.subtract(forward.scale(.37 + .23 * phase)), forward.cross(normal).scale(.096),
                        coal, tear, glint, alpha * (1 - phase));
            }
        } else if (skill.equals("feint")) {
            // The mortar descends to the authoritative delayed area.
            Vec3 orb = base.add(0, warning ? .5 + 4.8 * (1 - progress * progress) : .36, 0);
            for (int i = 0; i < 3; i++) {
                Vec3 out = outward(i * TWO_PI / 3 + age * .18);
                Vec3 edge = orb.add(out.scale(.48));
                streamer(edge.add(out.scale(.14)).add(0, 1.45, 0), edge.add(0, .65, 0), orb,
                        rightOf(out).scale(.15), tear, glint, alpha);
            }
        } else {
            Vec3 core = socket(skill.equals("updraft") ? "body" : "mouth");
            if (core == null) return;
            int ribbons = skill.equals("salvo") ? 3 : 2;
            for (int i = 0; i < ribbons; i++) {
                Vec3 offset = side.scale((i - (ribbons - 1) * .5) * .63);
                double pulse = .5 + .5 * Math.cos(age * .45 + i * 2.2);
                Vec3 cheek = core.add(offset).add(0, .24, 0);
                Vec3 drop = cheek.add(0, -.65 - .32 * pulse, 0).subtract(forward.scale(cold ? .65 : .15));
                streamer(cheek, cheek.lerp(drop, .44).add(offset.scale(.29)), drop, side.scale(.084), tear, glint, alpha);
                crystal(g, drop, .068, .14, tear, alpha, 1);
            }
        }
    }

    private void bee() {
        if (skill.equals("sting")) return;
        int pollen = 0xF5B93F, honey = 0xA5612A, cream = 0xFFF1B6;
        if (impact || skill.equals("nectar")) {
            // A cluster of translucent nectar cells, kept close to the affected unit.
            for (int i = 0; i < 3; i++) {
                Vec3 center = base.add(outward(i * 2.4).scale(.15 + .28 * progress))
                        .add(0, .13 + .32 * progress + .18 * i, 0);
                cell(center, .102 * (1 - .42 * progress), i == 1 ? 0x8FD79A : pollen, cream);
            }
            return;
        }
        switch (skill) {
            case "dust" -> {
                double reach = number("length", 7.5);
                double halfAngle = Math.toRadians(number("angle", 65) / 2);
                double wave = warning ? .12 * progress : .23 + .73 * easeOut((age + .35) / 6);
                for (int i = -2; i <= 2; i++) {
                    Vec3 dir = outward(halfAngle * i * .43);
                    Vec3 end = base.add(dir.scale(reach * wave * (1 - .06 * Math.abs(i)))).add(0, .28, 0);
                    Vec3 basket = end.subtract(dir.scale(.55 + .36 * wave));
                    streamer(basket, end.add(0, .43 + .11 * (i & 1), 0), end, rightOf(dir).scale(.12),
                            honey, pollen, alpha * .79);
                    // Flecks drift separately rather than forming another opaque fan.
                    Vec3 seed = end.add(0, .13 + .12 * Math.sin(.64 * age + i * 2.3), 0);
                    crystal(g, seed, .067, .045, cream, alpha, 1);
                }
            }
            case "wingbeat" -> {
                Vec3 body = socket("body");
                if (body == null) return;
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 hinge = body.add(side.scale(sign * .22));
                    double turn = .22 * Math.cos(age * 1.1);
                    Vec3 tip = hinge.add(side.scale(sign * (1.12 + turn))).subtract(forward.scale(.48)).add(0, .26 - turn, 0);
                    Vec3 trailing = hinge.subtract(forward.scale(.71)).add(side.scale(.56 * sign));
                    g.surfaceGradient(hinge, tip, trailing, hinge, tint(honey, alpha * .29),
                            tint(cream, alpha * .65), tint(0x84C9AE, alpha * .13), tint(honey, 0), 1);
                    for (int i = 1; i <= 3; i++) {
                        Vec3 vein = tip.lerp(trailing, i / 4.0);
                        g.line(hinge, vein, .013, tint(cream, alpha * .78));
                    }
                }
            }
            case "flower" -> {
                // Stations are fixed in the meadow as it blooms. Only the stems sway.
                double radius = number("radius", 3.8);
                for (int i = 0; i < 5; i++) {
                    Vec3 normal = outward(2.4 * i + frame.serial() * .27);
                    Vec3 ground = base.add(normal.scale(radius * (.34 + .127 * i)));
                    double bloom = warning ? .12 * progress : tail ? 1 - progress : ease((age + 2 - i * .9) / 8);
                    Vec3 bud = ground.add(0, (.19 + .07 * (i % 3)) * bloom, 0)
                            .add(side.scale(.06 * Math.sin(age * .17 + i)));
                    g.line(ground, bud, .023, tint(0x749A4D, alpha));
                    for (int p = 0; p < 4; p++) {
                        Vec3 leaf = outward(Math.PI / 2 * p + i);
                        Vec3 width = rightOf(leaf).scale(.095 * bloom);
                        Vec3 knuckle = bud.add(leaf.scale(.125 * bloom));
                        Vec3 tip = bud.add(leaf.scale(.22 * bloom)).add(0, .075 * bloom, 0);
                        g.surfaceGradient(bud, knuckle.subtract(width), tip, knuckle.add(width),
                                tint(pollen, alpha), tint(cream, alpha), tint(i % 2 == 0 ? 0xED9D6F : 0xF3D373, alpha),
                                tint(cream, alpha), 0);
                    }
                }
            }
        }
    }

    private void cell(Vec3 center, double radius, int wax, int glint) {
        Vec3 axis = forward.scale(.56).add(UP.scale(.83));
        Vec3 previous = center.add(side.scale(radius));
        for (int i = 1; i <= 6; i++) {
            double theta = i * Math.PI / 3;
            Vec3 next = center.add(side.scale(Math.cos(theta) * radius)).add(axis.scale(Math.sin(theta) * radius));
            g.surface(center, previous, next, center, tint(wax, alpha * .42), 1);
            g.line(previous, next, .012, tint(glint, alpha * .85));
            previous = next;
        }
    }

    private void slime() {
        boolean split = skill.equals("quiver") || skill.equals("quiver_fragment");
        int jelly = split ? 0x3DCBA5 : 0x85D854, light = split ? 0xC7FFE4 : 0xD9FBB1;
        if (skill.equals("bank_shot") && !impact) {
            Vec3 root = socket("body");
            if (root == null) return;
            double extension = warning ? .29 : .35 + .42 * Math.sin(Math.PI * ease(age / 7));
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 hand = root.add(side.scale(sign * .46)).add(forward.scale(extension));
                Vec3 web = hand.subtract(forward.scale(.35));
                for (int i = -1; i <= 1; i++) {
                    Vec3 knuckle = hand.add(side.scale(.13 * i)).add(0, i == 0 ? .09 : 0, 0);
                    streamer(web, hand.add(0, -.08, 0), knuckle, UP.scale(.105), jelly, light, alpha);
                }
            }
            return;
        }
        if (warning || frame.stage().equals("cast") && (split || skill.equals("body_slam"))) {
            // During flight, stretch the underside of the caster instead of splashing at the destination.
            Vec3 root = socket("body");
            if (root == null) return;
            for (int i = 0; i < 3; i++) {
                Vec3 drop = root.add(side.scale((i - 1) * .29));
                double stretch = .22 + .22 * Math.sin(i + age * .5);
                streamer(drop.subtract(forward.scale(.25)).add(0, -.38 - stretch, 0),
                        drop.add(0, -.31, 0), drop, side.scale(.095), jelly, light, alpha);
            }
            return;
        }
        if (skill.equals("springboard") && !impact) {
            double radius = number("radius", 1.1);
            for (int i = 0; i < 3; i++) {
                Vec3 origin = base.add(side.scale((i - 1) * radius * .43)).add(0, .19, 0);
                Vec3 peak = origin.add(0, .46 + .11 * Math.sin(age * .41 + i), 0);
                streamer(origin.subtract(forward.scale(.6 * radius)), peak, origin.add(forward.scale(.6 * radius)),
                        side.scale(.12), jelly, light, alpha);
            }
            return;
        }
        double spread = impact ? .65 : number("radius", 1.15) * .67;
        double rebound = unit((age + .6) / 8);
        int lobes = split ? 5 : 4;
        for (int i = 0; i < lobes; i++) {
            Vec3 ray = outward(i * TWO_PI / lobes + frame.serial() * .47);
            Vec3 ripple = base.add(ray.scale(spread * easeOut(rebound)));
            double lift = (.26 + .18 * (i % 2)) * Math.sin(Math.PI * rebound);
            Vec3 crest = ripple.add(0, lift + .12, 0);
            streamer(base.add(ray.scale(.12)), ripple.add(0, lift * 1.9, 0), crest,
                    rightOf(ray).scale(.18), jelly, light, alpha * (1 - rebound * .5));
            crystal(g, crest, .09 + .056 * rebound, .07 + lift * .23, jelly, alpha * .75, 1);
        }
    }

    private void magma() {
        int crust = 0x482B29, basalt = 0x875342, core = 0xFFAA3E;
        if (impact || skill.equals("hearth")) {
            fractures(6, .87, .75, crust, basalt, core);
            return;
        }
        if (skill.equals("spring") && warning) {
            Vec3 body = socket("body");
            if (body == null) return;
            for (int i = 0; i < 3; i++) {
                double unsettle = Math.sin(Math.PI * progress) * (.19 + .12 * i);
                Vec3 slab = body.add(0, -.24 + i * .145 + unsettle, 0).subtract(forward.scale(.41 + unsettle));
                fistBox(g, slab, forward, side, UP, .15, .44 - .064 * i, .058,
                        crust, basalt, core, alpha);
            }
            return;
        }
        if (skill.equals("vent")) {
            double len = number("length", 7.0);
            double spread = warning ? progress * .2 : easeOut((age + .6) / 4.5);
            for (int i = 0; i < 5; i++) {
                int sign = (i & 1) == 0 ? 1 : -1;
                Vec3 chip = base.add(forward.scale(len * spread * (i + .68) / 5))
                        .add(side.scale(.55 * sign)).add(0, .12, 0);
                vane(chip, chip.add(forward.scale(.38)).add(side.scale(.13 * sign)).add(0, .23, 0),
                        side.scale(.15), crust, basalt, core, alpha);
                g.line(chip, chip.subtract(forward.scale(.42)), .035, tint(core, alpha));
            }
            return;
        }
        boolean crater = skill.equals("caldera");
        double span = skill.equals("splash") ? number("length", 5.2) * .5 : number("radius", 2.8);
        double width = skill.equals("splash") ? number("width", 3) * .5 : span;
        double growth = warning ? progress * .65 : tail ? 1 - .25 * progress : easeOut((age + .9) / 4);
        // Main fissures split at their elbows, remaining inside the real elliptical footprint.
        for (int i = 0; i < 6; i++) {
            double theta = i * TWO_PI / 6 + frame.serial() * .72;
            Vec3 outward = forward.scale(Math.cos(theta) * span).add(side.scale(Math.sin(theta) * width));
            Vec3 tangent = rightOf(outward.normalize()).scale(.15);
            Vec3 bend = base.add(outward.scale(.41 * growth)).add(tangent);
            Vec3 tip = base.add(outward.scale(.86 * growth));
            g.line(base, bend, .053, tint(0xD14B24, alpha));
            g.line(bend, tip, .035, tint(core, alpha));
            g.line(bend, tip.lerp(bend, .32).add(tangent.scale(2.2)), .019, tint(core, alpha * .75));
            if (crater && !warning) {
                double flight = cycle(age / 19 + i * .317);
                Vec3 rock = bend.lerp(tip, flight).add(0, .12 + 1.12 * Math.sin(flight * Math.PI), 0);
                double size = .06 + .079 * (1 - flight);
                fistBox(g, rock, forward, side, UP, size, size * .78, size * .85,
                        crust, basalt, core, alpha * Math.sin(Math.PI * flight));
            }
        }
    }

    private void powder(boolean charged) {
        int metal = charged ? 0x41546E : 0x76583D;
        int fuse = charged ? 0x7ED7ED : 0xF29E37;
        int spark = charged ? 0xDAFBFF : 0xFFDEA0;
        if (impact || skill.equals("fuse") || skill.equals("anger_hurt")) {
            fractures(4, .73, .64, 0x353435, metal, fuse);
            if (charged && impact && age < 5) {
                for (int i = 0; i < 3; i++) {
                    Vec3 end = base.add(outward(i * 2.4 + frame.serial()).scale(.42 + .34 * progress));
                    bolt(g, base.add(0, .45, 0), end, 4, .125, .024, fuse, spark, alpha * (1 - age / 5), age + i);
                }
            }
            return;
        }
        switch (skill) {
            case "spark" -> {
                if (!warning) {
                    fractures(8, .79 * number("radius", 2.2), .92, 0x363433, metal, fuse);
                    return;
                }
                Vec3 core = socket("core");
                if (core == null) return;
                // Compressed fuse grains close in on the chest before the actual explosion.
                for (int i = 0; i < 5; i++) {
                    double phase = cycle(age * (.071 + .11 * progress) + i * .31);
                    Vec3 dir = outward(i * 2.4 + age * .08);
                    Vec3 cinder = core.add(dir.scale(.38 + .59 * (1 - phase))).add(0, -.55 + .96 * phase, 0);
                    fistBox(g, cinder, dir, rightOf(dir), UP, .055, .069, .052,
                            0x39302B, metal, fuse, alpha);
                    Vec3 ember = cinder.add(dir.scale(.16)).add(0, -.13, 0);
                    if (charged) bolt(g, cinder, ember, 3, .048, .016, fuse, spark, alpha, i * 1.7 + age);
                    else g.line(cinder, ember, .019, tint(spark, alpha * .88));
                }
            }
            case "leap" -> {
                Vec3 root = socket("core");
                if (root == null) return;
                for (int i = 0; i < 5; i++) {
                    double t = cycle(age * .146 + i * .21);
                    Vec3 cinder = root.subtract(forward.scale(.44 + t * 1.47))
                            .add(side.scale((i % 2 == 0 ? 1 : -1) * (.25 + .2 * t)))
                            .add(0, -.26 + .38 * Math.sin(Math.PI * t), 0);
                    vane(cinder, cinder.subtract(forward.scale(.3 + .3 * t)), UP.scale(.073),
                            0x484240, metal, fuse, alpha * (1 - t));
                }
            }
            case "defuse" -> {
                Vec3 core = socket("core");
                if (core == null) return;
                double pack = easeOut(age / 5);
                for (int i = 0; i < 4; i++) {
                    Vec3 normal = outward(i * Math.PI * .5 + .78);
                    Vec3 rim = core.add(normal.scale(1.16 - .24 * pack));
                    Vec3 tip = rim.add(0, .32 + .22 * pack, 0).subtract(normal.scale(.18));
                    vane(rim.add(0, -.35, 0), tip, rightOf(normal).scale(.24), 0x30353A, metal, fuse, alpha);
                    if (charged) bolt(g, rim, tip, 3, .075, .019, fuse, spark, alpha, age * .52 + i);
                }
            }
            case "overload" -> {
                // The same footprintHeading used by gameplay chooses + or diagonal X.
                double len = number("length", 5.0);
                double travel = warning ? ease(progress) : tail ? 1 : easeOut(.52 + age / 3);
                for (int i = 0; i < 4; i++) {
                    Vec3 arm = outward(i * Math.PI * .5);
                    Vec3 cross = rightOf(arm);
                    Vec3 tip = base.add(arm.scale(len * travel)).add(0, .055, 0);
                    for (int sign = -1; sign <= 1; sign += 2) {
                        Vec3 tab = tip.add(cross.scale(.18 * sign));
                        Vec3 end = tab.subtract(arm.scale(.46)).add(cross.scale(.2 * sign))
                                .add(0, warning ? .07 : .29 + .18 * (1 - progress), 0);
                        vane(tab, end, cross.scale(.122), 0x3E3536, metal, fuse, alpha);
                    }
                    Vec3 contact = tip.subtract(arm.scale(.54));
                    if (charged) bolt(g, contact, tip, 4, .074, .021, fuse, spark, alpha, age * .74 + i);
                    else g.line(contact, tip, .03, tint(spark, alpha * .87));
                }
            }
        }
    }

    private void prism(boolean ancient) {
        int stone = ancient ? 0x49636A : 0x185D60;
        int shard = ancient ? 0x97C2BD : 0x46ABA3;
        int focus = ancient ? 0xFFE0A2 : 0xFFAF62;
        if (impact && (skill.equals("ray") || skill.equals("thread") || skill.equals("prism"))) {
            double refract = easeOut((age + .5) / 6);
            for (int i = -1; i <= 1; i++) {
                Vec3 ray = outward(i * (.18 + .59 * refract));
                Vec3 tip = base.add(ray.scale(.27 + .68 * refract)).add(0, .21 + .13 * i, 0);
                Vec3 axis = rightOf(ray);
                vane(base, tip, axis.scale(.066), stone, shard, focus, alpha);
                g.line(tip, tip.add(ray.scale(.29)), .02, tint(i == 0 ? focus : 0xCEF7F8, alpha));
            }
            return;
        }
        if (impact || skill.equals("quill") || skill.equals("spines")) {
            fractures(4, .78, .56, stone, shard, focus);
            return;
        }
        switch (skill) {
            case "ray", "thread", "flick", "prism" -> {
                Vec3 eye = socket("eye");
                // A reflected beam or fading segment keeps its own public vertex.
                if (skill.equals("prism") && (eye == null || eye.distanceToSqr(base) > 6.25)) {
                    eye = base.add(0, .95, 0);
                }
                if (eye == null) return;
                Vec3 axis = forward;
                if (skill.equals("thread") && base.distanceToSqr(eye) > 1.5) {
                    axis = flatDir(base.subtract(eye));
                }
                Vec3 lateral = rightOf(axis);
                double iris = warning ? .48 - .31 * progress : .21 + .04 * Math.cos(.73 * age);
                if (skill.equals("flick")) iris += .11 * Math.sin(progress * Math.PI);
                int count = ancient ? 6 : 4;
                for (int i = 0; i < count; i++) {
                    double angle = i * TWO_PI / count + age * (ancient ? .044 : .117);
                    Vec3 arm = lateral.scale(Math.cos(angle)).add(UP.scale(Math.sin(angle)));
                    Vec3 plate = eye.add(arm.scale(iris + .24));
                    Vec3 tip = eye.add(arm.scale(iris)).add(axis.scale(.21));
                    vane(plate, tip, axis.cross(arm).scale(.102), stone, shard, focus, alpha);
                }
            }
            case "scale", "warding_tide" -> {
                double radius = number("radius", 3.2);
                double opening = warning ? progress * .22 : .29 + .61 * easeOut(age / 6);
                for (int i = 0; i < 6; i++) {
                    Vec3 normal = outward(i * TWO_PI / 6 + .27);
                    Vec3 root = base.add(normal.scale(radius * opening));
                    Vec3 top = root.add(0, ancient ? .69 : .29, 0).add(normal.scale(ancient ? -.24 : .27));
                    vane(root, top, rightOf(normal).scale(.25), stone, shard, ancient ? 0xA3FFE7 : focus, alpha);
                }
            }
            case "reef" -> {
                // A masonry course rises along both sides of each corner, aligned to the world grid.
                double rise = warning ? .23 * progress : .18 + .49 * easeOut(age / 4);
                for (int x = -1; x <= 1; x += 2) {
                    for (int z = -1; z <= 1; z += 2) {
                        Vec3 corner = new Vec3(Math.floor(base.x) + .5 + x * 2, base.y, Math.floor(base.z) + .5 + z * 2);
                        Vec3 along = new Vec3(x, 0, 0), across = new Vec3(0, 0, z);
                        fistBox(g, corner.add(0, rise, 0), along, across, UP, .34, .34, rise, stone, shard, 0xCEDED0, alpha);
                        g.line(corner.add(0, rise * 2, 0), corner.add(0, rise * 2 + .31, 0),
                                .043, tint(focus, alpha));
                    }
                }
            }
            case "sanctum" -> {
                double radius = number("radius", 4);
                for (int i = 0; i < 5; i++) {
                    double offset = TWO_PI * i / 5 + age * .059;
                    double drift = cycle(age / 21 + i * .31);
                    Vec3 current = outward(offset);
                    Vec3 crest = base.add(current.scale(radius * (.88 - .57 * drift))).add(0, .15, 0);
                    Vec3 end = base.add(outward(offset + .62).scale(radius * (.61 - .53 * drift))).add(0, .24, 0);
                    streamer(crest, crest.lerp(end, .5).add(rightOf(current).scale(.48)).add(0, .23, 0),
                            end, current.scale(.146), shard, 0xC7F9ED, alpha * Math.sin(Math.PI * drift));
                }
            }
        }
    }

    /** Stable per-cast fragments follow a ballistic rise and settle. No random sampling per render frame. */
    private void fractures(int count, double span, double height, int dark, int face, int hot) {
        double t = unit((age + .6) / 8);
        double fade = alpha * (1 - ease((t - .48) / .52));
        if (fade < .014) return;
        for (int i = 0; i < count; i++) {
            Vec3 dir = outward(i * 2.4 + frame.serial() * .38);
            double radius = span * (.52 + .23 * (i % 3));
            Vec3 p = base.add(dir.scale(radius * easeOut(t)))
                    .add(0, .15 + height * (1 - .18 * (i % 3)) * 4 * t * (1 - t), 0);
            Vec3 point = p.add(dir.scale(.2 - .12 * t)).add(0, .17 - t * .32, 0);
            vane(p, point, rightOf(dir).scale(.063 + .019 * (i % 3)), dark, face, hot, fade);
            g.line(p, p.subtract(dir.scale(.21 * (1 - t))).add(0, .08 * t, 0), .019, tint(hot, fade * .61));
        }
    }
}
