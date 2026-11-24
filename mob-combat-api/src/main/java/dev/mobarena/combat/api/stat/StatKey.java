package dev.mobarena.combat.api.stat;

import java.util.Objects;

public record StatKey(String value) {
    public StatKey {
        Objects.requireNonNull(value, "value");
        if (!value.matches("[a-z][a-z0-9_:.\\-/]*")) {
            throw new IllegalArgumentException("Invalid stat key: " + value);
        }
    }
}
