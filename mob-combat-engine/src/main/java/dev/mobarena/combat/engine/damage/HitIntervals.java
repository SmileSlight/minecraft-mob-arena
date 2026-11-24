package dev.mobarena.combat.engine.damage;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.damage.DamageRequest;
import dev.mobarena.combat.api.stat.SourceKey;
import java.util.HashMap;
import java.util.Objects;

public final class HitIntervals {
    private record Key(ActorId owner, ActorId target, SourceKey source) {}
    private final MainThreadGuard guard;
    private final HashMap<Key, Long> deadlines = new HashMap<>();

    public HitIntervals(MainThreadGuard guard) { this.guard = Objects.requireNonNull(guard, "guard"); }

    public boolean ready(DamageRequest request, long tick) {
        guard.check();
        return deadlines.getOrDefault(key(request), 0L) <= tick;
    }

    public void record(DamageRequest request, long tick) {
        guard.check();
        if (request.hitInterval() > 0) deadlines.put(key(request), Math.addExact(tick, request.hitInterval()));
    }

    public void prune(long tick) { guard.check(); deadlines.values().removeIf(due -> due <= tick); }

    public void removeActor(ActorId actor) {
        guard.check();
        deadlines.keySet().removeIf(key -> actor.equals(key.owner) || actor.equals(key.target));
    }

    private static Key key(DamageRequest request) {
        return new Key(request.attacker() == null ? null : request.attacker().id(), request.target().id(), request.source());
    }
}
