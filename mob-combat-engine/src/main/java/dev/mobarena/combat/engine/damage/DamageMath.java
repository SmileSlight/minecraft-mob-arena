package dev.mobarena.combat.engine.damage;

public final class DamageMath {
    private DamageMath() {}

    public static double resistanceMultiplier(double resistance) {
        return resistanceMultiplier(resistance, 100);
    }

    public static double resistanceMultiplier(double resistance, double constant) {
        if (!Double.isFinite(resistance) || !Double.isFinite(constant) || constant <= 0) {
            throw new IllegalArgumentException("Invalid resistance formula input");
        }
        return resistance >= 0 ? constant / (constant + resistance)
                : 2 - constant / (constant - resistance);
    }
}
