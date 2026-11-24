package dev.mobarena.combat.engine.actor;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.actor.HealthBackend;
import java.util.Objects;

public final class OwnedHealthBackend implements HealthBackend {
    private final MainThreadGuard guard;
    private Snapshot value;

    public OwnedHealthBackend(MainThreadGuard guard, double health, double maximum) {
        this.guard = Objects.requireNonNull(guard, "guard");
        value = new Snapshot(health, maximum, 0);
    }

    @Override public Snapshot snapshot() { guard.check(); return value; }

    @Override public boolean commit(Snapshot expected, double health, double maximum) {
        guard.check();
        if (!value.equals(expected)) return false;
        value = new Snapshot(health, maximum, Math.incrementExact(value.revision()));
        return true;
    }
}
