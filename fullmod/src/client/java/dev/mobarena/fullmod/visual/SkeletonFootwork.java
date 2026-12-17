package dev.mobarena.fullmod.visual;

import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** A pair of swept bone vanes at ankle level. Strafe trails follow motion even while drawing the bow. */
final class SkeletonFootwork {
    private SkeletonFootwork() {}

    static void draw(GpuSkillFx.Geometry g, Vec3 feet, Vec3 facing, Vec3 travel, double ticks, double alpha) {
        if (alpha < .02 || g.quads.size() >= g.limit) return;
        double speed = unit(travel.horizontalDistance() / .075);
        Vec3 forward = speed > .12 ? flatDir(travel) : flatDir(facing);
        Vec3 side = rightOf(forward);
        double flare = Math.max(0, 1 - ticks / 5);
        for (int sign = -1; sign <= 1 && g.quads.size() < g.limit; sign += 2) {
            Vec3 outward = side.scale(sign);
            double kick = .5 + .5 * sign * Math.sin(ticks * .75);
            Vec3 tip = feet.add(outward.scale(.21)).add(forward.scale(.12)).add(0, .09, 0);
            double sweep = .38 + .32 * flare + speed * (.42 + .22 * kick);
            for (int blade = 0; blade < 2; blade++) {
                double reach = sweep * (1 - blade * .38);
                Vec3 tail = tip.subtract(forward.scale(reach)).add(outward.scale(.18 + blade * .16))
                        .add(0, .13 + .15 * kick + blade * .08, 0);
                Vec3 ridge = tip.lerp(tail, .35).add(0, .055, 0);
                Vec3 outer = ridge.add(outward.scale(.085)).add(0, -.055, 0);
                Vec3 inner = ridge.subtract(outward.scale(.07)).add(0, -.07, 0);
                g.surface(tip, ridge, tail, outer, tint(0xFFFBE3, alpha * .88), 1);
                g.surface(tip, inner, tail, ridge, tint(0x82A9C5, alpha * .76), 1);
                g.line(tip, tail, .058, tint(0xA2DEFF, alpha * .40));
            }
            for (int i = 0; i < 3; i++) {
                double t = (ticks * .115 + i / 3. + (sign > 0 ? .16 : 0)) % 1;
                Vec3 mote = tip.subtract(forward.scale(.13 + sweep * t))
                        .add(outward.scale(.18 + .18 * t)).add(0, .07 + .31 * t, 0);
                g.line(mote, mote.add(.015, .06, 0), .024, tint(0xE1F6FF, alpha * (1 - t)));
            }
        }
    }
}
