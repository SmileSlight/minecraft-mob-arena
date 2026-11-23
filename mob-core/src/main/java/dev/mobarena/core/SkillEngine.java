package dev.mobarena.core;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

public final class SkillEngine implements Listener {
    private record Rule(UUID player, String skill) {}

    private static final class Chain {
        final Set<Rule> fired = new HashSet<>();
        int effects;
        boolean reaction;
        Player hurtPlayer;
        double hurtHealth;
    }

    private static final class Zone {
        final Player owner;
        final String skillId;
        final Model.Skill skill;
        final String profession;
        final int rank;
        final long born;
        final boolean reaction;
        final Set<UUID> hit = new HashSet<>();
        boolean selfHit;
        final Location origin;
        final List<Location> turns = new ArrayList<>();
        int pathSegment;
        Location anchor, lastScan;
        Vector direction;

        Zone(
                Player owner,
                String profession,
                String skillId,
                Model.Skill skill,
                int rank,
                long tick,
                boolean reaction) {
            this.reaction = reaction;
            this.owner = owner;
            this.profession = profession;
            this.skillId = skillId;
            this.skill = skill;
            this.rank = rank;
            this.born = tick;
            this.anchor = owner.getLocation();
            this.origin = anchor.clone();
            this.lastScan = anchor.clone();
            this.direction = SkillSpace.heading(owner);
        }
    }

    private final MobCorePlugin plugin;
    private final SkillStatus status;
    private final SkillVisuals visuals;
    private final Set<Zone> zones = new LinkedHashSet<>();
    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
    private final Map<UUID, Map<String, Long>> schedules = new HashMap<>();
    private final BukkitTask timer;
    private Chain chain;
    private long tick;
    private int tickEffects;

    public SkillEngine(MobCorePlugin plugin) {
        this.plugin = plugin;
        this.status = new SkillStatus(plugin);
        this.visuals = new SkillVisuals(plugin);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        this.timer = Bukkit.getScheduler().runTaskTimer(plugin, this::advance, 1L, 1L);
    }

    public String cast(Player owner, String skillId) {
        Model.Profession profession = profession(owner);
        if (profession == null) return "请先装备一个职业。";
        Model.Skill skill = profession.skills().get(skillId);
        if (skill == null && skillId.matches("[1-4]")) {
            int slot = Integer.parseInt(skillId);
            for (var entry : profession.skills().entrySet()) {
                if (entry.getValue().trigger().equals("cast") && entry.getValue().slot() == slot) {
                    skillId = entry.getKey();
                    skill = entry.getValue();
                    break;
                }
            }
        }
        if (skill == null || !skill.trigger().equals("cast")) return "没有这个主动技能。";
        if (!active(owner)) return "当前状态无法施法。";
        LivingEntity target = skill.area() == null ? SkillSpace.aim(owner) : null;
        String id = skillId;
        Model.Skill chosen = skill;
        return inChain(() -> activate(owner, id, chosen, target));
    }

    public void onHit(Player owner, LivingEntity target, boolean basic) {
        if (!basic || !active(owner)) return;
        Model.Profession definition = profession(owner);
        if (definition == null) return;
        inChain(
                () -> {
                    if (!definition.attackVisual().isEmpty())
                        visuals.play(owner, target, definition.attackVisual(), false, tick);
                    fire(owner, definition, "attack", target);
                    return null;
                });
    }

    public void onHurt(Player victim, LivingEntity source) {
        onHurt(victim, source, victim.getHealth());
    }

    public void onHurt(Player victim, LivingEntity source, double healthAfterHit) {
        Model.Profession definition = profession(victim);
        if (definition == null || !active(victim)) return;
        inChain(
                () -> {
                    boolean previous = chain.reaction;
                    Player previousPlayer = chain.hurtPlayer;
                    double previousHealth = chain.hurtHealth;
                    chain.reaction = true;
                    chain.hurtPlayer = victim;
                    chain.hurtHealth = healthAfterHit;
                    try {
                        fire(victim, definition, "hurt", source);
                    } finally {
                        chain.reaction = previous;
                        chain.hurtPlayer = previousPlayer;
                        chain.hurtHealth = previousHealth;
                    }
                    return null;
                });
    }

