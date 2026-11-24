package dev.mobarena.platform.display;

import org.bukkit.entity.Player;

interface DisplayTransport {
    int nextEntityId();
    void spawn(Player viewer, DisplaySnapshot display);
    void metadata(Player viewer, DisplaySnapshot display, DisplaySnapshot previous);
    void move(Player viewer, DisplaySnapshot display);
    void destroy(Player viewer, int entityId);
}
