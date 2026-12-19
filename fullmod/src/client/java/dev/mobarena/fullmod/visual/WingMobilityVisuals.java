package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.ShieldFit;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.movement.MotionCurve;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Wing traces use the visible, posed actor. Only a confirmed target cue creates a ward or fractures a mark. */
final class WingMobilityVisuals {
    private static final double HEX = Math.PI / 3;
    private static final double SEAM_STEP = .42;

    private WingMobilityVisuals() {}

    static void wingbeat(GpuSkillFx.Geometry g, JsonObject area, int phase, boolean warning, Vec3 floor,
                         Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a, int flags, float partial) {
        if (phase == Wire.CUE_IMPACT) {
            if ((flags & Wire.CUE_TERMINAL) != 0 && actor instanceof LivingEntity recipient) {
                waxWard(g, ShieldFit.of(recipient, partial), (flags & Wire.CUE_EMPOWERED) != 0, progress, a);
            }
            return;
        }
        if (phase == Wire.CUE_WINDUP || warning) {
            if (actor instanceof LivingEntity bee) wings(g, bee, fwd, false, age, a, partial);
        }
        if (phase != Wire.CUE_FIELD_START) return;
        // The warning tracks the resolved landing center. The one-tick pulse and its residue share
        // the same age clock, whereas normalized progress resets between those two stages.
        double r = ClientRoster.number(area, "radius", 3);
        double p = warning ? ease(progress) : easeOut(age / 8);
        for (int i = 0; i < 12 && g.quads.size() < g.limit; i++) {
            Vec3 ray = sweep(fwd, side, i * HEX * .5);
            Vec3 across = rightOf(ray);
            Vec3 edge = floor.add(ray.scale(r));
            Vec3 inner = edge.subtract(ray.scale(.13 + .09 * (1 - p)));
            Vec3 span = across.scale(.12 + .10 * p);
            g.surfaceGradient(inner, inner.add(span), edge, inner.subtract(span),
                    tint(0xF09D24, .14 * a), tint(0xFFE374, .35 * a),
                    tint(0xFFFFD8, .86 * a), tint(0xFFE374, .35 * a), 2);
            if (warning) {
                Vec3 drop = floor.add(ray.scale(r * (.36 + p * .48))).add(0, (1 - p) * (.58 + .1 * (i % 4)), 0);
                g.line(drop, drop.add(0, .18, 0).subtract(ray.scale(.14)), .022, tint(0xFFDF72, .66 * a));
            } else {
                Vec3 mote = floor.add(ray.scale(r * (.14 + p * (.64 + .09 * (i % 3)))))
                        .add(0, .13 + 4 * p * (1 - p) * (.32 + .15 * (i % 3)), 0);
                g.line(mote, mote.subtract(ray.scale(.12 + .36 * (1 - p))), .027, tint(0xFFF3AF, a));
                if ((i & 1) == 0) crystal(g, mote, .068, .102, 0xF6A229, .94 * a, 1);
            }
        }
    }

    /** Curved honeycomb petals close on the same ellipsoid as the persistent shield, even on mounts. */
    static void waxWard(GpuSkillFx.Geometry g, ShieldFit.Envelope fit, boolean ally, double progress, double a) {
        Vec3 eye = ShieldSurface.local(fit, g.eye.subtract(fit.center()));
        if (eye.lengthSqr() < 1.2) return;
        Vec3 front = eye.normalize();
        Vec3 side = (Math.abs(front.y) < .97 ? UP : new Vec3(1, 0, 0)).cross(front).normalize();
        Vec3 up = front.cross(side);
        Vec3 normal = front.add(side.scale(.52)).add(up.scale(.19)).normalize();
        int edge = ally ? 0xBFFFE2 : 0xFFE881;
        double seal = easeOut(progress * 1.6);
        double size = (.13 + .092 * seal) * (ally ? 1 : .86);
        for (int cell = 0; cell < (ally ? 7 : 3) && g.quads.size() < g.limit; cell++) {
            double angle = (cell - 1) * (ally ? HEX : Math.PI) + HEX / 2;
            Vec3 n = cell == 0 ? normal : normal.add(sweep(side, up, angle).scale(.91 - .51 * seal)).normalize();
            double shell = 1.05 + .14 * (1 - seal);
            Vec3 peak = fit.center().add(ShieldSurface.world(fit, n.scale(shell + .036)));
            Vec3 prev = null;
            for (int i = 0; i <= 6 && g.quads.size() < g.limit; i++) {
                Vec3 local = n.add(sweep(side, up, i * HEX).scale(size)).normalize().scale(shell);
                Vec3 corner = fit.center().add(ShieldSurface.world(fit, local));
                if (prev != null) {
                    g.surfaceGradient(peak, prev, corner, corner, tint(0xFFF4AE, .54 * a),
                            tint(0xD47F1B, .29 * a), tint(edge, .18 * a), tint(edge, .18 * a), 1);
                    g.line(prev, corner, .014, tint(edge, .86 * a));
                }
                prev = corner;
            }
        }
    }

