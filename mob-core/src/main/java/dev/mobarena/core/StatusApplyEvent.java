package dev.mobarena.core;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Protection adapters can reject state-only effects without inventing a damage event. */
public final class StatusApplyEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player source;
    private final LivingEntity target;
    private final String key, mechanic, auraLease;
    private final double strength, statScale;
    private final int duration, stacks;
    private boolean cancelled;

    StatusApplyEvent(Player source, LivingEntity target, String key, String mechanic, double strength,
                     int duration, int stacks, String auraLease, double statScale) {
        this.source = source;
        this.target = target;
        this.key = key;
        this.mechanic = mechanic;
        this.strength = strength;
        this.duration = duration;
        this.stacks = stacks;
        this.auraLease = auraLease;
        this.statScale = statScale;
    }

    /** May be null for a legacy, source-less API application. */
    public Player getSource() { return source; }
    public LivingEntity getTarget() { return target; }
    public String getKey() { return key; }
    public String getMechanic() { return mechanic; }
    public double getStrength() { return strength; }
    /** Effective ticks after tenacity; -1 is a stance or current aura membership. */
    public int getDuration() { return duration; }
    public int getStacks() { return stacks; }
    public String getAuraLease() { return auraLease; }
    public double getStatScale() { return statScale; }
    public boolean isAura() { return !auraLease.isEmpty(); }
    @Override public boolean isCancelled() { return cancelled; }
    @Override public void setCancelled(boolean value) { cancelled = value; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
