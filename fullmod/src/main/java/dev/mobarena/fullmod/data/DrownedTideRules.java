package dev.mobarena.fullmod.data;

import com.google.gson.JsonObject;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.data.DataJson.*;

/** Drowned W samples its opening combat state once. A hit during the dash cannot extend it. */
public final class DrownedTideRules {
    public static final String SURGE = "drowned_surge_v13";
    public static final String POOL = "drowned_tide_v6";

    private DrownedTideRules() {}

    public static double distance(JsonObject skill, boolean empowered) {
        var travel = obj(skill, "travel");
        double base = num(travel, "distance", 5);
        return (empowered ? num(travel, "tideDistance", base) : base) * SkillValues.movementScale(skill);
    }

    public static double reach(JsonObject skill, boolean empowered) {
        return distance(skill, empowered) + num(obj(skill, "area"), "radius", 0);
    }

    /** Aim is already directed at the target. Walls can shorten that approach, never lengthen it. */
    public static boolean canReach(Vec3 from, Vec3 destination, Vec3 target, double hitRadius) {
        double travel = destination == null ? 0 : destination.subtract(from).horizontalDistance();
        double reach = travel + hitRadius;
        return target.subtract(from).horizontalDistanceSqr() <= reach * reach + 1e-8;
    }
}
