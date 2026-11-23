package dev.mobarena.shop;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired after MobShop has persisted a player's new selection. An empty ID means unequipped. */
public final class ProfessionEquipEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final Player player;
    private final String professionId;
    public ProfessionEquipEvent(Player player, String professionId) { this.player = player; this.professionId = professionId; }
    public Player getPlayer() { return player; }
    public String getProfessionId() { return professionId; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
