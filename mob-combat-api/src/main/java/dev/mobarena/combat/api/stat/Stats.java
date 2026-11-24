package dev.mobarena.combat.api.stat;

public final class Stats {
    public static final StatKey HEALTH = new StatKey("health");
    public static final StatKey ATTACK_DAMAGE = new StatKey("attack_damage");
    public static final StatKey ABILITY_POWER = new StatKey("ability_power");
    public static final StatKey ARMOR = new StatKey("armor");
    public static final StatKey MAGIC_RESIST = new StatKey("magic_resist");
    public static final StatKey ARMOR_PENETRATION = new StatKey("armor_penetration");
    public static final StatKey MAGIC_PENETRATION = new StatKey("magic_penetration");
    public static final StatKey CRIT_CHANCE = new StatKey("crit_chance");
    public static final StatKey CRIT_MULTIPLIER = new StatKey("crit_multiplier");
    public static final StatKey ATTACK_SPEED = new StatKey("attack_speed");
    public static final StatKey ABILITY_HASTE = new StatKey("ability_haste");

    private Stats() {}
}
