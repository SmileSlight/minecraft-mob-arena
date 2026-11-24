package dev.mobarena.combat.api.skill;

public interface CooldownState {
    long readyAt();
    long duration();
    void start(long tick, long duration);
    void readyAt(long tick);

    default long remaining(long tick) { return Math.max(0, readyAt() - tick); }
}
