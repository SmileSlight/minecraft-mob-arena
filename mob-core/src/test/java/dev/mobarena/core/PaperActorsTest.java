package dev.mobarena.core;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.actor.ActorKind;
import dev.mobarena.combat.api.actor.HealthBackend;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.api.stat.StatModifier;
import dev.mobarena.combat.api.stat.Stats;
import dev.mobarena.combat.engine.scope.DefaultLifecycleScope;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

final class PaperActorsTest {
    @Test void actorLookupIsLazyAndPublicReadsSeeRulesWithoutPriorCombatStateReads() {
        var access = new FakeAccess(); var nativePlayer = access.player();
        access.definitions.put(nativePlayer.id, profession(Map.of("attack_damage", 90d), Map.of("attack_damage", 10d)));
        access.bonuses.put("attack_damage", 5d);
        try (var actors = new PaperActors(access)) {
            var actor = actors.get(nativePlayer.player());
            assertTrue(access.reads.isEmpty());
            assertEquals(105, actor.stats().value(Stats.ATTACK_DAMAGE));
            assertEquals(105, actor.stats().base(Stats.ATTACK_DAMAGE));
            assertEquals(2, access.reads.get("attack_damage"));
            assertFalse(access.reads.containsKey("health"));
            access.bonuses.put("attack_damage", 15d);
            assertEquals(115, actor.stats().value(Stats.ATTACK_DAMAGE));
        }
    }

    @Test void snapshotIncludesDefaultDefinitionGrowthQueriedAndModifierOnlyKeys() {
        var access = new FakeAccess(); var nativePlayer = access.player();
        access.definitions.put(nativePlayer.id, profession(Map.of("attack_damage", 90d, "crystal_power", 7d),
                Map.of("ability_power", 3d, "wing_lift", 4d)));
        access.bonuses.put("map:focus", 9d);
        var focus = new StatKey("map:focus"); var foreign = new StatKey("plugin:ward");
        try (var actors = new PaperActors(access)) {
            var actor = actors.get(nativePlayer.player()); var stats = actor.stats();
            assertEquals(9, stats.value(focus));
            stats.put(new StatModifier(new SourceKey("equipment/ward"), foreign, StatModifier.Operation.FLAT, 11));
            var snapshot = stats.snapshot();
            for (String key : access.defaults.keySet()) assertTrue(snapshot.containsKey(new StatKey(key)), key);
            assertEquals(3, snapshot.get(Stats.ABILITY_POWER));
            assertEquals(7, snapshot.get(new StatKey("crystal_power")));
            assertEquals(4, snapshot.get(new StatKey("wing_lift")));
            assertEquals(9, snapshot.get(focus)); assertEquals(11, snapshot.get(foreign));
            assertEquals(0, stats.bases().get(foreign));
            assertThrows(UnsupportedOperationException.class, () -> snapshot.put(focus, 100d));
            access.definitions.put(nativePlayer.id, profession(Map.of("attack_damage", 50d), Map.of()));
            assertEquals(0, stats.snapshot().get(new StatKey("crystal_power")));
            assertEquals(0, stats.snapshot().get(new StatKey("wing_lift")));
        }
    }

    @Test void sourcedModifiersAreNotFoldedIntoRuleBasesAndReplaceBySourceAndOperation() {
        var access = new FakeAccess(); var nativePlayer = access.player();
        access.definitions.put(nativePlayer.id, profession(Map.of("attack_damage", 100d), Map.of()));
        try (var actors = new PaperActors(access)) {
            var stats = actors.get(nativePlayer.player()).stats(); var item = new SourceKey("equipment/sword");
            stats.put(new StatModifier(item, Stats.ATTACK_DAMAGE, StatModifier.Operation.FLAT, 10));
            stats.put(new StatModifier(item, Stats.ATTACK_DAMAGE, StatModifier.Operation.FLAT, 20));
            stats.put(new StatModifier(item, Stats.ATTACK_DAMAGE, StatModifier.Operation.ADD_PERCENT, .25));
            stats.put(new StatModifier(item, Stats.ATTACK_DAMAGE, StatModifier.Operation.MULTIPLY, 2));
            assertEquals(300, stats.value(Stats.ATTACK_DAMAGE));
            assertEquals(300, stats.value(Stats.ATTACK_DAMAGE));
            assertEquals(100, stats.base(Stats.ATTACK_DAMAGE));
            assertEquals(300, actors.stat(nativePlayer.player(), "attack_damage", 100));
            assertEquals(3, stats.modifiers().size());
            assertThrows(UnsupportedOperationException.class, () -> stats.setBase(Stats.ATTACK_DAMAGE, 500));
            assertThrows(UnsupportedOperationException.class, () -> stats.setBases(Map.of(Stats.ATTACK_DAMAGE, 500d)));
            assertEquals(3, stats.removeSource(item)); assertEquals(100, stats.value(Stats.ATTACK_DAMAGE));
        }
    }

