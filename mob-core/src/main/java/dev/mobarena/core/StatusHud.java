package dev.mobarena.core;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Private native overlay lanes; never replace another plugin's scoreboard or boss bars. */
final class StatusHud {
    private static final int PAGE_TICKS = 20, PAGE_SIZE = 2;
    private final MobCorePlugin plugin;
    private final NamespacedKey disabledKey;
    private final Map<UUID, View> views = new HashMap<>();

    StatusHud(MobCorePlugin plugin) {
        this.plugin = plugin;
        disabledKey = new NamespacedKey(plugin, "status-hud-disabled");
    }

    void update(Player player, List<Model.StatusView> statuses, int ticks) {
        if (statuses.isEmpty() || !plugin.getConfig().getBoolean("status-ui.enabled", true)
                || player.getPersistentDataContainer().has(disabledKey, PersistentDataType.BYTE)) {
            clear(player);
            return;
        }
        View view = views.computeIfAbsent(player.getUniqueId(), ignored -> new View());
        view.durations.keySet().removeIf(key -> statuses.stream().noneMatch(s -> s.key().equals(key)));
        view.firstSeen.keySet().removeIf(key -> statuses.stream().noneMatch(s -> s.key().equals(key)));
        for (var status : statuses) view.firstSeen.putIfAbsent(status.key(), ticks);
        for (var status : statuses) if (status.remainingTicks() >= 0)
            view.durations.merge(status.key(), status.remainingTicks(), Math::max);
        List<Model.StatusView> buffs = statuses.stream().filter(s -> !StatusPresentation.harmful(s)).toList();
        List<Model.StatusView> debuffs = statuses.stream().filter(StatusPresentation::harmful).toList();
        updateLane(player, view, buffs, false, ticks);
        updateLane(player, view, debuffs, true, ticks);
    }

    boolean toggle(Player player) {
        boolean enabled = player.getPersistentDataContainer().has(disabledKey, PersistentDataType.BYTE);
        if (enabled) player.getPersistentDataContainer().remove(disabledKey);
        else {
            player.getPersistentDataContainer().set(disabledKey, PersistentDataType.BYTE, (byte) 1);
            clear(player);
        }
        return enabled;
    }

    private void updateLane(Player player, View view, List<Model.StatusView> states,
                            boolean harmful, int ticks) {
        BossBar bar = harmful ? view.debuffs : view.buffs;
        if (states.isEmpty()) {
            if (bar != null) player.hideBossBar(bar);
            if (harmful) view.debuffs = null;
            else view.buffs = null;
            return;
        }
        int newest = states.stream().mapToInt(s -> view.firstSeen.getOrDefault(s.key(), ticks)).max().orElse(ticks);
        List<Model.StatusView> ordered = states.stream().sorted((a, b) -> {
            int firstA = view.firstSeen.getOrDefault(a.key(), ticks), firstB = view.firstSeen.getOrDefault(b.key(), ticks);
            boolean freshA = ticks - firstA < PAGE_TICKS, freshB = ticks - firstB < PAGE_TICKS;
            if (freshA != freshB) return freshA ? -1 : 1;
            if (freshA && firstA != firstB) return Integer.compare(firstB, firstA);
            return Integer.compare(b.priority(), a.priority());
        }).toList();
        int pages = (ordered.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        int page = Math.floorMod((ticks - newest) / PAGE_TICKS, pages);
        var shown = ordered.subList(page * PAGE_SIZE, Math.min(ordered.size(), (page + 1) * PAGE_SIZE));
        String heading = harmful ? "减益 " : "增益 ";
        Component name = Component.text(heading, TextColor.color(harmful ? 0xff9b88 : 0xaadf94));
        float progress = 1;
        for (int i = 0; i < shown.size(); i++) {
            var status = shown.get(i);
            if (i > 0) name = name.append(Component.text(" | ", TextColor.color(0xb8c1c3)));
            String amount = StatusPresentation.compact(plugin.catalog(), status);
            name = name.append(Component.text(StatusPresentation.limit(status.name(), 7), StatusPresentation.color(status)))
                    .append(Component.text((amount.isEmpty() ? "" : " " + amount) + " "
                            + StatusPresentation.time(status.remainingTicks())));
            long duration = view.durations.getOrDefault(status.key(), Math.max(1L, status.remainingTicks()));
            if (status.remainingTicks() >= 0)
                progress = Math.min(progress, (float) Math.clamp(status.remainingTicks() / (double) Math.max(1L, duration), 0, 1));
        }
        if (pages > 1) name = name.append(Component.text(" [" + (page + 1) + "/" + pages + "]",
                TextColor.color(0xb8c1c3)));
        if (bar == null) {
            bar = BossBar.bossBar(name, progress, harmful ? BossBar.Color.RED : BossBar.Color.GREEN,
                    BossBar.Overlay.PROGRESS);
            if (harmful) view.debuffs = bar;
            else view.buffs = bar;
            player.showBossBar(bar);
        } else {
            if (!bar.name().equals(name)) bar.name(name);
            if (bar.progress() != progress) bar.progress(progress);
        }
    }

    void clear(Player player) {
        View view = views.remove(player.getUniqueId());
        if (view == null) return;
        if (view.buffs != null) player.hideBossBar(view.buffs);
        if (view.debuffs != null) player.hideBossBar(view.debuffs);
    }

    private static final class View {
        BossBar buffs, debuffs;
        final Map<String, Long> durations = new HashMap<>();
        final Map<String, Integer> firstSeen = new HashMap<>();
    }
}
