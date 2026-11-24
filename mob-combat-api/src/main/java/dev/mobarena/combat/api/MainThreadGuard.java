package dev.mobarena.combat.api;

@FunctionalInterface
public interface MainThreadGuard {
    void check();

    static MainThreadGuard ownerThread() {
        Thread owner = Thread.currentThread();
        return () -> {
            if (Thread.currentThread() != owner) {
                throw new IllegalStateException("Combat state accessed outside its owner thread");
            }
        };
    }
}