    static void sweepDash(GpuSkillFx.Geometry g, int phase, Vec3 at, Vec3 fwd, Vec3 side, Entity actor,
                          double age, double progress, double a, int flags, float partial) {
        if (phase == Wire.CUE_IMPACT) {
            if ((flags & Wire.CUE_TERMINAL) != 0) {
                crystalMark(g, at, fwd, side, (flags & Wire.CUE_EMPOWERED) != 0, progress, a);
            }
            return;
        }
        if (!(actor instanceof LivingEntity dragon)) return;
        if (phase == Wire.CUE_WINDUP) {
            wings(g, dragon, fwd, true, age, a, partial);
        } else if (phase == Wire.CUE_CAST && age <= MotionCurve.DASH_TICKS) {
            wings(g, dragon, fwd, true, age, a, partial);
            JsonObject skill = ClientRoster.skill("ender_dragon", "sweep");
            double radius = ClientRoster.number(ClientRoster.object(skill, "motionEffect"), "radius", 1.3);
            double distance = RigSocketRegistry.renderOrigin(dragon, partial).subtract(at).dot(fwd);
            double fade = 1 - ease((age - MotionCurve.DASH_TICKS + 2) / 2);
            sweepWake(g, at, fwd, side, Math.clamp(distance, 0, sweepRange(skill)), radius, age, a * fade);
        }
        // Stop sampling on the last movement tick. Existing ribbons dissipate in place even if
        // the dragon changes direction during recovery.
    }

    static double sweepRange(JsonObject skill) {
        if (skill.has("effects")) for (var raw : skill.getAsJsonArray("effects")) {
            JsonObject effect = raw.getAsJsonObject();
            if (ClientRoster.string(effect, "type", "").equals("dash")) {
                return MotionCurve.dashDistance(ClientRoster.number(effect, "amount", 0) * SkillValues.movementScale(skill));
            }
        }
        return 0;
    }

