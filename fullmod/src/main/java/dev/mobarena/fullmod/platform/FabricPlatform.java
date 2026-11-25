package dev.mobarena.fullmod.platform;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.engine.damage.DamageMath;
import dev.mobarena.combat.engine.event.ScopedEventBus;
import dev.mobarena.combat.engine.scope.DefaultLifecycleScope;
import dev.mobarena.combat.engine.stat.DirtyStatBlock;
import dev.mobarena.combat.engine.tick.CombatTicker;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** One server-owned clock and scope tree for the shared, loader-independent engine. */
public final class FabricPlatform {
    private static final Logger LOG = LoggerFactory.getLogger("MobArena/Platform");
    private static FabricPlatform instance;
    private final MainThreadGuard guard;
    private final DefaultLifecycleScope root;
    private final Map<UUID, LifecycleScope> actors = new HashMap<>();
    private final CombatTicker ticker;
    private final ScopedEventBus events;

    private FabricPlatform(MinecraftServer server) {
        guard = () -> {
            if (!server.isSameThread()) throw new IllegalStateException("Combat accessed outside server thread");
        };
        root = new DefaultLifecycleScope("fabric", guard);
        ticker = new CombatTicker(guard, failure -> LOG.error("Combat tick callback failed", failure));
        events = new ScopedEventBus(guard, failure -> LOG.error("Combat event callback failed", failure));
    }

    public static void start(MinecraftServer server) {
        if (instance != null) instance.closeAll();
        instance = new FabricPlatform(server);
    }

    public static FabricPlatform get() {
        if (instance == null) throw new IllegalStateException("Fabric combat platform is not started");
        return instance;
    }

    public CombatTicker ticker() { return ticker; }
    public ScopedEventBus events() { return events; }
    public LifecycleScope rootScope() { return root; }

    public LifecycleScope scope(UUID actor) {
        guard.check();
        return actors.computeIfAbsent(actor, key -> root.child("actor:" + key));
    }

    public void close(UUID actor) {
        guard.check();
        LifecycleScope scope = actors.remove(actor);
        if (scope != null) scope.close();
    }

    public void tick() { ticker.tick(); }

    public DirtyStatBlock stats(Map<String, Double> bases) {
        var stats = new DirtyStatBlock(guard);
        bases.forEach((key, value) -> stats.setBase(new StatKey(key), value));
        return stats;
    }

    public double damageMultiplier(double resistance) {
        guard.check();
        return DamageMath.resistanceMultiplier(resistance);
    }

    public void closeAll() {
        guard.check();
        try { root.close(); }
        finally {
            actors.clear();
            ticker.close();
            if (instance == this) instance = null;
        }
    }
}
