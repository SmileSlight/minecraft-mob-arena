package dev.mobarena.core;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.actor.ActorKind;
import dev.mobarena.combat.api.actor.CombatActor;
import dev.mobarena.combat.api.actor.HealthBackend;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.StatBlock;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.api.stat.StatModifier;
import dev.mobarena.combat.api.tick.TickPhase;
import dev.mobarena.combat.engine.stat.DirtyStatBlock;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Native HP and rule bases are read-only; callers add sourced stat modifiers through a lazy view. */
final class PaperActors implements Listener, AutoCloseable {
    private static final int MAX_ACTORS = 4096;
    interface Access {
        MainThreadGuard guard();
        LifecycleScope scope();
        Model.Profession definition(Player player);
        double ruleStat(LivingEntity entity, String key);
        Collection<String> defaultStatKeys();
        double maximumHealth(LivingEntity entity);
        boolean hasPendingObservation(LivingEntity entity);
        void removeActor(ActorId id);
    }

    private final Access access;
    private final MainThreadGuard guard;
    private final Map<UUID, Actor> actors = new HashMap<>();
    private final Map<String, StatKey> keys = new HashMap<>();
    private Registration cleanup = Registration.EMPTY;
    private long actorSequence;

    PaperActors(MobCorePlugin core) {
        this(new Access() {
            @Override public MainThreadGuard guard() { return core.loop().platform().guard(); }
            @Override public LifecycleScope scope() { return core.loop().scope(); }
            @Override public Model.Profession definition(Player player) {
                return core.state() == null ? null : core.state().definition(player);
            }
            @Override public double ruleStat(LivingEntity entity, String key) {
                if (entity instanceof Player player && definition(player) != null)
                    return core.state().ruleStat(player, key);
                return core.engine() == null ? 0 : core.engine().buffBonus(entity, key);
            }
            @Override public Collection<String> defaultStatKeys() { return CombatState.DEFAULTS.keySet(); }
            @Override public double maximumHealth(LivingEntity entity) {
                var attribute = entity.getAttribute(Attribute.MAX_HEALTH);
                return attribute == null ? 20 : Math.max(1, attribute.getValue());
            }
            @Override public boolean hasPendingObservation(LivingEntity entity) {
                return core.combat() != null && core.combat().hasPendingObservation(entity);
            }
            @Override public void removeActor(ActorId id) { core.damagePipeline().removeActor(id); }
        });
        core.getServer().getPluginManager().registerEvents(this, core);
        cleanup = core.loop().repeat(TickPhase.RESOURCE, "actor-cleanup", 100, this::cleanupActors);
    }

    PaperActors(Access access) {
        this.access = Objects.requireNonNull(access, "access");
        guard = Objects.requireNonNull(access.guard(), "guard");
    }

    void cleanupActors() {
        guard.check();
        for (Actor actor : List.copyOf(actors.values())) {
            boolean departed = actor.entity instanceof Player player ? !player.isOnline()
                    : !actor.entity.isValid() || actor.entity.isDead();
            // Online player deaths retain their life until respawn; fatal native observations
            // also need a non-player's scope until the adapter has acknowledged the outcome.
            if (departed && !access.hasPendingObservation(actor.entity)) remove(actor);
        }
    }

    CombatActor get(LivingEntity entity) {
        guard.check();
        Actor actor = actor(entity);
        actor.syncDefinition();
        return actor;
    }

    double stat(Player player, String key, double base) {
        guard.check();
        Actor actor = actor(player);
        actor.syncDefinition();
        return actor.stats.valueWithBase(typed(key), base);
    }

    private StatKey typed(String key) { return keys.computeIfAbsent(key, StatKey::new); }

    private Actor actor(LivingEntity entity) {
        Actor previous = actors.get(entity.getUniqueId());
        if (previous != null && previous.entity == entity && !previous.scope.closed()) return previous;
        if (previous != null) remove(previous);
        if (actors.size() >= MAX_ACTORS) throw new IllegalStateException("Combat actor capacity exceeded");
        Actor created = new Actor(entity);
        actors.put(entity.getUniqueId(), created);
        return created;
    }

    void invalidateClass(Player player) {
        guard.check();
        Actor actor = actors.get(player.getUniqueId());
        if (actor != null) actor.invalidateClass();
    }

    private void remove(Actor actor) {
        actors.remove(actor.entity.getUniqueId(), actor);
        actor.scope.close();
        access.removeActor(actor.id);
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        guard.check();
        Actor actor = actors.get(event.getPlayer().getUniqueId());
        if (actor != null) remove(actor);
    }

    @EventHandler public void world(PlayerChangedWorldEvent event) {
        guard.check();
        Actor actor = actors.get(event.getPlayer().getUniqueId());
        if (actor != null) remove(actor);
    }

    @EventHandler public void respawn(PlayerRespawnEvent event) {
        guard.check();
        Actor actor = actors.get(event.getPlayer().getUniqueId());
        if (actor != null) remove(actor);
    }

