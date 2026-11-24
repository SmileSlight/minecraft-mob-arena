package dev.mobarena.core;

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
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
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.persistence.PersistentDataType;
import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.actor.CombatActor;
import dev.mobarena.combat.api.damage.DamageCommit;
import dev.mobarena.combat.api.damage.DamageRequest;
import dev.mobarena.combat.api.damage.DamageResult;
import dev.mobarena.combat.api.damage.PreparedDamage;
import dev.mobarena.combat.api.scope.ScopeLease;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.tick.TickPhase;
import org.bukkit.inventory.ItemStack;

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
 * Paper 1.21.11 adapter. Native damage remains cancellable by protections and other plugins.
 */
@SuppressWarnings(
        "deprecation") // Native mitigation terms remain exposed through DamageModifier.
public final class StatCombat implements Listener {
    private static final int MAX_ACTIVE_SHOTS = 512, MAX_PLAYER_SHOTS = 16, MAX_SHOT_LIFETIME = 320;
    private static final Map<String, String> PROJECTILE_ART = Map.of(
            "skeleton", "arrow", "stray", "arrow", "piglin", "arrow",
            "blaze", "fireball", "ghast", "fireball", "wither", "wither_skull",
            "guardian", "prismarine", "elder_guardian", "prismarine");
    private static final class Cast {
        final Player source;
        final LivingEntity target;
        final String kind;
        final boolean reaction;
        final boolean periodic, nonlethal;
        final long revision;
        final ScopeLease sourceLease, targetLease;
        boolean claimed;
        boolean landed;
        EntityDamageEvent event;

        Cast(Player source, LivingEntity target, String kind, boolean reaction, boolean periodic,
             boolean nonlethal, long revision, ScopeLease sourceLease, ScopeLease targetLease) {
            this.source = source;
            this.target = target;
            this.kind = kind;
            this.reaction = reaction;
            this.periodic = periodic;
            this.nonlethal = nonlethal;
            this.revision = revision;
            this.sourceLease = sourceLease;
            this.targetLease = targetLease;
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
            Player source, LivingEntity target, boolean basic, Cast cast, double shield,
            Object basicSourceState, TargetLease basicTargetState, PreparedDamage prepared,
            ScopeLease sourceLease, ScopeLease targetLease) {}

    private static final class PendingDamage {
        final EntityDamageEvent event;
        final Resolution result;
        final List<ShieldUse> shields;
        final double healthBefore, absorptionBefore, consumedShield, expectedAbsorption, leech;
        final boolean offensive, muteTriggers;
        final Object sourceState, targetState;
        final LivingEntity instigator;
        final ScopeLease instigatorLease;
        final Location position;
        final long revision;
        NativeDamageObservation observation;
        boolean awaitingCallbacks;

        PendingDamage(EntityDamageEvent event, Resolution result, List<ShieldUse> shields,
                      double expectedAbsorption, double leech, boolean offensive, boolean muteTriggers,
                      Object sourceState, Object targetState, LivingEntity instigator,
                      ScopeLease instigatorLease, long revision) {
            this.event = event;
            this.result = result;
            this.shields = shields;
            this.healthBefore = result.target.getHealth();
            this.absorptionBefore = result.target.getAbsorptionAmount();
            this.consumedShield = shields.stream().mapToDouble(ShieldUse::amount).sum();
            this.expectedAbsorption = expectedAbsorption;
            this.leech = leech;
            this.offensive = offensive;
            this.muteTriggers = muteTriggers;
            this.sourceState = sourceState;
            this.targetState = targetState;
            this.instigator = instigator;
            this.instigatorLease = instigatorLease;
            this.position = result.target.getLocation().clone();
            this.revision = revision;
        }
    }

    private record AcceptedDamage(PendingDamage pending, DamageResult result) {}

    private record FrameLease(Player source, LivingEntity target, int ticks, TargetLease targetState) {}

    private static final class MeleeAttack {
        final Player source;
        final LivingEntity target;
        final Model.Profession definition;
        final Object generation;
        final long revision;
        final TargetLease targetState;
        EntityDamageEvent event;

        MeleeAttack(Player source, LivingEntity target, Model.Profession definition, Object generation,
                    long revision, TargetLease targetState) {
            this.source = source; this.target = target; this.definition = definition;
            this.generation = generation; this.revision = revision; this.targetState = targetState;
        }
    }

    private record TargetLease(LivingEntity target, Object generation, Model.Profession definition, ScopeLease scope) {}

    private record DeathCredit(EntityDamageEvent event, Player source, Object generation,
                               Model.Profession definition, long revision, long expiry) {}

    private final MobCorePlugin plugin;
    private final NamespacedKey shotClass;
    private final Map<UUID, List<Shield>> shields = new HashMap<>();
    private final Map<UUID, Integer> nextAttack = new HashMap<>();
    private final Set<UUID> forcedAttacks = new HashSet<>();
    private final Map<UUID, LivingEntity> issuedAttacks = new HashMap<>();
    private final Map<Projectile, StraightShot> straightShots = new HashMap<>();
    private final Map<UUID, Integer> activeShotCounts = new HashMap<>();
    private final Set<Projectile> resolvingShots = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private final NamespacedKey shotOrigin;
    private final NamespacedKey shotKind;
    private final Registration flightTick, observationTick, callbackTick;

    private static final class StraightShot {
        final Player source;
        final String profession, kind, damageType;
        final Model.Profession definition;
        final Object generation;
        final long revision;
        final ScopeLease sourceLease;
        final Location origin;
        final double range, speed;
        final int lifetime;
        boolean pending;
        long pendingUntil;
        LivingEntity target;
        Object targetGeneration;
        Model.Profession targetDefinition;
        ScopeLease targetLease;
        EntityDamageEvent event;
        boolean hitWithinReach;

