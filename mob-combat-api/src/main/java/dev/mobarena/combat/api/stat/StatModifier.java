package dev.mobarena.combat.api.stat;

import java.util.Objects;

public record StatModifier(SourceKey source, StatKey stat, Operation operation, double value) {
    public enum Operation { FLAT, ADD_PERCENT, MULTIPLY }

    public StatModifier {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(stat, "stat");
        Objects.requireNonNull(operation, "operation");
        if (!Double.isFinite(value) || operation == Operation.MULTIPLY && value < 0) {
            throw new IllegalArgumentException("Modifier must be finite; MULTIPLY is a nonnegative factor");
        }
    }
}
