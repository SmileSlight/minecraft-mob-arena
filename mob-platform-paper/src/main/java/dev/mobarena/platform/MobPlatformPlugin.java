package dev.mobarena.platform;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.event.EventBus;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.tick.TickPhase;
import dev.mobarena.combat.engine.event.ScopedEventBus;
import dev.mobarena.combat.engine.scope.DefaultLifecycleScope;
import dev.mobarena.combat.engine.tick.CombatTicker;
import dev.mobarena.platform.display.PacketDisplayRenderer;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Objects;
import java.util.logging.Level;

/** One platform clock and entity-id allocator shared by all dependent game plugins. */
public final class MobPlatformPlugin extends JavaPlugin {
    private final MainThreadGuard guard = () -> {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Combat state requires the Paper main thread");
    };
    private CombatTicker ticker;
    private LifecycleScope root;
    private EventBus events;
    private PacketDisplayRenderer displays;
    private ArenaResourcePack arenaPack;
    private BukkitTask task;
    private long scopeSequence;

    public static MobPlatformPlugin require(JavaPlugin dependent) {
        var plugin = dependent.getServer().getPluginManager().getPlugin("MobPlatform");
        if (!(plugin instanceof MobPlatformPlugin platform) || !platform.isEnabled())
            throw new IllegalStateException("A matching enabled MobPlatform is required");
        return platform;
    }

    public MainThreadGuard guard() { return guard; }
    public CombatTicker ticker() { guard.check(); return Objects.requireNonNull(ticker, "platform not enabled"); }
    public EventBus events() { guard.check(); return Objects.requireNonNull(events, "platform not enabled"); }
    public PacketDisplayRenderer displays() { guard.check(); return Objects.requireNonNull(displays, "platform not enabled"); }
    public ArenaResourcePack arenaPack() { return arenaPack; }
    public LifecycleScope scope(String owner) { guard.check(); return root.child(owner + "@" + ++scopeSequence); }

    @Override
    public void onEnable() {
        try {
            guard.check();
            root = new DefaultLifecycleScope("platform", guard);
            ticker = new CombatTicker(guard, failure -> getLogger().log(Level.SEVERE, "Combat tick participant failed", failure));
            root.onClose(ticker);
            events = new ScopedEventBus(guard);
            displays = new PacketDisplayRenderer(this);
            root.onClose(displays);
            arenaPack = new ArenaResourcePack(this);
            root.onClose(arenaPack);
            ticker.register(TickPhase.NETWORK_FLUSH, "platform/display-flush", displays::tick, root);
            task = Bukkit.getScheduler().runTaskTimer(this, ticker::tick, 1, 1);
            Objects.requireNonNull(getCommand("mobplatform")).setExecutor((sender, command, label, args) -> {
                if (!sender.hasPermission("mobplatform.admin")) return false;
                sender.sendMessage("MobPlatform tick=" + ticker.currentTick() + " displays=" + displays.stats());
                return true;
            });
        } catch (Exception | LinkageError failure) {
            getLogger().log(Level.SEVERE, "MobPlatform failed to initialize; dependent plugins will not start", failure);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        if (task != null) task.cancel();
        if (root != null) root.close();
        if (displays != null) displays.close();
    }
}
