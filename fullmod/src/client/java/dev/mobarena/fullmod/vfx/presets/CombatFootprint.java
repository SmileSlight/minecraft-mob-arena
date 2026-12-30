package dev.mobarena.fullmod.vfx.presets;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.data.DataJson.num;
import static dev.mobarena.fullmod.data.DataJson.str;

/** A planar surface in world coordinates. Radius and length scale local X and Z respectively. */
public record CombatFootprint(String shape, Vec3 origin, Vec3 direction,
                              float radius, float length, float angle, float innerRatio) {
    /** The packet already supplies the charged area and resolved centre. Mirror PlanarGeometry.inside
     * without target-specific collision radii. Additional surfaces represent a union, not extra hits. */
    public static List<CombatFootprint> resolve(JsonObject area, Vec3 center, Vec3 direction) {
        if (area == null || area.size() == 0) return List.of();
        Vec3 flat = direction.multiply(1, 0, 1).normalize();
        Vec3 forward = SkillShapeGeometry.footprintHeading(area,
                flat.lengthSqr() < 1e-9 ? new Vec3(0, 0, 1) : flat);
        Vec3 base = switch (str(area, "anchor", "fixed")) {
            case "ground", "lock" -> center;
            default -> center.add(0, -num(area, "originHeight", 0), 0);
        };
        double radius = num(area, "radius", 2.5), length = num(area, "length", 5);
        double halfWidth = num(area, "width", 2 * radius) * .5;
        var parts = new ArrayList<CombatFootprint>(2);
        switch (str(area, "shape", "sphere")) {
            case "sphere" -> circle(parts, base, forward, radius);
            case "ring" -> {
                double inner = Math.max(0, num(area, "innerRadius", radius * .5));
                add(parts, "ring", base, forward, radius, radius, 360, inner / radius);
                circle(parts, base, forward, num(area, "centerRadius", 0));
            }
            case "line" -> add(parts, "line", base, forward, radius, length, 360, 0);
            case "box" -> add(parts, "box", base.add(forward.scale(length * .5)), forward,
                    halfWidth, length * .5, 360, 0);
            case "ellipse" -> add(parts, "ellipse", base, forward, halfWidth, length * .5, 360, 0);
            case "cross" -> {
                add(parts, "box", base, forward, radius, length, 360, 0);
                add(parts, "box", base, new Vec3(forward.z, 0, -forward.x), radius, length, 360, 0);
            }
            case "cone" -> {
                add(parts, "cone", base, forward, length, length, num(area, "angle", 70), 0);
                circle(parts, base, forward, num(area, "endSweepRadius", 0));
            }
            case "line_fan" -> {
                add(parts, "line", base, forward, halfWidth, length, 360, 0);
                Vec3 tip = base.add(forward.scale(length));
                double reach = num(area, "endLength", 4);
                add(parts, "cone", tip, forward, reach, reach, num(area, "endAngle", 110), 0);
                circle(parts, tip, forward, num(area, "endSweepRadius", 0));
            }
        }
        // Only the caster contact disk reverses fixedCenter's forward offset.
        if (area.has("startSweepRadius")) {
            Vec3 start = base.subtract(forward.scale(num(area, "forwardOffset", 0)));
            circle(parts, start, forward, num(area, "startSweepRadius", 0));
        }
        return List.copyOf(parts);
    }

    private static void circle(List<CombatFootprint> parts, Vec3 center, Vec3 forward, double radius) {
        if (radius > 0) add(parts, "round", center, forward, radius, radius, 360, 0);
    }

    private static void add(List<CombatFootprint> parts, String shape, Vec3 center, Vec3 forward,
                            double radius, double length, double angle, double innerRatio) {
        if (!(radius > 0 && length > 0 && angle > 0 && angle <= 360
                && innerRatio >= 0 && (float) innerRatio < 1)) return;
        parts.add(new CombatFootprint(shape, center, forward, (float) radius, (float) length,
                (float) angle, (float) innerRatio));
    }
}
