package dev.mobarena.core;

/** Snapshot deltas are bounded by the final event; predicted lethality is never an outcome. */
record NativeDamageObservation(double healthDamage, double absorbedDamage, double remainingHealth) {
    NativeDamageObservation {
        if (!finite(healthDamage, absorbedDamage, remainingHealth))
            throw new IllegalArgumentException("Native damage totals must be finite and nonnegative");
    }

    static NativeDamageObservation capture(double healthBefore, double absorptionBefore,
                                           double healthAfter, double absorptionAfter,
                                           double finalDamage, double expectedAbsorption,
                                           double consumedShield) {
        if (!finite(healthBefore, absorptionBefore, healthAfter, absorptionAfter,
                finalDamage, expectedAbsorption, consumedShield))
            throw new IllegalArgumentException("Native damage observation must be finite and nonnegative");
        double health = Math.min(Math.max(0, healthBefore - healthAfter), Math.min(finalDamage, healthBefore));
        double absorption = Math.min(Math.max(0, absorptionBefore - absorptionAfter), expectedAbsorption);
        return new NativeDamageObservation(health, consumedShield + absorption, healthAfter);
    }

    boolean landed() { return healthDamage > 0 || absorbedDamage > 0; }

    private static boolean finite(double... values) {
        for (double value : values) if (!Double.isFinite(value) || value < 0) return false;
        return true;
    }
}
