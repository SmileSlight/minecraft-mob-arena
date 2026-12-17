package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Ironhide's shield is drawn separately. These claws only persist until the first weapon hit. */
final class ZombieRushVisuals {
    private static final int HIDE = 0x314323, RIND = 0x75A23D, ACID = 0xB9F559, IVORY = 0xF2F4B6;

    private ZombieRushVisuals() {}

    static void brace(GpuSkillFx.Geometry g, Vec3 feet, Vec3 fwd, boolean warning,
                      double age, double progress, double alpha) {
        if (!warning && age >= 8) return;
        Vec3 side = rightOf(fwd);
        double close = warning ? ease(progress) : 1;
        double fade = warning ? alpha : alpha * (1 - ease(age / 8));
        for (int s = -1; s <= 1; s += 2) {
            // Segmented breastplates fold inward from both shoulders before the first stride.
            for (int i = 0; i < 3 && g.quads.size() < g.limit; i++) {
                double locked = unit(close * 1.3 - i * .14);
                Vec3 at = feet.add(side.scale(s * (.77 - .58 * locked)))
                        .add(fwd.scale(.18 + .19 * locked)).add(0, .82 + .16 * i + .21 * locked, 0);
                Vec3 axis = flatDir(fwd.add(side.scale(s * (.88 - .63 * locked))));
                fistBox(g, at, axis, rightOf(axis), UP, .056, .14 + .018 * i, .075, HIDE, RIND, ACID, fade);
                g.line(at.add(axis.scale(.063)).add(side.scale(-.115)), at.add(axis.scale(.063))
                        .add(side.scale(.115)), .023, tint(IVORY, fade * .85));
            }
        }
    }

    static void armed(GpuSkillFx.Geometry g, Entity actor, Vec3 heading, double age, double alpha, float partial) {
        Vec3 feet = actor.getPosition(partial);
        Vec3 fwd = flatDir(heading), side = rightOf(fwd);
        for (int s = -1; s <= 1; s += 2) {
            Vec3 hand = RigSocketRegistry.position(actor.getId(), s < 0 ? RigSocketRegistry.LEFT_HAND
                    : RigSocketRegistry.RIGHT_HAND, partial);
            if (hand == null) hand = feet.add(side.scale(.39 * s)).add(fwd.scale(.29)).add(0, 1.02, 0);
            talons(g, hand, fwd, age, alpha);
        }
        Vec3 step = actor.position().subtract(actor.getPosition(0));
        wake(g, feet, step, age, alpha);
    }

    static void talons(GpuSkillFx.Geometry g, Vec3 hand, Vec3 fwd, double age, double alpha) {
        Vec3 side = rightOf(fwd);
        double glint = .83 + .14 * Math.sin(age * .43);
        for (int i = -1; i <= 1 && g.quads.size() < g.limit; i++) {
            Vec3 base = hand.add(side.scale(.079 * i));
            Vec3 knuckle = base.add(fwd.scale(.14)).add(0, .04, 0);
            Vec3 tip = knuckle.add(fwd.scale(i == 0 ? .18 : .12)).add(0, -.116, 0);
            fistBox(g, base, fwd, side, UP, .086, .036, .04, HIDE, RIND, ACID, alpha);
            g.line(base, knuckle, .057, tint(IVORY, alpha));
            g.line(knuckle, tip, .046, tint(ACID, alpha * glint));
        }
    }

    static void wake(GpuSkillFx.Geometry g, Vec3 feet, Vec3 step, double age, double alpha) {
        double speed = unit(step.horizontalDistance() * 5.5);
        if (speed < .06) return;
        Vec3 back = flatDir(step).scale(-1), side = rightOf(back);
        for (int i = 0; i < 4 && g.quads.size() < g.limit; i++) {
            double phase = (age * .105 + i * .25) % 1;
            double shade = alpha * (1 - phase) * speed;
            Vec3 track = feet.add(side.scale((i % 2 == 0 ? 1 : -1) * (.29 + .19 * phase)))
                    .add(back.scale(.18 + phase * .85)).add(0, .095 + .11 * Math.sin(phase * Math.PI), 0);
            g.line(track, track.add(back.scale(.43 * speed)), .042, tint(ACID, shade));
            fistBox(g, track, back, side, UP, .055, .047, .04, HIDE, RIND, ACID, shade);
        }
    }

    static void contact(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, double age, double alpha) {
        if (age >= 9) return;
        Vec3 side = rightOf(fwd);
        double t = easeOut(age / 3), fade = alpha * (1 - ease((age - 3) / 6));
        for (int i = -1; i <= 1 && g.quads.size() < g.limit; i++) {
            Vec3 start = floor.add(side.scale(i * .21 - .38)).add(fwd.scale(-.34)).add(0, 1.18, 0);
            Vec3 end = start.add(side.scale(.14 + .65 * t)).add(fwd.scale(.21 * t)).add(0, -.18 - .91 * t, 0);
            g.line(start, end, .102, tint(HIDE, fade));
            g.line(start, end, .047, tint(ACID, fade));
            g.line(end.lerp(start, .22), end, .039, tint(IVORY, fade));
            if (age >= 2) {
                Vec3 chip = floor.add(side.scale(i * .32)).add(fwd.scale(-.35));
                matteBoneStake(g, chip, side.scale(-i), (.1 + .24 * fade) * t, .09, ACID, HIDE, fade);
            }
        }
    }
}
