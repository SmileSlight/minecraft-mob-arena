package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRoster;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Solid powder cartridges for the demolition kit and conducting vanes for the storm kit. */
final class PowderCastVisuals {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int COAL = 0x33261E, COPPER = 0x9F4B1D, FIRE = 0xFF8B21, GOLD = 0xFFE594;
    private static final int IRON = 0x13273A, STEEL = 0x2F668E, BLUE = 0x219EFF, ICE = 0xD8FAFF;

    private PowderCastVisuals() {}

    // Called only for living, visible bodies. The stored E charge outlives the shield.
    static void body(GpuSkillFx.Geometry g, Entity actor, Vec3 foot, double age, boolean storm) {
        if (SkeletonVisuals.hasStatus(actor.getId(), storm ? "charged_fuse_060" : "creeper_high_pressure_v8")) {
            Vec3 facing = flatDir(actor.getLookAngle()), across = rightOf(facing);
            Vec3 chest = foot.add(0, .92, 0).add(facing.scale(.47));
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 cap = chest.add(across.scale(.33 * sign));
                fistBox(g, cap, facing, across, UP, .082, .09, .194,
                        storm ? IRON : COAL, storm ? STEEL : COPPER, storm ? BLUE : FIRE, .97);
                Vec3 wick = cap.add(0, .21, 0);
                if (storm) bolt(g, wick, chest.add(0, .34, 0), 3, .075, .02, BLUE, ICE, .92, age + sign);
                else crystal(g, wick, .065, .13 + .045 * Math.sin(age * .82 + sign), GOLD, .93, 2);
            }
        }
    }

    static void lightning(GpuSkillFx.Geometry g, Vec3 victim, double age, double a) {
        Vec3 fork = victim.add(.32, 1.97, -.18);
        bolt(g, victim.add(-.12, 4.68, .23), fork, 4, .21, .057, BLUE, ICE, a, age);
        bolt(g, fork, victim, 5, .22, .083, BLUE, ICE, a, age * 1.7);
        bolt(g, fork, victim.add(-.55, .32, .28), 4, .1, .027, BLUE, ICE, a * .77, age);
        double wave = easeOut(age / 5);
        for (int i = 0; i < 5 && g.quads.size() < g.limit; i++) {
            double angle = i * Math.PI * .4;
            Vec3 p = victim.add(.63 * Math.cos(angle) * wave, .18 + .42 * wave, .63 * Math.sin(angle) * wave);
            crystal(g, p, .055, .13, ICE, a, 2);
        }
    }

    // Broken ember seams show the true edge while smoke rises just inside it.
    // Use world-space spokes so a turn does not spin the whole screen around.
    static void smokeScreen(GpuSkillFx.Geometry g, Vec3 foot, JsonObject area, double age, double progress,
                            boolean warning, boolean residue, double alpha) {
        double radius = ClientRoster.number(area, "radius", 2.2);
        double interval = Math.max(1, ClientRoster.number(area, "every", 4));
        double pulse = warning ? easeOut(progress) : 1 - ease(age % interval / interval);
        double build = warning ? .24 + .76 * pulse : 1;
        if (residue && alpha <= .01) return;
        for (int i = 0; i < 12 && g.quads.size() < g.limit; i++) {
            double angle = i * Math.PI / 6;
            Vec3 ray = new Vec3(Math.cos(angle), 0, Math.sin(angle)), side = rightOf(ray);
            Vec3 a = sweep(ray, side, -.155), b = sweep(ray, side, .155);
            if (!residue) {
                int ember = tint(FIRE, alpha * (.47 + .47 * pulse));
                int fuse = tint(GOLD, alpha * (.61 + .35 * pulse));
                g.surfaceGradient(foot.add(a.scale(radius - .043)), foot.add(b.scale(radius - .043)),
                        foot.add(b.scale(radius)), foot.add(a.scale(radius)), ember, ember, fuse, fuse, 2);
            }
            double t = (age / (interval * 2.8) + i * .381966) % 1;
            double drift = .8 * build + .12 * t;
            double low = .035 + .33 * t;
            double high = low + .27 + .43 * t;
            Vec3 base = foot.add(ray.scale(radius * (.25 + .24 * t) * build)).add(0, low, 0);
            Vec3 tip = foot.add(ray.scale(radius * drift)).add(0, high, 0);
            Vec3 root = side.scale(.12 * radius * build);
            Vec3 cap = side.scale(.30 * radius * build);
            double density = alpha * (1 - ease((t - .55) / .45)) * build;
            int hot = tint(0x9A572C, density * .62);
            int soot = tint(0x4A4141, density * .5);
            g.surfaceGradient(base.subtract(root), base.add(root), tip.add(cap), tip.subtract(cap),
                    hot, hot, soot, soot, 3);
            if (!warning) {
                Vec3 mist = foot.add(0, .03 + .2 * t, 0);
                int ash = tint(0x514745, density * .54);
                int smoke = tint(0xB5A79B, density * .16);
                g.surfaceGradient(mist.add(a.scale(radius * .48)), mist.add(b.scale(radius * .48)),
                        mist.add(b.scale(radius * .98)).add(0, .37, 0), mist.add(a.scale(radius * .98)).add(0, .37, 0),
                        ash, ash, smoke, smoke, 3);
            }
            if ((i & 1) == 0 && !residue) {
                Vec3 granule = base.lerp(tip, .58).add(0, .11 * Math.sin(t * Math.PI), 0);
                crystal(g, granule, .047, .079, COAL, density, 0);
                g.line(granule, granule.subtract(ray.scale(.18)), .022, tint(GOLD, density));
            }
        }
    }

    // A black powder flash marks only a confirmed blind. Keep it off the victim's own lens.
    static void blindPuff(GpuSkillFx.Geometry g, Vec3 eye, double age, double alpha) {
        if (g.eye.distanceToSqr(eye) < .81 || age >= 9) return;
        double bloom = easeOut(age / 3.2);
        double opacity = alpha * (1 - ease((age - 3) / 6));
        Vec3 center = eye.add(0, .025 * age, 0);
        for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
            double angle = i * Math.PI / 3;
            Vec3 dir = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 span = rightOf(dir).scale(.24 + .1 * bloom);
            Vec3 tip = center.add(dir.scale(.19 + .4 * bloom)).add(0, .16 * (i % 2), 0);
            g.surface(center.subtract(span), center.add(span), tip.add(span), tip.subtract(span),
                    tint(0x322F32, .83 * opacity), 3);
            g.line(tip, tip.subtract(dir.scale(.13)), .035, tint(FIRE, opacity));
        }
    }

    static void draw(GpuSkillFx.Geometry g, boolean storm, String skill, JsonObject area, int phase,
                     boolean warning, boolean liveRegion, Vec3 foot, Vec3 dir, Vec3 side, Entity actor,
                     double age, double p, double a, int flags, float partial) {
        int light = storm ? ICE : GOLD, glow = storm ? BLUE : FIRE;
        switch (skill) {
            case "spark" -> {
                double radius = ClientRoster.number(area, "radius", storm ? 2.6 : 2.3);
                if (warning) {
                    // Only ordinary powder grows in radius. Its final three ticks indicate the
                    // locked-in size, not a second charge that starts over from zero.
                    boolean charging = phase == Wire.CUE_WINDUP;
                    double charge = charging ? unit(p) : 1;
                    if (!storm && charging) {
                        var rule = ClientRoster.object(ClientRoster.skill("creeper", "spark"), "charge");
                        radius *= 1 + (ClientRoster.number(rule, "maxMultiplier", 1.5) - 1) * charge;
                    }
                    shockRing(g, foot.add(0, .08, 0), radius, charging ? .085 : .18, light, glow, a * .82, 24);
                    for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
                        Vec3 normal = sweep(dir, side, Math.PI * i / 3 + age * .082);
                        Vec3 pack = foot.add(normal.scale(.98 - charge * .31)).add(0, .37 + .39 * charge, 0);
                        fistBox(g, pack, normal, rightOf(normal), UP, .08, .114, .16,
                                storm ? IRON : COAL, storm ? STEEL : COPPER, glow, a);
                        Vec3 seam = pack.add(0, .17, 0);
                        if (storm) bolt(g, seam, foot.add(0, 1.21 + charge * .34, 0),
                                4, .103 + charge * .11, .029 + .016 * charge, BLUE, ICE, a, age + i);
                        else {
                            Vec3 end = seam.add(normal.scale(.13)).add(0, .1 + .07 * Math.sin(i + age), 0);
                            g.line(seam, end, .038, tint(FIRE, a));
                            crystal(g, end, .072 + charge * .039, .112, GOLD, a, 2);
                        }
                    }
                    return;
                }
                double wave = easeOut(.25 + age / 4);
                Vec3 heart = foot.add(0, .82, 0);
                shockRing(g, foot.add(0, .095, 0), radius * wave, .23, light, glow, a, 26);
                for (int i = 0; i < 10 && g.quads.size() < g.limit; i++) {
                    Vec3 ray = sweep(dir, side, Math.PI * i / 5);
                    Vec3 tip = foot.add(ray.scale(radius * wave * (.82 + i % 3 * .075)))
                            .add(0, .18 + .58 * Math.sin(unit(age / 8) * Math.PI) + i % 3 * .16, 0);
                    if (storm) {
                        bolt(g, heart, tip, 5, .23, .061, BLUE, ICE, a, age + i);
                        crystal(g, tip, .096, .17, ICE, a, 2);
                    } else {
                        fistBox(g, tip, ray, rightOf(ray), UP, .145, .09, .11, COAL, COPPER, FIRE, a);
                        g.line(heart.lerp(tip, .27), tip, .121, tint(FIRE, a * .83));
                        g.line(heart.lerp(tip, .66), tip, .054, tint(GOLD, a));
                    }
                }
            }
            case "leap" -> {
                if (!storm) {
                    if (phase != Wire.CUE_FIELD_START) return;
                    smokeScreen(g, foot, area, age, p, warning, !liveRegion, a);
                    if (actor == null || !liveRegion) return;
                    Vec3 motion = actor.getDeltaMovement();
                    Vec3 run = motion.horizontalDistanceSqr() > .001 ? flatDir(motion) : flatDir(actor.getLookAngle());
                    Vec3 back = actor.getPosition(partial).subtract(run.scale(.37)).add(0, .62, 0);
                    for (int i = 0; i < 6; i++) {
                        double phaseT = (age * .11 + i / 6.) % 1;
                        Vec3 coal = back.subtract(run.scale(phaseT * 1.4)).add(rightOf(run).scale((i % 2 == 0 ? .21 : -.21)))
                                .add(0, -.42 * phaseT + .13 * Math.sin(i + age * .65), 0);
                        crystal(g, coal, .083, .094, i % 2 == 0 ? COAL : FIRE, a * (1 - phaseT), i % 2 == 0 ? 0 : 2);
                        g.line(coal, coal.add(run.scale(.24)), .036, tint(GOLD, a * (1 - phaseT)));
                    }
                    return;
                }
                double len = ClientRoster.number(area, "length", 5.5);
                double elapsed = warning ? age : age + ClientRoster.number(area, "delay", 1);
                double span = actor != null && liveRegion
                        ? Math.clamp(actor.getPosition(partial).subtract(foot).dot(dir), 0, len)
                        : len * unit(elapsed / 8);
                Vec3 tip = foot.add(0, .84, 0).add(dir.scale(span));
                Vec3 root = tip.subtract(dir.scale(Math.min(2.35, span)));
                if (span > .1) {
                    spear(g, root, tip, 1.28, IRON, STEEL, BLUE, ICE, a);
                    for (int s = -1; s <= 1; s += 2)
                        bolt(g, root.add(side.scale(.45 * s)), tip, 5, .18, .046, BLUE, ICE, a, age + s);
                }
            }
            case "defuse" -> {
                if (!warning && age >= 7) return;
                double close = warning ? .6 * ease(p) : .6 + .4 * easeOut(age / 7);
                double flash = a * (warning ? 1 : 1 - ease(age / 7));
                Vec3 base = actor == null ? foot : actor.getPosition(partial);
                double radius = 1.73 - .36 * close;
                for (int i = 0; i < 4 && g.quads.size() < g.limit; i++) {
                    Vec3 n = sweep(dir, side, i * Math.PI * .5 + .87 * close);
                    Vec3 crest = base.add(0, .49 + (.71 + .26 * (i % 2)) * close, 0);
                    Vec3 tip = crest.add(n.scale(radius));
                    wardWisp(g, crest, n, radius, .73, .38, glow, light, flash);
                    if (storm) {
                        Vec3 fork = tip.add(n.scale(.15)).add(rightOf(n).scale(.23)).add(0, .39, 0);
                        bolt(g, tip, fork, 4, .075, .026, BLUE, ICE, flash, age + i);
                    } else {
                        Vec3 ember = tip.add(n.scale(.08)).add(0, .16 + .06 * Math.sin(age + i), 0);
                        g.line(tip, ember, .021, tint(FIRE, flash));
                        crystal(g, ember, .049, .082, GOLD, flash, 2);
                    }
                }
            }
            case "overload" -> {
                boolean empowered = (flags & Wire.CUE_CONSUMED) != 0 || !ClientRoster.string(area, "_consumedBuff", "").isEmpty();
                double len = ClientRoster.number(area, "length", 5.5);
                double half = ClientRoster.number(area, "radius", storm ? .9 : 1);
                // dir already incorporates diagonalCross. The four arms never become a disk.
                for (int i = 0; i < 4 && g.quads.size() < g.limit; i++) {
                    Vec3 arm = sweep(dir, side, i * Math.PI / 2), across = rightOf(arm);
                    energyLane(g, foot, arm, across, len, half, warning ? .065 : .14,
                            storm ? IRON : COAL, glow, light, a * (warning ? .28 + .41 * unit(p) : .95));
                    if (warning) {
                        Vec3 tip = foot.add(arm.scale(len * unit(p))).add(0, .17, 0);
                        fistBox(g, tip, arm, across, UP, .14, half * .66, .107,
                                storm ? IRON : COAL, storm ? STEEL : COPPER, glow, a);
                        if (storm) bolt(g, foot.add(0, .45, 0), tip, 5, .13, .033, BLUE, ICE, a, age + i);
                        else g.line(foot.add(0, .14, 0), tip, .06, tint(GOLD, a));
                        continue;
                    }
                    for (int j = 1; j <= 3 && g.quads.size() < g.limit; j++) {
                        Vec3 at = foot.add(arm.scale((len - .26) * j / 3));
                        if (storm) {
                            bolt(g, at.add(0, 2.42 + .43 * j, 0), at, 6, .29, .065, BLUE, ICE, a, age + i * 3 + j);
                            crystal(g, at.add(0, .28, 0), .16, .34, STEEL, a, 0);
                        } else {
                            double h = .76 + .52 * Math.sin(unit((age + j * .4) / 8) * Math.PI);
                            pillar(g, at, .24, h, COAL, COPPER, FIRE, a);
                            crystal(g, at.add(0, h + .12, 0), .134, .3, GOLD, a, 2);
                        }
                    }
                    if (empowered && storm) {
                        // Pull begins outside the 1.5-block core.
                        Vec3 point = foot.add(arm.scale(1.5 + (len - 1.5) * (1 - easeOut(age / 7)))).add(0, .33, 0);
                        for (int s = -1; s <= 1; s += 2)
                            g.line(point, point.add(arm.scale(.4)).add(across.scale(s * .36)), .086, tint(ICE, a));
                    } else if (empowered) {
                        for (int s = -1; s <= 1; s += 2) {
                            Vec3 root = foot.add(across.scale(half * s * .69)).add(0, .082, 0);
                            g.line(root, root.add(arm.scale(len)), .116, tint(FIRE, a));
                        }
                    }
                }
            }
        }
    }
}