    /** Two broken seams of rising amethyst, clipped to the part of the lane actually traversed. */
    static void sweepWake(GpuSkillFx.Geometry g, Vec3 at, Vec3 fwd, Vec3 side,
                          double travelled, double radius, double age, double a) {
        int available = g.limit - g.quads.size();
        if (!Double.isFinite(travelled) || travelled < .04 || radius <= 0 || a < .01 || available < 2) return;
        // Keep the two boundaries legible under load. Coarsen the segments before
        // dropping any of the covered distance; only spare quads can become facets.
        int segments = Math.min((int)Math.ceil(travelled / SEAM_STEP), available / 2);
        double step = Math.max(SEAM_STEP, travelled / segments);
        int spare = available - 2 * segments;
        Vec3 start = at.add(0, .068, 0);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 across = side.scale(sign * radius);
            Vec3 prev = start.add(across.scale(.68));
            for (int i = 0; i < segments; i++) {
                double near = i * step;
                double end = Math.min(near + step, travelled);
                Vec3 next = start.add(fwd.scale(end)).add(across.scale((i & 1) == 0 ? .96 : .77));
                Vec3 inset = across.scale(-.17);
                g.surfaceGradient(prev, next, next.add(inset), prev.add(inset),
                        tint(0xEDBCFF, .83 * a), tint(0xFCEDFF, .95 * a),
                        tint(0x8D3CCD, .08 * a), tint(0x762DB5, .08 * a), 2);
                if ((i & 1) == 0 && spare > 0) {
                    double rise = easeOut((travelled - near) / .56);
                    Vec3 tip = prev.lerp(next, .72).add(0, (.17 + .11 * Math.sin(age * .69 + i)) * rise, 0);
                    Vec3 ridge = prev.lerp(next, .5).add(inset.scale(.65));
                    g.surface(tip, prev, ridge, ridge, tint(0xAC70E4, .87 * a), 1);
                    if (--spare > 0) {
                        g.surface(tip, ridge, next, next, tint(0xEBC3FF, .92 * a), 1);
                        spare--;
                    }
                }
                prev = next;
            }
        }
    }

    private static void crystalMark(GpuSkillFx.Geometry g, Vec3 at, Vec3 fwd, Vec3 side, boolean fracture,
                                    double progress, double a) {
        double p = easeOut(progress);
        if (!fracture) {
            crystal(g, at, .135 + .04 * p, .24, 0xC48BFF, a, 1);
        } else {
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 arm = side.scale(.76).add(0, sign * .68, 0).scale(1 - p);
                g.line(at.subtract(arm), at.add(arm), .064, tint(0xF8E3FF, a));
            }
        }
        for (int i = 0; i < (fracture ? 8 : 3) && g.quads.size() < g.limit; i++) {
            Vec3 ray = sweep(fwd, side, i * 2.4);
            Vec3 shard = at.add(ray.scale(fracture ? .12 + p * .85 : .51 - p * .35))
                    .add(0, (i % 3 - 1) * .34 + p * (.58 - p * .76), 0);
            crystal(g, shard, .057, .135, (i & 1) == 0 ? 0xF4DCFF : 0xA66CE8, .93 * a, 2);
            g.line(shard, shard.add(ray.scale(fracture ? -.22 : .16)), .028, tint(0xEAC8FF, .81 * a));
        }
    }

    // GpuSkillFx supplies visibleActor only. No lookup by id here can reattach a hidden wing or ally.
    private static void wings(GpuSkillFx.Geometry g, LivingEntity actor, Vec3 fwd, boolean dragon,
                              double age, double a, float partial) {
        int id = actor.getId();
        Vec3 ground = RigSocketRegistry.position(id, RigSocketRegistry.GROUND, partial);
        Vec3 root = RigSocketRegistry.position(id, dragon ? RigSocketRegistry.CHEST : RigSocketRegistry.CENTER, partial);
        if (ground == null || root == null) return;
        Vec3 offset = RigSocketRegistry.renderOrigin(actor, partial).subtract(ground);
        root = root.add(offset);
        int core = dragon ? 0xF4DEFF : 0xFFF9CC, glow = dragon ? 0xAA60F6 : 0xF9B438;
        for (int i = 0; i < 2 && g.quads.size() < g.limit; i++) {
            String socket = i == 0 ? RigSocketRegistry.LEFT_WING : RigSocketRegistry.RIGHT_WING;
            Vec3 tip = RigSocketRegistry.position(id, socket, partial);
            if (tip == null) continue;
            tip = tip.add(offset);
            long key = ((long) id << 32) ^ ((dragon ? 0x57444700L : 0x57424500L) + i);
            recordSmoothTrail(key, tip, dragon ? .12 : .069, core, glow, .82 * a, dragon ? .34 : .26);
            Vec3 inner = root.lerp(tip, .34);
            Vec3 vane = fwd.scale(dragon ? -.86 : -.36).add(0, .08 * Math.sin(age * 1.4), 0);
            Vec3 back = tip.add(vane);
            g.surfaceGradient(inner, tip, back, inner.add(vane.scale(.57)), tint(glow, .07 * a),
                    tint(core, .69 * a), tint(glow, .18 * a), tint(glow, .04 * a), 2);
            g.line(inner, tip, dragon ? .032 : .022, tint(core, .92 * a));
            for (int j = 1; j <= 3; j++) {
                Vec3 vein = inner.lerp(tip, j / 3.0);
                g.line(vein, vein.add(vane.scale(.54 + .18 * j)), .015, tint(glow, .75 * a));
            }
        }
    }
}
