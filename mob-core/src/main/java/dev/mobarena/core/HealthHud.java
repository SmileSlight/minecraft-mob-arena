package dev.mobarena.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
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

final class HealthHud implements Listener {
    private final MobCorePlugin plugin;
    private final SkillItems items;
    private final OverheadHealth heads;
    private final Map<UUID, View> views = new HashMap<>();
    private final BukkitTask timer;
    private int ticks;

    HealthHud(MobCorePlugin plugin, SkillItems items) {
        this.plugin = plugin;
        this.items = items;
        heads = new OverheadHealth(plugin);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        timer = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 2);
    }

    void hint(Player player, String text) {
        if (!hasVitals(player)) {
            player.sendActionBar(Component.text(text));
            return;
        }
        View view = views.computeIfAbsent(player.getUniqueId(), ignored -> new View());
        // A three-row mount occupies the regular feedback lane. Keep its health, the resource
        // meter and the feedback all readable while riding it.
        if (mountRows(player) == 3 && items.packed(player)) {
            player.sendMessage(Component.text(text));
            return;
        }
        view.message = text;
        view.expiry = ticks + 40;
        refresh(player, view);
    }

    private boolean hasVitals(Player p) {
        return !p.isDead() && switch (p.getGameMode()) {
            case SURVIVAL, ADVENTURE -> true;
            case CREATIVE -> plugin.state().definition(p) != null;
            default -> false;
        };
    }

    private void tick() {
        ticks += 2;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (hasVitals(p)) refresh(p, views.computeIfAbsent(p.getUniqueId(), ignored -> new View()));
            else remove(p);
        }
        heads.update();
    }

    private void refresh(Player p, View view) {
        var attribute = p.getAttribute(Attribute.MAX_HEALTH);
        if (attribute == null) return;
        double hp = p.getHealth(), max = attribute.getValue();
        var profession = plugin.state().definition(p);
        view.scale(p, profession != null && max > 20);
        String type = profession == null ? "food" : profession.resource().type();
        int palette = switch (type) {
            case "mana" -> 1;
            case "rage" -> 2;
            case "energy" -> 3;
            default -> 4;
        };
        // These are only display values. A spent spell must never change food, saturation or sprint.
        double resource = profession == null ? p.getFoodLevel() : plugin.state().resource(p);
        double limit = profession == null ? 20 : plugin.state().maxResource(p);
        double shield = plugin.combat().availableShield(p) + p.getAbsorptionAmount();
        String health = number(hp) + "/" + number(max);
        if (shield > 0 && health.length() + number(shield).length() < 19) health += "+" + number(shield);
        String resourceText = limit > 0 ? number(resource) + "/" + number(limit) : "--";
        String hint = ticks < view.expiry ? view.message : "";
        String condition = condition(p);
        boolean packed = items.packed(p);
        int level = 0, xpStep = 0;
        String progress = "";
        if (p.getGameMode() == GameMode.CREATIVE && profession != null) {
            level = plugin.state().level(p);
            int xp = plugin.state().xp(p);
            boolean capped = level >= profession.progression().maxLevel();
            int goal = capped ? 0 : profession.progression().requiredXp(level);
            xpStep = capped ? 40 : steps(xp, goal);
            progress = "等级 " + level + (capped ? " · 满级" : " · 经验 " + xp + "/" + goal)
                    + " · 技能点 " + plugin.state().points(p);
            if (packed && hint.isEmpty() && mountRows(p) < 3) hint = progress;
        }
        if (packed && !condition.isEmpty()) hint = hint.isEmpty() ? condition : condition + " · " + hint;
        var next = new Reading(health, steps(hp, max), resourceText, steps(resource, limit),
                               palette, packed, hint, condition, mountRows(p), level, xpStep, progress);
        if (next.equals(view.last) && ticks % 20 != 0) return;
        if (packed) {
            p.sendActionBar(CombatHudFont.display(next.healthStep(), health, palette, next.resourceStep(),
                                                  resourceText, hint, next.mountRows(), level, xpStep));
        } else {
            String title = switch (type) {
                case "mana" -> "法力"; case "rage" -> "怒气"; case "energy" -> "能量";
                case "food" -> "饱食"; default -> "资源";
            };
            String plain = "生命 " + health + (condition.isEmpty() ? "" : " " + condition)
                    + (limit > 0 ? "   " + title + " " + resourceText : "")
                    + (progress.isEmpty() ? "" : "   " + progress);
            p.sendActionBar(Component.text(hint.isEmpty() ? plain : hint));
        }
        view.last = next;
    }

    private static String condition(Player p) {
        if (p.hasPotionEffect(PotionEffectType.POISON)) return "中毒";
        if (p.hasPotionEffect(PotionEffectType.WITHER)) return "凋零";
        return p.isFrozen() ? "冰冻" : "";
    }

    private static int mountRows(Player p) {
        if (!(p.getVehicle() instanceof LivingEntity vehicle)) return 0;
        var max = vehicle.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return 0;
        int hearts = Math.min(30, (int) (max.getValue() + 0.5) / 2);
        return (hearts + 9) / 10;
    }

    private static int steps(double value, double max) {
        return max <= 0 || value <= 0 ? 0 : Math.clamp(Math.round(value / max * 40), 1, 40);
    }

    private static String number(double value) {
        long n = value > 0 ? Math.max(1L, Math.round(value * 10)) : 0L;
        return n % 10 == 0 ? Long.toString(n / 10) : n / 10 + "." + n % 10;
    }

    private record Reading(String hp, int healthStep, String resource, int resourceStep,
                           int palette, boolean packed, String hint, String condition, int mountRows,
                           int creativeLevel, int xpStep, String progress) {}

    private static final class View {
        Reading last;
        String message = "";
        int expiry;
        boolean ownsScale, previousEnabled;
        double previousScale;

        void scale(Player player, boolean compact) {
            if (!compact) {
                if (ownsScale && player.isHealthScaled() && player.getHealthScale() == 20) {
                    if (previousScale != 20) player.setHealthScale(previousScale);
                    player.setHealthScaled(previousEnabled);
                }
                ownsScale = false;
            } else if (!player.isHealthScaled() || player.getHealthScale() > 20) {
                previousEnabled = player.isHealthScaled();
                previousScale = player.getHealthScale();
                ownsScale = true;
                player.setHealthScale(20);
            }
        }
    }

    private void remove(Player p) {
        View view = views.remove(p.getUniqueId());
        if (view != null) {
            view.scale(p, false);
            p.sendActionBar(Component.empty());
        }
    }
    @EventHandler public void quit(PlayerQuitEvent event) { remove(event.getPlayer()); }
    @EventHandler public void respawn(PlayerRespawnEvent event) { remove(event.getPlayer()); }

    void close() {
        timer.cancel();
        HandlerList.unregisterAll(this);
        for (Player p : Bukkit.getOnlinePlayers()) remove(p);
        heads.close();
    }
}