    @Test void sameDefinitionReselectAndExternallyClosedClassesGetUniqueIdsAndRevisions() {
        var access = new FakeAccess(); var nativePlayer = access.player();
        access.definitions.put(nativePlayer.id, profession(Map.of("attack_damage", 100d), Map.of()));
        try (var actors = new PaperActors(access)) {
            var actor = actors.get(nativePlayer.player()); var previous = actor.classScope();
            var lease = previous.lease(); long revision = actor.revision();
            actor.stats().put(new StatModifier(new SourceKey("class/stance"), Stats.ATTACK_DAMAGE, StatModifier.Operation.FLAT, 7));
            actor.stats().put(new StatModifier(new SourceKey("equipment/sword"), Stats.ATTACK_DAMAGE, StatModifier.Operation.FLAT, 3));
            actors.invalidateClass(nativePlayer.player());
            var current = actor.classScope();
            assertFalse(lease.valid()); assertNotEquals(previous.id(), current.id()); assertTrue(actor.revision() > revision);
            assertEquals(103, actor.stats().value(Stats.ATTACK_DAMAGE));
            long nextRevision = actor.revision(); String currentId = current.id();
            current.close(); var replacement = actor.classScope();
            assertNotEquals(currentId, replacement.id()); assertTrue(actor.revision() > nextRevision);
            assertEquals(103, actor.stats().value(Stats.ATTACK_DAMAGE));
        }
    }

    @Test void fatalScopesWaitForObservationAndRespawnWorldAndOfflineRemoveOldLives() {
        var access = new FakeAccess(); var nativePlayer = access.player(); var mob = access.mob();
        try (var actors = new PaperActors(access)) {
            var playerActor = actors.get(nativePlayer.player()); var mobActor = actors.get(mob.entity);
            assertEquals(ActorKind.PLAYER, playerActor.kind()); assertEquals(ActorKind.MOB, mobActor.kind());
            nativePlayer.dead = true; nativePlayer.valid = false; mob.dead = true; mob.valid = false;
            access.pending.add(mob.entity); actors.cleanupActors();
            assertFalse(playerActor.actorScope().closed()); assertFalse(mobActor.actorScope().closed());
            access.pending.remove(mob.entity); actors.cleanupActors();
            assertTrue(mobActor.actorScope().closed()); assertTrue(access.removed.contains(mobActor.id()));
            nativePlayer.dead = false; nativePlayer.valid = true;
            actors.respawn(new PlayerRespawnEvent(nativePlayer.player(), new Location(nativePlayer.world, 0, 64, 0), false));
            assertTrue(playerActor.actorScope().closed());
            var respawned = actors.get(nativePlayer.player());
            assertEquals(playerActor.id(), respawned.id()); assertNotEquals(playerActor.actorScope().id(), respawned.actorScope().id());
            actors.world(new PlayerChangedWorldEvent(nativePlayer.player(), nativePlayer.world));
            assertTrue(respawned.actorScope().closed());
            var moved = actors.get(nativePlayer.player()); nativePlayer.online = false; actors.cleanupActors();
            assertTrue(moved.actorScope().closed());
        }
    }

