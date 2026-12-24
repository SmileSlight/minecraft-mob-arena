package dev.mobarena.fullmod.data;

import net.minecraft.world.phys.Vec3;

/** The bite cone starts at the landing point. Don't leap through an enemy in the path. */
public final class CaveSpiderBite {
    private CaveSpiderBite() {}

    public static boolean matches(String hero, String id) {
        return "cave_spider".equals(hero) && "pinch".equals(id);
    }

    public static double limit(Vec3 origin, Vec3 heading, double distance, Vec3 target, double hitRadius) {
        Vec3 forward = heading.multiply(1, 0, 1).normalize();
        Vec3 offset = target.subtract(origin).multiply(1, 0, 1);
        // When the two centres overlap there is no direction to project onto.
        if (offset.lengthSqr() <= hitRadius * hitRadius) return 0;
        double along = offset.dot(forward);
        if (along <= 0 || Math.abs(offset.x * forward.z - offset.z * forward.x) > hitRadius + .35)
            return distance;
        double reach = Math.min(distance, along - Math.max(.65, hitRadius));
        return reach < .5 ? 0 : reach;
    }
}
