package dev.mobarena.combat.api.vfx;

import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.damage.DamageResult;
import dev.mobarena.combat.api.geometry.Vec3;
import java.util.Objects;
import java.util.UUID;

public record VfxCue(Phase phase, String scopeId, ActorId source, ActorId target, UUID worldId,
                     Vec3 position, Vec3 direction, String appearanceKey, long tick,
                     int lifetimeTicks, DamageResult damage) {
    public enum Phase { CHARGE, RELEASE, HIT, CANCEL, KILL }

    public VfxCue {
        Objects.requireNonNull(phase, "phase");
        Objects.requireNonNull(worldId, "worldId");
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(direction, "direction");
        if (scopeId == null || scopeId.isBlank() || appearanceKey == null || appearanceKey.isBlank()
                || tick < 0 || lifetimeTicks < 0) throw new IllegalArgumentException("Invalid VFX cue");
        if (damage != null && (phase == Phase.HIT || phase == Phase.KILL) && !damage.landed()) {
            throw new IllegalArgumentException("Damage VFX requires a confirmed landed result");
        }
    }
}
