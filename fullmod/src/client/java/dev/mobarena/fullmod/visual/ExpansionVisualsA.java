package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** The field sample owns the hit geometry. Hands, confirmed contacts and dissipating fields are separate passes. */
final class ExpansionVisualsA {
    private ExpansionVisualsA() {}

    static boolean handles(String hero) {
        return switch (hero) {
            case "shulker", "endermite", "breeze", "creaking", "evoker",
                 "vex", "illusioner", "witch", "bogged", "parched" -> true;
            default -> false;
        };
    }

    static void draw(GpuSkillFx.Geometry g, String hero, String skill, JsonObject area, int phase,
                     boolean warning, Vec3 at, Vec3 heading, Entity actor, double age, double progress,
                     float alpha, ClientRegions.Sample region, int flags, int targetId, int serial, float partial) {
        if (alpha < .01 || g.quads.size() >= g.limit || !handles(hero)) return;
        if ((phase == Wire.CUE_FIELD_START || phase == Wire.CUE_FIELD_END)
                && SignatureVisuals.placementOnly(hero, skill)) return;
        boolean impact = phase == Wire.CUE_IMPACT || (flags & Wire.CUE_TERMINAL) != 0;
        if (!impact && region != null && !SignatureVisuals.placementOnly(hero, skill)
                && (phase == Wire.CUE_WINDUP || phase == Wire.CUE_CAST)) return;
        String anchor = ClientRoster.string(area, "anchor", "fixed");
        boolean flight = phase == Wire.CUE_PROJECTILE || anchor.equals("projectile") || anchor.equals("path");
        if (flight && phase == Wire.CUE_FIELD_END) return;

        // A delayed field may be several blocks from the caster. Never extend an arm or ribbon
        // back to the origin of a shot in fog. Only the local start of a cast uses the actor.
        boolean hand = !impact && (phase == Wire.CUE_WINDUP || phase == Wire.CUE_CAST && area.has("shape"));
        double lift = impact || hand || anchor.equals("ground") || anchor.equals("lock") ? 0
                : ClientRoster.number(area, "originHeight", 0);
        Vec3 point = hand && actor != null ? actor.getPosition(partial) : at;
        Vec3 floor = point.add(0, .065 - lift, 0);
        Vec3 f = SkillShapeGeometry.footprintHeading(area, flatDir(heading));
        Vec3 aim = heading.lengthSqr() > 1e-8 ? heading.normalize() : f;
        var shot = new Shot(g, area, floor, at, f, aim, age, progress, alpha, warning, phase == Wire.CUE_FIELD_END);
        if (impact || skill.equals("passive")) {
            if (skill.equals("passive") && !impact && phase == Wire.CUE_WINDUP) return;
            // Damage and passive packets already contain the recipient's bounding-box center.
            Vec3 hit = phase == Wire.CUE_IMPACT ? point : point.add(0, .78, 0);
            switch (hero) {
                case "shulker", "endermite", "breeze", "creaking" -> RiftGarden.contact(shot, hero, skill, hit);
                case "bogged", "parched" -> SporeAndSun.contact(shot, hero, skill, hit);
                default -> Hexwork.contact(shot, hero, skill, hit);
            }
            return;
        }

        if (hand) {
            double charge = warning ? .25 + .75 * shot.t : 1 - ease(age / 5);
            if (charge < .025) return;
            Vec3 palm = floor.add(f.scale(.55 + .24 * charge)).add(0, switch (hero) {
                case "endermite" -> .43;
                case "shulker" -> .84;
                default -> 1.24;
            }, 0);
            switch (hero) {
                case "shulker", "endermite", "breeze", "creaking" -> RiftGarden.gather(shot, hero, palm, charge);
                case "bogged", "parched" -> SporeAndSun.gather(shot, hero, skill, palm, charge);
                default -> Hexwork.gather(shot, hero, skill, palm, charge);
            }
            return;
        }
        switch (hero) {
            case "shulker" -> RiftGarden.shell(shot, skill);
            case "endermite" -> RiftGarden.mite(shot, skill);
            case "breeze" -> {
                // A terrain collision can reverse the blade well before its scripted turn tick.
                var start = flight && region != null ? ClientRegions.release(region.actor(), region.serial()) : null;
                RiftGarden.wind(shot, skill, start != null && start.direction().dot(aim) < 0);
            }
            case "creaking" -> RiftGarden.thorn(shot, skill);
            case "evoker" -> Hexwork.choir(shot, skill);
            case "vex" -> Hexwork.wraith(shot, skill, (flags & Wire.CUE_CONSUMED) != 0
                    || "ethereal".equals(ClientRoster.string(area, "_consumedBuff", "")));
            case "illusioner" -> Hexwork.mirage(shot, skill);
            case "witch" -> Hexwork.brew(shot, skill);
            case "bogged" -> SporeAndSun.marsh(shot, skill, area);
            case "parched" -> SporeAndSun.dune(shot, skill);
        }
    }

    /** Age starts at actual damage onset for live areas. Tail progress is its own normalized clock. */
    static final class Shot {
        private static final JsonObject EMPTY = new JsonObject();
        final GpuSkillFx.Geometry g;
        final Vec3 floor, at, f, side, aim;
        final double age, t, a, r, inner, len, half, fan, decay;
        final boolean warn, tail;