        StraightShot(Player source, String profession, Model.Profession definition, Object generation,
                     long revision, ScopeLease sourceLease, Location origin, double range, double speed, String kind, String damageType) {
            this.source = source;
            this.profession = profession;
            this.definition = definition;
            this.generation = generation;
            this.revision = revision;
            this.sourceLease = sourceLease;
            this.origin = origin;
            this.range = range;
            this.speed = speed;
            this.kind = kind;
            this.damageType = damageType;
            this.lifetime = Math.min(MAX_SHOT_LIFETIME, (int) Math.ceil(range / speed) + 20);
        }
    }
    private final Map<UUID, Object> generations = new HashMap<>();
    private final Map<UUID, FrameLease> frames = new HashMap<>();
    private final Map<EntityDamageEvent, Resolution> resolutions = new IdentityHashMap<>();
    private final Map<EntityDamageEvent, PendingDamage> pendingDamage = new IdentityHashMap<>();
    private final Deque<PendingDamage> pendingOrder = new ArrayDeque<>();
    private final Map<LivingEntity, Deque<PendingDamage>> pendingTargets = new IdentityHashMap<>();
    private final Map<LivingEntity, EntityDamageEvent> nativeDeathCauses = new IdentityHashMap<>();
    private final Deque<AcceptedDamage> acceptedCallbacks = new ArrayDeque<>();
    private final Map<LivingEntity, DeathCredit> basicDeaths = new IdentityHashMap<>();
    private final Deque<Cast> casts = new ArrayDeque<>();
    private final Deque<MeleeAttack> nativeAttacks = new ArrayDeque<>();
    private final Registration cleanup;
    private boolean dispatching;
    private long revision;

