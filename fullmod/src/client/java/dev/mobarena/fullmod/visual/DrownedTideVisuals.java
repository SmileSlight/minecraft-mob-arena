package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.ClientStatusCounts;
import dev.mobarena.fullmod.client.ShieldFit;
import dev.mobarena.fullmod.data.DrownedTideRules;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Ready fins use the same state as the cast preview. The spent wave and shield use server cues. */
final class DrownedTideVisuals {
    private static final int SEA = 0x0B5985, FOAM = 0xE6FFFF, SURF = 0x29DBFB, MINT = 0x5CFFBE;

    private DrownedTideVisuals() {}

    static void ready(GpuSkillFx.Geometry g, LivingEntity actor, Vec3 base, double age) {
        if (!DrownedTide.active(actor)) return;
        double left = ClientStatusCounts.remainingTicks(actor.getId(), DrownedTideRules.SURGE)
                / EngineClock.scale(actor.level());
        double yaw = Math.toRadians(actor.yBodyRot);
        Vec3 fwd = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        fins(g, base, fwd, age, left);
    }

    /** Free-standing side crests mark a usable tide, with sea glass rising on the first hit.
     * A self-created pool alone sustains blue fins without the green combat pearls. */
    static void fins(GpuSkillFx.Geometry g, Vec3 base, Vec3 fwd, double age, double remaining) {
        Vec3 side = rightOf(fwd);
        boolean surge = remaining > 0;
        double lift = surge ? easeOut((60 - remaining) / 8) : 1;
        double glow = surge ? unit(remaining / 6) : 0;
        for (int s = -1; s <= 1 && g.quads.size() < g.limit; s += 2) {
            Vec3 outward = side.scale(s);
            Vec3 origin = base.add(outward.scale(.40)).add(fwd.scale(.20)).add(0, .10, 0);
            Vec3 last = origin;
            Vec3 foot = origin;
            for (int j = 1; j <= 5 && g.quads.size() < g.limit; j++) {
                double u = j / 5.;
                double curve = Math.sin(Math.PI * u);
                Vec3 low = origin.add(outward.scale(.21 * curve)).subtract(fwd.scale(.95 * u));
                double height = (.24 + .17 * glow + .055 * Math.sin(.32 * age - u * 4)) * curve;
                Vec3 high = low.add(outward.scale(.12 * curve)).add(0, height, 0).subtract(fwd.scale(.11 * curve));
                g.surfaceGradient(foot, last, high, low, tint(SEA, .12), tint(SURF, .85),
                        tint(surge ? MINT : FOAM, .86), tint(SEA, .14), 2);
                g.line(last, high, .021, tint(FOAM, .86));
                last = high;
                foot = low;
            }
            if (!surge) continue;
            Vec3 jewel = base.add(outward.scale(.60 + .26 * (1 - lift))).subtract(fwd.scale(.19))
                    .add(0, .23 + lift * (1.01 + .08 * Math.sin(age * .16 + s)), 0);
            crystal(g, jewel, .088, .17, MINT, .9 * glow, 2);
            g.line(jewel, jewel.add(0, -.29, 0), .024, tint(FOAM, glow * .83));
            if (lift < 1) {
                Vec3 jet = base.add(outward.scale(.86)).add(0, .10, 0);
                g.line(jet, jewel, .044, tint(SURF, (1 - lift) * .8));
            }
        }
    }

    /** Twin crests break backwards along the sides of the enhanced charge. */
    static void wake(GpuSkillFx.Geometry g, Vec3 base, Vec3 fwd, Vec3 side,
                     double radius, double age, double alpha) {
        for (int s = -1; s <= 1 && g.quads.size() < g.limit; s += 2) {
            Vec3 last = null;
            Vec3 foot = null;
            for (int i = 0; i <= 9 && g.quads.size() < g.limit; i++) {
                double u = i / 9.;
                double curl = Math.sin(Math.PI * u);
                double ripple = .13 * Math.sin(age * .7 - 8 * u);
                Vec3 low = base.add(side.scale(s * radius * (.24 + .68 * u)))
                        .add(fwd.scale(.64 - 2.4 * u)).add(0, .08, 0);
                Vec3 high = low.add(side.scale(s * radius * .23 * curl)).add(0, (1.31 + ripple) * curl, 0);
                if (i > 0) {
                    g.surfaceGradient(foot, last, high, low, tint(SEA, .24 * alpha), tint(MINT, .85 * alpha),
                            tint(FOAM, .9 * alpha), tint(SURF, .33 * alpha), 2);
                    g.line(last, high, .041, tint(MINT, alpha));
                }
                foot = low;
                last = high;
            }
        }
    }

    /** Spray collapses where the travelling field stopped, never at a later caster position. */
    static void breakWave(GpuSkillFx.Geometry g, Vec3 base, Vec3 heading, double r, double p, double a) {
        if (p >= 1 || a < .01) return;
        Vec3 fwd = flatDir(heading), side = rightOf(fwd);
        for (int i = 0; i < 11 && g.quads.size() < g.limit; i++) {
            Vec3 ray = sweep(fwd, side, (i - 5) * .29);
            double radius = r * (.23 + .72 * easeOut(p));
            double lift = .10 + .32 * (1 - p) + 4 * p * (1 - p) * (.42 + .16 * (i % 3));
            Vec3 point = base.add(ray.scale(radius)).add(0, lift, 0);
            g.line(point.subtract(ray.scale(.28 * (1 - p))).add(0, .23 * (p - .5), 0), point,
                    .053 * (1 - p), tint(i % 2 == 0 ? SURF : FOAM, a));
            if ((i & 1) == 0) crystal(g, point, .055, .076, FOAM, .89 * a, 2);
        }
    }

    /** Dark shell scales seal along the sides of the recipient's actual shield envelope. */
    static void ward(GpuSkillFx.Geometry g, ShieldFit.Envelope fit, double p, double a) {
        Vec3 eye = ShieldSurface.local(fit, g.eye.subtract(fit.center()));
        if (eye.lengthSqr() < 1.2 || a < .01) return;
        Vec3 front = eye.normalize();
        Vec3 right = (Math.abs(front.y) < .97 ? UP : new Vec3(1, 0, 0)).cross(front).normalize();
        Vec3 up = front.cross(right);
        for (int s = -1; s <= 1; s += 2) {
            Vec3 outward = right.scale(s);
            for (int i = 0; i < 4 && g.quads.size() < g.limit; i++) {
                double seal = easeOut(p * 1.85 - .15 * i);
                Vec3 axis = front.add(outward.scale(.91 + (1 - seal) * .72)).add(up.scale(i * .46 - .72));
                Vec3 top = point(fit, axis.add(up.scale(.34)));
                Vec3 edge = point(fit, axis.add(outward.scale(.38)));
                Vec3 tip = point(fit, axis.subtract(up.scale(.28)));
                Vec3 inside = point(fit, axis.subtract(outward.scale(.30)));
                g.surfaceGradient(top, edge, tip, inside, tint(0x4269A5, .78 * a), tint(0x152C63, .88 * a),
                        tint(SURF, .61 * a), tint(0x07192D, .62 * a), 1);
                g.line(inside, tip, .019, tint(MINT, .91 * a));
                g.line(tip, edge, .019, tint(FOAM, .87 * a));
            }
        }
    }

    private static Vec3 point(ShieldFit.Envelope fit, Vec3 normal) {
        return fit.center().add(ShieldSurface.world(fit, normal.normalize().scale(1.07)));
    }
}