    @Test void healthBackendOnlyObservesNativeHealthAndCannotApplyItTwice() {
        var access = new FakeAccess(); var nativePlayer = access.player();
        nativePlayer.maximum = 500; nativePlayer.health = 480;
        try (var actors = new PaperActors(access)) {
            var actor = actors.get(nativePlayer.player()); var before = actor.health().snapshot();
            assertEquals(480, before.health()); assertEquals(500, before.maximum()); assertEquals(actor.revision(), before.revision());
            assertThrows(UnsupportedOperationException.class, () -> actor.health().commit(before, 470, 500));
            assertEquals(480, nativePlayer.health);
            actor.actorScope().close();
            HealthBackend.Snapshot closed = actor.health().snapshot(); assertEquals(480, closed.health());
        }
    }

    private static Model.Profession profession(Map<String, Double> stats, Map<String, Double> growth) {
        return new Model.Profession("Test", "", "", false, List.of(), stats, growth, null, null, Map.of(), "", null);
    }

    private static final class FakeAccess implements PaperActors.Access {
        private final MainThreadGuard guard = MainThreadGuard.ownerThread();
        private final LifecycleScope scope = new DefaultLifecycleScope("paper-actors-test", guard);
        private final Map<UUID, Model.Profession> definitions = new HashMap<>();
        private final Map<String, Double> defaults = Map.of("health", 20d, "attack_damage", 4d,
                "ability_power", 0d, "attack_speed", 2d, "ability_haste", 0d, "tenacity", 0d);
        private final Map<String, Double> bonuses = new HashMap<>();
        private final Map<String, Integer> reads = new HashMap<>();
        private final Map<UUID, NativeEntity> entities = new HashMap<>();
        private final Set<LivingEntity> pending = new HashSet<>();
        private final List<ActorId> removed = new ArrayList<>();
        private NativeEntity player() { return entity(Player.class); }
        private NativeEntity mob() { return entity(LivingEntity.class); }
        private NativeEntity entity(Class<? extends LivingEntity> type) {
            var nativeEntity = new NativeEntity(type); entities.put(nativeEntity.id, nativeEntity); return nativeEntity;
        }
        @Override public MainThreadGuard guard() { return guard; }
        @Override public LifecycleScope scope() { return scope; }
        @Override public Model.Profession definition(Player player) { return definitions.get(player.getUniqueId()); }
        @Override public double ruleStat(LivingEntity entity, String key) {
            reads.merge(key, 1, Integer::sum); var definition = definitions.get(entity.getUniqueId());
            return (definition == null ? 0 : definition.stats().getOrDefault(key, defaults.getOrDefault(key, 0d))
                    + definition.growth().getOrDefault(key, 0d)) + bonuses.getOrDefault(key, 0d);
        }
        @Override public Collection<String> defaultStatKeys() { return defaults.keySet(); }
        @Override public double maximumHealth(LivingEntity entity) { return entities.get(entity.getUniqueId()).maximum; }
        @Override public boolean hasPendingObservation(LivingEntity entity) { return pending.contains(entity); }
        @Override public void removeActor(ActorId id) { removed.add(id); }
    }

    private static final class NativeEntity {
        private final UUID id = UUID.randomUUID();
        private final World world = (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[]{World.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getName" -> "test-world";
                    case "getUID" -> id;
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> primitiveDefault(method.getReturnType());
                });
        private final LivingEntity entity;
        private boolean valid = true, dead, online = true;
        private double health = 100, maximum = 100;
        private NativeEntity(Class<? extends LivingEntity> type) {
            entity = (LivingEntity) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
                return switch (method.getName()) {
                    case "getUniqueId" -> id;
                    case "getName" -> "test-actor";
                    case "getWorld" -> world;
                    case "getLocation" -> new Location(world, 0, 64, 0);
                    case "isValid" -> valid;
                    case "isDead" -> dead;
                    case "isOnline" -> online;
                    case "getHealth" -> health;
                    case "setHealth" -> throw new AssertionError("Native backend must not write health");
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "test-actor/" + id;
                    default -> primitiveDefault(method.getReturnType());
                };
            });
        }
        private Player player() { return (Player) entity; }
    }

    private static Object primitiveDefault(Class<?> type) {
        if (!type.isPrimitive() || type == void.class) return null;
        if (type == boolean.class) return false;
        if (type == char.class) return '\0';
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0F;
        return 0D;
    }
}
