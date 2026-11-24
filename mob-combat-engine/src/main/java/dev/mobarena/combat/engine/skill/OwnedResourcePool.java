package dev.mobarena.combat.engine.skill;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.skill.ResourcePool;
import java.util.Objects;

public final class OwnedResourcePool implements ResourcePool {
    private final MainThreadGuard guard;
    private final double maximum;
    private double current;

    public OwnedResourcePool(MainThreadGuard guard, double current, double maximum) {
        this.guard = Objects.requireNonNull(guard, "guard");
        if (!Double.isFinite(current) || !Double.isFinite(maximum) || current < 0 || current > maximum || maximum < 0) throw new IllegalArgumentException("Invalid resource pool");
        this.current = current; this.maximum = maximum;
    }

    @Override public double current() { guard.check(); return current; }
    @Override public boolean trySpend(double amount) {
        guard.check();
        if (!Double.isFinite(amount) || amount < 0 || amount > current) return false;
        current -= amount; return true;
    }
    @Override public void refund(double amount) {
        guard.check();
        if (!Double.isFinite(amount) || amount < 0) throw new IllegalArgumentException("Invalid resource refund");
        current = Math.min(maximum, current + amount);
    }
}
