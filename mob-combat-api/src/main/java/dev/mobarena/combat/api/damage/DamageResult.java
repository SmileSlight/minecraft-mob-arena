package dev.mobarena.combat.api.damage;

import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.stat.SourceKey;

public record DamageResult(ActorId attacker, ActorId target, SourceKey source, DamageType type,
                           long tick, double rawDamage, double healthDamage, double absorbedDamage,
                           double remainingHealth, boolean critical, String cancellation) {
    public boolean landed() { return cancellation == null && (healthDamage > 0 || absorbedDamage > 0); }
    public boolean killed() { return landed() && remainingHealth <= 0; }
}
