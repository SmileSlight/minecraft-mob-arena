package dev.mobarena.combat.engine;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.actor.ActorKind;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.stat.Stats;
import dev.mobarena.combat.engine.actor.MutableCombatActor;
import dev.mobarena.combat.engine.actor.OwnedHealthBackend;
import dev.mobarena.combat.engine.scope.DefaultLifecycleScope;
import dev.mobarena.combat.engine.stat.DirtyStatBlock;
import java.util.UUID;

public final class Fixtures {
    private Fixtures() {}

    public static MutableCombatActor actor(MainThreadGuard guard, LifecycleScope match, ActorKind kind) {
        var stats = new DirtyStatBlock(guard);
        stats.setBase(Stats.HEALTH, 100);
        stats.setBase(Stats.CRIT_MULTIPLIER, 1.5);
        var id = new ActorId(UUID.randomUUID());
        return new MutableCombatActor(guard, id, kind, stats, new OwnedHealthBackend(guard, 100, 100), match.child(id.value().toString()));
    }

    public static LifecycleScope scope(MainThreadGuard guard) { return new DefaultLifecycleScope("match", guard); }
}
