package dev.mobarena.combat.api.stat;

import java.util.Objects;

public record SourceKey(String value) {
    public SourceKey {
        Objects.requireNonNull(value, "value");
        if (value.isBlank() || value.endsWith("/")) {
            throw new IllegalArgumentException("Source key must be nonblank and have no trailing slash");
        }
    }

    public boolean within(SourceKey prefix) {
        return value.equals(prefix.value) || value.startsWith(prefix.value + "/");
    }
}
