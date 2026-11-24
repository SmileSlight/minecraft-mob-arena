package dev.mobarena.core;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.wrappers.EnumWrappers;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Observe key release before Paper can discard it for an already-stopped carried stack. */
final class RightUsePackets implements AutoCloseable {
    private final ProtocolManager manager;
    private final PacketAdapter listener;
    private final MobCorePlugin core;
    private final Map<Player, Integer> clientProtocols = new IdentityHashMap<>();
    private Plugin viaPlugin;
    private Object viaApi;
    private Method viaPlayerVersion;
    private boolean warnedProtocol;

    RightUsePackets(MobCorePlugin core, SkillItems input) {
        this.core = core;
        manager = ProtocolLibrary.getProtocolManager();
        AtomicBoolean threadWarning = new AtomicBoolean();
        listener = new PacketAdapter(PacketAdapter.params(core, PacketType.Play.Client.BLOCK_DIG)
                .optionSync().listenerPriority(ListenerPriority.MONITOR)) {
            @Override
            public void onPacketReceiving(PacketEvent event) {
                if (event.isPlayerTemporary()
                        || event.getPacket().getPlayerDigTypes().readSafely(0)
                        != EnumWrappers.PlayerDigType.RELEASE_USE_ITEM) return;
                if (!Bukkit.isPrimaryThread()) {
                    if (threadWarning.compareAndSet(false, true))
                        core.getLogger().severe("ProtocolLib 松手监听未在主线程执行；未处理原始松手输入，请检查配套版本。");
                    return;
                }
                input.packetReleased(event.getPlayer(), !event.isCancelled());
            }
        };
        manager.addPacketListener(listener);
    }

    int clientProtocol(Player player) {
        Integer cached = clientProtocols.get(player);
        if (cached != null) return cached;
        int protocol;
        try {
            Plugin via = Bukkit.getPluginManager().getPlugin("ViaVersion");
            if (via != null && via.isEnabled()) {
                if (viaPlugin != via) {
                    viaPlugin = via;
                    viaApi = null;
                    viaPlayerVersion = null;
                    ClassLoader loader = via.getClass().getClassLoader();
                    Class<?> entry = Class.forName("com.viaversion.viaversion.api.Via", true, loader);
                    Class<?> api = Class.forName("com.viaversion.viaversion.api.ViaAPI", true, loader);
                    viaApi = entry.getMethod("getAPI").invoke(null);
                    viaPlayerVersion = api.getMethod("getPlayerVersion", UUID.class);
                }
                // Via can translate the handshake observed by ProtocolLib to the server version.
                // Query the client version from its public API rather than enabling slow old clients.
                if (viaApi == null || viaPlayerVersion == null) return Integer.MIN_VALUE;
                Object version = viaPlayerVersion.invoke(viaApi, player.getUniqueId());
                protocol = version instanceof Integer value ? value : Integer.MIN_VALUE;
            } else protocol = manager.getProtocolVersion(player);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            if (!warnedProtocol) {
                warnedProtocol = true;
                core.getLogger().warning("无法确认客户端协议；已禁用该连接的按住施法输入，避免原版减速。" + failure.getClass().getSimpleName());
            }
            return Integer.MIN_VALUE;
        }
        if (protocol > 0) clientProtocols.put(player, protocol);
        return protocol;
    }

    void forget(Player player) {
        clientProtocols.remove(player);
    }

    @Override
    public void close() {
        manager.removePacketListener(listener);
        clientProtocols.clear();
        viaPlugin = null;
        viaApi = null;
        viaPlayerVersion = null;
    }
}
