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
import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.tick.TickPhase;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class HealthHud implements Listener {
    private final MobCorePlugin plugin;
    private final SkillItems items;
    private final OverheadHealth heads;
    private final StatusOrbit orbits;
    private final StatusHud statuses;
    private final StatusParticles statusParticles;
    private final Map<UUID, View> views = new HashMap<>();
    private final Registration timer;
    private int ticks;

    HealthHud(MobCorePlugin plugin, SkillItems items) {
        this.plugin = plugin;
        this.items = items;
        orbits = new StatusOrbit(plugin, items);
        statuses = new StatusHud(plugin);
        statusParticles = new StatusParticles(plugin);
        heads = new OverheadHealth(plugin);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        timer = plugin.loop().repeat(TickPhase.PRESENTATION, "health-hud", 2, this::tick);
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

    boolean toggleStatusHud(Player player) {
        return statuses.toggle(player);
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
        var statusReading = StatusPresentation.reading(plugin, p);
        statuses.update(p, statusReading, ticks);
        statusParticles.update(p, statusReading, ticks);
        view.scale(p, profession != null && max > 20);
        String type = profession == null ? "food" : profession.resource().type();
        // These are only display values. A spent spell must never change food, saturation or sprint.
        double resource = profession == null ? p.getFoodLevel() : plugin.state().resource(p);
        double limit = profession == null ? 20 : plugin.state().maxResource(p);
        var shields = plugin.combat().shieldReading(p);
        int appearance = plugin.engine().statusAppearance(p);
        boolean empowered = (appearance & SkillStatus.WEAPON) != 0;
        if (empowered != view.empowered) {
            view.empowered = empowered;
            plugin.updateSkillItems(p);
        }
        int flags = (shields.timed() > 0 ? 1 : 0) | (shields.decaying() > 0 ? 2 : 0)
                | (shields.charges() > 0 ? 4 : 0) | ((appearance & SkillStatus.AURA) != 0 ? 8 : 0);
        orbits.update(p, flags, ticks);
        String hint = ticks < view.expiry ? view.message : "";
        int level = 0, xp = 0, goal = 0, points = 0;
        if (p.getGameMode() == GameMode.CREATIVE && profession != null) {
            level = plugin.state().level(p);
            xp = plugin.state().xp(p);
            goal = level >= profession.progression().maxLevel() ? 0 : profession.progression().requiredXp(level);
            points = plugin.state().points(p);
        }
        var next = new Reading(tenths(hp), tenths(max), steps(hp, max), tenths(p.getAbsorptionAmount()),
                tenths(shields.timed()), tenths(shields.decaying()), tenths(shields.charged()), shields.charges(),
                tenths(resource), tenths(limit), steps(resource, limit), type, items.packed(p),
                hint, condition(p), mountRows(p), level, xp, goal, points);
        if (!next.equals(view.last)) {
            view.last = next;
            view.component = render(next);
        } else if (ticks % 20 != 0) return;
        p.sendActionBar(view.component);
    }

    private static Component render(Reading r) {
        int palette = switch (r.type()) {
            case "mana" -> 1;
            case "rage" -> 2;
            case "energy" -> 3;
            default -> 4;
        };
        String health = number(r.hp()) + "/" + number(r.max());
        if (r.absorption() > 0 && health.length() + number(r.absorption()).length() < 19)
            health += "+" + number(r.absorption());
        String resource = r.limit() > 0 ? number(r.resource()) + "/" + number(r.limit()) : "--";
        String progress = "";
        String hint = r.hint();
        int xpStep = 0;
        if (r.level() > 0) {
            progress = "等级 " + r.level() + (r.goal() == 0 ? " · 满级" : " · 经验 " + r.xp() + "/" + r.goal())
                    + " · 技能点 " + r.points();
            xpStep = r.goal() == 0 ? 40 : steps(r.xp(), r.goal());
            if (r.packed() && hint.isEmpty() && r.mountRows() < 3) hint = progress;
        }
        if (r.packed()) {
            if (!r.condition().isEmpty()) hint = hint.isEmpty() ? r.condition() : r.condition() + " · " + hint;
            return CombatHudFont.display(r.healthStep(), health, palette, r.resourceStep(), resource,
                    hint, r.mountRows(), r.level(), xpStep,
                    r.timed(), r.decaying(), r.charged(), r.charges());
        }

        String title = switch (r.type()) {
            case "mana" -> "法力"; case "rage" -> "怒气"; case "energy" -> "能量";
            case "food" -> "饱食"; default -> "资源";
        };
        Component result = hint.isEmpty() ? Component.text("生命 " + health + (r.condition().isEmpty() ? "" : " " + r.condition())
                + (r.limit() > 0 ? "   " + title + " " + resource : "")
                + (progress.isEmpty() ? "" : "   " + progress)) : Component.text(hint);
        if (r.timed() > 0) result = result.append(shieldLabel(" 蓝盾 ", r.timed(), 0x79c9fa));
        if (r.decaying() > 0) result = result.append(shieldLabel(" 灰盾 ", r.decaying(), 0xc2cad0));
        if (r.charged() > 0) result = result.append(shieldLabel(" 金盾 ", r.charged(), 0xf8d47b))
                .append(Component.text("×" + r.charges(), net.kyori.adventure.text.format.TextColor.color(0xf8d47b)));
        return result;
    }

    private static Component shieldLabel(String name, long amount, int rgb) {
        return Component.text(name + number(amount), net.kyori.adventure.text.format.TextColor.color(rgb));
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

    private static long tenths(double value) {
        return value > 0 ? Math.max(1L, Math.round(value * 10)) : 0L;
    }

    private static String number(long n) {
        return n % 10 == 0 ? Long.toString(n / 10) : n / 10 + "." + n % 10;
    }

    private record Reading(long hp, long max, int healthStep, long absorption, long timed, long decaying, long charged, int charges, long resource, long limit,
                           int resourceStep, String type, boolean packed, String hint, String condition,
                           int mountRows, int level, int xp, int goal, int points) {}

    private static final class View {
        Reading last;
        Component component;
        String message = "";
        int expiry;
        boolean ownsScale, previousEnabled, empowered;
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
        orbits.clear(p);
        statuses.clear(p);
        View view = views.remove(p.getUniqueId());
        if (view != null) {
            view.scale(p, false);
            p.sendActionBar(Component.empty());
        }
    }
    @EventHandler public void quit(PlayerQuitEvent event) { remove(event.getPlayer()); }
    @EventHandler public void respawn(PlayerRespawnEvent event) { remove(event.getPlayer()); }

    void close() {
        timer.close();
        HandlerList.unregisterAll(this);
        for (Player p : Bukkit.getOnlinePlayers()) remove(p);
        heads.close();
        orbits.close();
    }
}
