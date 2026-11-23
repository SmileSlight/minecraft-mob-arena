package dev.mobarena.core;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Paper 1.21.4 combat. Native damage events remain cancellable by protections and other plugins.
 */
@SuppressWarnings(
        "deprecation") // Paper 1.21.4 exposes native mitigation terms through DamageModifier.
public final class StatCombat implements Listener {
    private static final class Cast {
        final Player source;
        final LivingEntity target;
        final String kind;
        final boolean reaction;
        final long revision;
        boolean claimed;
        boolean landed;
        EntityDamageEvent event;

        Cast(Player source, LivingEntity target, String kind, boolean reaction, long revision) {
            this.source = source;
            this.target = target;
            this.kind = kind;
            this.reaction = reaction;
            this.revision = revision;
        }
    }

    private static final class Shield {
        final long expiry;
        double amount;

        Shield(long expiry, double amount) {
            this.expiry = expiry;
            this.amount = amount;
        }
    }

    private record Resolution(
            Player source, LivingEntity target, boolean basic, Cast cast, double shield) {}

    private record FrameLease(Player source, LivingEntity target, int ticks) {}

    private final MobCorePlugin plugin;
    private final NamespacedKey shotClass;
    private final Map<UUID, List<Shield>> shields = new HashMap<>();
    private final Map<UUID, Integer> nextAttack = new HashMap<>();
    private final Map<Arrow, StraightShot> straightShots = new HashMap<>();
    private final NamespacedKey shotOrigin;
    private final BukkitTask flightTick;

    private static final class StraightShot {
        final Location origin;
        final double range;
        double speedBeforeClip;

        StraightShot(Location origin, double range) {
            this.origin = origin;
            this.range = range;
        }

        boolean advance(Arrow arrow) {
            if (!arrow.isValid()) return false;
            if (arrow.getWorld() != origin.getWorld() || arrow.isInBlock() || arrow.getTicksLived() >= 80) {
                arrow.remove();
                return false;
            }
            double remaining = range - origin.distance(arrow.getLocation());
            if (remaining <= 0.0001) {
                arrow.remove();
                return false;
            }
            var velocity = arrow.getVelocity();
            double speed = velocity.length();
            if (speed > remaining) {
                speedBeforeClip = speed;
                arrow.setVelocity(velocity.multiply(remaining / speed));
            }
            return true;
        }
    }
    private final Map<UUID, Object> generations = new HashMap<>();
    private final Map<UUID, FrameLease> frames = new HashMap<>();
    private final Map<EntityDamageEvent, Resolution> resolutions = new IdentityHashMap<>();
    private final Deque<Cast> casts = new ArrayDeque<>();
    private final BukkitTask cleanup;
    private boolean dispatching;
    private long revision;

    public StatCombat(MobCorePlugin plugin) {
        this.plugin = plugin;
        this.shotClass = new NamespacedKey(plugin, "basic_shot_class");
        this.shotOrigin = new NamespacedKey(plugin, "basic_shot_origin");
        Bukkit.getPluginManager().registerEvents(this, plugin);
        flightTick = Bukkit.getScheduler().runTaskTimer(plugin,
                () -> straightShots.entrySet().removeIf(row -> !row.getValue().advance(row.getKey())), 1, 1);
        cleanup =
                Bukkit.getScheduler()
                        .runTaskTimer(
                                plugin,
                                () -> {
                                    var iter = shields.entrySet().iterator();
                                    while (iter.hasNext()) {
                                        var entry = iter.next();
                                        entry.getValue()
                                                .removeIf(
                                                        shield ->
                                                                shield.expiry
                                                                        <= Bukkit.getCurrentTick());
                                        if (entry.getValue().isEmpty()) iter.remove();
                                    }
                                },
                                20L,
                                20L);
    }

    public boolean hit(Player caster, LivingEntity target, double amount, String kind) {
        return deal(caster, target, amount, kind, false);
    }

    /**
     * A hurt-triggered skill can deal damage (including delayed areas) without triggering another
     * retaliation.
     */
    public boolean hitReaction(Player caster, LivingEntity target, double amount, String kind) {
        return deal(caster, target, amount, kind, true);
    }

