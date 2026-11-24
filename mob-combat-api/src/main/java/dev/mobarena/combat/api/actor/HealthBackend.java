package dev.mobarena.combat.api.actor;

/** Platform implementations may expose native health; the owned backend uses compare-and-set. */
public interface HealthBackend {
    record Snapshot(double health, double maximum, long revision) {
        public Snapshot {
            if (!Double.isFinite(health) || !Double.isFinite(maximum) || maximum <= 0
                    || health < 0 || health > maximum) {
                throw new IllegalArgumentException("Invalid health snapshot");
            }
        }
    }

    Snapshot snapshot();
    /** Atomic compare-and-set with no synchronous domain callbacks; presentation follows commit. */
    boolean commit(Snapshot expected, double health, double maximum);
}
