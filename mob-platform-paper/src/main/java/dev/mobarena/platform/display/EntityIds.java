package dev.mobarena.platform.display;

import java.util.concurrent.atomic.AtomicInteger;

final class EntityIds {
    private EntityIds() {}

    static int allocate(AtomicInteger counter) {
        // Reserve both sides of the returned ID, independent of vanilla's increment convention.
        for (;;) {
            int before = counter.get();
            if (before < 0 || before > Integer.MAX_VALUE - 2)
                throw new IllegalStateException("Minecraft entity ID allocator exhausted");
            if (counter.compareAndSet(before, before + 2)) return before + 1;
        }
    }
}
