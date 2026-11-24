package dev.mobarena.combat.api.geometry;

import java.util.Objects;
import java.util.UUID;

public record ProjectileSpec(UUID worldId, Vec3 origin, Vec3 velocity, double gravity, double radius,
                              double maxRange, long lifetimeTicks, int maxHits) {
    public ProjectileSpec {
        Objects.requireNonNull(worldId, "worldId");
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(velocity, "velocity");
        if (!Double.isFinite(gravity) || gravity < 0 || !Double.isFinite(radius) || radius < 0
                || !Double.isFinite(maxRange) || maxRange <= 0 || lifetimeTicks <= 0 || maxHits < 1) {
            throw new IllegalArgumentException("Invalid projectile specification");
        }
    }
}
