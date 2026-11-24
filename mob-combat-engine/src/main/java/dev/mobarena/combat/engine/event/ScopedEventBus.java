package dev.mobarena.combat.engine.event;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.event.EventBus;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.scope.ScopeLease;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Objects;
import java.util.function.Consumer;

public final class ScopedEventBus implements EventBus {
    private final MainThreadGuard guard;
    private final Consumer<Throwable> failureHandler;
    private final ArrayList<Subscription<?>> subscriptions = new ArrayList<>();
    private final ArrayList<Subscription<?>> pending = new ArrayList<>();
    private long sequence;
    private int depth;

    public ScopedEventBus(MainThreadGuard guard) {
        this(guard, failure -> { throw new IllegalStateException("Domain listener failed", failure); });
    }

    public ScopedEventBus(MainThreadGuard guard, Consumer<Throwable> failureHandler) {
        this.guard = Objects.requireNonNull(guard, "guard");
        this.failureHandler = Objects.requireNonNull(failureHandler, "failureHandler");
    }

    @Override
    public <E> Registration subscribe(Class<E> type, int priority, Consumer<? super E> listener,
                                      LifecycleScope scope) {
        guard.check();
        Objects.requireNonNull(scope, "scope");
        if (scope.closed()) return Registration.EMPTY;
        var subscription = new Subscription<>(Objects.requireNonNull(type, "type"), priority,
                Objects.requireNonNull(listener, "listener"), scope.lease(), sequence++);
        subscription.ownership = scope.onClose(subscription);
        if (depth > 0) pending.add(subscription);
        else { subscriptions.add(subscription); sort(); }
        return subscription;
    }

    @Override
    public void publish(Object event) {
        guard.check();
        Objects.requireNonNull(event, "event");
        if (depth >= 64) throw new IllegalStateException("Domain event recursion limit exceeded");
        depth++;
        ArrayList<Throwable> failures = null;
        try {
            for (var subscription : subscriptions) {
                if (!subscription.active || !subscription.lease.valid() || !subscription.type.isInstance(event)) continue;
                try { subscription.accept(event); }
                catch (Throwable failure) {
                    if (failures == null) failures = new ArrayList<>();
                    failures.add(failure);
                }
            }
        } finally {
            if (--depth == 0) {
                subscriptions.removeIf(s -> !s.active || !s.lease.valid());
                for (var subscription : pending) if (subscription.active && subscription.lease.valid()) subscriptions.add(subscription);
                pending.clear();
                sort();
            }
        }
        if (failures != null) for (Throwable failure : failures) failureHandler.accept(failure);
    }

    private void sort() {
        subscriptions.sort(Comparator.comparingInt((Subscription<?> s) -> s.priority).thenComparingLong(s -> s.sequence));
    }

    private final class Subscription<E> implements Registration {
        private final Class<E> type;
        private final int priority;
        private final Consumer<? super E> listener;
        private final ScopeLease lease;
        private final long sequence;
        private Registration ownership = Registration.EMPTY;
        private boolean active = true;

        private Subscription(Class<E> type, int priority, Consumer<? super E> listener, ScopeLease lease, long sequence) {
            this.type = type; this.priority = priority; this.listener = listener;
            this.lease = lease; this.sequence = sequence;
        }

        private void accept(Object event) { listener.accept(type.cast(event)); }

        @Override public void close() {
            guard.check();
            if (!active) return;
            active = false;
            ownership.close();
        }
    }
}
