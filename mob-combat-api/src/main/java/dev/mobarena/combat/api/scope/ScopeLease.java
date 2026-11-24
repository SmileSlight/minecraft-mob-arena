package dev.mobarena.combat.api.scope;

import java.util.Objects;

public record ScopeLease(LifecycleScope scope, long revision) {
    public ScopeLease {
        Objects.requireNonNull(scope, "scope");
    }

    public boolean valid() {
        return !scope.closed() && scope.revision() == revision;
    }
}
