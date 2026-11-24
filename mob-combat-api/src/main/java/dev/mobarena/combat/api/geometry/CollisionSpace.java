package dev.mobarena.combat.api.geometry;

import java.util.UUID;

/** World implementations perform protected block queries and must not load chunks during a sweep. */
public interface CollisionSpace {
    double blockFraction(UUID worldId, Vec3 from, Vec3 to, double radius);
    Iterable<TargetBox> targets(UUID worldId, Aabb sweptBounds);
}
