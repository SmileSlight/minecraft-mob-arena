package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** The venom beads last until the first hit. Ankle silk only appears on a confirmed immobilization. */
final class VenomFangVisuals {
    private static final int JADE = 0x1A573D, SAP = 0x69DE54, RIM = 0xD1FF9B;

    private VenomFangVisuals() {}

    static void armed(GpuSkillFx.Geometry g, LivingEntity actor, double age, float partial, boolean web) {
        if (actor.getPosition(partial).distanceToSqr(g.eye) < 1) return;
        Vec3 left = RigSocketRegistry.position(actor.getId(), RigSocketRegistry.LEFT_FANG, partial);
        Vec3 right = RigSocketRegistry.position(actor.getId(), RigSocketRegistry.RIGHT_FANG, partial);
        if (left == null || right == null) return;
        bead(g, left, age, web);
        bead(g, right, age + 5, web);
        if (web) silkStrand3D(g, left, right, .061, .025, .008, age, SAP, RIM, .94, 4);
    }

    private static void bead(GpuSkillFx.Geometry g, Vec3 tip, double age, boolean web) {
        double r = (web ? .105 : .076) + .012 * Math.sin(age * .41);
        crystal(g, tip, r, 1.7 * r, web ? RIM : SAP, .93, 2);
        g.line(tip, tip.add(0, -.15, 0), .019, tint(RIM, .77));
    }

    /** Pulled threads split off the front legs and recoil towards the spinnerets. */
    static void drawSilk(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side, double age, double t, double a) {
        double spread = easeOut(unit(t * 3.2)), curl = unit((t - .35) / .65);
        for (int s = -1; s <= 1 && g.quads.size() < g.limit; s += 2) {
            Vec3 paw = floor.add(fwd.scale(.46)).add(side.scale(s * (.46 + .16 * spread))).add(0, .26, 0);
            Vec3 spinneret = floor.add(fwd.scale(-.67)).add(0, .48, 0);
            Vec3 end = floor.add(side.scale(s * (.36 + .73 * spread - .38 * curl)))
                    .subtract(fwd.scale(.22 + 1.31 * spread)).add(0, .042 + .17 * curl, 0);
            silkStrand3D(g, paw.lerp(end, curl), end, .09, .033, .03, age, JADE, RIM, a, 5);
            silkStrand3D(g, spinneret.lerp(end, curl), end, .12, .026, .016, age, SAP, RIM, .73 * a, 4);
            crystal(g, end, .11 * (1 - curl), .17, RIM, .84 * a, 2);
        }
    }

    static void contact(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side, double t, double a, boolean rooted) {
        double snap = easeOut(unit(t * 3.6));
        double dissolve = unit((t - .48) / .52);
        a *= 1 - dissolve;
        if (a < .01) return;
        for (int s = -1; s <= 1 && g.quads.size() < g.limit; s += 2) {
            Vec3 base = floor.add(side.scale(s * (.96 - .44 * snap))).add(0, .67 - .31 * snap, 0);
            Vec3 bend = base.add(fwd.scale(.18)).add(side.scale(-s * .14)).add(0, -.21, 0);
            Vec3 point = bend.add(side.scale(-s * .31)).add(0, -.12, 0);
            Vec3 ridge = base.add(fwd.scale(.06)).add(side.scale(-s * .1));
            Vec3 edge = bend.add(fwd.scale(.08)).add(side.scale(s * .095));
            Vec3 back = bend.subtract(fwd.scale(.12));
            g.surface(base, bend, edge, ridge, tint(JADE, a), 0);
            g.surface(ridge, edge, back, base, tint(0x318746, a), 0);
            g.surface(edge, point, point, back, tint(SAP, a), 1);
            g.surface(edge, bend, point, point, tint(RIM, a), 1);
            g.line(bend, point, .024, tint(RIM, a));
            Vec3 bead = point.add(side.scale(s * (.11 + .65 * dissolve))).add(0, .13 + .4 * Math.sin(t * Math.PI), 0);
            crystal(g, bead, .089, .14, SAP, a, 2);
        }
        if (!rooted) return;
        for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
            Vec3 ray = sweep(fwd, side, i * Math.PI / 3);
            Vec3 across = sweep(fwd, side, (i + 2) * Math.PI / 3);
            Vec3 anchor = floor.add(ray.scale(.93 - .16 * snap));
            Vec3 knot = floor.add(across.scale(.32 + .23 * dissolve)).add(0, .13 + (.24 + .08 * (i & 1)) * snap, 0);
            silkStrand3D(g, anchor, knot, .10 * (1 - snap), .026, .012, t * 11, JADE, RIM, a, 4);
            crystal(g, anchor, .065, .085, i % 2 == 0 ? SAP : RIM, .9 * a, 1);
        }
    }
}
