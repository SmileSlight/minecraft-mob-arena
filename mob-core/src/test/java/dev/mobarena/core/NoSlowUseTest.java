package dev.mobarena.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class NoSlowUseTest {
    @Test
    void allowsTheFirstStableUseEffectsClient() {
        assertTrue(NoSlowUse.supportsClient(774));
    }

    @Test
    void rejectsTranslatedOlderClients() {
        assertFalse(NoSlowUse.supportsClient(769));
        assertFalse(NoSlowUse.supportsClient(773));
    }

    @Test
    void failsClosedWhenTheProtocolIsUnknown() {
        assertFalse(NoSlowUse.supportsClient(-1));
        assertFalse(NoSlowUse.supportsClient(0));
        assertFalse(NoSlowUse.supportsClient(Integer.MIN_VALUE));
    }

    @Test
    void doesNotMistakeAnOlderSnapshotForANewerStableProtocol() {
        assertFalse(NoSlowUse.supportsClient((1 << 30) | 211));
    }

    @Test
    void allowsLaterStableClients() {
        assertTrue(NoSlowUse.supportsClient(775));
    }
}
