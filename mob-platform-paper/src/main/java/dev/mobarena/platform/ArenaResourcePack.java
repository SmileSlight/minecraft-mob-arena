package dev.mobarena.platform;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.wrappers.EnumWrappers;
import com.google.common.collect.MapMaker;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.Plugin;

import java.net.SocketAddress;
import java.util.Map;
import java.util.UUID;

/** Per-connection acknowledgements for the arena pack, including the initial configuration phase. */
public final class ArenaResourcePack implements AutoCloseable, Listener {
    public static final UUID ID = UUID.fromString("07299f6b-110b-4c50-8f66-46bfa01c04ac");
    // Both APIs expose the Netty channel's cached remoteAddress object. Weak identity keys keep
    // simultaneous clients, reconnects reusing a port, and abandoned logins independent.
    private final Map<SocketAddress, Boolean> applied = new MapMaker().weakKeys().makeMap();
    // ProtocolLib can also supply Paper's retained login CraftPlayer before its
    // game connection is attached. Its identity is specific to this login.
    private final Map<Player, Boolean> loginPlayers = new MapMaker().weakKeys().makeMap();
    private final PacketAdapter configuration;

    ArenaResourcePack(Plugin plugin) {
        configuration = new PacketAdapter(PacketAdapter.params(plugin, PacketType.Configuration.Client.RESOURCE_PACK_ACK)
                .optionAsync().listenerPriority(ListenerPriority.MONITOR)) {
            @Override
            public void onPacketReceiving(PacketEvent event) {
                if (event.isCancelled() || !ID.equals(event.getPacket().getUUIDs().readSafely(0))) return;
                var status = event.getPacket().getResourcePackStatus().readSafely(0);
                var player = event.getPlayer();
                boolean success = status == EnumWrappers.ResourcePackStatus.SUCCESSFULLY_LOADED;
                if (event.isPlayerTemporary()) record(player.getAddress(), success);
                else if (success) loginPlayers.put(player, true);
                else loginPlayers.remove(player);
            }
        };
        ProtocolLibrary.getProtocolManager().addPacketListener(configuration);
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void inGame(PlayerResourcePackStatusEvent event) {
        if (!ID.equals(event.getID())) return;
        loginPlayers.remove(event.getPlayer());
        record(event.getPlayer().getConnection().getAddress(),
                event.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED);
    }

    private void record(SocketAddress address, boolean success) {
        if (address == null) return;
        if (success) applied.put(address, true);
        else applied.remove(address);
    }

    public boolean loaded(Player player) {
        var connection = player.getConnection();
        return loginPlayers.containsKey(player) || (connection != null && connection.getAddress() != null
                && applied.containsKey(connection.getAddress()));
    }

    @Override
    public void close() {
        ProtocolLibrary.getProtocolManager().removePacketListener(configuration);
        HandlerList.unregisterAll(this);
        applied.clear();
        loginPlayers.clear();
    }
}