        Shot(GpuSkillFx.Geometry g, JsonObject area, Vec3 floor, Vec3 at, Vec3 f, Vec3 aim, double age,
             double progress, float alpha, boolean warn, boolean tail) {
            this(g, area, floor, at, f, aim, age, progress, alpha, warn, tail, ClientRoster.number(area, "radius", 1));
        }

        Shot(GpuSkillFx.Geometry g, Vec3 at, Vec3 f, double age, double progress, double alpha, double radius) {
            this(g, EMPTY, at.add(0, .065, 0), at, f, f, age, progress, alpha, false, false, radius);
        }

        private Shot(GpuSkillFx.Geometry g, JsonObject area, Vec3 floor, Vec3 at, Vec3 f, Vec3 aim, double age,
                     double progress, double alpha, boolean warn, boolean tail, double radius) {
            this.g = g;
            this.floor = floor;
            this.at = at;
            this.f = f;
            this.side = rightOf(f);
            this.aim = aim;
            this.age = Math.max(0, age);
            this.t = unit(progress);
            this.a = unit(alpha);
            this.warn = warn;
            this.tail = tail;
            this.decay = tail ? 1 - ease((t - .25) / .75) : 1;
            this.r = Math.clamp(radius, .05, 32);
            this.inner = Math.clamp(ClientRoster.number(area, "innerRadius", 0), 0, r);
            this.len = Math.clamp(ClientRoster.number(area, "length", r), .05, 48);
            this.half = ClientRoster.string(area, "shape", "").equals("line") ? r
                    : Math.clamp(ClientRoster.number(area, "width", r * 2) * .5, .04, 16);
            this.fan = Math.toRadians(Math.clamp(ClientRoster.number(area, "angle", 90), 1, 360) * .5);
        }

        Vec3 dir(double radians) { return sweep(f, side, radians); }
        Vec3 point(double ahead, double across, double y) {
            return floor.add(f.scale(ahead)).add(side.scale(across)).add(0, y, 0);
        }
        double rise(double ticks) { return warn ? 0 : easeOut(age / ticks); }
        boolean full() { return g.quads.size() >= g.limit; }

        // Faceted and tapered spine with a lit seam. Four faces support tilted roots, ivory teeth,
        // alloy ferrules and arrow shafts without separate voxel models for every articulation.
        void spine(Vec3 foot, Vec3 end, double root, double tip, int dark, int metal, int seam, double opacity) {
            Vec3 axis = end.subtract(foot);
            if (full() || axis.lengthSqr() < 1e-6 || root < .001 || opacity < .005) return;
            Vec3 z = axis.normalize();
            Vec3 x = z.cross(Math.abs(z.y) > .89 ? side : UP).normalize();
            Vec3 y = z.cross(x);
            Vec3 p = foot.add(x.scale(root)), q = end.add(x.scale(tip));
            Vec3 b = foot.add(y.scale(root)), c = end.add(y.scale(tip));
            Vec3 u = foot.subtract(x.scale(root)), v = end.subtract(x.scale(tip));
            Vec3 w = foot.subtract(y.scale(root)), h = end.subtract(y.scale(tip));
            g.surface(p, q, c, b, tint(metal, opacity), 0);
            g.surface(b, c, v, u, tint(dark, opacity), 0);
            g.surface(u, v, h, w, tint(dark, opacity), 0);
            g.surface(w, h, q, p, tint(metal, opacity), 0);
            if (tip > .004) g.surface(q, h, v, c, tint(metal, opacity), 0);
            g.line(w, h, Math.min(.037, root * .23), tint(seam, opacity));
        }

        // Folded petal. The two planes meet along a raised rib instead of a flat billboard.
        void leaf(Vec3 stem, Vec3 tip, Vec3 transverse, double width, int low, int high, int edge, double opacity) {
            Vec3 cross = tip.subtract(stem).cross(transverse);
            if (full() || cross.lengthSqr() < 1e-7 || width < .002 || opacity < .005) return;
            Vec3 mid = stem.lerp(tip, .43);
            Vec3 rib = mid.add(cross.normalize().scale(width * .36));
            Vec3 left = mid.subtract(transverse.scale(width)), right = mid.add(transverse.scale(width));
            g.surface(stem, left, tip, rib, tint(low, opacity), 0);
            g.surface(stem, rib, tip, right, tint(high, opacity), 0);
            g.line(stem, rib, width * .13, tint(edge, opacity * .72));
            g.line(rib, tip, width * .10, tint(edge, opacity));
        }

        /** Localized chips follow ballistic paths. Their trajectories do not change with frame rate. */
        void chips(Vec3 center, int count, double reach, int body, int lit) {
            double u = unit(age / 8.0);
            for (int i = 0; i < count && !full(); ++i) {
                Vec3 axis = dir(2.39996 * i);
                Vec3 p = center.add(axis.scale(reach * (.15 + .85 * easeOut(u)) * (.65 + .16 * (i % 3))))
                        .add(0, (1.5 + .45 * (i % 4)) * u - 2 * u * u, 0);
                leaf(p, p.add(axis.scale(.16)).add(0, .17 - .29 * u, 0), rightOf(axis), .06, body, lit, lit, a);
            }
        }
    }
}
