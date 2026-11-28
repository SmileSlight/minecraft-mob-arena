package dev.mobarena.fullmod.data;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.data.DataJson.*;

/** Shared classification for the optional, one-release cursor target intent. */
public final class TargetCastRules {
    private TargetCastRules() {}

    public static boolean groundPoint(JsonObject skill) {
        return skill != null && str(obj(skill, "area"), "anchor", "").equals("ground");
    }

    /** Clamp the picked location to the caster's ground circle, retaining nearby cursor coordinates. */
    public static Vec3 clampGroundPoint(Vec3 casterFeet, Vec3 requested, double range) {
        if (!finitePoint(casterFeet) || !finitePoint(requested) || !Double.isFinite(range) || range <= 0) return null;
        double distance = requested.subtract(casterFeet).horizontalDistance();
        return distance > range ? casterFeet.lerp(requested, range / distance) : requested;
    }

    /** A remote ledge's height must not move a same-layer probe away from the floor at the range edge. */
    public static Vec3 groundProbe(Vec3 origin, Vec3 requested, double range, double support, boolean crossLayers) {
        Vec3 point = clampGroundPoint(origin, requested, range);
        if (point == null || !Double.isFinite(support)) return null;
        return crossLayers || point.equals(requested) ? point : new Vec3(point.x, support, point.z);
    }

    private static boolean finitePoint(Vec3 point) {
        return point != null && Double.isFinite(point.lengthSqr())
                && Math.abs(point.x) <= 30_000_000 && Math.abs(point.z) <= 30_000_000;
    }

    public static boolean pointTarget(JsonObject skill) {
        if (skill == null || skill.has("drag")) return false;
        if (obj(skill, "v9").has("targetRetreat")) return true;
        if (skill.has("area")) return str(obj(skill, "area"), "anchor", "fixed").equals("lock");
        return array(skill, "effects").asList().stream().anyMatch(row -> {
            JsonObject effect = row.getAsJsonObject();
            String target = str(effect, "target", "self");
            return !str(effect, "type", "").equals("visual") && target.equals("enemy");
        });
    }

    public static boolean releasePhase(int phase) {
        return phase == Wire.CAST || phase == Wire.CAST_RELEASE || phase == Wire.CAST_RELEASE_MANUAL;
    }

    public static boolean validDirection(Vec3 direction) {
        if (direction == null || !Double.isFinite(direction.x) || !Double.isFinite(direction.y) || !Double.isFinite(direction.z)) return false;
        double length = direction.lengthSqr();
        return length >= .25 && length <= 4;
    }
}
