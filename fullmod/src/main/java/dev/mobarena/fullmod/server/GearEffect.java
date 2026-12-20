package dev.mobarena.fullmod.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Each effect object belongs to one match account. Inputs and timers use the room clock. */
interface GearEffect {
    default void equip(Gear g, String id, boolean worn) {}
    default void tick(Gear g) {}
    default void cast(Gear g,String skill,int slot) {}
    default boolean crit(Gear g,LivingEntity target) {return false;}
    default double outgoing(Gear g,GearHit h,double amount){return amount;}
    default double incoming(Gear g,GearHit h,double amount){return amount;}
    default double mitigated(Gear g,GearHit h,double amount){return amount;}
    default void hit(Gear g,GearHit h,double dealt) {}
    default void hurt(Gear g,GearHit h,double dealt) {}
    default void control(Gear g,ServerPlayer target,String status) {}
    default void aid(Gear g,ServerPlayer target,double amount,boolean shield) {}
    default void kill(Gear g,LivingEntity target) {}
    default void takedown(Gear g,ServerPlayer victim,boolean assist) {}
    default void death(Gear g,ServerPlayer killer) {}
    default boolean active(Gear g,String id) {return false;}
    /** Consumables must remove the pressed slot even when the player owns two identical potions. */
    default boolean active(Gear g, String id, int slot) { return active(g, id); }
    default void describe(Gear g,com.google.gson.JsonObject out) {}
    default void stats(Gear g,java.util.Map<String,Double> extra) {}
}