    public boolean canAffectHostile(Player caster, LivingEntity target) {
        if (!valid(target)
                || target.isInvulnerable()
                || !caster.isOnline()
                || caster.isDead()
                || caster.getGameMode() == GameMode.SPECTATOR
                || !caster.getWorld().equals(target.getWorld())
                || !caster.canSee(target)) return false;
        if (!(target instanceof Player player)) return true;
        if (player.getGameMode() == GameMode.CREATIVE || !player.canSee(caster)) return false;
        if (player.equals(caster)) return true;
        if (!player.getWorld().getPVP()) return false;
        var team = caster.getScoreboard().getEntityTeam(caster);
        return team == null || team.allowFriendlyFire() || !team.hasEntity(player);
    }

    private boolean deal(
            Player caster, LivingEntity target, double amount, String kind, boolean reaction) {
        if (!canAffectHostile(caster, target) || !positive(amount) || casts.size() >= 8)
            return false;
        DamageType type =
                switch (kind) {
                    case "physical" -> DamageType.PLAYER_ATTACK;
                    case "magic" -> DamageType.INDIRECT_MAGIC;
                    case "true" -> DamageType.GENERIC;
                    default -> throw new IllegalArgumentException("未知伤害类型 " + kind);
                };
        DamageSource source =
                DamageSource.builder(type)
                        .withCausingEntity(caster)
                        .withDirectEntity(caster)
                        .build();
        Cast cast = new Cast(caster, target, kind, reaction, revision);
        int oldFrames = target.getNoDamageTicks();
        double beforeHealth = target.getHealth(), beforeAbsorption = target.getAbsorptionAmount();
        casts.push(cast);
        try {
            // Apply this skill independently of another attacker's damage cooldown; never shorten
            // max frames.
            target.setNoDamageTicks(0);
            target.damage(Math.min(amount, 1_000_000d), source);
            cast.landed =
                    cast.revision == revision
                            && cast.event != null
                            && !cast.event.isCancelled()
                            && (cast.landed
                                    || target.getHealth() < beforeHealth
                                    || target.getAbsorptionAmount() < beforeAbsorption);
        } finally {
            casts.pop();
            if (!cast.landed && target.isValid()) target.setNoDamageTicks(oldFrames);
        }
        return cast.landed;
    }

    public boolean heal(Player caster, LivingEntity target, double amount) {
        if (!valid(target) || !positive(amount)) return false;
        double before = target.getHealth();
        AttributeInstance max = target.getAttribute(Attribute.MAX_HEALTH);
        if (max == null || before >= max.getValue()) return false;
        double healing = amplified(caster, amount);
        if (!positive(healing)) return false;
        target.heal(healing);
        return target.getHealth() > before;
    }

    public boolean shield(Player caster, LivingEntity target, double amount, int ticks) {
        if (!valid(target) || !positive(amount) || ticks <= 0) return false;
        double value = amplified(caster, amount);
        if (!positive(value)) return false;
        List<Shield> layers =
                shields.computeIfAbsent(target.getUniqueId(), ignored -> new ArrayList<>());
        layers.add(new Shield((long) Bukkit.getCurrentTick() + ticks, value));
        layers.sort(Comparator.comparingLong(layer -> layer.expiry));
        return true;
    }

    public int controlTicks(LivingEntity target, int ticks) {
        double tenacity =
                target instanceof Player player
                        ? plugin.state().stat(player, "tenacity")
                        : plugin.engine().buffBonus(target, "tenacity");
        return (int) Math.ceil(Math.max(0, ticks) * (1 - Math.clamp(tenacity, 0d, 1d)));
    }

    private double amplified(Player caster, double amount) {
        return Math.min(
                1_000_000d,
                amount * Math.max(0, 1 + plugin.state().stat(caster, "heal_shield_power")));
    }

    private static boolean positive(double number) {
        return Double.isFinite(number) && number > 0;
    }

    private static boolean valid(LivingEntity target) {
        return target.isValid()
                && !target.isDead()
                && !(target instanceof ArmorStand)
                && !(target instanceof Player p && p.getGameMode() == GameMode.SPECTATOR);
    }

