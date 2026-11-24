package dev.mobarena.core;

import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.tick.TickPhase;
import dev.mobarena.platform.MobPlatformPlugin;

/** Plugin-local ownership of participants in the platform's single scheduler task. */
final class PaperCombatLoop implements AutoCloseable {
    private final MobPlatformPlugin platform;
    private final LifecycleScope scope;

    PaperCombatLoop(MobCorePlugin core) {
        platform = MobPlatformPlugin.require(core);
        scope = platform.scope("mobcore");
    }

    LifecycleScope scope() { return scope; }
    MobPlatformPlugin platform() { return platform; }
    long now() { return platform.ticker().currentTick(); }

    Registration repeat(TickPhase phase, String key, int period, Runnable action) {
        return repeat(phase, key, 1, period, action);
    }

    Registration repeat(TickPhase phase, String key, int delay, int period, Runnable action) {
        if (period < 1 || delay < 1) throw new IllegalArgumentException("Tick periods must be positive");
        long[] due = {now() + delay};
        return platform.ticker().register(phase, "mobcore/" + key, tick -> {
            if (tick < due[0]) return;
            due[0] = tick + period;
            action.run();
        }, scope);
    }

    Registration nextTick(Runnable action) {
        return nextTick(TickPhase.INPUT, scope, action);
    }

    Registration nextTick(TickPhase phase, LifecycleScope owner, Runnable action) {
        return platform.ticker().afterTicks(1, phase, owner, action);
    }

    @Override public void close() { scope.close(); }
}