    public double buffBonus(LivingEntity target, String stat) {
        return status.bonus(target, stat, tick);
    }

    public boolean previewVisual(Player player, String visualId) {
        return visuals.play(player, player, visualId, true, tick);
    }

    private Model.Profession profession(Player owner) {
        return plugin.catalog().professions().get(plugin.state().profession(owner));
    }

    private boolean active(Player player) {
        return player.isOnline() && !player.isDead() && player.getGameMode() != GameMode.SPECTATOR;
    }

    private void fire(
            Player owner, Model.Profession definition, String trigger, LivingEntity target) {
        for (var entry : definition.skills().entrySet()) {
            if (entry.getValue().trigger().equals(trigger))
                activate(owner, entry.getKey(), entry.getValue(), target);
        }
    }

    private <T> T inChain(Supplier<T> work) {
        if (chain != null) return work.get();
        chain = new Chain();
        try {
            return work.get();
        } finally {
            chain = null;
        }
    }

    private String activate(Player owner, String id, Model.Skill skill, LivingEntity target) {
        int rank = plugin.state().rank(owner, id);
        if (rank < 1) return "这个技能尚未解锁。";
        var clocks = cooldowns.computeIfAbsent(owner.getUniqueId(), ignored -> new HashMap<>());
        String clockKey = plugin.state().profession(owner) + "/" + id;
        long left = clocks.getOrDefault(clockKey, 0L) - tick;
        if (left > 0) return String.format(Locale.ROOT, "技能冷却中，还需 %.1f 秒。", left / 20.0);
        Rule rule = new Rule(owner.getUniqueId(), id);
        if (chain.fired.size() >= 64 || chain.fired.contains(rule) || tickEffects >= 8192)
            return "本次技能触发已达上限。";
        if (skill.area() == null) {
            if (target == null
                    && skill.effects().stream().noneMatch(e -> e.target().equals("self")))
                return "准星内没有有效目标。";
            if (!matches(skill.condition(), owner, target)) return "尚未满足技能的触发条件。";
        } else if (zones.size() >= 256
                || zones.stream().filter(z -> z.owner.equals(owner)).count() >= 12) {
            return "场上持续区域已达上限。";
        }
        if (!plugin.state().spend(owner, skill.cost())) return "当前职业资源不足。";
        chain.fired.add(rule);
        double haste = Math.max(0, plugin.state().stat(owner, "ability_haste"));
        long delay = (long) Math.ceil(skill.cooldown() * 20.0 / (1.0 + haste / 100.0));
        if (delay > 0) clocks.put(clockKey, tick + delay);
        if (skill.area() == null) {
            if (!apply(owner, target, skill, rank, true, true))
                return "已施放「" + skill.name() + "」，本次没有效果生效。";
        } else {
            Zone zone =
                    new Zone(
                            owner,
                            plugin.state().profession(owner),
                            id,
                            skill,
                            rank,
                            tick,
                            chain.reaction);
            if (zone.skill.area().duration() > 1) zones.add(zone);
            AreaMarker.draw(owner, skill.area(), zone.anchor, zone.direction, tick);
            scan(zone);
        }
        return "已施放「" + skill.name() + "」。";
    }

    private boolean matches(Model.Condition condition, Player owner, LivingEntity other) {
        LivingEntity subject = condition.subject().equals("self") ? owner : other;
        return switch (condition.type()) {
            case "always" -> true;
            case "all" ->
                    condition.children().stream().allMatch(child -> matches(child, owner, other));
            case "any" ->
                    condition.children().stream().anyMatch(child -> matches(child, owner, other));
            case "not" -> !matches(condition.children().getFirst(), owner, other);
            case "buff" ->
                    subject != null
                            && status.stacks(subject, condition.key(), tick) >= condition.value();
            case "effect" ->
                    subject != null
                            && status.recent(subject, condition.key(), condition.value(), tick);
            case "health_below" -> {
                var max = subject == null ? null : subject.getAttribute(Attribute.MAX_HEALTH);
                if (max == null) yield false;
                double health =
                        subject.equals(chain.hurtPlayer) ? chain.hurtHealth : subject.getHealth();
                yield health < max.getValue() * condition.value();
            }
            case "resource_at_least" ->
                    subject instanceof Player player
                            && plugin.state().resource(player) >= condition.value();
            case "level_at_least" ->
                    subject instanceof Player player
                            && plugin.state().level(player) >= condition.value();
            case "chance" -> ThreadLocalRandom.current().nextDouble() < condition.value();
            default -> false;
        };
    }