    private boolean equipped(Player player) {
        return plugin.state().definition(player) != null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMeleeInput(PrePlayerAttackEntityEvent event) {
        if (!event.willAttack()
                || !(event.getAttacked() instanceof LivingEntity target)
                || !valid(target)
                || !equipped(event.getPlayer())) return;
        Player player = event.getPlayer();
        Location eye = player.getEyeLocation();
        if (!inReach(target, eye.getX(), eye.getY(), eye.getZ(), plugin.state().meleeReach(player))
                || !takeAttack(player)) event.setCancelled(true);
    }

    private static boolean inReach(LivingEntity target, double x, double y, double z, double range) {
        var box = target.getBoundingBox();
        double dx = x - Math.clamp(x, box.getMinX(), box.getMaxX());
        double dy = y - Math.clamp(y, box.getMinY(), box.getMaxY());
        double dz = z - Math.clamp(z, box.getMinZ(), box.getMaxZ());
        return range > 0 && dx * dx + dy * dy + dz * dz <= range * range + 1e-7;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void allowMeleeThroughFrames(PrePlayerAttackEntityEvent event) {
        if (event.willAttack()
                && event.getAttacked() instanceof LivingEntity target
                && valid(target)
                && equipped(event.getPlayer())) leaseFrames(event.getPlayer(), target);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)
                || !(arrow.getShooter() instanceof Player source)
                || !equipped(source)) return;
        if (!takeAttack(source)) {
            event.setCancelled(true);
            return;
        }
        arrow.getPersistentDataContainer()
                .set(shotClass, PersistentDataType.STRING, plugin.state().profession(source));
        var start = arrow.getLocation();
        arrow.getPersistentDataContainer().set(shotOrigin, PersistentDataType.LIST.doubles(),
                List.of(start.getX(), start.getY(), start.getZ(), plugin.state().attackRange(source)));
    }

    void shootBasic(Player source) {
        double reach = plugin.state().attackRange(source);
        if (reach <= 0) return;
        Arrow arrow = source.launchProjectile(Arrow.class,
                source.getEyeLocation().getDirection().multiply(3), shot -> {
                    shot.setGravity(false);
                    shot.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                    shot.setPersistent(false);
                });
        var flight = new StraightShot(arrow.getLocation(), reach);
        if (flight.advance(arrow)) straightShots.put(arrow, flight);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArrowImpact(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)
                || !(arrow.getShooter() instanceof Player source)
                || !(event.getHitEntity() instanceof LivingEntity target)
                || !valid(target)) return;
        if (isClassArrow(source, arrow)) leaseFrames(source, target);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void checkImpactReach(ProjectileHitEvent event) {
        if (event.getEntity() instanceof AbstractArrow arrow
                && event.getHitEntity() instanceof LivingEntity target && beyondShotReach(arrow, target))
            event.setCancelled(true);
    }

    private boolean beyondShotReach(AbstractArrow arrow, LivingEntity target) {
        var start = arrow.getPersistentDataContainer().get(shotOrigin, PersistentDataType.LIST.doubles());
        return start != null && start.size() == 4
                && !inReach(target, start.get(0), start.get(1), start.get(2), start.get(3));
    }

    private boolean isClassArrow(Player player, AbstractArrow arrow) {
        String shot = arrow.getPersistentDataContainer().get(shotClass, PersistentDataType.STRING);
        return shot != null && shot.equals(plugin.state().profession(player));
    }

    private boolean takeAttack(Player source) {
        int now = Bukkit.getCurrentTick();
        if (now < nextAttack.getOrDefault(source.getUniqueId(), now)) return false;
        AttributeInstance attribute = source.getAttribute(Attribute.ATTACK_SPEED);
        double speed =
                attribute == null
                        ? plugin.state().stat(source, "attack_speed")
                        : attribute.getValue();
        int interval = (int) Math.ceil(20d / Math.clamp(speed, 0.1d, 20d));
        nextAttack.put(source.getUniqueId(), now + interval);
        return true;
    }

