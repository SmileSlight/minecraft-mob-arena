package dev.mobarena.combat.api.actor;

import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.stat.StatBlock;

public interface CombatActor {
    ActorId id();
    ActorKind kind();
    StatBlock stats();
    HealthBackend health();
    LifecycleScope actorScope();
    LifecycleScope classScope();
    long revision();
}