    private boolean apply(
            Player owner,
            LivingEntity other,
            Model.Skill skill,
            int rank,
            boolean self,
            boolean targeted) {
        boolean done = false;
        for (Model.Effect effect : skill.effects()) {
            if (!active(owner)) break;
            boolean isSelf = effect.target().equals("self");
            if (isSelf ? !self : !targeted) continue;
            LivingEntity entity = isSelf ? owner : other;
            if (entity == null || entity.isDead() || !owner.getWorld().equals(entity.getWorld()))
                continue;
            if (chain.effects >= 2048 || tickEffects >= 8192) break;
            chain.effects++;
            tickEffects++;
            if (effect(owner, entity, effect, rank)) {
                done = true;
                if (!effect.tag().isEmpty() && entity.isValid() && !entity.isDead())
                    status.tag(entity, effect.tag(), tick);
            }
        }
        return done;
    }

    private boolean effect(Player owner, LivingEntity target, Model.Effect effect, int rank) {
        double amount = effect.amount() + (rank - 1) * effect.perRank();
        if (effect.adRatio() != 0)
            amount += effect.adRatio() * plugin.state().stat(owner, "attack_damage");
        if (effect.apRatio() != 0)
            amount += effect.apRatio() * plugin.state().stat(owner, "ability_power");
        if (!Double.isFinite(amount)) return false;
        if (!owner.equals(target)
                && hostile(effect, amount)
                && !plugin.combat().canAffectHostile(owner, target)) return false;
        return switch (effect.type()) {
            case "damage" ->
                    amount > 0
                            && (chain.reaction
                                    ? plugin.combat()
                                            .hitReaction(owner, target, amount, effect.key())
                                    : plugin.combat().hit(owner, target, amount, effect.key()));
            case "heal" -> amount > 0 && plugin.combat().heal(owner, target, amount);
            case "shield" ->
                    amount > 0
                            && plugin.combat()
                                    .shield(owner, target, amount, Math.max(1, effect.duration()));
            case "buff" -> status.addBuff(target, effect, tick);
            case "remove_buff" -> status.removeBuff(target, effect.key());
            case "slow" ->
                    status.slow(
                            target,
                            amount,
                            plugin.combat().controlTicks(target, effect.duration()),
                            tick);
            case "dash", "knockback" ->
                    displace(owner, target, amount, effect.type().equals("dash"));
            case "resource" -> {
                if (!(target instanceof Player player)) yield false;
                double before = plugin.state().resource(player);
                plugin.state().gain(player, amount);
                yield plugin.state().resource(player) != before;
            }
            case "visual" -> visuals.play(owner, target, effect.key(), false, tick);
            case "fabled" -> !chain.reaction && plugin.castFabled(owner, effect.key());
            default -> false;
        };
    }

    private boolean hostile(Model.Effect effect, double amount) {
        return switch (effect.type()) {
            case "damage", "dash", "knockback", "slow" -> true;
            case "resource" -> amount < 0;
            case "buff", "remove_buff" -> {
                Model.Buff buff = plugin.catalog().buffs().get(effect.key());
                boolean removing = effect.type().equals("remove_buff");
                yield buff != null
                        && buff.stats().values().stream()
                                .anyMatch(value -> removing ? value > 0 : value < 0);
            }
            default -> false;
        };
    }

