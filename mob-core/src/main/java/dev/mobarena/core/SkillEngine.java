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
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.scope.ScopeLease;
import dev.mobarena.combat.api.tick.TickPhase;
import dev.mobarena.combat.api.vfx.VfxCue;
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

    private static final class CastResult {
        LivingEntity recipient;
        Location wall;
        boolean object, calledFunction;
        CastVisuals.Handle visual = CastVisuals.Handle.EMPTY;

        void createdObject() {
            object = true;
            visual.dismiss();
        }

        boolean wallAt(Location at) {
            if (at == null) return false;
            wall = at;
            return true;
        }
    }

    private static final class Chain {
        final Set<Rule> fired = new HashSet<>();
        final Set<UUID> stopped = new HashSet<>();
        int effects;
        boolean reaction, invalidated;
        Player hurtPlayer;
        double hurtHealth;
    }

    private static final class Zone {
        final Player owner;
        final String skillId;
        final Model.Skill skill;
        final String profession;
        final ScopeLease sourceLease;
        int rank;
        final long born;
        long until;
        final boolean reaction;
        final Set<UUID> hit = new HashSet<>();
        boolean selfHit;
        final Location origin;
        final LivingEntity lock;
        final List<Location> turns = new ArrayList<>();
        int pathSegment;
        boolean returning;
        double returnSpeed;
        boolean releasePlayed;

        final CastResult result = new CastResult();
        Location anchor, lastScan;
        Vector direction;

        Zone(
                Player owner,
                String profession,
                String skillId,
                Model.Skill skill,
                int rank,
                long tick,
                boolean reaction,
                Location origin,
                LivingEntity lock,
                ScopeLease sourceLease) {
            this.lock = lock;
            this.reaction = reaction;
            this.owner = owner;
            this.profession = profession;
            this.sourceLease = sourceLease;
            this.skillId = skillId;
            this.skill = skill;
            this.rank = rank;
            this.born = tick;
            this.until = tick + skill.area().duration();
            this.anchor = origin.clone();
            this.origin = anchor.clone();
            this.lastScan = anchor.clone();
            this.direction = SkillSpace.heading(owner);
            this.releasePlayed = skill.area().delay() == 0;
        }
    }

    private final MobCorePlugin plugin;
    private final SkillStatus status;
    private final PhaseSteps phases = new PhaseSteps();
    private final SkillVisuals visuals;
    private final CastVisuals castVisuals;
    private final TerrainWalls walls;
    private final PackSkills pack;
    private final ArenaObjects objects;
    private final AuraFields auras = new AuraFields(this);
    private final Set<Zone> zones = new LinkedHashSet<>();
    private record PendingArt(UUID owner, Runnable show) {}
    private final java.util.ArrayDeque<PendingArt> pendingArt = new java.util.ArrayDeque<>();
    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
    private record Pulse(UUID player, String id, Model.Skill skill, long due) {}
    private final java.util.PriorityQueue<Pulse> pulses = new java.util.PriorityQueue<>(
            java.util.Comparator.comparingLong(Pulse::due).thenComparing(Pulse::player).thenComparing(Pulse::id));
    private final Map<UUID, Model.Profession> periodicOwners = new HashMap<>();
    private final Registration timer, statusTimer, projectileTimer, presentationTimer;
    private Chain chain;
    private long tick;
    private int tickEffects;

    public SkillEngine(MobCorePlugin plugin) {
        this.plugin = plugin;
        this.tick = plugin.loop().now();
        this.status = new SkillStatus(plugin);
        this.visuals = new SkillVisuals(plugin);
        this.castVisuals = new CastVisuals(plugin);
        this.walls = new TerrainWalls(plugin);
        this.pack = new PackSkills(plugin);
        this.objects = new ArenaObjects(plugin);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        statusTimer = plugin.loop().repeat(TickPhase.STATUS, "skill-status", 1, this::advanceStatus);
        projectileTimer = plugin.loop().repeat(TickPhase.PROJECTILE, "skill-regions", 1, this::advanceZones);
        timer = plugin.loop().repeat(TickPhase.SKILL, "skill-timelines", 1, this::advance);
        presentationTimer = plugin.loop().repeat(TickPhase.PRESENTATION, "skill-visuals", 1, () -> {
            visuals.tick(tick);
            castVisuals.tick(tick);
        });
    }

    /** Resolve one public input slot against its owner's current buffs in declaration order. */
    String activeSkillId(Player player, int slot) {
        Model.Profession definition = profession(player);
        if (definition == null) return null;
        for (var row : definition.skills().entrySet()) {
            var skill = row.getValue();
            if (skill.trigger().equals("variant")
                    && skill.slot() == slot
                    && status.stacks(player, skill.activationBuff(), tick) > 0) return row.getKey();
        }
        return definition.baseId(slot);
    }

    int cooldownTicks(Player player, String id) {
        var clocks = cooldowns.get(player.getUniqueId());
        if (clocks == null) return 0;
        String key = plugin.state().profession(player) + "/" + id;
        return (int) Math.clamp(clocks.getOrDefault(key, 0L) - tick, 0L, (long) Integer.MAX_VALUE);
    }

    record CastAttempt(boolean spent, String message) {}

    public String cast(Player owner, String token) {
        return tryCast(owner, token).message();
    }

    CastAttempt tryCast(Player owner, String token) {
        Model.Profession profession = profession(owner);
        if (profession == null) return new CastAttempt(false, "请先装备一个职业。");
        if (!active(owner)) return new CastAttempt(false, "当前状态无法施法。");
        if (!status.canCast(owner, tick)) return new CastAttempt(false, "处于沉默或硬控状态，无法施放主动技能。");
        Model.Skill named = profession.skills().get(token);
        int slot;
        if (token.matches("[1-4]")) slot = Integer.parseInt(token);
        else if (named != null
                && (named.trigger().equals("cast") || named.trigger().equals("variant")))
            slot = named.slot();
        else return new CastAttempt(false, "没有这个主动技能。");
        String id = activeSkillId(owner, slot);
        if (id == null) return new CastAttempt(false, "当前职业未配置主动技能 " + slot + "。");
        if (named != null && named.trigger().equals("variant") && !token.equals(id))
            return new CastAttempt(false, "当前姿态或强化窗口尚未开启这个变招。");
        Model.Skill chosen = profession.skills().get(id);
        LivingEntity target =
                chosen.area() == null
                        ? SkillSpace.aim(owner)
                        : chosen.area().anchor().equals("lock")
                                ? SkillSpace.sight(owner, chosen.area().range()).entity()
                                : null;
        CastAttempt result = inChain(() -> activate(owner, id, chosen, target));
        plugin.updateSkillItems(owner);
        return result;
    }

    /**
     * Called for the currently selected, armed slot. Preview must never trigger an effect or change
     * a cooldown.
     */
    void previewAim(Player owner, String id, AimOverlay preview) {
        if (!active(owner) || plugin.state().rank(owner, id) < 1) return;
        Model.Skill skill = profession(owner).skills().get(id);
        Model.Area area = skill.area();
        if (area == null) {
            previewDirect(owner, skill, id, preview);
            return;
        }
        Location origin = SkillSpace.origin(owner, area);
        if (area.anchor().equals("lock")) {
            var sight = SkillSpace.sight(owner, area.range());
            if (!lockValid(owner, sight.entity(), area.range())) {
                preview.trace(owner.getEyeLocation(), sight.end());
                preview.point(sight.end(), false);
                return;
            }
            origin = sight.entity().getLocation();
            preview.trace(owner.getEyeLocation(), sight.entity().getEyeLocation());
        }
        if (origin == null) {
            preview.point(SkillSpace.sight(owner, area.range()).end(), false);
            return;
        }
        Vector direction = SkillSpace.heading(owner);
        AreaMarker.outline(preview, area, origin, direction);
        if (area.anchor().equals("projectile") || area.anchor().equals("path")) {
            previewRoute(owner, area, origin, direction, preview);
        }
    }

    private void previewDirect(Player owner, Model.Skill skill, String id, AimOverlay preview) {
        boolean targetBased =
                usesTarget(skill.condition())
                        || skill.effects().stream()
                                .anyMatch(effect -> !effect.target().equals("self"));
        if (targetBased) {
            var sight = SkillSpace.sight(owner);
            preview.trace(owner.getEyeLocation(), sight.end());
            boolean eligible =
                    skill.effects().stream().allMatch(e -> e.target().equals("self"))
                            || skill.effects().stream()
                                    .anyMatch(
                                            e ->
                                                    !e.target().equals("self")
                                                            && recipient(
                                                                    owner,
                                                                    sight.entity(),
                                                                    e.target()));
            boolean valid =
                    sight.entity() != null
                            && eligible
                            && (hasChance(skill.condition())
                                    || matchesSkill(skill, owner, sight.entity()));
            preview.point(sight.end(), valid);
            if (valid && skill.effects().stream().anyMatch(e -> e.type().equals("chain_damage"))) {
                Set<UUID> visited = new HashSet<>();
                LivingEntity previous = sight.entity();
                for (int hop = 1; hop < 3; hop++) {
                    visited.add(previous.getUniqueId());
                    LivingEntity next =
                            nextLink(
                                    owner,
                                    previous.getLocation(),
                                    previous.getEyeLocation(),
                                    visited);
                    if (next == null) break;
                    preview.trace(previous.getEyeLocation(), next.getEyeLocation());
                    previous = next;
                }
            }
        }
        boolean motion = false;
        for (var e : skill.effects()) {
            if (e.type().equals("function") && objects.preview(owner, e.key(), preview)) {
                motion = true;
            } else if (e.type().equals("blink") || e.type().equals("blink_strike")) {
                Location destination = e.type().equals("blink")
                        ? phases.destination(owner, e.key(), magnitude(owner, e, plugin.state().rank(owner, id)), tick)
                        : phases.behind(owner, SkillSpace.aim(owner));
                if (destination != null) preview.point(destination.clone().add(0, .18, 0), true);
                else preview.point(owner.getLocation().add(0, .2, 0), false);
                motion = true;
            } else if (e.type().equals("terrain")) {
                var cells = walls.plan(owner);
                if (cells.isEmpty())
                    preview.point(owner.getLocation().add(SkillSpace.heading(owner).multiply(3)),
                            false);
                for (var cell : cells) preview.wallCell(cell.getLocation());
                motion = true;
            } else if (e.target().equals("self")
                    && (e.type().equals("dash") || e.type().equals("recoil"))) {
                double speed =
                        Math.clamp(magnitude(owner, e, plugin.state().rank(owner, id)), 0, 3.5);
                Vector velocity =
                        e.type().equals("dash")
                                ? owner.getEyeLocation().getDirection().multiply(speed)
                                : SkillSpace.heading(owner).multiply(-speed).setY(.25);
                // Show initial impulse direction. Actual jump distance depends on collisions, drag
                // and input.
                Location start = owner.getLocation().add(0, .4, 0);
                preview.trace(start, start.clone().add(velocity.multiply(3)));
                motion = true;
            }
        }
        if (!targetBased && !motion)
            preview.point(owner.getLocation().add(0, .2, 0), true);
    }

    private void previewRoute(Player owner, Model.Area area, Location origin, Vector heading, AimOverlay preview) {
        Location prev = origin;
        // A returning path retraces the same segment. Mark its actual turning point, including
        // when an obstacle shortens the outbound leg.
        int count = area.anchor().equals("projectile") || area.obstacle().equals("return")
                ? 1 : area.path().size() - 1;
        double remaining = 64;
        for (int i = 1; i <= count && remaining > 0; i++) {
            Location end;
            if (area.anchor().equals("projectile")) {
                end =
                        origin.clone()
                                .add(
                                        heading.clone()
                                                .multiply(area.speed() * (area.duration() - 1)));
            } else {
                var wp = area.path().get(i);
                end = pathPoint(origin, heading, wp, wp, 0);
            }
            double distance = prev.distance(end);
            boolean capped = distance > remaining;
            if (capped) {
                Vector v = end.toVector().subtract(prev.toVector()).multiply(remaining / distance);
                end = prev.clone().add(v);
            }
            // Use the same half-block-high collision probe as the moving area.
            Location actual = travel(prev, end, area);
            double lift = area.originHeight() >= 0 ? 0 : .2;
            preview.trace(prev.clone().add(0, lift, 0), actual.clone().add(0, lift, 0));
            if (actual != end || i == count) {
                if (!capped || actual != end) AreaMarker.outline(preview, area, actual, heading);
                break;
            }
            remaining -= distance;
            prev = end;
        }
    }

    @EventHandler(ignoreCancelled = true, priority = org.bukkit.event.EventPriority.MONITOR)
    public void sneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        Model.Profession definition = profession(player);
        if (event.isSneaking() && definition != null && active(player)) {
            inChain(
                    () -> {
                        fire(player, definition, "sneak", null);
                        return null;
                    });
        }
    }

    public void onHit(Player owner, LivingEntity target, boolean basic) {
        if (!basic || !active(owner)) return;
        status.breakConceal(owner, tick);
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

    int statusAppearance(Player player) {
        return status.appearance(player, profession(player), tick);
    }

    public boolean weaponEmpowered(Player player) {
        return (statusAppearance(player) & SkillStatus.WEAPON) != 0;
    }

    public double buffBonus(LivingEntity target, String stat) {
        return status.bonus(target, stat, tick);
    }

    public List<Model.StatusView> statusReading(LivingEntity target) {
        return status.reading(target, tick);
    }

    public boolean hasStatusMechanic(LivingEntity target, String mechanic) {
        return status.has(target, mechanic, tick);
    }

    public boolean hasStatus(LivingEntity target, String key) {
        return status.stacks(target, key, tick) > 0;
    }

    public boolean isConcealed(Player target) { return status.isConcealed(target); }

    public boolean applyStatus(Player source, LivingEntity target, String key, double strength, int duration, int stacks) {
        return applyStatus(source, target, key, strength, duration, stacks, false);
    }

    boolean applyObjectStatus(Player source, LivingEntity target, String key, double strength, int duration, int stacks) {
        return applyStatus(source, target, key, strength, duration, stacks, true);
    }

    private boolean applyStatus(Player source, LivingEntity target, String key, double strength, int duration,
                                int stacks, boolean objectSource) {
        var rule = plugin.catalog().buffs().get(key);
        if (rule == null || source == null || !source.isOnline() || source.isDead()
                || source.getWorld() != target.getWorld()) return false;
        if (SkillStatus.hostile(rule) && !source.equals(target) && !plugin.combat().canAffectHostile(source, target)) return false;
        Model.Effect effect = new Model.Effect("buff", "target", key, "", strength, 0, 0, 0,
                duration, stacks, "timed", 0, new Model.Condition("always", "self", "", 1, List.of()));
        return objectSource ? status.addObjectBuff(source, target, effect, strength, tick)
                : status.addBuff(source, target, effect, strength, false, tick);
    }

    public boolean applyAuraBuff(Player source, LivingEntity target, String key, double strength, int duration,
                                 int stacks, String lease, double statScale) {
        var rule = plugin.catalog().buffs().get(key);
        if (rule == null || !active(source) || source.getWorld() != target.getWorld()) return false;
        if (SkillStatus.hostile(rule) && !source.equals(target) && !plugin.combat().canAffectHostile(source, target)) return false;
        return status.addAura(source, target, key, strength, duration, stacks, lease, statScale, tick);
    }

    public boolean applyAuraBuff(Player source, LivingEntity target, String key, double strength, int duration,
                                 int stacks, String lease) {
        return applyAuraBuff(source, target, key, strength, duration, stacks, lease, 1);
    }

    public boolean clearAuraLease(LivingEntity target, String lease) { return status.clearAuraLease(target, lease, tick); }
    public boolean releaseAuraLease(LivingEntity target, String lease, int linger) { return status.releaseAuraLease(target, lease, linger, tick); }

    public boolean canBasicAttack(Player source) { return status.canAttack(source, false, tick); }
    boolean canBasicAttack(Player source, boolean forced) { return status.canAttack(source, forced, tick); }
    boolean canUseMobility(Player source) { return status.canDash(source, tick); }
    boolean canReceiveDisplacement(LivingEntity target) { return status.canDisplace(target, tick); }
    double statusStatMultiplier(LivingEntity target, String key) { return status.statMultiplier(target, key, tick); }
    double outgoingStatusMultiplier(LivingEntity target) { return status.outgoing(target, tick); }
    double incomingStatusMultiplier(LivingEntity target, String kind, boolean periodic) {
        return status.incoming(target, kind, tick) * (!periodic ? 1 + status.strength(target, "sleep", tick) : 1);
    }
    double recoveryStatusMultiplier(LivingEntity target) { return status.recovery(target, tick); }
    boolean statusDamageImmune(LivingEntity target, String kind) { return status.damageImmune(target, kind, tick); }
    boolean hasCombatStatus(LivingEntity target) { return status.any(target, tick); }
    void statusDirectDamage(LivingEntity target) { status.wake(target, tick); }
    void statusBasicStarted(Player source) { status.breakConceal(source, tick); }

    public boolean previewVisual(Player player, String visualId) {
        return visuals.play(player, player, visualId, true, tick);
    }

    private Model.Profession profession(Player owner) {
        return plugin.catalog().professions().get(plugin.state().profession(owner));
    }

    private boolean active(Player player) {
        return (chain == null || !chain.invalidated && !chain.stopped.contains(player.getUniqueId()))
                && player.isOnline() && !player.isDead() && player.getGameMode() != GameMode.SPECTATOR
                && plugin.hasActiveHeroPermission(player);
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

    private CastAttempt activate(Player owner, String id, Model.Skill skill, LivingEntity target) {
        if (!active(owner)) return new CastAttempt(false, "职业或本次触发链已经失效。");
        boolean manual = skill.trigger().equals("cast") || skill.trigger().equals("variant");
        if (manual && !status.canCast(owner, tick)) return new CastAttempt(false, "处于沉默或硬控状态，无法施放主动技能。");
        if (!manual && status.has(owner, "break_passive", tick)) return new CastAttempt(false, "被动效果已被破坏。");
        if (manual && skill.effects().stream().anyMatch(SkillEngine::mobilityEffect)
                && !status.canDash(owner, tick)) return new CastAttempt(false, "被禁锢、缠绕或残废，无法使用位移技能。");
        int rank = plugin.state().rank(owner, id);
        if (rank < 1) return new CastAttempt(false, "这个技能尚未解锁。");
        String missing = pack.missing(skill);
        if (!missing.isEmpty()) return new CastAttempt(false, "职业数据包缺少 " + missing + "，请联系管理员。");
        var clocks = cooldowns.computeIfAbsent(owner.getUniqueId(), ignored -> new HashMap<>());
        String clockKey = plugin.state().profession(owner) + "/" + id;
        int left = cooldownTicks(owner, id);
        if (left > 0) return new CastAttempt(false, String.format(Locale.ROOT, "技能冷却中，还需 %.1f 秒。", left / 20.0));
        Rule rule = new Rule(owner.getUniqueId(), id);
        if (chain.fired.size() >= 64 || chain.fired.contains(rule) || tickEffects >= 8192)
            return new CastAttempt(false, "本次技能触发已达上限。");
        if (skill.area() == null) {
            if (skill.effects().stream().noneMatch(e -> recipient(owner, target, e.target())))
                return new CastAttempt(false, "准星内没有符合敌友条件的目标。");
            if (!matchesSkill(skill, owner, target)) return new CastAttempt(false, "尚未满足技能的触发条件。");
        } else if (skill.area().aura() != null && !auras.enabled(owner, skill.area())) {
            return new CastAttempt(false, "光环所需的状态尚未开启。");
        } else if (zones.stream().filter(z -> !sameAura(z, owner, id, skill)).count() >= 256
                || zones.stream().filter(z -> z.owner.equals(owner) && !sameAura(z, owner, id, skill)).count() >= 12) {
            return new CastAttempt(false, "场上持续区域已达上限。");
        }
        Location origin =
                skill.area() == null ? owner.getLocation() : SkillSpace.origin(owner, skill.area());
        if (skill.area() != null && skill.area().anchor().equals("lock")) {
            if (!lockValid(owner, target, skill.area().range())) return new CastAttempt(false, "请瞄准射程内无遮挡的敌人。");
            origin = target.getLocation();
        }
        if (origin == null) return new CastAttempt(false, "准星范围内没有可施法的地面。");
        if (!manual && skill.area() != null && skill.area().aura() != null) {
            for (Zone running : zones) if (sameAura(running, owner, id, skill)) {
                running.until = tick + skill.area().duration();
                running.rank = rank;
                chain.fired.add(rule);
                return new CastAttempt(false, "光环仍在生效。");
            }
        }
        if (!plugin.state().spend(owner, skill.cost())) return new CastAttempt(false, "当前职业资源不足。");
        if (manual) status.breakConceal(owner, tick);
        chain.fired.add(rule);
        double haste = Math.max(0, plugin.state().stat(owner, "ability_haste"));
        long delay = (long) Math.ceil(skill.cooldown() * 20.0 / (1.0 + haste / 100.0));
        if (delay > 0) clocks.put(clockKey, tick + delay);
        if (manual) plugin.combatCue(owner, plugin.state().profession(owner) + "/" + id,
                skill.area() != null && skill.area().delay() > 0 ? VfxCue.Phase.CHARGE : VfxCue.Phase.RELEASE);
        if (skill.area() == null) {
            CastResult result = new CastResult();
            String profession = plugin.state().profession(owner);
            if (!apply(owner, target, skill, rank, true, true, origin, result))
                return new CastAttempt(true, "已施放「" + skill.name() + "」，本次没有效果生效。");
            if (!result.object && active(owner) && profession.equals(plugin.state().profession(owner))) {
                Location at = result.wall != null ? result.wall : result.recipient.getLocation();
                if (at.getWorld().equals(owner.getWorld()))
                    startArt(owner, profession, id, skill, at, SkillSpace.heading(owner), result, null);
            }
        } else {
            if (skill.area().aura() != null) {
                for (Zone previous : List.copyOf(zones)) if (sameAura(previous, owner, id, skill)) {
                    zones.remove(previous);
                    auras.stop(previous, 0);
                    previous.result.visual.close();
                }
            }
            Zone zone =
                    new Zone(
                            owner,
                            plugin.state().profession(owner),
                            id,
                            skill,
                            rank,
                            tick,
                            chain.reaction,
                            origin,
                            target,
                            plugin.combatActor(owner).classScope().lease());
            boolean persistent = skill.area().duration() > 1;
            if (persistent) zones.add(zone);
            if (skill.area().delay() == 0) scan(zone);
            if (active(owner) && zone.profession.equals(plugin.state().profession(owner))
                    && zone.anchor.getWorld().equals(owner.getWorld()) && (!persistent || zones.contains(zone))) {
                if (!zone.result.object)
                    startArt(owner, zone.profession, id, skill, zone.anchor, zone.direction, zone.result, zone);
                if (zone.lock != null)
                    AreaMarker.arc(owner.getEyeLocation(), zone.lock.getEyeLocation());
                if (!skill.area().castVisual().isEmpty())
                    visuals.playCast(owner, skill.area().castVisual(), tick,
                            zone.result.visual.modeled() || zone.result.object);
                drawZone(zone, 0);
                if (!persistent) {
                    if (skill.area().aura() != null) auras.stop(zone, skill.area().aura().linger());
                    zone.result.visual.close();
                }
            }
        }
        return new CastAttempt(true, "已施放「" + skill.name() + "」。");
    }

    private static boolean sameAura(Zone zone, Player owner, String id, Model.Skill skill) {
        return skill.area() != null && skill.area().aura() != null && zone.skill.area().aura() != null
                && zone.owner.equals(owner) && zone.skillId.equals(id);
    }

    private void startArt(Player owner, String profession, String id, Model.Skill skill,
                          Location at, Vector direction, CastResult result, Zone zone) {
        if (!skill.trigger().equals("cast") && !skill.trigger().equals("variant")) return;
        if (!result.calledFunction) {
            result.visual = castVisuals.start(owner, profession, id, skill, at, direction, tick);
            return;
        }
        // Let a queued native function supply its own model before emitting a fallback flash.
        pendingArt.add(new PendingArt(owner.getUniqueId(), () -> {
            if (result.object || !active(owner) || !profession.equals(plugin.state().profession(owner))
                    || owner.getWorld() != at.getWorld()
                    || zone != null && skill.area().duration() > 1 && !zones.contains(zone)) return;
            result.visual = castVisuals.start(owner, profession, id, skill, at, direction, tick);
        }));
    }

    // A condition on an enemy's mark cannot power a self effect by aiming at a marked ally.
    // A legacy target selector accepts either team, and self-only skills may observe any target.
    private boolean matchesSkill(Model.Skill skill, Player owner, LivingEntity other) {
        if (usesTarget(skill.condition())) {
            boolean hasNonSelf = false;
            boolean eligible = false;
            for (var effect : skill.effects()) {
                if (effect.target().equals("self")) continue;
                hasNonSelf = true;
                if (effect.target().equals("target") || recipient(owner, other, effect.target())) {
                    eligible = true;
                    break;
                }
            }
            if (hasNonSelf && !eligible) return false;
        }
        return matches(skill.condition(), owner, other);
    }

    private static boolean hasChance(Model.Condition c) {
        return c.type().equals("chance") || c.children().stream().anyMatch(SkillEngine::hasChance);
    }

    private static boolean usesTarget(Model.Condition c) {
        return switch (c.type()) {
            case "always", "chance" -> false;
            case "looking_at" -> true;
            case "all", "any", "not" -> c.children().stream().anyMatch(SkillEngine::usesTarget);
            default -> c.subject().equals("target");
        };
    }

    private boolean matches(Model.Condition condition, Player owner, LivingEntity other) {
        LivingEntity subject = condition.subject().equals("self") ? owner : other;
        return switch (condition.type()) {
            case "always" -> true;
            case "surface_tag" -> subject != null && pack.onSurface(subject, condition.key());
            case "looking_at" -> {
                LivingEntity seen = subject == owner ? other : owner;
                if (subject == null || seen == null || seen.equals(subject)
                        || !subject.getWorld().equals(seen.getWorld())) yield false;
                var eye = subject.getEyeLocation();
                Vector toward = seen.getEyeLocation().toVector().subtract(eye.toVector());
                yield toward.lengthSquared() > 0.000001
                        && eye.getDirection().dot(toward.normalize()) >= Math.cos(Math.toRadians(condition.value()))
                        && subject.hasLineOfSight(seen);
            }
            case "distance_at_least" ->
                    other != null
                            && owner.getWorld().equals(other.getWorld())
                            && owner.getLocation().distanceSquared(other.getLocation())
                                    >= condition.value() * condition.value();
            case "sprinting" ->
                    subject instanceof Player runner
                            && runner.isSprinting()
                            && !runner.isSneaking();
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
                        chain != null && subject.equals(chain.hurtPlayer)
                                ? chain.hurtHealth
                                : subject.getHealth();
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
            boolean targeted,
            Location center,
            CastResult result) {
        boolean done = false;
        ScopeLease sourceLease = plugin.combatActor(owner).classScope().lease();
        ScopeLease targetLease = other == null ? null : plugin.combatActor(other).classScope().lease();
        if (!skill.trigger().equals("cast") && !skill.trigger().equals("variant")
                && status.has(owner, "break_passive", tick)) return false;
        for (Model.Effect effect : skill.effects()) {
            if (!sourceLease.valid() || targetLease != null && !targetLease.valid() || !active(owner)) break;
            boolean isSelf = effect.target().equals("self");
            if (isSelf ? !self : !targeted) continue;
            if (!recipient(owner, other, effect.target())) continue;
            LivingEntity entity = isSelf ? owner : other;
            if (entity == null || entity.isDead() || !owner.getWorld().equals(entity.getWorld()))
                continue;
            if (!matches(effect.condition(), owner, other)) continue;
            if (chain.effects >= 2048 || tickEffects >= 8192) break;
            chain.effects++;
            tickEffects++;
            if (effect(owner, entity, effect, rank, center, result,
                    !skill.trigger().equals("cast") && !skill.trigger().equals("variant"))) {
                done = true;
                if (!sourceLease.valid() || targetLease != null && !targetLease.valid() || !active(owner)) break;
                if (skill.area() == null && (result.recipient == null || !isSelf)) result.recipient = entity;
                if (!effect.tag().isEmpty() && entity.isValid() && !entity.isDead())
                    status.tag(entity, effect.tag(), tick);
            }
        }
        return done;
    }

    private boolean recipient(Player caster, LivingEntity other, String selection) {
        if (selection.equals("self")) return true;
        if (other == null) return false;
        if (selection.equals("target")) return true;
        var team = caster.getScoreboard().getEntityTeam(caster);
        boolean teammate = caster.equals(other) || (team != null && team.hasEntity(other));
        return selection.equals("ally")
                ? other instanceof Player && !caster.equals(other) && teammate
                : !teammate && plugin.combat().canAffectHostile(caster, other);
    }

    private boolean effect(
            Player owner, LivingEntity target, Model.Effect effect, int rank, Location center, CastResult result, boolean passive) {
        double amount = magnitude(owner, effect, rank);
        if (!Double.isFinite(amount)) return false;
        if (!owner.equals(target)
                && hostile(effect, amount)
                && !plugin.combat().canAffectHostile(owner, target)) return false;
        if (mobilityEffect(effect) && !status.canDash(owner, tick)) return false;
        if ((effect.type().equals("pull") || effect.type().equals("knockback")
                || effect.type().equals("dash") && !owner.equals(target)) && !status.canDisplace(target, tick)) return false;
        return switch (effect.type()) {
            case "damage" ->
                    amount > 0
                            && (chain.reaction
                                    ? plugin.combat()
                                            .hitReaction(owner, target, amount, effect.key())
                                    : plugin.combat().hit(owner, target, amount, effect.key()));
            case "chain_damage" -> chainDamage(owner, target, effect, amount);
            case "break_shield" -> plugin.combat().breakShield(target, amount);
            case "pull" -> {
                Vector delta = center.toVector().subtract(target.getLocation().toVector()).setY(0);
                double distance = delta.length();
                if (amount <= 0 || distance < .01) yield false;
                target.setVelocity(
                        delta.multiply(Math.min(distance, Math.min(amount, 3.5)) / distance)
                                .setY(.12));
                yield true;
            }
            case "blink" -> {
                Chain expectedChain = chain;
                yield phases.blink(owner, effect, amount, tick,
                        () -> chain == expectedChain && active(owner));
            }
            case "blink_strike" -> {
                Chain expectedChain = chain;
                if (amount <= 0 || !PhaseSteps.move(owner, phases.behind(owner, target))
                        || chain != expectedChain || !active(owner)
                        || target.isDead() || owner.getWorld() != target.getWorld()
                        || owner.getLocation().distanceSquared(target.getLocation()) > 16) yield false;
                yield expectedChain.reaction ? plugin.combat().hitReaction(owner, target, amount, effect.key())
                        : plugin.combat().hit(owner, target, amount, effect.key());
            }
            case "recoil" -> {
                if (amount <= 0) yield false;
                target.setVelocity(
                        SkillSpace.heading(owner).multiply(-Math.min(amount, 3.5)).setY(.25));
                yield true;
            }
            case "heal" -> amount > 0 && plugin.combat().heal(owner, target, amount);
            case "shield" -> amount > 0 && plugin.combat().grantShield(owner, target, amount,
                    effect.shieldMode().equals("timed") ? Math.max(1, effect.duration()) : 0,
                    effect.decayPerSecond(), effect.shieldMode().equals("charges") ? effect.stacks() : -1);
            case "buff" -> status.addBuff(owner, target, effect, amount, chain.reaction, passive, tick);
            case "remove_buff" -> status.removeBuff(target, effect.key());
            case "cleanse" -> status.cleanse(target, effect.key(), tick);
            case "slow" ->
                    status.slow(
                            owner,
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
            case "break_wall" -> result.wallAt(walls.breakEnemyWall(owner));
            case "terrain" -> result.wallAt(walls.place(owner, effect.key(), effect.duration(), tick));
            case "toggle_buff" -> status.toggleBuff(owner, effect, amount, passive, tick);
            case "function" -> {
                result.calledFunction = true;
                yield objects.duringFunction(owner, result::createdObject,
                        call -> pack.execute(owner, target, effect.key(), rank, amount, center, call));
            }
            case "fabled" -> !chain.reaction && plugin.castFabled(owner, effect.key());
            default -> false;
        };
    }

    private double magnitude(Player owner, Model.Effect effect, int rank) {
        double amount = effect.amount() + (rank - 1) * effect.perRank();
        if (effect.adRatio() != 0)
            amount += effect.adRatio() * plugin.state().stat(owner, "attack_damage");
        if (effect.apRatio() != 0)
            amount += effect.apRatio() * plugin.state().stat(owner, "ability_power");
        return amount;
    }

    private boolean chainDamage(
            Player owner, LivingEntity first, Model.Effect effect, double amount) {
        if (amount <= 0) return false;
        LivingEntity target = first;
        Set<UUID> visited = new HashSet<>();
        Location from = owner.getEyeLocation();
        for (int hop = 0; hop < 3 && target != null && active(owner); hop++) {
            if (hop > 0) {
                if (chain.effects >= 2048 || tickEffects >= 8192) break;
                chain.effects++;
                tickEffects++;
            }
            Location eyes = target.getEyeLocation();
            boolean landed =
                    chain.reaction
                            ? plugin.combat().hitReaction(owner, target, amount, effect.key())
                            : plugin.combat().hit(owner, target, amount, effect.key());
            if (!landed) break;
            visited.add(target.getUniqueId());
            if (!active(owner)) break;
            if (hop > 0 && !effect.tag().isEmpty() && target.isValid() && !target.isDead())
                status.tag(target, effect.tag(), tick);
            AreaMarker.arc(from, eyes);
            if (hop == 2
                    || !owner.getWorld().equals(eyes.getWorld())
                    || !target.getWorld().equals(eyes.getWorld())) break;
            from = eyes;
            target = nextLink(owner, target.getLocation(), eyes, visited);
        }
        return !visited.isEmpty();
    }

    private LivingEntity nextLink(
            Player owner, Location previous, Location eyes, Set<UUID> visited) {
        return owner.getWorld().getNearbyLivingEntities(previous, 4).stream()
                .filter(
                        entity ->
                                !visited.contains(entity.getUniqueId())
                                        && SkillSpace.candidate(owner, entity)
                                        && recipient(owner, entity, "enemy")
                                        && previous.distanceSquared(entity.getLocation()) <= 16
                                        && SkillSpace.clearSight(eyes, entity.getEyeLocation()))
                .min(
                        java.util.Comparator.comparingDouble(
                                        (LivingEntity entity) ->
                                                previous.distanceSquared(entity.getLocation()))
                                .thenComparing(LivingEntity::getUniqueId))
                .orElse(null);
    }

    private boolean lockValid(Player owner, LivingEntity target, double range) {
        return target != null
                && SkillSpace.candidate(owner, target)
                && recipient(owner, target, "enemy")
                && owner.getLocation().distanceSquared(target.getLocation()) <= range * range
                && SkillSpace.clearSight(owner.getEyeLocation(), target.getEyeLocation());
    }

    private boolean hostile(Model.Effect effect, double amount) {
        return switch (effect.type()) {
            case "damage", "chain_damage", "blink_strike", "break_shield", "pull", "dash", "knockback", "slow" -> true;
            case "resource" -> amount < 0;
            case "buff", "remove_buff" -> {
                Model.Buff buff = plugin.catalog().buffs().get(effect.key());
                boolean removing = effect.type().equals("remove_buff");
                yield buff != null
                        && (removing ? !SkillStatus.hostile(buff) : SkillStatus.hostile(buff));
            }
            default -> false;
        };
    }

    private static boolean mobilityEffect(Model.Effect effect) {
        return effect.type().equals("blink") || effect.type().equals("blink_strike")
                || effect.type().equals("recoil") || effect.type().equals("dash") && effect.target().equals("self");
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
        if (!zone.sourceLease.valid() || !active(zone.owner)) return;
        if (!zone.releasePlayed && tick - zone.born >= zone.skill.area().delay()) {
            zone.releasePlayed = true;
            if (Set.of("cast", "variant").contains(zone.skill.trigger()))
                plugin.combatCue(zone.owner, zone.profession + "/" + zone.skillId, VfxCue.Phase.RELEASE);
        }
        Model.Area area = zone.skill.area();
        if (area.aura() != null) {
            auras.scan(zone, zone.owner, zone.skill, zone.anchor, zone.direction,
                    (target, effect) -> {
                        LivingEntity other = target.equals(zone.owner) ? null : target;
                        boolean selected = target.equals(zone.owner) ? effect.target().equals("self")
                                : !effect.target().equals("self") && recipient(zone.owner, target, effect.target());
                        return selected && zone.sourceLease.valid() && active(zone.owner) && matchesSkill(zone.skill, zone.owner, other)
                                && matches(effect.condition(), zone.owner, other);
                    },
                    (target, effect, lease, scale) -> {
                        if (!zone.sourceLease.valid() || !active(zone.owner)
                                || chain.effects >= 2048 || tickEffects >= 8192) return false;
                        chain.effects++;
                        tickEffects++;
                        Model.Buff rule = plugin.catalog().buffs().get(effect.key());
                        if (rule == null) return false;
                        double amount = magnitude(zone.owner, effect, zone.rank);
                        double strength = (amount > 0 ? amount : rule.strength()) * scale;
                        boolean applied = applyAuraBuff(zone.owner, target, effect.key(), strength, -1,
                                effect.stacks(), lease, scale);
                        if (applied && !effect.tag().isEmpty()) status.tag(target, effect.tag(), tick);
                        return applied;
                    });
            zone.turns.clear();
            zone.lastScan = zone.anchor.clone();
            return;
        }
        boolean once = !area.hit().equals("repeat");
        Set<LivingEntity> targets = new LinkedHashSet<>();
        Location from = zone.lastScan;
        zone.turns.add(zone.anchor);
        // The returning blade's model, wall probe and swept damage share a center.
        boolean oldBladeCenter = area.obstacle().equals("return") && area.originHeight() < 0;
        for (Location corner : zone.turns) {
            for (LivingEntity entity :
                    SkillSpace.targets(
                            zone.owner,
                            area,
                            oldBladeCenter ? from.clone().add(0, .5, 0) : from,
                            oldBladeCenter ? corner.clone().add(0, .5, 0) : corner,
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
            if (!zone.sourceLease.valid() || !active(zone.owner) || !zone.profession.equals(plugin.state().profession(zone.owner))
                    || area.duration() > 1 && !zones.contains(zone)) break;
            if (!matchesSkill(zone.skill, zone.owner, other)) continue;
            if (once) {
                if (zone.hit.size() >= 256) break;
                zone.hit.add(other.getUniqueId());
            }
            apply(
                    zone.owner,
                    other,
                    zone.skill,
                    zone.rank,
                    allowSelf && !selfVisited,
                    true,
                    zone.anchor,
                    zone.result);
            selfVisited = true;
        }
        if (allowSelf
                && !selfVisited
                && targets.isEmpty()
                && matchesSkill(zone.skill, zone.owner, null)) {
            apply(zone.owner, null, zone.skill, zone.rank, true, false, zone.anchor, zone.result);
            selfVisited = true;
        }
        if (once && selfVisited) zone.selfHit = true;
        zone.lastScan = zone.anchor.clone();
    }

    private void advanceStatus() {
        tick = plugin.loop().now();
        while (!pendingArt.isEmpty()) pendingArt.remove().show().run();
        tickEffects = 0;
        status.tick(tick);
    }

    private void advanceZones() {
        objects.tick();
        walls.tick(tick);
        // Damage callbacks may start or remove zones synchronously during a scan.
        for (Zone zone : List.copyOf(zones)) {
            if (!zones.contains(zone)) continue;
            if (!step(zone) && zones.remove(zone)) {
                if (zone.skill.area().aura() != null) auras.stop(zone, zone.skill.area().aura().linger());
                zone.result.visual.close();
            }
        }
    }

    private void advance() {
        if (tick % 100 == 0) cooldowns.values().removeIf(clocks -> {
            clocks.values().removeIf(until -> until <= tick);
            return clocks.isEmpty();
        });
        while (!pulses.isEmpty() && pulses.peek().due() <= tick) {
            Pulse pulse = pulses.remove();
            Player player = Bukkit.getPlayer(pulse.player());
            if (player == null) continue;
            // Queue before invoking the skill: a synchronous death or unequip cancels the next wakeup.
            pulses.add(new Pulse(pulse.player(), pulse.id(), pulse.skill(), tick + pulse.skill().interval()));
            if (active(player)) inChain(() -> activate(player, pulse.id(), pulse.skill(), null));
        }
    }

    void registerPeriodic(Player player) {
        var definition = profession(player);
        var uuid = player.getUniqueId();
        if (periodicOwners.get(uuid) == definition) return;
        unregisterPeriodic(uuid);
        if (definition == null) return;
        periodicOwners.put(uuid, definition);
        definition.skills().forEach((id, skill) -> {
            if (skill.trigger().equals("pulse") || skill.trigger().equals("area"))
                pulses.add(new Pulse(uuid, id, skill, tick + skill.interval()));
        });
    }

    private void unregisterPeriodic(UUID owner) {
        if (periodicOwners.remove(owner) != null) pulses.removeIf(pulse -> pulse.player().equals(owner));
    }

    private boolean step(Zone zone) {
        long age = tick - zone.born;
        Model.Area area = zone.skill.area();
        if (tick >= zone.until
                || !zone.sourceLease.valid()
                || !active(zone.owner)
                || !zone.owner.getWorld().equals(zone.anchor.getWorld())
                || !zone.profession.equals(plugin.state().profession(zone.owner))) return false;
        if (area.aura() != null && (!auras.enabled(zone.owner, area)
                || !Set.of("cast", "variant").contains(zone.skill.trigger())
                && status.has(zone.owner, "break_passive", tick))) return false;
        boolean stopped = false;
        boolean turnBack = false;
        if (area.anchor().equals("lock")) {
            if (!status.canCast(zone.owner, tick)) return false;
            if (!lockValid(zone.owner, zone.lock, area.range())) return false;
            zone.anchor = zone.lock.getLocation();
            zone.lastScan = zone.anchor.clone();
            if (age % 4 == 0)
                AreaMarker.arc(zone.owner.getEyeLocation(), zone.lock.getEyeLocation());
        } else if (area.anchor().equals("follow")) {
            zone.anchor = SkillSpace.origin(zone.owner, area);
            zone.direction = SkillSpace.heading(zone.owner);
            zone.lastScan = zone.anchor.clone();
        } else if (area.obstacle().equals("return")) {
            if (zone.returning) {
                Vector home = zone.origin.toVector().subtract(zone.anchor.toVector());
                double remaining = home.length();
                Location next = remaining <= zone.returnSpeed + 1e-9 ? zone.origin
                        : zone.anchor.clone().add(home.multiply(zone.returnSpeed / remaining));
                stopped = advanceAnchor(zone, next) || next == zone.origin;
            } else {
                Location next = pathPosition(zone, age);
                boolean collided = advanceAnchor(zone, next);
                turnBack = collided || age == area.path().get(1).tick();
                // A wall at the launch point leaves no return leg to sweep.
                stopped = collided && zone.origin.distanceSquared(zone.anchor) < 1e-8;
            }
        } else if (area.anchor().equals("projectile") || area.anchor().equals("path")) {
            Location next =
                    area.anchor().equals("projectile")
                            ? zone.anchor.clone().add(zone.direction.clone().multiply(area.speed()))
                            : pathPosition(zone, age);
            stopped = advanceAnchor(zone, next);
        }
        boolean mobile = area.anchor().equals("projectile") || area.anchor().equals("path");
        if (area.aura() != null) auras.check(zone, zone.anchor, zone.direction);
        zone.result.visual.pose(zone.anchor, zone.direction, age);
        if (age % 4 == 0) drawZone(zone, age);
        if (age <= area.delay()) {
            zone.lastScan = zone.anchor.clone();
            zone.turns.clear();
        }
        boolean legEnd =
                !area.obstacle().equals("return") && area.hit().equals("per_leg")
                        && zone.pathSegment + 1 < area.path().size()
                        && area.path().get(zone.pathSegment + 1).tick() == age;
        if (age >= area.delay() && (stopped || turnBack
                || legEnd
                || (age - area.delay()) % area.every() == 0
                || (mobile && age + 1 == area.duration()))) {
            inChain(
                    () -> {
                        chain.fired.add(new Rule(zone.owner.getUniqueId(), zone.skillId));
                        chain.reaction = zone.reaction;
                        scan(zone);
                        return null;
                    });
        }
        if (turnBack && !stopped) {
            var tip = area.path().get(1);
            var end = area.path().get(2);
            zone.returnSpeed = Math.sqrt(tip.x() * tip.x() + tip.y() * tip.y() + tip.z() * tip.z())
                    / (end.tick() - tip.tick());
            zone.returning = true;
            if (area.hit().equals("per_leg")) {
                zone.hit.clear();
                zone.selfHit = false;
            }
        }
        return !stopped;
    }

    private void drawZone(Zone zone, long age) {
        var area = zone.skill.area();
        if (!zone.result.visual.modeled() || age < area.delay()
                || !zone.result.visual.replacesOutline() && age % 12 == 0) {
            AreaMarker.draw(zone.owner, area, zone.anchor, zone.direction, tick);
        } else if (age % 12 == 0 && area.shape().equals("ring")) {
            for (var viewer : zone.result.visual.stakeViewers())
                if (!plugin.hasSkillPack(viewer))
                    AreaMarker.stakeBoundary(viewer, area, zone.anchor, tick);
        }
    }

    private static Location pathPosition(Zone zone, long age) {
        List<Model.Waypoint> points = zone.skill.area().path();
        // The importer guarantees a tick-zero origin and strictly increasing waypoint ticks.
        if (points.isEmpty()) return zone.anchor;
        while (zone.pathSegment + 1 < points.size()
                && points.get(zone.pathSegment + 1).tick() < age) {
            zone.pathSegment++;
            zone.turns.add(zone.anchor.clone());
            if (zone.skill.area().hit().equals("per_leg") && zone.pathSegment + 1 < points.size()) {
                zone.hit.clear();
                zone.selfHit = false;
            }
        }
        Model.Waypoint a = points.get(zone.pathSegment);
        Model.Waypoint b = points.get(Math.min(zone.pathSegment + 1, points.size() - 1));
        double f =
                a == b ? 0 : Math.clamp((age - a.tick()) / (double) (b.tick() - a.tick()), 0d, 1d);
        return pathPoint(zone.origin, zone.direction, a, b, f);
    }

    private static Location pathPoint(
            Location origin, Vector dir, Model.Waypoint a, Model.Waypoint b, double f) {
        double right = a.x() + (b.x() - a.x()) * f;
        double up = a.y() + (b.y() - a.y()) * f;
        double forward = a.z() + (b.z() - a.z()) * f;
        return origin.clone()
                .add(
                        dir.getX() * forward - dir.getZ() * right,
                        up,
                        dir.getZ() * forward + dir.getX() * right);
    }

    private static boolean advanceAnchor(Zone zone, Location next) {
        Location actual = travel(zone.anchor, next, zone.skill.area());
        zone.anchor = actual;
        return actual != next;
    }

    /**
     * Returns the destination itself on success and a clipped endpoint when the probe is stopped.
     */
    private static Location travel(Location start, Location next, Model.Area area) {
        Vector shift = next.toVector().subtract(start.toVector());
        double length = shift.length();
        if (length < 1e-9) return next;
        if (!SkillSpace.loadedBetween(start, next)) return start;
        Vector direction = shift.multiply(1 / length);
        Location probe = area.originHeight() < 0 ? start.clone().add(0, .5, 0) : start;
        RayTraceResult wall =
                probe.getWorld()
                        .rayTraceBlocks(probe, direction, length, FluidCollisionMode.NEVER, true);
        if (wall == null) return next;
        double travelled = Math.max(0, wall.getHitPosition().distance(probe.toVector()) - .015);
        return start.clone().add(direction.multiply(travelled));
    }

    public void clear(Player owner) {
        clearOwnedEffects(owner);
        status.clear(owner);
    }

    void clearClass(Player owner) {
        clearOwnedEffects(owner);
        status.clearClass(owner, tick);
    }

    private void clearOwnedEffects(Player owner) {
        UUID id = owner.getUniqueId();
        if (chain != null) chain.stopped.add(id);
        // Cooldowns are keyed by profession and keep running across switches, death and reconnects.
        walls.clear(id);
        objects.clear(id);
        phases.clear(id);
        unregisterPeriodic(id);
        auras.clear(owner);
        pendingArt.removeIf(art -> art.owner().equals(id));
        zones.removeIf(zone -> zone.owner.equals(owner));
        visuals.clear(id);
        castVisuals.clear(id);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clear(event.getPlayer());
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        if (event.getEntity() instanceof Player player) clear(player);
        else status.clear(event.getEntity());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        if (chain != null) chain.stopped.add(event.getPlayer().getUniqueId());
        auras.clear(event.getPlayer());
        status.clear(event.getPlayer());
        pendingArt.removeIf(art -> art.owner().equals(event.getPlayer().getUniqueId()));
        // Preserve cooldowns and resource costs when a player changes worlds.
        walls.clear(event.getPlayer().getUniqueId());
        objects.clear(event.getPlayer().getUniqueId());
        phases.clear(event.getPlayer().getUniqueId());
        zones.removeIf(zone -> zone.owner.equals(event.getPlayer()));
        visuals.clear(event.getPlayer().getUniqueId());
        castVisuals.clear(event.getPlayer().getUniqueId());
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
        timer.close();
        statusTimer.close();
        projectileTimer.close();
        presentationTimer.close();
        status.unregister();
        HandlerList.unregisterAll(pack);
        HandlerList.unregisterAll(objects);
        HandlerList.unregisterAll(walls);
        HandlerList.unregisterAll(this);
        reset();
    }

    /**
     * Discard all old definitions, including state on non-player targets, after a successful
     * reload.
     */
    String dataPackStatus() {
        return pack.status(plugin.catalog());
    }

    public void reset() {
        if (chain != null) chain.invalidated = true;
        auras.close();
        pack.invalidate();
        objects.reset();
        walls.reset();
        phases.reset();
        status.close();
        visuals.close();
        castVisuals.close();
        zones.clear();
        pendingArt.clear();
        periodicOwners.clear();
        pulses.clear();
        cooldowns.clear();
    }
}
