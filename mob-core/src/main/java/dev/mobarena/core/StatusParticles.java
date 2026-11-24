package dev.mobarena.core;

import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Bounded receiver-specific feedback; no persistent entity for each status. */
final class StatusParticles {
    private final MobCorePlugin plugin;

    StatusParticles(MobCorePlugin plugin) {
        this.plugin = plugin;
    }

    void update(Player owner, List<Model.StatusView> statuses, int tick) {
        statuses = statuses.stream().filter(s -> !s.mechanic().startsWith("shield_")).toList();
        if (statuses.isEmpty() || !plugin.getConfig().getBoolean("status-effects.enabled", true)
                || owner.getGameMode() == GameMode.SPECTATOR) return;
        int interval = Math.clamp(plugin.getConfig().getInt("status-effects.interval", 10), 4, 40);
        if (Math.floorMod(tick + owner.getEntityId(), interval) > 1) return;
        int statusLimit = Math.clamp(plugin.getConfig().getInt("status-effects.max-statuses", 3), 1, 3);
        int viewerLimit = Math.clamp(plugin.getConfig().getInt("status-effects.max-viewers", 16), 1, 32);
        double radius = Math.clamp(plugin.getConfig().getDouble("status-effects.radius", 24), 4, 48);
        Location origin = owner.getLocation();
        List<Player> viewers = new ArrayList<>();
        viewers.add(owner);
        if (!owner.isInvisible() && !plugin.engine().isConcealed(owner)) for (Player viewer : owner.getTrackedBy()) {
            if (viewers.size() >= viewerLimit) break;
            if (viewer != owner && viewer.isOnline() && viewer.getWorld() == origin.getWorld()
                    && viewer.canSee(owner) && viewer.getLocation().distanceSquared(origin) <= radius * radius)
                viewers.add(viewer);
        }
        // Reading is sorted by rule priority. Rotate lower-priority entries without creating rigs.
        int start = statuses.size() > statusLimit ? Math.floorMod(tick / 40, statuses.size()) : 0;
        List<Model.StatusView> chosen = new ArrayList<>();
        if (statuses.getFirst().priority() >= 80) chosen.add(statuses.getFirst());
        for (int i = 0; i < statuses.size() && chosen.size() < statusLimit; i++) {
            var status = statuses.get((start + i) % statuses.size());
            if (!chosen.contains(status)) chosen.add(status);
        }
        for (var status : chosen) {
            var visual = plugin.catalog().visuals().get(status.visual());
            var color = StatusPresentation.color(status);
            var dust = new Particle.DustOptions(Color.fromRGB(color.value()),
                    visual == null ? .65f : (float) Math.clamp(visual.size(), .2, 1.5));
            Particle particle = Particle.DUST;
            if (visual != null) try {
                var wanted = Particle.valueOf(visual.particle().toUpperCase(java.util.Locale.ROOT));
                if (wanted.getDataType() == Void.class) particle = wanted;
            } catch (IllegalArgumentException ignored) { }
            var points = points(status.mechanic(), tick, owner.isSneaking() ? 1.5 : 1.8);
            if (status.mechanic().equals("none") && visual != null && visual.pattern().equals("beam")) {
                points = List.of(new double[]{0, .35, -.4}, new double[]{0, .75, -.4},
                        new double[]{0, 1.15, -.4}, new double[]{0, 1.55, -.4});
            }
            for (Player viewer : viewers) for (var point : points) {
                if (particle == Particle.DUST)
                    viewer.spawnParticle(particle, origin.getX() + point[0], origin.getY() + point[1],
                            origin.getZ() + point[2], 1, 0, 0, 0, 0, dust);
                else viewer.spawnParticle(particle, origin.getX() + point[0], origin.getY() + point[1],
                        origin.getZ() + point[2], 1, 0, 0, 0, 0);
            }
        }
    }

    static List<double[]> points(String mechanic, int tick, double height) {
        List<double[]> result = new ArrayList<>(4);
        double phase = tick * .095;
        for (int point = 0; point < 4; point++) {
            double angle = phase + point * Math.PI / 2;
            switch (mechanic) {
                case "root", "grounded", "cripple", "entangle", "tether", "suppress", "suppression", "grab" -> {
                    double x = point < 2 ? -.43 : .43, z = point % 2 == 0 ? -.43 : .43;
                    result.add(new double[]{x, .12 + .025 * Math.sin(phase), z});
                }
                case "stun", "sleep", "fear", "charm", "taunt", "airborne" ->
                        result.add(new double[]{Math.cos(angle) * .32, height + .25 + .08 * Math.sin(angle * 2), Math.sin(angle) * .32});
                case "silence", "break_passive" ->
                        result.add(new double[]{(point - 1.5) * .12, height + .2 - (point - 1.5) * .08, .03});
                case "disarm", "blind", "attack_slow" ->
                        result.add(new double[]{.43, .8 + point * .12, Math.sin(angle) * .2});
                case "slow" ->
                        result.add(new double[]{Math.cos(angle) * .5, .06, Math.sin(angle) * .5});
                case "poison", "wither", "burn", "ignite", "resource_drain", "grievous" ->
                        result.add(new double[]{Math.cos(angle) * .43, .3 + ((tick * .025 + point * .25) % 1) * (height - .25), Math.sin(angle) * .43});
                case "mark" ->
                        result.add(new double[]{Math.sin(point * Math.PI / 2) * .14, height + .35 + Math.cos(point * Math.PI / 2) * .14, 0});
                case "invulnerable", "control_immune", "cc_immune", "magic_immune", "ethereal" ->
                        result.add(new double[]{Math.cos(angle) * .57, .3 + point * (height - .25) / 3, Math.sin(angle) * .57});
                default ->
                        result.add(new double[]{Math.cos(angle) * .57, .75 + .16 * Math.sin(angle * 2), Math.sin(angle) * .57});
            }
        }
        return result;
    }
}