    private void leaseFrames(Player source, LivingEntity target) {
        int before = target.getNoDamageTicks();
        if (before <= target.getMaximumNoDamageTicks() / 2) return;
        FrameLease lease = new FrameLease(source, target, before);
        frames.put(target.getUniqueId(), lease);
        target.setNoDamageTicks(0);
        // The server can reject an attack before firing any damage event (e.g. protected target).
        Bukkit.getScheduler()
                .runTask(
                        plugin,
                        () -> {
                            if (frames.remove(target.getUniqueId(), lease)
                                    && target.isValid()
                                    && target.getNoDamageTicks() == 0)
                                target.setNoDamageTicks(Math.max(0, before - 1));
                        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target)
                || !valid(target)
                || event.getDamage() <= 0) return;
        if (event instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof AbstractArrow arrow
                && beyondShotReach(arrow, target)) {
            event.setCancelled(true);
            return;
        }
        LivingEntity cause = source(event);
        Player attacker = cause instanceof Player p ? p : null;
        Cast cast = casts.peek();
        if (cast != null
                && !cast.claimed
                && cast.revision == revision
                && cast.source.equals(attacker)
                && cast.target.equals(target)) cast.claimed = true;
        else cast = null;
        boolean classSource = attacker != null && equipped(attacker);
        boolean classTarget = target instanceof Player player && equipped(player);
        boolean hasShield = shields.containsKey(target.getUniqueId());
        if (cast == null && !classSource && !classTarget && !hasShield) return;
        Entity direct = event instanceof EntityDamageByEntityEvent by ? by.getDamager() : null;
        if (cast == null && classSource && event.getCause() == DamageCause.ENTITY_SWEEP_ATTACK) {
            event.setCancelled(true);
            return;
        }
        boolean basic =
                cast == null
                        && classSource
                        && (direct instanceof Player
                                        && event.getCause() == DamageCause.ENTITY_ATTACK
                                || direct instanceof AbstractArrow arrow
                                        && isClassArrow(attacker, arrow));
        String kind = cast == null ? kind(event.getCause()) : cast.kind;
        double raw = event.getDamage();
        if (basic) {
            // Keep changes already made by other listeners, while stripping vanilla weapon and
            // jumping crit damage.
            double original = event.getOriginalDamage(DamageModifier.BASE);
            double priorFactor = original > 0 ? raw / original : 1;
            double charge = 1d;
            if (direct instanceof AbstractArrow arrow) {
                var flight = straightShots.get(arrow);
                double speed = flight != null && flight.speedBeforeClip > 0
                        ? flight.speedBeforeClip : arrow.getVelocity().length();
                charge = Math.clamp(speed / 3d, 0.1d, 1d);
            }
            raw =
                    Math.max(0, plugin.state().stat(attacker, "attack_damage"))
                            * priorFactor
                            * charge;
            if (ThreadLocalRandom.current().nextDouble()
                    < plugin.state().stat(attacker, "crit_chance"))
                raw *= Math.max(1, plugin.state().stat(attacker, "crit_multiplier"));
        }
        boolean modeled = classSource && basic || cast != null || classTarget;
        double nativePenetration = 0;
        if (classTarget && cast == null && direct instanceof AbstractArrow && kind.equals("physical")) {
            raw *= 1 - Math.clamp(plugin.state().stat((Player) target, "projectile_resist"), 0, 1);
        }
        if (modeled && (kind.equals("physical") || kind.equals("magic"))) {
            String defense = kind.equals("magic") ? "magic_resist" : "armor";
            double resistance =
                    classTarget
                            ? plugin.state().stat((Player) target, defense)
                            : plugin.engine().buffBonus(target, defense);
            double penetration =
                    classSource && kind.equals("physical")
                            ? Math.max(0, plugin.state().stat(attacker, "armor_penetration"))
                            : 0;
            raw *= 100d / (100 + Math.max(0, resistance - penetration));
            nativePenetration = Math.max(0, penetration - Math.max(0, resistance));
        }
        if (raw != event.getDamage()) event.setDamage(Math.clamp(raw, 0d, 1_000_000d));
        boolean bypassArmor =
                kind.equals("true")
                        || classTarget && (kind.equals("physical") || kind.equals("magic"));
        double armorFraction = bypassArmor ? 0 : 1;
        if (!bypassArmor && classSource && kind.equals("physical") && (basic || cast != null)) {
            AttributeInstance armor = target.getAttribute(Attribute.ARMOR);
            if (armor != null && armor.getValue() > 0) {
                armorFraction = Math.clamp(1 - nativePenetration / armor.getValue(), 0d, 1d);
            }
        }
        if (armorFraction < 1 || kind.equals("true"))
            adjustNativeMitigation(event, target, armorFraction, kind.equals("true"));
        double shielded = 0;
        if (hasShield
                && event.getCause() != DamageCause.KILL
                && event.getCause() != DamageCause.VOID) {
            shielded = Math.min(Math.max(0, event.getFinalDamage()), availableShield(target));
            // Preserve the other calculated modifiers (including vanilla absorption) when
            // subtracting custom shield.
            if (shielded > 0) event.setDamage(DamageModifier.BASE, event.getDamage() - shielded);
        }
        resolutions.put(event, new Resolution(attacker, target, basic, cast, shielded));
    }

