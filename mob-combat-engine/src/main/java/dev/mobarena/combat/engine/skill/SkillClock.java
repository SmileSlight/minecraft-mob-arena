package dev.mobarena.combat.engine.skill;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.skill.CooldownState;
import java.util.Objects;

public final class SkillClock implements CooldownState {
    private final MainThreadGuard guard;
    private long readyAt;
    private long duration;

    public SkillClock(MainThreadGuard guard) { this.guard = Objects.requireNonNull(guard, "guard"); }

    @Override public long readyAt() { guard.check(); return readyAt; }
    @Override public long duration() { guard.check(); return duration; }
    @Override public void start(long tick, long duration) {
        guard.check();
        if (tick < 0 || duration < 0) throw new IllegalArgumentException("Negative cooldown");
        long deadline = Math.addExact(tick, duration);
        this.readyAt = deadline; this.duration = duration;
    }
    @Override public void readyAt(long tick) {
        guard.check();
        if (tick < 0) throw new IllegalArgumentException("Negative cooldown deadline");
        readyAt = tick;
    }
}
