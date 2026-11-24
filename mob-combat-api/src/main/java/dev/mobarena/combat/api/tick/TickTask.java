package dev.mobarena.combat.api.tick;

@FunctionalInterface
public interface TickTask {
    void tick(long tick);
}
