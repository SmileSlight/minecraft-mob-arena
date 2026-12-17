package dev.mobarena.fullmod.visual;

import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Recipient-bound ice spurs. The short passive never takes the archer out of a bow animation. */
final class FrostStepVisuals {
    private FrostStepVisuals() {}

    static void draw(GpuSkillFx.Geometry g, Vec3 feet, Vec3 look, Vec3 movement, double age, double alpha) {
        if (alpha < .02 || g.quads.size() >= g.limit) return;
        // Attack facing and movement can diverge. Aim the wake opposite the actual step.
        boolean moving = movement.horizontalDistanceSqr() > .0001;
        Vec3 fwd = flatDir(moving ? movement : look), side = rightOf(fwd);
        double grow = easeOut(age / 3);
        double length = (.25 + (moving ? .97 : .27) * grow) * (.5 + alpha * .5);
        double burst = 1 - ease(age / 7);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 outside = side.scale(sign);
            double step = .5 + .5 * sign * Math.sin(age * .62);
            Vec3 heel = feet.add(outside.scale(.26)).add(fwd.scale(.1 - step * .12)).add(0, .1 + .045 * step, 0);
            for (int i = 0; i < 3; i++) {
                double size = length * (1 - i * .24);
                Vec3 base = heel.add(outside.scale(i * .045)).add(0, i * .042, 0);
                Vec3 end = base.subtract(fwd.scale(size))
                        .add(outside.scale(.09 + i * .14 + .14 * burst)).add(0, .08 + i * .1 + step * .06, 0);
                Vec3 center = base.lerp(end, .34);
                Vec3 spine = center.add(0, .1 - i * .018, 0);
                Vec3 edge = center.add(outside.scale(.09 - .016 * i));
                Vec3 inner = center.subtract(outside.scale(.065));
                int frost = tint(0xE5FFFF, alpha), blue = tint(0x5AD9FF, .9 * alpha);
                int tip = tint(0x7CDEFF, .22 * alpha), shade = tint(0x1D76BE, .85 * alpha);
                g.surfaceGradient(base, edge, end, spine, blue, frost, tip, blue, 1);
                g.surfaceGradient(base, spine, end, inner, frost, blue, tip, shade, 1);
                g.surfaceGradient(base, inner, end, edge, blue, shade, tip, blue, 0);
                g.line(spine, end, .018 + .014 * burst, tint(0xB7F7FF, .8 * alpha));
            }
            double phase = (age * .12 + (sign == 1 ? 0 : .5)) % 1;
            Vec3 flake = heel.subtract(fwd.scale(length * phase)).add(outside.scale(.12 + phase * .27))
                    .add(0, .28 * Math.sin(phase * Math.PI), 0);
            crystal(g, flake, .062, .09, 0xACEFFF, alpha * Math.sin(phase * Math.PI), 2);
        }
    }
}
