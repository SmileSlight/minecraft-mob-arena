package dev.mobarena.combat.api.damage;

public interface PreparedDamage {
    DamageRequest request();
    double previewDamage();
    double healthDamage();
    double absorbedDamage();
    /** Health floor requested by preparation hooks; native adapters must enforce it before damage. */
    double minimumHealth();
    boolean critical();
    boolean valid();
    String cancellation();
    void cancel(String reason);
}
