package dev.mobarena.combat.engine.actor;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.actor.ActorKind;
import dev.mobarena.combat.api.actor.CombatActor;
import dev.mobarena.combat.api.actor.HealthBackend;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.stat.StatBlock;
import java.util.Objects;

public final class MutableCombatActor implements CombatActor {
    private final MainThreadGuard guard;
    private final ActorId id;
    private final ActorKind kind;
    private final StatBlock stats;
    private final HealthBackend health;
    private final LifecycleScope actorScope;
    private LifecycleScope classScope;
    private long revision;

    public MutableCombatActor(MainThreadGuard guard, ActorId id, ActorKind kind, StatBlock stats,
                              HealthBackend health, LifecycleScope actorScope) {
        this.guard = Objects.requireNonNull(guard, "guard");
        this.id = Objects.requireNonNull(id, "id");
        this.kind = Objects.requireNonNull(kind, "kind");
        this.stats = Objects.requireNonNull(stats, "stats");
        this.health = Objects.requireNonNull(health, "health");
        this.actorScope = Objects.requireNonNull(actorScope, "actorScope");
        this.classScope = actorScope.child("class:initial");
    }

    @Override public ActorId id() { return id; }
    @Override public ActorKind kind() { return kind; }
    @Override public StatBlock stats() { return stats; }
    @Override public HealthBackend health() { return health; }
    @Override public LifecycleScope actorScope() { return actorScope; }
    @Override public LifecycleScope classScope() { return classScope; }
    @Override public long revision() { return revision; }

    public void replaceClassScope(LifecycleScope next) {
        guard.check();
        if (actorScope.closed() || next.closed()) throw new IllegalStateException("Actor or new class scope is closed");
        if (next == classScope) return;
        classScope = Objects.requireNonNull(next, "next");
        revision = Math.incrementExact(revision);
    }
}
