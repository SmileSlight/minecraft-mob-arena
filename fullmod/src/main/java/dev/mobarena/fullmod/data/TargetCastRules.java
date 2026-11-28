package dev.mobarena.fullmod.data;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.data.DataJson.*;

/** Shared classification for the optional, one-release cursor target intent. */
public final class TargetCastRules {
    private TargetCastRules() {}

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
