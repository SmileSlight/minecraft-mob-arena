package dev.mobarena.combat.api.geometry;

import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.scope.ScopeLease;
import java.util.Objects;

public record TargetBox(ActorId actor, Aabb bounds, ScopeLease lease) {
    public TargetBox {
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(bounds, "bounds");
        Objects.requireNonNull(lease, "lease");
    }
}