    private static boolean displace(
            Player owner, LivingEntity target, double strength, boolean dash) {
        if (strength <= 0) return false;
        Vector direction =
                dash
                        ? owner.getEyeLocation().getDirection()
                        : target.getLocation()
                                .toVector()
                                .subtract(owner.getLocation().toVector())
                                .setY(0);
        if (direction.lengthSquared() < 1e-8) direction = SkillSpace.heading(owner);
        direction.normalize().multiply(Math.min(strength, 3.5));
        if (!dash) direction.setY(Math.min(.55, .18 + .15 * strength));
        target.setVelocity(direction);
        return true;
    }

    private void scan(Zone zone) {
        Model.Area area = zone.skill.area();
        boolean once = area.hit().equals("once");
        Set<LivingEntity> targets = new LinkedHashSet<>();
        Location from = zone.lastScan;
        zone.turns.add(zone.anchor);
        for (Location corner : zone.turns) {
            for (LivingEntity entity :
                    SkillSpace.targets(
                            zone.owner,
                            area,
                            from,
                            corner,
                            zone.direction,
                            once ? zone.hit : Set.of())) {
                targets.add(entity);
                if (targets.size() >= 48) break;
            }
            if (targets.size() >= 48) break;
            from = corner;
        }
        zone.turns.clear();
        boolean allowSelf = !once || !zone.selfHit;
        boolean selfVisited = false;
        for (LivingEntity other : targets) {
            if (!matches(zone.skill.condition(), zone.owner, other)) continue;
            if (once) {
                if (zone.hit.size() >= 256) break;
                zone.hit.add(other.getUniqueId());
            }
            apply(zone.owner, other, zone.skill, zone.rank, allowSelf && !selfVisited, true);
            selfVisited = true;
        }
        if (allowSelf
                && !selfVisited
                && targets.isEmpty()
                && matches(zone.skill.condition(), zone.owner, null)) {
            apply(zone.owner, null, zone.skill, zone.rank, true, false);
            selfVisited = true;
        }
        if (once && selfVisited) zone.selfHit = true;
        zone.lastScan = zone.anchor.clone();
    }

