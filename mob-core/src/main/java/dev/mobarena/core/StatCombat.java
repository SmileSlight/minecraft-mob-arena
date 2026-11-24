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
import org.bukkit.event.entity.EntityRegainHealthEvent;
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
import java.util.HashSet;
import java.util.Set;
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
        final boolean periodic, nonlethal;
        final long revision;
        boolean claimed;
        boolean landed;
        EntityDamageEvent event;

        Cast(Player source, LivingEntity target, String kind, boolean reaction, long revision) {
            this(source, target, kind, reaction, false, false, revision);
        }

        Cast(Player source, LivingEntity target, String kind, boolean reaction, boolean periodic,
             boolean nonlethal, long revision) {
            this.source = source;
            this.target = target;
            this.kind = kind;
            this.reaction = reaction;
            this.periodic = periodic;
            this.nonlethal = nonlethal;
            this.revision = revision;
        }
    }

    private static final class Shield {
        final long expiry, created;
        final double decayPerTick;
        double amount;
        int charges; // -1 for point-only shields

        Shield(double amount, int duration, double decayPerSecond, int charges) {
            this.amount = amount;
            this.created = Bukkit.getCurrentTick();
            this.expiry = duration > 0 ? created + duration : Long.MAX_VALUE;
            this.decayPerTick = decayPerSecond / 20;
            this.charges = charges;
        }

        double remaining(long now) {
            return expiry <= now || charges == 0 ? 0
                    : Math.max(0, amount - decayPerTick * (now - created));
        }
    }

    record ShieldReading(double timed, double decaying, double charged, int charges) {
        static final ShieldReading EMPTY = new ShieldReading(0, 0, 0, 0);
    }

    private record ShieldUse(Shield layer, double amount) {}

    private record Resolution(
            Player source, LivingEntity target, boolean basic, Cast cast, double shield) {}

    private record FrameLease(Player source, LivingEntity target, int ticks) {}

    private final MobCorePlugin plugin;
    private final NamespacedKey shotClass;
    private final Map<UUID, List<Shield>> shields = new HashMap<>();
    private final Map<UUID, Integer> nextAttack = new HashMap<>();
    private final Set<UUID> forcedAttacks = new HashSet<>();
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
                                                                shield.remaining(Bukkit.getCurrentTick()) <= 0);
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

    boolean hitPeriodic(Player caster, LivingEntity target, double amount, String kind, boolean nonlethal, boolean reaction) {
        return deal(caster, target, amount, kind, reaction, true, nonlethal);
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
        return deal(caster, target, amount, kind, reaction, false, false);
    }

    private boolean deal(Player caster, LivingEntity target, double amount, String kind, boolean reaction,
                         boolean periodic, boolean nonlethal) {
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
        Cast cast = new Cast(caster, target, kind, reaction, periodic, nonlethal, revision);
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
        return ticks > 0 && grantShield(caster, target, amount, ticks, 0, -1);
    }

    boolean grantShield(Player caster, LivingEntity target, double amount, int duration,
                        double decayPerSecond, int charges) {
        if (!valid(target) || !positive(amount)) return false;
        double value = amplified(caster, amount) * plugin.engine().recoveryStatusMultiplier(target);
        if (!positive(value)) return false;
        List<Shield> layers =
                shields.computeIfAbsent(target.getUniqueId(), ignored -> new ArrayList<>());
        layers.removeIf(row -> row.remaining(Bukkit.getCurrentTick()) <= 0);
        if (layers.size() >= 64) return false;
        layers.add(new Shield(value, duration, decayPerSecond, charges));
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

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onRecovery(EntityRegainHealthEvent event) {
        if (!(event.getEntity() instanceof LivingEntity target) || event.getAmount() <= 0 || plugin.engine() == null) return;
        double factor = plugin.engine().recoveryStatusMultiplier(target);
        if (factor <= 0) event.setCancelled(true);
        else if (factor < 1) event.setAmount(event.getAmount() * factor);
    }

    private boolean equipped(Player player) {
        return plugin.hasActiveHeroPermission(player) && plugin.state().definition(player) != null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMeleeInput(PrePlayerAttackEntityEvent event) {
        if (!event.willAttack()
                || !(event.getAttacked() instanceof LivingEntity target)
                || !valid(target)) return;
        Player player = event.getPlayer();
        if (!plugin.engine().canBasicAttack(player, forcedAttacks.contains(player.getUniqueId()))) {
            event.setCancelled(true);
            return;
        }
        if (!equipped(player)) return;
        Location eye = player.getEyeLocation();
        if (!inReach(target, eye.getX(), eye.getY(), eye.getZ(), plugin.state().meleeReach(player))
                || !forcedAttacks.contains(player.getUniqueId()) && !takeAttack(player)) event.setCancelled(true);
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
                || !(arrow.getShooter() instanceof Player source)) return;
        if (!plugin.engine().canBasicAttack(source, forcedAttacks.contains(source.getUniqueId()))) {
            event.setCancelled(true);
            return;
        }
        if (!equipped(source)) return;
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

    boolean shootBasic(Player source) {
        double reach = plugin.state().attackRange(source);
        if (reach <= 0) return false;
        Arrow arrow = source.launchProjectile(Arrow.class,
                source.getEyeLocation().getDirection().multiply(3), shot -> {
                    shot.setGravity(false);
                    shot.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                    shot.setPersistent(false);
                });
        var flight = new StraightShot(arrow.getLocation(), reach);
        if (!flight.advance(arrow)) return false;
        straightShots.put(arrow, flight);
        return true;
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
        if (!plugin.engine().canBasicAttack(source, forcedAttacks.contains(source.getUniqueId()))) return false;
        int now = Bukkit.getCurrentTick();
        if (now < nextAttack.getOrDefault(source.getUniqueId(), now)) return false;
        AttributeInstance attribute = source.getAttribute(Attribute.ATTACK_SPEED);
        double speed =
                attribute == null
                        ? plugin.state().stat(source, "attack_speed")
                        : attribute.getValue();
        int interval = (int) Math.ceil(20d / Math.clamp(speed, 0.1d, 20d));
        nextAttack.put(source.getUniqueId(), now + interval);
        plugin.engine().statusBasicStarted(source);
        return true;
    }

    void forceBasic(Player source, LivingEntity target) {
        if (!valid(target) || !canAffectHostile(source, target) || !equipped(source)
                || !plugin.engine().canBasicAttack(source, true)) return;
        if (!inReach(target, source.getEyeLocation().getX(), source.getEyeLocation().getY(),
                source.getEyeLocation().getZ(), plugin.state().meleeReach(source))) return;
        if (!forcedAttacks.add(source.getUniqueId())) return;
        try {
            if (!takeAttack(source)) return;
            leaseFrames(source, target);
            source.attack(target);
        }
        finally { forcedAttacks.remove(source.getUniqueId()); }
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
        String kind = cast == null ? kind(event.getCause()) : cast.kind;
        if (plugin.engine().statusDamageImmune(target, kind)) { event.setCancelled(true); return; }
        Entity direct = event instanceof EntityDamageByEntityEvent by ? by.getDamager() : null;
        if (cast == null && direct instanceof Player directPlayer
                && !plugin.engine().canBasicAttack(directPlayer, forcedAttacks.contains(directPlayer.getUniqueId()))) {
            event.setCancelled(true);
            return;
        }
        boolean statusTarget = plugin.engine().hasCombatStatus(target);
        boolean statusSource = cause != null && plugin.engine().hasCombatStatus(cause);
        if (cast == null && !classSource && !classTarget && !hasShield && !statusTarget && !statusSource) return;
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
        if (cause != null) raw *= plugin.engine().outgoingStatusMultiplier(cause);
        raw *= plugin.engine().incomingStatusMultiplier(target, kind, periodic(event, cast));
        boolean modeled = classSource && basic || cast != null || classTarget || statusTarget;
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
        if (cast != null && cast.nonlethal) capNonlethal(event, target);
        resolutions.put(event, new Resolution(attacker, target, basic, cast, shielded));
    }

    private static boolean periodic(EntityDamageEvent event, Cast cast) {
        return cast != null ? cast.periodic : event.getCause() == DamageCause.POISON
                || event.getCause() == DamageCause.WITHER || event.getCause() == DamageCause.FIRE_TICK;
    }

    private static void capNonlethal(EntityDamageEvent event, LivingEntity target) {
        double ceiling = Math.max(0, target.getHealth() - 1);
        double excess = event.getFinalDamage() - ceiling;
        if (excess > 0) event.setDamage(DamageModifier.BASE, event.getDamage() - excess);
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
        // Re-cap our own nonlethal DoT after other ordinary damage listeners have calculated it.
        if (result.cast != null && result.cast.nonlethal) capNonlethal(event, result.target);
        double damage = Math.max(0, event.getFinalDamage());
        List<ShieldUse> taken = consumeShield(result.target, result.shield);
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
                            if (!periodic(event, result.cast) && valid(result.target)
                                    && (finalDamage > 0 || result.shield > 0 || absorption > 0))
                                plugin.engine().statusDirectDamage(result.target);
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
        long now = Bukkit.getCurrentTick();
        double total = 0;
        for (var layer : layers) total += layer.remaining(now);
        return total;
    }

    ShieldReading shieldReading(LivingEntity target) {
        var layers = shields.get(target.getUniqueId());
        if (layers == null) return ShieldReading.EMPTY;
        long now = Bukkit.getCurrentTick();
        double timed = 0, decaying = 0, charged = 0;
        int charges = 0;
        for (var layer : layers) {
            double remaining = layer.remaining(now);
            if (remaining <= 0) continue;
            if (layer.charges > 0) {
                charged += remaining;
                charges += layer.charges;
            } else if (layer.decayPerTick > 0) decaying += remaining;
            else timed += remaining;
        }
        return new ShieldReading(timed, decaying, charged, charges);
    }

    List<Model.StatusView> shieldStatusReading(LivingEntity target) {
        var layers = shields.get(target.getUniqueId());
        if (layers == null) return List.of();
        long now = Bukkit.getCurrentTick();
        double[] amount = new double[3];
        long[] left = {Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE};
        int charges = 0;
        for (Shield layer : layers) {
            double remaining = layer.remaining(now);
            if (remaining <= 0) continue;
            int mode = layer.charges > 0 ? 2 : layer.decayPerTick > 0 ? 1 : 0;
            amount[mode] += remaining;
            long life = layer.expiry == Long.MAX_VALUE ? Long.MAX_VALUE : layer.expiry - now;
            if (layer.decayPerTick > 0) life = Math.min(life, (long) Math.ceil(remaining / layer.decayPerTick));
            left[mode] = Math.min(left[mode], life);
            if (mode == 2) charges += layer.charges;
        }
        List<Model.StatusView> result = new ArrayList<>();
        String[] names = {"定时护盾", "衰减护盾", "次数护盾"};
        String[] colors = {"#79C9FA", "#C2CAD0", "#F8D47B"};
        String[] modes = {"shield_timed", "shield_decaying", "shield_charges"};
        for (int i = 0; i < 3; i++) if (amount[i] > 0)
            result.add(new Model.StatusView(modes[i], names[i], "剩余容量；计时为当前最早结束的护盾层", "buff", modes[i],
                    left[i] == Long.MAX_VALUE ? -1 : left[i], i == 2 ? charges : 1, amount[i], "", colors[i], "SHIELD", 45));
        return List.copyOf(result);
    }

    boolean breakShield(LivingEntity target, double amount) {
        return positive(amount) && !consumeShield(target, amount, false).isEmpty();
    }

    private List<ShieldUse> consumeShield(LivingEntity target, double amount) {
        return consumeShield(target, amount, true);
    }

    private List<ShieldUse> consumeShield(LivingEntity target, double amount, boolean hit) {
        List<Shield> layers = shields.get(target.getUniqueId());
        if (layers == null || amount <= 0) return List.of();
        long now = Bukkit.getCurrentTick();
        List<ShieldUse> taken = new ArrayList<>();
        for (Shield layer : layers) {
            double used = Math.min(amount, layer.remaining(now));
            if (used <= 0) continue;
            layer.amount -= used;
            if (hit && layer.charges > 0) layer.charges--;
            amount -= used;
            taken.add(new ShieldUse(layer, used));
            if (amount <= 0) break;
        }
        layers.removeIf(layer -> layer.remaining(now) <= 0);
        if (layers.isEmpty()) shields.remove(target.getUniqueId());
        return taken;
    }

    private void refundShield(LivingEntity target, List<ShieldUse> taken) {
        if (taken.isEmpty() || !valid(target)) return;
        long now = Bukkit.getCurrentTick();
        for (var use : taken) {
            Shield layer = use.layer();
            layer.amount += use.amount();
            if (layer.charges >= 0) layer.charges++;
            if (layer.remaining(now) <= 0) continue;
            var layers = shields.computeIfAbsent(target.getUniqueId(), ignored -> new ArrayList<>());
            if (!layers.contains(layer)) {
                layers.add(layer);
                layers.sort(Comparator.comparingLong(it -> it.expiry));
            }
        }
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
        forcedAttacks.remove(player.getUniqueId());
    }

    @EventHandler
    public void onChunkUnload(org.bukkit.event.world.EntitiesUnloadEvent event) {
        if (shields.isEmpty()) return;
        for (var entity : event.getEntities()) shields.remove(entity.getUniqueId());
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
