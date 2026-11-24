package dev.mobarena.combat.api.damage;

/** Prepare hooks may change calculations, but must defer external side effects to POST_DAMAGE. */
public final class DamageFrame {
    private final DamageRequest request;
    private double damage;
    private double absorbedDamage;
    private double healthDamage;
    private double remainingHealth;
    private double minimumHealth;
    private boolean critical;
    private boolean committed;
    private boolean sealed;
    private String cancellation;
    private DamagePhase phase;

    public DamageFrame(DamageRequest request, double currentHealth) {
        this.request = request;
        this.damage = request.amount();
        this.remainingHealth = currentHealth;
        minimumHealth = request.nonlethal() ? 1 : 0;
    }

    public DamageRequest request() { return request; }
    public double damage() { return damage; }
    public double absorbedDamage() { return absorbedDamage; }
    public double healthDamage() { return healthDamage; }
    public double remainingHealth() { return remainingHealth; }
    public double minimumHealth() { return minimumHealth; }
    public boolean critical() { return critical; }
    public boolean committed() { return committed; }
    public boolean cancelled() { return cancellation != null; }
    public String cancellation() { return cancellation; }
    public DamagePhase phase() { return phase; }

    public void damage(double value) {
        mutable();
        if (phase != null && phase.ordinal() > DamagePhase.SHIELD_ABSORPTION.ordinal()) {
            throw new IllegalStateException("Damage amount is frozen after shield planning");
        }
        damage = nonnegative(value);
    }
    public void minimumHealth(double value) { mutable(); minimumHealth = nonnegative(value); }
    public void critical(boolean value) { mutable(); critical = value; }
    public void cancel(String reason) {
        if (committed) throw new IllegalStateException("Damage was already committed");
        cancellation = reason == null || reason.isBlank() ? "cancelled" : reason;
    }

    public void phase(DamagePhase phase) { this.phase = phase; }

    public void preview(double absorbed, double healthDamage, double remainingHealth) {
        mutable();
        this.absorbedDamage = nonnegative(absorbed);
        this.healthDamage = nonnegative(healthDamage);
        this.remainingHealth = nonnegative(remainingHealth);
    }

    public void commit(double absorbed, double healthDamage, double remainingHealth) {
        if (committed) throw new IllegalStateException("Damage was already committed");
        this.absorbedDamage = nonnegative(absorbed);
        this.healthDamage = nonnegative(healthDamage);
        this.remainingHealth = nonnegative(remainingHealth);
        committed = true;
    }

    public void seal() { sealed = true; }

    private void mutable() {
        if (committed || sealed) throw new IllegalStateException("Damage calculation is frozen");
    }

    private static double nonnegative(double value) {
        if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException("Damage values must be finite and nonnegative");
        return value;
    }
}
