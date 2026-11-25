package dev.mobarena.fullmod.platform;

import java.util.UUID;

/** Events carry accepted results; previews and rejected requests must not publish damage. */
public final class ArenaEvents {
    private ArenaEvents() {}

    public record DamageApplied(UUID source, UUID target, String hero, double damage, String type, boolean critical) {
        public DamageApplied {
            if (!Double.isFinite(damage) || damage < 0) throw new IllegalArgumentException("Invalid accepted damage");
        }
    }
}
