package dev.mobarena.core;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Personal numeric health. The title reads real server values, independently of client heart
 * scaling.
 */
final class HealthHud implements Listener {
    private static final double VANILLA_ROW = 20;
    private final MobCorePlugin plugin;
    private final Map<UUID, View> viewers = new HashMap<>();
    private final BukkitTask timer;

    HealthHud(MobCorePlugin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        timer = Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 1, 2);
    }

    private void refresh() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            GameMode mode = player.getGameMode();
            if (player.isDead() || (mode != GameMode.SURVIVAL && mode != GameMode.ADVENTURE)) {
                remove(player);
                continue;
            }
            // A locally installed resource pack can hide hearts before a player has a class or
            // reports a pack status. All survival/adventure players need the replacement display.
            var maximum = player.getAttribute(Attribute.MAX_HEALTH);
            if (maximum == null) continue;
            double max = maximum.getValue();
            double hp = player.getHealth();
            var view = viewers.computeIfAbsent(player.getUniqueId(), ignored -> new View());
            view.scale(player, plugin.state().definition(player) != null && max > VANILLA_ROW);
            var next =
                    new Readout(
                            tenths(hp),
                            tenths(max),
                            tenths(plugin.combat().availableShield(player)),
                            tenths(player.getAbsorptionAmount()),
                            condition(player));
            float progress = max <= 0 ? 0 : (float) Math.clamp(hp / max, 0d, 1d);
            if (view.bar == null) {
                view.bar =
                        BossBar.bossBar(
                                next.title(),
                                progress,
                                BossBar.Color.RED,
                                BossBar.Overlay.PROGRESS);
                player.showBossBar(view.bar);
            } else {
                if (!next.equals(view.readout)) view.bar.name(next.title());
                if (progress != view.bar.progress()) view.bar.progress(progress);
            }
            view.readout = next;
        }
    }

    private static String condition(Player player) {
        if (player.hasPotionEffect(PotionEffectType.POISON)) return "中毒";
        if (player.hasPotionEffect(PotionEffectType.WITHER)) return "凋零";
        return player.isFrozen() ? "冰冻" : "";
    }

    // Show one decimal when needed. A living target below 0.05 HP must not read as dead.
    private static long tenths(double value) {
        return value > 0 ? Math.max(1L, Math.round(value * 10)) : 0L;
    }

    private record Readout(long hp, long max, long shield, long absorption, String condition) {
        private static String number(long value) {
            return value % 10 == 0 ? Long.toString(value / 10) : value / 10 + "." + value % 10;
        }

        Component title() {
            StringBuilder label =
                    new StringBuilder("生命 ").append(number(hp)).append(" / ").append(number(max));
            if (shield > 0) label.append("  护盾 ").append(number(shield));
            if (absorption > 0) label.append("  伤害吸收 ").append(number(absorption));
            if (!condition.isEmpty()) label.append("  ").append(condition);
            return Component.text(label.toString());
        }
    }

    private static final class View {
        BossBar bar;
        Readout readout;
        boolean ownsScale, previousEnabled;
        double previousScale;

        void scale(Player player, boolean compact) {
            if (!compact) {
                if (ownsScale
                        && player.isHealthScaled()
                        && player.getHealthScale() == VANILLA_ROW) {
                    if (previousScale != VANILLA_ROW) player.setHealthScale(previousScale);
                    player.setHealthScaled(previousEnabled);
                }
                ownsScale = false;
                return;
            }
            if (player.isHealthScaled() && player.getHealthScale() <= VANILLA_ROW) return;
            previousEnabled = player.isHealthScaled();
            previousScale = player.getHealthScale();
            ownsScale = true;
            // Paper only scales the packets used to draw hearts; combat still uses real HP.
            player.setHealthScale(VANILLA_ROW);
        }
    }

    private void remove(Player player) {
        View view = viewers.remove(player.getUniqueId());
        if (view != null) {
            if (view.bar != null) player.hideBossBar(view.bar);
            view.scale(player, false);
        }
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        remove(event.getPlayer());
    }

    @EventHandler
    public void respawn(PlayerRespawnEvent event) {
        remove(event.getPlayer());
    }

    void close() {
        timer.cancel();
        HandlerList.unregisterAll(this);
        for (Player player : Bukkit.getOnlinePlayers()) remove(player);
        viewers.clear();
    }
}
