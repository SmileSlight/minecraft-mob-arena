package dev.mobarena.platform.display;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class EntityIdsTest {
    @Test void reservedVirtualIdsDoNotCollideWithEitherNativeAllocatorStyle() {
        var counter = new AtomicInteger();
        Set<Integer> used = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            assertTrue(used.add(EntityIds.allocate(counter)));
            assertTrue(used.add(counter.getAndIncrement()));
            assertTrue(used.add(EntityIds.allocate(counter)));
            assertTrue(used.add(counter.incrementAndGet()));
        }
        assertEquals(4000, used.size());
    }

    @Test void overflowOrAlreadyWrappedCounterFailsWithoutMutatingIt() {
        for (int value : new int[] {Integer.MAX_VALUE - 1, Integer.MAX_VALUE, -1, Integer.MIN_VALUE}) {
            var counter = new AtomicInteger(value);
            assertThrows(IllegalStateException.class, () -> EntityIds.allocate(counter));
            assertEquals(value, counter.get());
        }
    }
}