    @EventHandler public void unload(EntitiesUnloadEvent event) {
        guard.check();
        for (var entity : event.getEntities()) {
            Actor actor = actors.get(entity.getUniqueId());
            if (actor != null) remove(actor);
        }
    }

    @Override public void close() {
        guard.check();
        cleanup.close();
        HandlerList.unregisterAll(this);
        for (Actor actor : List.copyOf(actors.values())) remove(actor);
        keys.clear();
    }

    private final class Actor implements CombatActor {
        private final LivingEntity entity;
        private final ActorId id;
        private final LifecycleScope scope;
        private final RuleStats stats;
        private LifecycleScope classScope;
        private Model.Profession definition;
        private long revision;
        private final HealthBackend health = new HealthBackend() {
            @Override public Snapshot snapshot() {
                guard.check();
                if (!scope.closed()) syncDefinition();
                double maximum = access.maximumHealth(entity);
                return new Snapshot(Math.clamp(entity.getHealth(), 0, maximum), maximum, revision);
            }

            @Override public boolean commit(Snapshot expected, double health, double maximum) {
                guard.check();
                throw new UnsupportedOperationException("Use NATIVE_OBSERVED for Paper-owned health");
            }
        };

        Actor(LivingEntity entity) {
            this.entity = entity;
            id = new ActorId(entity.getUniqueId());
            scope = access.scope().child("actor/" + id.value() + "/" + ++actorSequence);
            stats = new RuleStats();
            scope.onClose(() -> actors.remove(entity.getUniqueId(), this));
        }

        private void syncDefinition() {
            guard.check();
            if (scope.closed()) throw new IllegalStateException("Combat actor life is closed");
            Model.Profession current = entity instanceof Player player ? access.definition(player) : null;
            if (classScope != null && !classScope.closed() && definition == current) return;
            if (classScope != null) invalidateClass();
            definition = current;
            classScope = scope.child("class/" + ++revision);
        }

        private void invalidateClass() {
            LifecycleScope previous = classScope;
            classScope = null;
            definition = null;
            revision++;
            stats.delegate.clearSourcePrefix(new SourceKey("class"));
            if (previous != null) previous.close();
        }

        private final class RuleStats implements StatBlock {
            private final DirtyStatBlock delegate = new DirtyStatBlock(guard);
            private final Set<StatKey> queried = new LinkedHashSet<>();

            private void refresh(StatKey key) {
                syncDefinition();
                queried.add(Objects.requireNonNull(key, "key"));
                delegate.setBase(key, access.ruleStat(entity, key.value()));
            }

            private double valueWithBase(StatKey key, double base) {
                queried.add(key);
                delegate.setBase(key, base);
                return delegate.value(key);
            }

            private void refreshAll() {
                syncDefinition();
                var snapshotKeys = new LinkedHashSet<>(queried);
                for (String key : access.defaultStatKeys()) snapshotKeys.add(typed(key));
                if (definition != null) {
                    for (String key : definition.stats().keySet()) snapshotKeys.add(typed(key));
                    for (String key : definition.growth().keySet()) snapshotKeys.add(typed(key));
                }
                queried.addAll(snapshotKeys);
                for (StatKey key : snapshotKeys) delegate.setBase(key, access.ruleStat(entity, key.value()));
            }

            @Override public double value(StatKey key) { refresh(key); return delegate.value(key); }
            @Override public double base(StatKey key) { refresh(key); return delegate.base(key); }
            @Override public void setBase(StatKey key, double value) {
                guard.check();
                throw new UnsupportedOperationException("Paper rule bases are read-only; use sourced modifiers");
            }
            @Override public void setBases(Map<StatKey, Double> bases) {
                guard.check();
                throw new UnsupportedOperationException("Paper rule bases are read-only; use sourced modifiers");
            }
            @Override public void put(StatModifier modifier) {
                syncDefinition();
                queried.add(Objects.requireNonNull(modifier, "modifier").stat());
                delegate.put(modifier);
            }
            @Override public int removeSource(SourceKey source) { return delegate.removeSource(source); }
            @Override public int clearSourcePrefix(SourceKey prefix) { return delegate.clearSourcePrefix(prefix); }
            @Override public Map<StatKey, Double> bases() { refreshAll(); return delegate.bases(); }
            @Override public List<StatModifier> modifiers() { return delegate.modifiers(); }
            @Override public Map<StatKey, Double> snapshot() { refreshAll(); return delegate.snapshot(); }
        }

        @Override public ActorId id() { return id; }
        @Override public ActorKind kind() { return entity instanceof Player ? ActorKind.PLAYER : ActorKind.MOB; }
        @Override public StatBlock stats() { guard.check(); return stats; }
        @Override public HealthBackend health() { return health; }
        @Override public LifecycleScope actorScope() { return scope; }
        @Override public LifecycleScope classScope() { syncDefinition(); return classScope; }
        @Override public long revision() { guard.check(); return revision; }
    }
}
