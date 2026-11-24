package dev.mobarena.combat.api.damage;

@FunctionalInterface
public interface CombatHook {
    void apply(DamageFrame frame);
}
