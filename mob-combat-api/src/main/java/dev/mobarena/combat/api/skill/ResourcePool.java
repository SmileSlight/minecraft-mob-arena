package dev.mobarena.combat.api.skill;

/** Mutations must be atomic and must not synchronously reenter combat callbacks. */
public interface ResourcePool {
    double current();
    boolean trySpend(double amount);
    void refund(double amount);
}
