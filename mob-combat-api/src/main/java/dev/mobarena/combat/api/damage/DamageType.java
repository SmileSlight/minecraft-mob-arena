package dev.mobarena.combat.api.damage;

public enum DamageType {
    PHYSICAL, MAGIC, TRUE,
    /** Native mitigation remains authoritative; domain resistance and critical rolls do not apply. */
    ENVIRONMENT
}
