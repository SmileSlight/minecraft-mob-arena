package dev.mobarena.combat.api.event;

import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.scope.LifecycleScope;
import java.util.function.Consumer;

public interface EventBus {
    <E> Registration subscribe(Class<E> type, int priority, Consumer<? super E> listener,
                               LifecycleScope scope);
    void publish(Object event);
}