    public StatCombat(MobCorePlugin plugin) {
        this.plugin = plugin;
        this.shotClass = new NamespacedKey(plugin, "basic_shot_class");
        this.shotOrigin = new NamespacedKey(plugin, "basic_shot_origin");
        this.shotKind = new NamespacedKey(plugin, "basic_shot_kind");
        Bukkit.getPluginManager().registerEvents(this, plugin);
        observationTick = plugin.loop().repeat(TickPhase.INPUT, "native-damage-observations", 1, this::settleNativeDamage);
        callbackTick = plugin.loop().repeat(TickPhase.CALLBACK, "native-damage-triggers", 1, this::dispatchNativeCallbacks);
        flightTick = plugin.loop().repeat(TickPhase.PROJECTILE, "basic-projectiles", 1, this::advanceShots);
        cleanup = plugin.loop().repeat(TickPhase.STATUS, "shield-expiry", 20, 20,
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
                                });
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
        Cast cast = new Cast(caster, target, kind, reaction, periodic, nonlethal, revision,
                plugin.combatActor(caster).classScope().lease(), plugin.combatActor(target).classScope().lease());
        int oldFrames = target.getNoDamageTicks();
        double beforeHealth = target.getHealth(), beforeAbsorption = target.getAbsorptionAmount();
        casts.push(cast);
        try {
            // Apply this skill independently of another attacker's damage cooldown; never shorten
            // max frames.
            target.setNoDamageTicks(0);
            target.damage(Math.min(amount, 1_000_000d), source);
            captureNative(cast.event);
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

    private boolean healBasicLeech(Player source, double amount, Object sourceState, ScopeLease sourceLease) {
        if (!sourceLease.valid() || !unchanged(source, sourceState) || !positive(amount)) return false;
        double before = source.getHealth();
        var max = source.getAttribute(Attribute.MAX_HEALTH);
        if (max == null || before >= max.getValue()) return false;
        double healing = amplified(source, amount);
        if (!positive(healing) || !unchanged(source, sourceState) || !sourceLease.valid()) return false;
        var event = new EntityRegainHealthEvent(source, healing, EntityRegainHealthEvent.RegainReason.CUSTOM);
        Bukkit.getPluginManager().callEvent(event);
        // Native heal applies health immediately after its callbacks. This basic-only path keeps
        // the same cancellable recovery event but can reject a newly selected life before commit.
        if (event.isCancelled() || !positive(event.getAmount()) || !unchanged(source, sourceState)
                || !sourceLease.valid()) return false;
        max = source.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return false;
        source.setHealth(Math.min(max.getValue(), source.getHealth() + event.getAmount()));
        return source.getHealth() > before;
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

    @EventHandler(priority = EventPriority.LOWEST)
    public void beforeRecovery(EntityRegainHealthEvent event) {
        if (event.getEntity() instanceof LivingEntity target) capturePending(target);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void beforeDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof LivingEntity target) capturePending(target);
    }

    private boolean equipped(Player player) {
        return plugin.hasActiveHeroPermission(player) && plugin.state().definition(player) != null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMeleeInput(PrePlayerAttackEntityEvent event) {
        Player player = event.getPlayer();
        boolean classPlayer = equipped(player);
        if (classPlayer && issuedAttacks.get(player.getUniqueId()) != event.getAttacked()) {
            event.setCancelled(true);
            return;
        }
        if (!event.willAttack()
                || !(event.getAttacked() instanceof LivingEntity target)
                || !valid(target)) return;
        if (!plugin.engine().canBasicAttack(player, forcedAttacks.contains(player.getUniqueId()))) {
            event.setCancelled(true);
            return;
        }
        if (!classPlayer) return;
        Location eye = player.getEyeLocation();
        if (!inReach(target, eye.getX(), eye.getY(), eye.getZ(), plugin.state().meleeReach(player)))
            event.setCancelled(true);
    }

    private static boolean inReach(LivingEntity target, double x, double y, double z, double range) {
        var box = target.getBoundingBox();
        double dx = x - Math.clamp(x, box.getMinX(), box.getMaxX());
        double dy = y - Math.clamp(y, box.getMinY(), box.getMaxY());
        double dz = z - Math.clamp(z, box.getMinZ(), box.getMaxZ());
        return range > 0 && dx * dx + dy * dy + dz * dz <= range * range + 1e-7;
    }

    private boolean inMeleeReach(Player source, LivingEntity target) {
        var eye = source.getEyeLocation();
        return inReach(target, eye.getX(), eye.getY(), eye.getZ(), plugin.state().meleeReach(source));
    }

    private boolean currentNativeAttack(MeleeAttack attack) {
        return sameSource(attack.source, attack.generation, attack.definition, attack.revision)
                && sameTarget(attack.targetState) && canAffectHostile(attack.source, attack.target)
                && inMeleeReach(attack.source, attack.target);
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
        var projectile = event.getEntity();
        var shot = straightShots.get(projectile);
        // Third-party skills may create arrows; a launch is not proof of a basic-attack input.
        if (shot != null && !currentShot(projectile, shot)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onNativeBow(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player player && (!plugin.engine().canBasicAttack(player)
                || equipped(player))) event.setCancelled(true);
    }

    private boolean canShoot(Player source) {
        return straightShots.size() < MAX_ACTIVE_SHOTS
                && activeShotCounts.getOrDefault(source.getUniqueId(), 0) < MAX_PLAYER_SHOTS;
    }

    /** One right-click attack attempt, including a melee miss; accepted attempts occupy the cycle. */
    public boolean basicAttack(Player source) {
        if (!equipped(source) || source.isDead() || nextBasicTicks(source) > 0 || issuedAttacks.containsKey(source.getUniqueId())
                || nativeAttacks.size() >= 8 || nativeAttacks.stream().anyMatch(attack -> attack.source == source)) return false;
        Model.Profession definition = plugin.state().definition(source);
        Object sourceState = generation(source);
        long sourceRevision = revision;
        boolean ranged = plugin.state().ranged(source);
        boolean empowered = plugin.engine().weaponEmpowered(source);
        double reach = ranged ? plugin.state().attackRange(source) : plugin.state().meleeReach(source);
        if (reach <= 0 || ranged && !canShoot(source)) return false;
        if (!sameSource(source, sourceState, definition, sourceRevision)
                || !takeAttack(source) || !sameSource(source, sourceState, definition, sourceRevision)) return false;
        if (ranged) {
            shootBasic(source, definition, sourceState, sourceRevision, empowered, reach,
                    source.getEyeLocation().getDirection());
        } else {
            var eye = source.getEyeLocation();
            var trace = source.getWorld().rayTrace(eye, eye.getDirection(), reach,
                    FluidCollisionMode.NEVER, true, 0.05,
                    entity -> entity != source && entity instanceof LivingEntity living && valid(living));
            if (trace != null && trace.getHitEntity() instanceof LivingEntity target
                    && canAffectHostile(source, target)
                    && sameSource(source, sourceState, definition, sourceRevision)) {
                issuedAttacks.put(source.getUniqueId(), target);
                var nativeAttack = new MeleeAttack(source, target, definition, sourceState, sourceRevision, targetLease(target));
                nativeAttacks.push(nativeAttack);
                try {
                    leaseFrames(source, target);
                    source.attack(target);
                } finally {
                    captureNative(nativeAttack.event);
                    nativeAttacks.removeFirstOccurrence(nativeAttack);
                    issuedAttacks.remove(source.getUniqueId(), target);
                }
            }
        }
        return true;
    }

    boolean shootBasic(Player source) {
        return plugin.state().ranged(source) && basicAttack(source);
    }

    public int nextBasicTicks(Player source) {
        return Math.max(0, nextAttack.getOrDefault(source.getUniqueId(), Bukkit.getCurrentTick()) - Bukkit.getCurrentTick());
    }

    private Projectile shootBasic(Player source, Model.Profession definition, Object sourceState,
                            long sourceRevision, boolean empowered, double reach, org.bukkit.util.Vector direction) {
        if (!sameSource(source, sourceState, definition, sourceRevision) || !canShoot(source)) return null;
        var weapon = definition.weapon();
        String kind = weapon == null ? "arrow" : empowered && !weapon.empoweredProjectile().isEmpty()
                ? weapon.empoweredProjectile() : weapon.projectile();
        double speed = weapon == null ? 3 : weapon.projectileSpeed();
        String damageType = weapon == null ? "physical" : weapon.damageType();
        String profession = plugin.state().profession(source);
        var origin = source.getEyeLocation();
        var flight = new StraightShot(source, profession, definition, sourceState, sourceRevision,
                plugin.combatActor(source).classScope().lease(), origin.clone(), reach, speed, kind, damageType);
        java.util.function.Consumer<Projectile> configure = shot -> {
            shot.setGravity(false);
            shot.setPersistent(false);
            shot.getPersistentDataContainer().set(shotClass, PersistentDataType.STRING, profession);
            shot.getPersistentDataContainer().set(shotKind, PersistentDataType.STRING, kind);
            shot.getPersistentDataContainer().set(shotOrigin, PersistentDataType.LIST.doubles(),
                    List.of(origin.getX(), origin.getY(), origin.getZ(), reach));
            // Registration precedes ProjectileLaunchEvent; cancelled launches still cannot turn
            // another plugin's projectile into a paid attack or replace its skill damage.
            straightShots.put(shot, flight);
            activeShotCounts.merge(source.getUniqueId(), 1, Integer::sum);
        };
        Projectile projectile;
        if (kind.equals("arrow")) {
            projectile = source.launchProjectile(Arrow.class, direction.clone().multiply(speed), shot -> {
                shot.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
                configure.accept(shot);
            });
        } else {
            projectile = source.launchProjectile(Snowball.class, direction.clone().multiply(speed), shot -> {
                ItemStack item = new ItemStack(Material.SNOWBALL);
                item.editMeta(meta -> meta.setItemModel(projectileModel(profession, kind, empowered)));
                shot.setItem(item);
                configure.accept(shot);
            });
        }
        if (!projectile.isValid() || !currentShot(projectile, flight)) discardShot(projectile, flight);
        return projectile;
    }

    private static NamespacedKey projectileModel(String profession, String kind, boolean empowered) {
        String hero = kind.equals(PROJECTILE_ART.get(profession)) ? profession : switch (kind) {
            case "fireball" -> "blaze";
            case "wither_skull" -> "wither";
            case "prismarine" -> "guardian";
            default -> "";
        };
        if (!hero.isEmpty()) return new NamespacedKey("mobarena",
                "basic_projectile/" + hero + "/" + (empowered ? "charged" : "normal"));
        return NamespacedKey.minecraft(switch (kind) {
            case "dragon_breath" -> "dragon_breath";
            case "slime" -> "slime_ball";
            case "ink" -> "ink_sac";
            default -> "snowball";
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArrowImpact(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)
                || !(arrow.getShooter() instanceof Player source)
                || !(event.getHitEntity() instanceof LivingEntity target)
                || !valid(target)) return;
        if (isClassProjectile(source, arrow)) {
            rememberTarget(arrow, straightShots.get(arrow), target);
            leaseFrames(source, target);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void captureImpact(ProjectileHitEvent event) {
        StraightShot shot = straightShots.get(event.getEntity());
        if (shot != null && currentShot(event.getEntity(), shot)
                && event.getHitEntity() instanceof LivingEntity target && valid(target))
            rememberTarget(event.getEntity(), shot, target);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void checkImpactReach(ProjectileHitEvent event) {
        var projectile = event.getEntity();
        var shot = straightShots.get(projectile);
        if (shot == null) return;
        if (!currentShot(projectile, shot)
                || event.getHitEntity() instanceof LivingEntity target && beyondShotReach(projectile, target)) {
            event.setCancelled(true);
            discardShot(projectile, shot);
        }
    }

    private boolean beyondShotReach(Projectile projectile, LivingEntity target) {
        var start = projectile.getPersistentDataContainer().get(shotOrigin, PersistentDataType.LIST.doubles());
        return start != null && start.size() == 4
                && !inReach(target, start.get(0), start.get(1), start.get(2), start.get(3));
    }

    private boolean isClassProjectile(Player player, Projectile projectile) {
        var shot = straightShots.get(projectile);
        return shot != null && shot.source == player && currentShot(projectile, shot);
    }

    private boolean sameSource(Player source, Object sourceState, Model.Profession definition, long sourceRevision) {
        if (sourceRevision != revision || definition != plugin.state().definition(source)
                || !unchanged(source, sourceState)) return false;
        return sourceRevision == revision && definition == plugin.state().definition(source)
                && sourceState == generations.get(source.getUniqueId());
    }

    private boolean currentShot(Projectile projectile, StraightShot shot) {
        if (straightShots.get(projectile) != shot || projectile.getShooter() != shot.source
                || !shot.sourceLease.valid()
                || projectile.getWorld() != shot.origin.getWorld()
                || shot.source.getWorld() != shot.origin.getWorld()
                || !sameSource(shot.source, shot.generation, shot.definition, shot.revision)) return false;
        return straightShots.get(projectile) == shot;
    }

    private void rememberTarget(Projectile projectile, StraightShot shot, LivingEntity target) {
        if (shot.target != null) return;
        shot.target = target;
        shot.targetLease = plugin.combatActor(target).classScope().lease();
        shot.hitWithinReach = !beyondShotReach(projectile, target);
        if (target instanceof Player player) {
            shot.targetGeneration = generation(player);
            shot.targetDefinition = plugin.state().definition(player);
        }
    }

    private boolean currentTarget(StraightShot shot, LivingEntity target) {
        if (!valid(target) || target.getWorld() != shot.origin.getWorld()) return false;
        if (shot.target == null) return true;
        return shot.target == target && shot.targetLease != null && shot.targetLease.valid()
                && (!(target instanceof Player player)
                || shot.targetGeneration == generations.get(player.getUniqueId())
                    && shot.targetDefinition == plugin.state().definition(player));
    }

    private void discardShot(Projectile projectile, StraightShot shot) {
        if (straightShots.remove(projectile, shot)) {
            activeShotCounts.compute(shot.source.getUniqueId(), (id, count) -> count == null || count <= 1 ? null : count - 1);
            projectile.remove();
        }
    }

    private void advanceShots() {
        long now = Bukkit.getCurrentTick();
        basicDeaths.entrySet().removeIf(row -> row.getValue().expiry <= now);
        for (var row : List.copyOf(straightShots.entrySet())) {
            Projectile projectile = row.getKey();
            StraightShot shot = row.getValue();
            if (!currentShot(projectile, shot)) {
                discardShot(projectile, shot);
                continue;
            }
            if (shot.pending) {
                if (Bukkit.getCurrentTick() >= shot.pendingUntil) discardShot(projectile, shot);
                continue;
            }
            if (!projectile.isValid() || projectile instanceof AbstractArrow arrow && arrow.isInBlock()
                    || projectile.getTicksLived() >= shot.lifetime) {
                discardShot(projectile, shot);
                continue;
            }
            double remaining = shot.range - shot.origin.distance(projectile.getLocation());
            var velocity = projectile.getVelocity();
            if (remaining <= 0.0001 || velocity.lengthSquared() <= 1e-12) {
                discardShot(projectile, shot);
                continue;
            }
            projectile.setVelocity(velocity.normalize().multiply(Math.min(shot.speed, remaining)));
            if (projectile.getTicksLived() % 3 == 0) {
                Particle particle = switch (shot.kind) {
                    case "fireball" -> Particle.FLAME;
                    case "wither_skull" -> Particle.SMOKE;
                    case "prismarine" -> Particle.END_ROD;
                    case "dragon_breath" -> Particle.DRAGON_BREATH;
                    default -> null;
                };
                if (particle != null) projectile.getWorld().spawnParticle(particle,
                        projectile.getLocation(), 1, 0, 0, 0, 0);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBasicCarrierImpact(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball projectile)) return;
        var shot = straightShots.get(projectile);
        if (shot == null || shot.pending || !currentShot(projectile, shot)) return;
        shot.pending = true;
        shot.pendingUntil = Bukkit.getCurrentTick() + 5L;
        projectile.remove();
        if (!(event.getHitEntity() instanceof LivingEntity target) || !valid(target)) {
            discardShot(projectile, shot);
            return;
        }
        rememberTarget(projectile, shot, target);
        // Vanilla snowballs have no explosion, fire or terrain mutation. Their incidental native
        // damage (notably against blazes) is blocked below; only this protected hit can deal AD.
        plugin.loop().nextTick(() -> {
            try {
                if (event.isCancelled() || !currentShot(projectile, shot) || !shot.hitWithinReach
                        || !currentTarget(shot, target) || !canAffectHostile(shot.source, target)) return;
                if (!currentShot(projectile, shot)) return;
                leaseFrames(shot.source, target);
                resolvingShots.add(projectile);
                DamageType type = shot.damageType.equals("magic") ? DamageType.INDIRECT_MAGIC : DamageType.ARROW;
                target.damage(1, DamageSource.builder(type).withCausingEntity(shot.source)
                        .withDirectEntity(projectile).build());
            } finally {
                captureNative(shot.event);
                resolvingShots.remove(projectile);
                discardShot(projectile, shot);
            }
        });
    }

    private boolean takeAttack(Player source) {
        if (!plugin.engine().canBasicAttack(source, forcedAttacks.contains(source.getUniqueId()))) return false;
        int now = Bukkit.getCurrentTick();
        if (now < nextAttack.getOrDefault(source.getUniqueId(), now)) return false;
        Model.Profession definition = plugin.state().definition(source);
        Object sourceState = generation(source);
        long sourceRevision = revision;
        boolean empowered = plugin.engine().weaponEmpowered(source);
        AttributeInstance attribute = source.getAttribute(Attribute.ATTACK_SPEED);
        double speed =
                attribute == null
                        ? plugin.state().stat(source, "attack_speed")
                        : attribute.getValue();
        int interval = (int) Math.ceil(20d / Math.clamp(speed, 0.1d, 20d));
        if (!sameSource(source, sourceState, definition, sourceRevision)) return false;
        nextAttack.put(source.getUniqueId(), now + interval);
        plugin.engine().statusBasicStarted(source);
        if (!sameSource(source, sourceState, definition, sourceRevision)) return false;
        plugin.basicAnimation(source, interval, empowered, plugin.state().ranged(source) ? "ranged" : "melee");
        plugin.combatCue(source, plugin.state().profession(source) + "/basic",
                dev.mobarena.combat.api.vfx.VfxCue.Phase.RELEASE);
        return sameSource(source, sourceState, definition, sourceRevision);
    }

    void forceBasic(Player source, LivingEntity target) {
        if (source == target || nextBasicTicks(source) > 0 || !valid(target) || !canAffectHostile(source, target) || !equipped(source)
                || !plugin.engine().canBasicAttack(source, true)) return;
        Model.Profession definition = plugin.state().definition(source);
        Object sourceState = generation(source);
        long sourceRevision = revision;
        TargetLease targetState = targetLease(target);
        boolean ranged = plugin.state().ranged(source);
        double reach = ranged ? plugin.state().attackRange(source) : plugin.state().meleeReach(source);
        var direction = forcedDirection(source, target, reach);
        if (direction == null || ranged && !canShoot(source)
                || !sameSource(source, sourceState, definition, sourceRevision) || !sameTarget(targetState)) return;
        if (issuedAttacks.containsKey(source.getUniqueId()) || nativeAttacks.size() >= 8
                || nativeAttacks.stream().anyMatch(attack -> attack.source == source)
                || !forcedAttacks.add(source.getUniqueId())) return;
        boolean empowered = plugin.engine().weaponEmpowered(source);
        MeleeAttack nativeAttack = null;
        try {
            if (!sameSource(source, sourceState, definition, sourceRevision) || !sameTarget(targetState)
                    || !takeAttack(source) || !sameSource(source, sourceState, definition, sourceRevision)
                    || !sameTarget(targetState) || !canAffectHostile(source, target)) return;
            direction = forcedDirection(source, target, reach);
            if (direction == null) return;
            if (ranged) {
                Projectile projectile = shootBasic(source, definition, sourceState, sourceRevision, empowered, reach, direction);
                if (projectile == null) return;
                if (!sameTarget(targetState) || !canAffectHostile(source, target)) {
                    var shot = straightShots.get(projectile);
                    if (shot != null) discardShot(projectile, shot);
                }
                return;
            }
            issuedAttacks.put(source.getUniqueId(), target);
            nativeAttack = new MeleeAttack(source, target, definition, sourceState, sourceRevision, targetState);
            nativeAttacks.push(nativeAttack);
            leaseFrames(source, target);
            source.attack(target);
        }
        finally {
            if (nativeAttack != null) captureNative(nativeAttack.event);
            if (nativeAttack != null) nativeAttacks.removeFirstOccurrence(nativeAttack);
            issuedAttacks.remove(source.getUniqueId(), target);
            forcedAttacks.remove(source.getUniqueId());
        }
    }

    private org.bukkit.util.Vector forcedDirection(Player source, LivingEntity target, double reach) {
        if (reach <= 0 || !inMeleeOrShotReach(source, target, reach)) return null;
        var eye = source.getEyeLocation();
        var direction = target.getBoundingBox().getCenter().subtract(eye.toVector());
        if (direction.lengthSquared() <= 1e-12) return null;
        direction.normalize();
        var trace = source.getWorld().rayTrace(eye, direction, reach, FluidCollisionMode.NEVER, true, 0.05,
                entity -> entity == target);
        return trace != null && trace.getHitEntity() == target ? direction : null;
    }

    private boolean inMeleeOrShotReach(Player source, LivingEntity target, double reach) {
        var eye = source.getEyeLocation();
        return inReach(target, eye.getX(), eye.getY(), eye.getZ(), reach);
    }

    private boolean sameTarget(TargetLease targetState) {
        LivingEntity target = targetState.target;
        return targetState.scope.valid() && valid(target) && (!(target instanceof Player player)
                || targetState.generation == generations.get(player.getUniqueId())
                    && targetState.definition == plugin.state().definition(player));
    }

    private TargetLease targetLease(LivingEntity target) {
        ScopeLease scope = plugin.combatActor(target).classScope().lease();
        return target instanceof Player player
                ? new TargetLease(target, generation(player), plugin.state().definition(player), scope)
                : new TargetLease(target, null, null, scope);
    }

    private void leaseFrames(Player source, LivingEntity target) {
        int before = target.getNoDamageTicks();
        if (before <= target.getMaximumNoDamageTicks() / 2) return;
        FrameLease lease = new FrameLease(source, target, before, targetLease(target));
        frames.put(target.getUniqueId(), lease);
        target.setNoDamageTicks(0);
        // The server can reject an attack before firing any damage event (e.g. protected target).
        plugin.loop().nextTick(() -> {
                            if (frames.remove(target.getUniqueId(), lease)
                                    && sameTarget(lease.targetState)
                                    && target.getNoDamageTicks() == 0)
                                target.setNoDamageTicks(Math.max(0, before - 1));
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        StraightShot basicShot = null;
        Projectile basicProjectile = null;
        if (event instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof Projectile projectile
                && projectile.getPersistentDataContainer().has(shotClass, PersistentDataType.STRING)) {
            basicProjectile = projectile;
            basicShot = straightShots.get(projectile);
            if (basicShot == null || !currentShot(projectile, basicShot)
                    || projectile instanceof Snowball && !resolvingShots.contains(projectile)) {
                event.setCancelled(true);
                return;
            }
        }
        if (!(event.getEntity() instanceof LivingEntity target)
                || !valid(target)
                || event.getDamage() <= 0) return;
        if (basicShot != null && (!currentTarget(basicShot, target) || !canAffectHostile(basicShot.source, target))) {
            event.setCancelled(true);
            return;
        }
        if (event instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof Projectile projectile
                && basicShot != null && (basicShot.pending ? !basicShot.hitWithinReach : beyondShotReach(projectile, target))) {
            event.setCancelled(true);
            return;
        }
        LivingEntity cause = source(event);
        Player attacker = cause instanceof Player p ? p : null;
        Cast cast = casts.peek();
        if (cast != null
                && !cast.claimed
                && cast.source.equals(attacker)
                && cast.target.equals(target)) {
            if (cast.revision != revision || !cast.sourceLease.valid() || !cast.targetLease.valid()) {
                event.setCancelled(true);
                return;
            }
            cast.claimed = true;
        }
        else cast = null;
        MeleeAttack nativeAttack = nativeAttacks.peek();
        if (cast == null && nativeAttack != null && nativeAttack.source == attacker
                && nativeAttack.target == target && event.getCause() == DamageCause.ENTITY_ATTACK
                && !currentNativeAttack(nativeAttack)) {
            event.setCancelled(true);
            return;
        }
        boolean classSource = attacker != null && equipped(attacker);
        boolean classTarget = target instanceof Player player && equipped(player);
        boolean lostNativeAttack = cast == null && nativeAttack != null && nativeAttack.source == attacker
                && nativeAttack.target == target && event.getCause() == DamageCause.ENTITY_ATTACK
                && !currentNativeAttack(nativeAttack);
        if (lostNativeAttack || basicShot != null && (!currentShot(basicProjectile, basicShot)
                || !currentTarget(basicShot, target))) {
            event.setCancelled(true);
            return;
        }
        boolean hasShield = shields.containsKey(target.getUniqueId());
        String kind = cast == null ? basicShot == null ? kind(event.getCause()) : basicShot.damageType : cast.kind;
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
        if (pendingDamage.size() >= 4096) { event.setCancelled(true); return; }
        if (cast == null && classSource && event.getCause() == DamageCause.ENTITY_SWEEP_ATTACK) {
            event.setCancelled(true);
            return;
        }
        boolean basic =
                cast == null
                        && classSource
                        && (direct instanceof Player
                                        && event.getCause() == DamageCause.ENTITY_ATTACK
                                || direct instanceof Projectile projectile
                                        && isClassProjectile(attacker, projectile));
        double raw = event.getDamage();
        if (basic) {
            // Keep changes already made by other listeners, while stripping vanilla weapon and
            // jumping crit damage.
            double original = event.getOriginalDamage(DamageModifier.BASE);
            double priorFactor = original > 0 ? raw / original : 1;
            raw =
                    Math.max(0, plugin.state().stat(attacker, "attack_damage"))
                            * priorFactor;
        }
        if (cause != null) raw *= plugin.engine().outgoingStatusMultiplier(cause);
        raw *= plugin.engine().incomingStatusMultiplier(target, kind, periodic(event, cast));
        boolean modeled = classSource && basic || cast != null || classTarget || statusTarget;
        double nativePenetration = 0;
        if (classTarget && cast == null && (direct instanceof AbstractArrow || basicShot != null)
                && kind.equals("physical")) {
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
            nativePenetration = Math.max(0, penetration - Math.max(0, resistance));
        }
        CombatActor sourceActor = cause == null ? null : plugin.combatActor(cause);
        CombatActor targetActor = plugin.combatActor(target);
        dev.mobarena.combat.api.damage.DamageType domainType = switch (kind) {
            case "magic" -> dev.mobarena.combat.api.damage.DamageType.MAGIC;
            case "true" -> dev.mobarena.combat.api.damage.DamageType.TRUE;
            case "physical" -> dev.mobarena.combat.api.damage.DamageType.PHYSICAL;
            default -> dev.mobarena.combat.api.damage.DamageType.ENVIRONMENT;
        };
        ScopeLease sourceLease = sourceActor == null ? null : cast != null ? cast.sourceLease
                : basicShot != null ? basicShot.sourceLease : sourceActor.classScope().lease();
        ScopeLease targetScope = targetActor.classScope().lease();
        String sourceId = attacker != null ? plugin.state().profession(attacker)
                : cause == null ? "environment" : "mob/" + cause.getType().name().toLowerCase(java.util.Locale.ROOT);
        PreparedDamage prepared = plugin.damagePipeline().prepare(new DamageRequest(sourceActor, targetActor,
                Math.clamp(raw, 0d, 1_000_000d), domainType,
                new SourceKey((sourceId.isEmpty() ? "native" : sourceId) + "/" + (basic ? "basic" : cast == null ? "native" : "skill")),
                plugin.loop().now(), 0, basic, ThreadLocalRandom.current().nextDouble(), true, false,
                sourceLease));
        if (!prepared.valid()) { event.setCancelled(true); return; }
        raw = prepared.previewDamage();
        if (raw != event.getDamage()) event.setDamage(Math.clamp(raw, 0d, 1_000_000d));
        boolean bypassArmor =
                kind.equals("true")
                        || basic && kind.equals("magic")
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
        capHealthFloor(event, target, Math.max(prepared.minimumHealth(), cast != null && cast.nonlethal ? 1 : 0));
        Object basicSourceState = null;
        TargetLease basicTargetState = null;
        if (basic) {
            basicSourceState = basicShot != null ? basicShot.generation
                    : nativeAttack != null && nativeAttack.source == attacker && nativeAttack.target == target
                        ? nativeAttack.generation : generation(attacker);
            basicTargetState = basicShot != null && basicShot.target == target
                    ? new TargetLease(target, basicShot.targetGeneration, basicShot.targetDefinition, basicShot.targetLease)
                    : nativeAttack != null && nativeAttack.source == attacker && nativeAttack.target == target
                        ? nativeAttack.targetState : targetLease(target);
        }
        resolutions.put(event, new Resolution(attacker, target, basic, cast, shielded,
                basicSourceState, basicTargetState, prepared, sourceLease, targetScope));
        if (cast != null) cast.event = event;
        if (basicShot != null) basicShot.event = event;
        if (nativeAttack != null && nativeAttack.source == attacker && nativeAttack.target == target)
            nativeAttack.event = event;
        if (basic && (basicShot != null || nativeAttack != null
                && nativeAttack.source == attacker && nativeAttack.target == target)) {
            Model.Profession original = basicShot != null ? basicShot.definition : nativeAttack.definition;
            long originalRevision = basicShot != null ? basicShot.revision : nativeAttack.revision;
            // Keep the marker through source/target clear and catalog reset. Dropping it then
            // would make a superseded basic kill fall through to the ordinary current-hero rule.
            basicDeaths.put(target, new DeathCredit(event, attacker, basicSourceState,
                    original, originalRevision, Bukkit.getCurrentTick() + 2L));
        }
    }

    private static boolean periodic(EntityDamageEvent event, Cast cast) {
        return cast != null ? cast.periodic : event.getCause() == DamageCause.POISON
                || event.getCause() == DamageCause.WITHER || event.getCause() == DamageCause.FIRE_TICK;
    }

    private static void capHealthFloor(EntityDamageEvent event, LivingEntity target, double floor) {
        if (floor <= 0) return;
        double ceiling = Math.max(0, target.getHealth() - floor);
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
        if (result != null && !result.prepared.valid()) event.setCancelled(true);
        // A later ordinary listener may re-equip either player after our damage calculation.
        if (result != null && result.basic && (!unchanged(result.source, result.basicSourceState)
                || !sameTarget(result.basicTargetState))) event.setCancelled(true);
        FrameLease lease = frames.get(event.getEntity().getUniqueId());
        if (lease != null && lease.source.equals(source(event))) {
            frames.remove(lease.target.getUniqueId());
            if (event.isCancelled() && sameTarget(lease.targetState))
                lease.target.setNoDamageTicks(lease.ticks);
        }
        if (event.isCancelled() || result == null) return;
        List<ShieldUse> taken = consumeShield(result.target, result.shield);
        double shieldTaken = taken.stream().mapToDouble(ShieldUse::amount).sum();
        if (shieldTaken < result.shield)
            event.setDamage(DamageModifier.BASE, event.getDamage() + result.shield - shieldTaken);
        capHealthFloor(event, result.target, Math.max(result.prepared.minimumHealth(),
                result.cast != null && result.cast.nonlethal ? 1 : 0));
        double damage = Math.max(0, event.getFinalDamage());
        double absorption =
                event.isApplicable(DamageModifier.ABSORPTION)
                        ? Math.max(0, -event.getDamage(DamageModifier.ABSORPTION))
                        : 0;
        boolean landed = damage > 0 || shieldTaken > 0 || absorption > 0;
        if (result.cast != null) {
            result.cast.event = event;
            result.cast.landed = shieldTaken > 0;
        }
        if (!landed) return;
        Player source = result.source;
        Player victim = result.target instanceof Player p && equipped(p) ? p : null;
        boolean offensive = source != null && (result.basic || result.cast != null);
        Object sourceState = offensive ? result.basic ? result.basicSourceState : generation(source) : null;
        Object targetState = victim == null ? null : result.basic
                ? result.basicTargetState.generation : generation(victim);
        double leech =
                offensive
                        ? plugin.state().stat(source, result.basic ? "life_steal" : "spell_vamp")
                        : 0;
        boolean muteTriggers = dispatching || result.cast != null && result.cast.reaction;
        LivingEntity instigator = source(event);
        ScopeLease instigatorLease = instigator == null ? null : plugin.combatActor(instigator).classScope().lease();
        var pending = new PendingDamage(event, result, taken, absorption, leech, offensive, muteTriggers,
                sourceState, targetState, instigator, instigatorLease, revision);
        pendingDamage.put(event, pending);
        pendingOrder.addLast(pending);
        pendingTargets.computeIfAbsent(result.target, ignored -> new ArrayDeque<>()).addLast(pending);
    }

    boolean hasPendingObservation(LivingEntity target) { return pendingTargets.containsKey(target); }

    private void capturePending(LivingEntity target) {
        var entries = pendingTargets.get(target);
        if (entries == null) return;
        for (PendingDamage pending : List.copyOf(entries)) {
            if (pending.observation != null || target.getLastDamageCause() != pending.event) continue;
            if (pending.result.cast != null && casts.contains(pending.result.cast)) continue;
            if (nativeAttacks.stream().anyMatch(attack -> attack.event == pending.event)) continue;
            if (resolvingShots.stream().anyMatch(shot -> {
                StraightShot flight = straightShots.get(shot);
                return flight != null && flight.event == pending.event;
            })) continue;
            // Paper assigns lastDamageCause before equipment/exhaustion callbacks and HP loss.
            // Never freeze an unlanded zero-delta snapshot inside those callbacks.
            if (target.getHealth() >= pending.healthBefore
                    && target.getAbsorptionAmount() >= pending.absorptionBefore
                    && !(pending.event.getFinalDamage() <= 0 && pending.consumedShield > 0)) continue;
            captureNative(pending.event);
        }
    }

    private void captureNative(EntityDamageEvent event) {
        PendingDamage pending = pendingDamage.get(event);
        if (pending == null || pending.observation != null || event.isCancelled()) return;
        LivingEntity target = pending.result.target;
        if (target.getHealth() <= 0 && nativeDeathCauses.get(target) != event) {
            pending.result.prepared.cancel("native-death-not-owned-by-hit");
            return;
        }
        pending.observation = NativeDamageObservation.capture(pending.healthBefore, pending.absorptionBefore,
                Math.max(0, target.getHealth()), Math.max(0, target.getAbsorptionAmount()),
                Math.max(0, event.getFinalDamage()), pending.expectedAbsorption, pending.consumedShield);
    }

    private void settleNativeDamage() {
        for (int count = pendingOrder.size(); count > 0; count--) {
            PendingDamage pending = pendingOrder.removeFirst();
            try { settle(pending); }
            finally {
                pendingDamage.remove(pending.event);
                if (!pending.awaitingCallbacks) releasePending(pending);
            }
        }
    }

    private void settle(PendingDamage pending) {
        Resolution result = pending.result;
        EntityDamageEvent event = pending.event;
        if (pending.revision != revision) return;
        if (event.isCancelled()) {
            if (result.targetLease.valid()) refundShield(result.target, pending.shields);
            result.prepared.cancel("native-cancelled");
            return;
        }
        if (!result.prepared.valid()) return;
        captureNative(event);
        NativeDamageObservation reading = pending.observation;
        if (reading == null) return;
        DamageResult observed = plugin.damagePipeline().commit(result.prepared,
                DamageCommit.nativeObserved(plugin.loop().now(), reading.healthDamage(),
                        reading.absorbedDamage(), reading.remainingHealth()));
        if (!observed.landed()) return;
        plugin.combatFeedback(result.source, result.target, pending.position, observed);
        pending.awaitingCallbacks = true;
        acceptedCallbacks.addLast(new AcceptedDamage(pending, observed));
    }

    private void releasePending(PendingDamage pending) {
        var entries = pendingTargets.get(pending.result.target);
        if (entries != null && entries.remove(pending) && entries.isEmpty())
            pendingTargets.remove(pending.result.target);
        if (!pendingTargets.containsKey(pending.result.target)) nativeDeathCauses.remove(pending.result.target);
    }

    private void dispatchNativeCallbacks() {
        for (int count = acceptedCallbacks.size(); count > 0; count--) {
            AcceptedDamage accepted = acceptedCallbacks.removeFirst();
            try { dispatchAccepted(accepted.pending, accepted.result); }
            finally { releasePending(accepted.pending); }
        }
    }

    private boolean sourceCurrent(PendingDamage pending) {
        Resolution result = pending.result;
        return pending.offensive && result.sourceLease != null && result.sourceLease.valid()
                && unchanged(result.source, pending.sourceState) && result.sourceLease.valid();
    }

    private boolean targetCurrent(PendingDamage pending) {
        Resolution result = pending.result;
        return targetLifetimeCurrent(pending, false) && valid(result.target)
                && (!(result.target instanceof Player player)
                || pending.targetState == null || unchanged(player, pending.targetState)) && result.targetLease.valid();
    }

    private boolean targetLifetimeCurrent(PendingDamage pending, boolean confirmedKill) {
        Resolution result = pending.result;
        return result.targetLease.valid() && (!(result.target instanceof Player player)
                || pending.targetState == null || pending.targetState == generations.get(player.getUniqueId())
                || confirmedKill && player.isDead());
    }

    private void dispatchAccepted(PendingDamage pending, DamageResult observed) {
        Resolution result = pending.result;
        if (pending.revision != revision || !observed.landed()) return;
        if (!periodic(pending.event, result.cast) && targetCurrent(pending))
            plugin.engine().statusDirectDamage(result.target);
        if (sourceCurrent(pending) && result.targetLease.valid() && pending.leech > 0
                && !result.source.equals(result.target) && observed.healthDamage() > 0) {
            double recovery = observed.healthDamage() * pending.leech;
            healBasicLeech(result.source, recovery, pending.sourceState, result.sourceLease);
        }
        if (pending.muteTriggers || dispatching) return;
        dispatching = true;
        try {
            if (sourceCurrent(pending) && targetLifetimeCurrent(pending, observed.killed())
                    && result.source.getWorld().equals(result.target.getWorld()))
                plugin.engine().onHit(result.source, result.target, result.basic);
            if (result.target instanceof Player victim && targetCurrent(pending) && equipped(victim)) {
                LivingEntity nearby = pending.instigator != null && pending.instigatorLease != null
                        && pending.instigatorLease.valid() && pending.instigator.isValid() && !pending.instigator.isDead()
                        && pending.instigator.getWorld().equals(victim.getWorld()) ? pending.instigator : null;
                plugin.engine().onHurt(victim, nearby, observed.remainingHealth());
            }
        } finally { dispatching = false; }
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
        DeathCredit credit = basicDeaths.remove(target);
        Player killer = target.getKiller();
        if (killer == null
                || killer.equals(target)
                || !equipped(killer)
                || target instanceof ArmorStand) return;
        boolean ownBasic = credit != null && credit.source == killer
                && credit.event == target.getLastDamageCause() && !credit.event.isCancelled()
                && credit.expiry > Bukkit.getCurrentTick();
        if (ownBasic && !sameSource(killer, credit.generation, credit.definition, credit.revision)) return;
        plugin.state().addXp(killer, plugin.state().definition(killer).progression().killXp());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void recordNativeDeath(EntityDeathEvent event) {
        LivingEntity target = event.getEntity();
        EntityDamageEvent cause = target.getLastDamageCause();
        var entries = pendingTargets.get(target);
        if (entries == null || cause == null || !event.getDamageSource().equals(cause.getDamageSource())) return;
        PendingDamage candidate = null;
        for (PendingDamage pending : entries) {
            if (pending.observation != null || pending.event.isCancelled()) continue;
            if (candidate != null) return; // Nested native hits without a post-damage event are ambiguous.
            candidate = pending;
        }
        if (candidate != null && candidate.event == cause) nativeDeathCauses.put(target, cause);
    }

    public void clear(Player player) {
        invalidateClass(player);
        shields.remove(player.getUniqueId());
        nextAttack.remove(player.getUniqueId());
    }

    void invalidateClass(Player player) {
        generations.remove(player.getUniqueId());
        forcedAttacks.remove(player.getUniqueId());
        issuedAttacks.remove(player.getUniqueId());
        for (var row : List.copyOf(straightShots.entrySet()))
            if (row.getValue().source == player) discardShot(row.getKey(), row.getValue());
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
        cleanup.close();
        flightTick.close();
        observationTick.close();
        callbackTick.close();
        HandlerList.unregisterAll(this);
        reset();
        resolutions.clear();
        basicDeaths.clear();
    }

    /**
     * Discard old definition-dependent state without unregistering listeners or stopping timers.
     */
    public void reset() {
        revision++;
        for (Projectile projectile : List.copyOf(straightShots.keySet())) projectile.remove();
        straightShots.clear();
        activeShotCounts.clear();
        resolvingShots.clear();
        for (FrameLease lease : frames.values()) {
            if (sameTarget(lease.targetState) && lease.target.getNoDamageTicks() == 0)
                lease.target.setNoDamageTicks(lease.ticks);
        }
        shields.clear();
        frames.clear();
        nextAttack.clear();
        forcedAttacks.clear();
        issuedAttacks.clear();
        generations.clear();
        pendingDamage.clear();
        pendingOrder.clear();
        pendingTargets.clear();
        nativeDeathCauses.clear();
        acceptedCallbacks.clear();
        // Keep in-flight basics until MONITOR can reject their superseded generations.
        resolutions.entrySet().removeIf(entry -> !entry.getValue().basic);
    }
}