    private void advance() {
        tick++;
        tickEffects = 0;
        status.tick(tick);
        visuals.tick(tick);
        if (tick % 100 == 0) {
            cooldowns
                    .values()
                    .removeIf(
                            timers -> {
                                timers.values().removeIf(until -> until <= tick);
                                return timers.isEmpty();
                            });
        }
        // Damage callbacks may start or remove zones synchronously during a scan.
        for (Zone zone : List.copyOf(zones)) {
            if (!zones.contains(zone)) continue;
            if (!step(zone)) zones.remove(zone);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!active(player)) continue;
            Model.Profession profession = profession(player);
            if (profession == null) continue;
            for (var entry : profession.skills().entrySet()) {
                String id = entry.getKey();
                Model.Skill skill = entry.getValue();
                if (!skill.trigger().equals("pulse") && !skill.trigger().equals("area")) continue;
                Map<String, Long> timers =
                        schedules.computeIfAbsent(player.getUniqueId(), ignored -> new HashMap<>());
                long next = timers.computeIfAbsent(id, ignored -> tick + skill.interval());
                if (tick < next) continue;
                timers.put(id, tick + skill.interval());
                inChain(() -> activate(player, id, skill, null));
            }
        }
    }

    private boolean step(Zone zone) {
        long age = tick - zone.born;
        Model.Area area = zone.skill.area();
        if (age >= area.duration()
                || !active(zone.owner)
                || !zone.owner.getWorld().equals(zone.anchor.getWorld())
                || !zone.profession.equals(plugin.state().profession(zone.owner))) return false;
        boolean stopped = false;
        if (area.anchor().equals("follow")) {
            zone.anchor = zone.owner.getLocation();
            zone.direction = SkillSpace.heading(zone.owner);
            zone.lastScan = zone.anchor.clone();
        } else if (area.anchor().equals("projectile") || area.anchor().equals("path")) {
            Location next =
                    area.anchor().equals("projectile")
                            ? zone.anchor.clone().add(zone.direction.clone().multiply(area.speed()))
                            : pathPosition(zone, age);
            stopped = advanceAnchor(zone, next);
        }
        boolean mobile = area.anchor().equals("projectile") || area.anchor().equals("path");
        if (age % 4 == 0) AreaMarker.draw(zone.owner, area, zone.anchor, zone.direction, tick);
        if (stopped || age % area.every() == 0 || (mobile && age + 1 == area.duration())) {
            inChain(
                    () -> {
                        chain.fired.add(new Rule(zone.owner.getUniqueId(), zone.skillId));
                        chain.reaction = zone.reaction;
                        scan(zone);
                        return null;
                    });
        }
        return !stopped;
    }

    private static Location pathPosition(Zone zone, long age) {
        List<Model.Waypoint> points = zone.skill.area().path();
        // The importer guarantees a tick-zero origin and strictly increasing waypoint ticks.
        if (points.isEmpty()) return zone.anchor;
        while (zone.pathSegment + 1 < points.size()
                && points.get(zone.pathSegment + 1).tick() < age) {
            zone.pathSegment++;
            zone.turns.add(zone.anchor.clone());
        }
        Model.Waypoint a = points.get(zone.pathSegment);
        Model.Waypoint b = points.get(Math.min(zone.pathSegment + 1, points.size() - 1));
        double f =
                a == b ? 0 : Math.clamp((age - a.tick()) / (double) (b.tick() - a.tick()), 0d, 1d);
        double right = a.x() + (b.x() - a.x()) * f;
        double up = a.y() + (b.y() - a.y()) * f;
        double forward = a.z() + (b.z() - a.z()) * f;
        Vector dir = zone.direction;
        return zone.origin
                .clone()
                .add(
                        dir.getX() * forward - dir.getZ() * right,
                        up,
                        dir.getZ() * forward + dir.getX() * right);
    }

    private static boolean advanceAnchor(Zone zone, Location next) {
        Vector shift = next.toVector().subtract(zone.anchor.toVector());
        double length = shift.length();
        if (length < 1e-9) return false;
        // Do not load chunks to simulate an offscreen projectile or an imported long path segment.
        int a = zone.anchor.getBlockX() >> 4, b = next.getBlockX() >> 4;
        int c = zone.anchor.getBlockZ() >> 4, d = next.getBlockZ() >> 4;
        for (int cx = Math.min(a, b); cx <= Math.max(a, b); cx++) {
            for (int cz = Math.min(c, d); cz <= Math.max(c, d); cz++) {
                if (!next.getWorld().isChunkLoaded(cx, cz)) return true;
            }
        }
        Vector direction = shift.multiply(1 / length);
        Location probe = zone.anchor.clone().add(0, .5, 0);
        RayTraceResult wall =
                probe.getWorld()
                        .rayTraceBlocks(probe, direction, length, FluidCollisionMode.NEVER, true);
        if (wall == null) {
            zone.anchor = next;
            return false;
        }
        double travelled = Math.max(0, wall.getHitPosition().distance(probe.toVector()) - .015);
        zone.anchor.add(direction.multiply(travelled));
        return true;
    }

    public void clear(Player owner) {
        UUID id = owner.getUniqueId();
        // Cooldowns are keyed by profession and keep running across switches, death and reconnects.
        schedules.remove(id);
        zones.removeIf(zone -> zone.owner.equals(owner));
        status.clear(owner);
        visuals.clear(id);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clear(event.getPlayer());
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        if (event.getEntity() instanceof Player player) clear(player);
        else status.clear(event.getEntity());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        // Preserve cooldowns and resource costs when a player changes worlds.
        zones.removeIf(zone -> zone.owner.equals(event.getPlayer()));
        visuals.clear(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onEntitiesUnload(EntitiesUnloadEvent event) {
        event.getEntities()
                .forEach(
                        entity -> {
                            if (entity instanceof LivingEntity living
                                    && !(entity instanceof Player)) status.clear(living);
                        });
    }

    public void close() {
        timer.cancel();
        HandlerList.unregisterAll(this);
        reset();
    }

    /**
     * Discard all old definitions, including state on non-player targets, after a successful
     * reload.
     */
    public void reset() {
        status.close();
        visuals.close();
        zones.clear();
        schedules.clear();
        cooldowns.clear();
    }
}
