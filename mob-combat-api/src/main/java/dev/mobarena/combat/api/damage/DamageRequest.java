package dev.mobarena.combat.api.damage;

import dev.mobarena.combat.api.actor.CombatActor;
import dev.mobarena.combat.api.scope.ScopeLease;
import dev.mobarena.combat.api.stat.SourceKey;
import java.util.Objects;

public record DamageRequest(CombatActor attacker, CombatActor target, double amount, DamageType type,
                            SourceKey source, long tick, long hitInterval, boolean canCrit,
                            double critRoll, boolean bypassShields, boolean nonlethal,
                            ScopeLease sourceLease) {
    public DamageRequest {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(source, "source");
        if (sourceLease == null && attacker != null) sourceLease = attacker.classScope().lease();
        if (!Double.isFinite(amount) || amount < 0 || tick < 0 || hitInterval < 0
                || !Double.isFinite(critRoll) || critRoll < 0 || critRoll > 1) {
            throw new IllegalArgumentException("Invalid damage request");
        }
    }

    public DamageRequest(CombatActor attacker, CombatActor target, double amount, DamageType type,
                         SourceKey source, long tick) {
        this(attacker, target, amount, type, source, tick, 0, false, 1, false, false,
                attacker == null ? null : attacker.classScope().lease());
    }
}