    private static void adjustNativeMitigation(
            EntityDamageEvent event,
            LivingEntity target,
            double armorFraction,
            boolean trueDamage) {
        double oldRunning = event.getDamage();
        double running = oldRunning;
        for (DamageModifier term : DamageModifier.values()) {
            if (term == DamageModifier.BASE || !event.isApplicable(term)) continue;
            double old = event.getDamage(term);
            double modified = old;
            if (term == DamageModifier.ARMOR) modified = old * armorFraction;
            else if (trueDamage
                    && (term == DamageModifier.RESISTANCE || term == DamageModifier.MAGIC))
                modified = 0;
            else if (term == DamageModifier.ABSORPTION && running != oldRunning && old < 0)
                modified = -Math.min(Math.max(0, running), target.getAbsorptionAmount());
            else if (running != oldRunning && oldRunning > 0) modified = old * running / oldRunning;
            if (modified != old) event.setDamage(term, modified);
            oldRunning += old;
            running += modified;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void afterDamage(EntityDamageEvent event) {
        Resolution result = resolutions.remove(event);
        FrameLease lease = frames.get(event.getEntity().getUniqueId());
        if (lease != null && lease.source.equals(source(event))) {
            frames.remove(lease.target.getUniqueId());
            if (event.isCancelled()) lease.target.setNoDamageTicks(lease.ticks);
        }
        if (event.isCancelled() || result == null) return;
        double damage = Math.max(0, event.getFinalDamage());
        List<Shield> taken = consumeShield(result.target, result.shield);
        double absorption =
                event.isApplicable(DamageModifier.ABSORPTION)
                        ? Math.max(0, -event.getDamage(DamageModifier.ABSORPTION))
                        : 0;
        boolean landed = damage > 0 || result.shield > 0 || absorption > 0;
        if (result.cast != null) {
            result.cast.event = event;
            result.cast.landed = result.shield > 0;
        }
        if (!landed) return;
        Player source = result.source;
        Player victim = result.target instanceof Player p && equipped(p) ? p : null;
        boolean offensive = source != null && (result.basic || result.cast != null);
        Object sourceState = offensive ? generation(source) : null;
        Object targetState = victim == null ? null : generation(victim);
        double leech =
                offensive
                        ? plugin.state().stat(source, result.basic ? "life_steal" : "spell_vamp")
                        : 0;
        double healthBefore = result.target.getHealth();
        boolean muteTriggers = dispatching || result.cast != null && result.cast.reaction;
        LivingEntity instigator = source(event);
        long eventRevision = revision;
        // MONITOR runs before NMS applies the main hit. Let it finish before any retaliation or
        // on-hit damage, and observe a cancellation by a listener registered after ours.
        Bukkit.getScheduler()
                .runTask(
                        plugin,
                        () -> {
                            if (eventRevision != revision) return;
                            if (event.isCancelled()) {
                                if (victim == null || unchanged(victim, targetState))
                                    refundShield(result.target, taken);
                                return;
                            }
                            double finalDamage = Math.max(0, event.getFinalDamage());
                            boolean activeSource = offensive && unchanged(source, sourceState);
                            if (activeSource
                                    && leech > 0
                                    && !source.equals(result.target)
                                    && finalDamage > 0) {
                                heal(source, source, Math.min(finalDamage, healthBefore) * leech);
                            }
                            if (muteTriggers
                                    || dispatching
                                    || (finalDamage <= 0 && result.shield <= 0 && absorption <= 0))
                                return;
                            dispatching = true;
                            try {
                                if (activeSource
                                        && valid(result.target)
                                        && source.getWorld().equals(result.target.getWorld()))
                                    plugin.engine().onHit(source, result.target, result.basic);
                                if (victim != null && unchanged(victim, targetState)) {
                                    LivingEntity nearby =
                                            instigator != null
                                                            && instigator.isValid()
                                                            && instigator
                                                                    .getWorld()
                                                                    .equals(victim.getWorld())
                                                    ? instigator
                                                    : null;
                                    plugin.engine()
                                            .onHurt(
                                                    victim,
                                                    nearby,
                                                    Math.max(0, healthBefore - finalDamage));
                                }
                            } finally {
                                dispatching = false;
                            }
                        });
    }

    private Object generation(Player player) {
        return generations.computeIfAbsent(player.getUniqueId(), ignored -> new Object());
    }

    private boolean unchanged(Player player, Object generation) {
        return player.isOnline()
                && !player.isDead()
                && equipped(player)
                && generation == generations.get(player.getUniqueId());
    }

    private static LivingEntity source(EntityDamageEvent event) {
        Entity attacker = event.getDamageSource().getCausingEntity();
        if (attacker instanceof LivingEntity living) return living;
        if (event instanceof EntityDamageByEntityEvent by) {
            if (by.getDamager() instanceof LivingEntity living) return living;
            if (by.getDamager() instanceof Projectile projectile
                    && projectile.getShooter() instanceof LivingEntity living) return living;
        }
        return null;
    }

    private static String kind(DamageCause cause) {
        return switch (cause) {
            case ENTITY_ATTACK,
                            ENTITY_SWEEP_ATTACK,
                            PROJECTILE,
                            THORNS,
                            ENTITY_EXPLOSION,
                            BLOCK_EXPLOSION ->
                    "physical";
            case MAGIC, POISON, WITHER, DRAGON_BREATH, LIGHTNING -> "magic";
            default -> "environment";
        };
    }

    double availableShield(LivingEntity target) {
        List<Shield> layers = shields.get(target.getUniqueId());
        if (layers == null) return 0;
        layers.removeIf(layer -> layer.expiry <= Bukkit.getCurrentTick());
        return layers.stream().mapToDouble(s -> s.amount).sum();
    }

    boolean breakShield(LivingEntity target, double amount) {
        if (!positive(amount) || availableShield(target) <= 0) return false;
        return !consumeShield(target, amount).isEmpty();
    }

    private List<Shield> consumeShield(LivingEntity target, double amount) {
        List<Shield> layers = shields.get(target.getUniqueId());
        if (layers == null || amount <= 0) return List.of();
        List<Shield> taken = new ArrayList<>();
        for (Shield layer : layers) {
            double used = Math.min(amount, layer.amount);
            layer.amount -= used;
            amount -= used;
            if (used > 0) taken.add(new Shield(layer.expiry, used));
            if (amount <= 0) break;
        }
        layers.removeIf(layer -> layer.amount <= 0);
        if (layers.isEmpty()) shields.remove(target.getUniqueId());
        return taken;
    }

    private void refundShield(LivingEntity target, List<Shield> taken) {
        if (taken.isEmpty() || !valid(target)) return;
        List<Shield> layers =
                shields.computeIfAbsent(target.getUniqueId(), ignored -> new ArrayList<>());
        for (Shield layer : taken) if (layer.expiry > Bukkit.getCurrentTick()) layers.add(layer);
        layers.sort(Comparator.comparingLong(layer -> layer.expiry));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKill(EntityDeathEvent event) {
        LivingEntity target = event.getEntity();
        shields.remove(target.getUniqueId());
        Player killer = target.getKiller();
        if (killer == null
                || killer.equals(target)
                || !equipped(killer)
                || target instanceof ArmorStand) return;
        plugin.state().addXp(killer, plugin.state().definition(killer).progression().killXp());
    }

    public void clear(Player player) {
        generations.remove(player.getUniqueId());
        shields.remove(player.getUniqueId());
        nextAttack.remove(player.getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        clear(event.getPlayer());
    }

    public void close() {
        cleanup.cancel();
        flightTick.cancel();
        HandlerList.unregisterAll(this);
        reset();
    }

    /**
     * Discard old definition-dependent state without unregistering listeners or stopping timers.
     */
    public void reset() {
        revision++;
        straightShots.keySet().forEach(Arrow::remove);
        straightShots.clear();
        for (FrameLease lease : frames.values()) {
            if (lease.target.isValid() && lease.target.getNoDamageTicks() == 0)
                lease.target.setNoDamageTicks(lease.ticks);
        }
        shields.clear();
        frames.clear();
        nextAttack.clear();
        generations.clear();
        resolutions.clear();
    }
}
