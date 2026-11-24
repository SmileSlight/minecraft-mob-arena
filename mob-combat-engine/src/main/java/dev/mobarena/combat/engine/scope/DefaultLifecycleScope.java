package dev.mobarena.combat.engine.scope;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.scope.LifecycleScope;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Objects;

public final class DefaultLifecycleScope implements LifecycleScope {
    private final String id;
    private final MainThreadGuard guard;
    private final DefaultLifecycleScope parent;
    private final LinkedHashSet<DefaultLifecycleScope> children = new LinkedHashSet<>();
    private final LinkedHashSet<Owned> resources = new LinkedHashSet<>();
    private boolean closed;
    private long revision;

    public DefaultLifecycleScope(String id, MainThreadGuard guard) {
        this(id, guard, null);
    }

    private DefaultLifecycleScope(String id, MainThreadGuard guard, DefaultLifecycleScope parent) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Scope ID is blank");
        this.id = id;
        this.guard = Objects.requireNonNull(guard, "guard");
        this.parent = parent;
        guard.check();
    }

    @Override public String id() { return id; }
    @Override public long revision() { return revision; }
    @Override public boolean closed() { return closed; }

    @Override
    public LifecycleScope child(String name) {
        guard.check();
        if (closed) throw new IllegalStateException("Scope is closed: " + id);
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Child name is blank");
        var child = new DefaultLifecycleScope(id + "/" + name, guard, this);
        children.add(child);
        return child;
    }

    @Override
    public Registration onClose(AutoCloseable resource) {
        guard.check();
        var owned = new Owned(Objects.requireNonNull(resource, "resource"));
        if (closed) owned.close();
        else resources.add(owned);
        return owned;
    }

    @Override
    public void close() {
        guard.check();
        if (closed) return;
        closed = true;
        revision++;
        if (parent != null) parent.children.remove(this);
        RuntimeException failure = null;
        var childSnapshot = new ArrayList<>(children);
        for (int i = childSnapshot.size() - 1; i >= 0; i--) {
            try { childSnapshot.get(i).close(); }
            catch (RuntimeException ex) { failure = append(failure, ex); }
        }
        children.clear();
        var resourceSnapshot = new ArrayList<>(resources);
        for (int i = resourceSnapshot.size() - 1; i >= 0; i--) {
            try { resourceSnapshot.get(i).close(); }
            catch (RuntimeException ex) { failure = append(failure, ex); }
        }
        resources.clear();
        if (failure != null) throw failure;
    }

    private static RuntimeException append(RuntimeException previous, RuntimeException failure) {
        if (previous == null) return failure;
        if (previous != failure) previous.addSuppressed(failure);
        return previous;
    }

    private final class Owned implements Registration {
        private final AutoCloseable resource;
        private boolean disposed;

        private Owned(AutoCloseable resource) { this.resource = resource; }

        @Override
        public void close() {
            guard.check();
            if (disposed) return;
            disposed = true;
            resources.remove(this);
            try { resource.close(); }
            catch (Exception ex) { throw new IllegalStateException("Scope cleanup failed: " + id, ex); }
        }
    }
}
