package dev.mobarena.combat.api.scope;

import dev.mobarena.combat.api.Registration;

public interface LifecycleScope extends AutoCloseable {
    String id();
    long revision();
    boolean closed();
    LifecycleScope child(String name);
    Registration onClose(AutoCloseable resource);

    default ScopeLease lease() {
        return new ScopeLease(this, revision());
    }

    @Override
    void close();
}
