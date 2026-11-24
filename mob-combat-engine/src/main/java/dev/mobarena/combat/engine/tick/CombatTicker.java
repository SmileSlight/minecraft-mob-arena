package dev.mobarena.combat.engine.tick;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.scope.ScopeLease;
import dev.mobarena.combat.api.tick.TickPhase;
import dev.mobarena.combat.api.tick.TickTask;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Objects;
import java.util.function.Consumer;

/** Registrations made during a tick become visible only at the next tick boundary. */
public final class CombatTicker implements AutoCloseable {
    private final MainThreadGuard guard;
    private final Consumer<Throwable> failureHandler;
    private final EnumMap<TickPhase, ArrayList<Entry>> entries = new EnumMap<>(TickPhase.class);
    private final ArrayList<Entry> pending = new ArrayList<>();
    private boolean advancing;
    private boolean closed;
    private long tick;

    public CombatTicker(MainThreadGuard guard) {
        this(guard, failure -> { throw new IllegalStateException("Combat tick callback failed", failure); });
    }

    public CombatTicker(MainThreadGuard guard, Consumer<Throwable> failureHandler) {
        this.guard = Objects.requireNonNull(guard, "guard");
        this.failureHandler = Objects.requireNonNull(failureHandler, "failureHandler");
        for (TickPhase phase : TickPhase.values()) entries.put(phase, new ArrayList<>());
    }

    public long currentTick() { guard.check(); return tick; }

    public Registration register(TickPhase phase, String key, TickTask task, LifecycleScope scope) {
        return add(phase, key, task, scope, false, 0);
    }

    public Registration afterTicks(long delay, LifecycleScope scope, Runnable task) {
        return afterTicks(delay, TickPhase.CALLBACK, scope, task);
    }

    public Registration afterTicks(long delay, TickPhase phase, LifecycleScope scope, Runnable task) {
        guard.check();
        if (delay < 0) throw new IllegalArgumentException("Negative tick delay");
        Objects.requireNonNull(task, "task");
        long due = Math.addExact(tick, Math.max(1, delay));
        return add(phase, "after:" + due, ignored -> task.run(), scope, true, due);
    }

    private Registration add(TickPhase phase, String key, TickTask task, LifecycleScope scope,
                             boolean once, long due) {
        guard.check();
        if (closed) throw new IllegalStateException("Ticker is closed");
        Objects.requireNonNull(phase, "phase");
        Objects.requireNonNull(task, "task");
        Objects.requireNonNull(scope, "scope");
        if (scope.closed()) return Registration.EMPTY;
        Entry entry = new Entry(phase, Objects.requireNonNull(key, "key"), task, scope.lease(), once, due);
        entry.ownership = scope.onClose(entry);
        if (advancing) pending.add(entry);
        else entries.get(phase).add(entry);
        return entry;
    }

    public void tick() {
        guard.check();
        if (closed) return;
        if (advancing) throw new IllegalStateException("Reentrant combat tick");
        tick = Math.incrementExact(tick);
        advancing = true;
        ArrayList<Throwable> failures = null;
        try {
            for (TickPhase phase : TickPhase.values()) {
                for (Entry entry : entries.get(phase)) {
                    if (!entry.active || !entry.lease.valid() || entry.once && tick < entry.due) continue;
                    if (entry.once) entry.close();
                    try { entry.task.tick(tick); }
                    catch (Throwable failure) {
                        if (failures == null) failures = new ArrayList<>();
                        failures.add(new IllegalStateException("Tick task failed: " + entry.key, failure));
                    }
                }
            }
        } finally {
            advancing = false;
            for (var phaseEntries : entries.values()) phaseEntries.removeIf(e -> !e.active || !e.lease.valid());
            for (Entry entry : pending) if (entry.active && entry.lease.valid()) entries.get(entry.phase).add(entry);
            pending.clear();
        }
        if (failures != null) for (Throwable failure : failures) failureHandler.accept(failure);
    }

    @Override
    public void close() {
        guard.check();
        if (closed) return;
        closed = true;
        for (var phaseEntries : entries.values()) for (Entry entry : phaseEntries) entry.close();
        for (Entry entry : pending) entry.close();
        if (!advancing) for (var phaseEntries : entries.values()) phaseEntries.clear();
        pending.clear();
    }

    private final class Entry implements Registration {
        private final TickPhase phase;
        private final String key;
        private final TickTask task;
        private final ScopeLease lease;
        private final boolean once;
        private final long due;
        private Registration ownership = Registration.EMPTY;
        private boolean active = true;

        private Entry(TickPhase phase, String key, TickTask task, ScopeLease lease, boolean once, long due) {
            this.phase = phase; this.key = key; this.task = task; this.lease = lease;
            this.once = once; this.due = due;
        }

        @Override public void close() {
            guard.check();
            if (!active) return;
            active = false;
            ownership.close();
        }
    }
}
