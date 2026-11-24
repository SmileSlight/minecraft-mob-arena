package dev.mobarena.combat.api.damage;

/** NATIVE_OBSERVED never calls HealthBackend.commit; the adapter must supply confirmed outcomes. */
public record DamageCommit(Mode mode, long tick, double healthDamage, double absorbedDamage,
                           double remainingHealth) {
    public enum Mode { OWNED_HEALTH, NATIVE_OBSERVED }

    public DamageCommit {
        if (mode == null || tick < 0 || !Double.isFinite(healthDamage) || healthDamage < 0
                || !Double.isFinite(absorbedDamage) || absorbedDamage < 0
                || !Double.isFinite(remainingHealth) || remainingHealth < 0) {
            throw new IllegalArgumentException("Invalid damage commit");
        }
    }

    public static DamageCommit owned(long tick) {
        return new DamageCommit(Mode.OWNED_HEALTH, tick, 0, 0, 0);
    }

    public static DamageCommit nativeObserved(long tick, double healthDamage, double absorbedDamage,
                                               double remainingHealth) {
        return new DamageCommit(Mode.NATIVE_OBSERVED, tick, healthDamage, absorbedDamage, remainingHealth);
    }
}
