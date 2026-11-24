package dev.mobarena.combat.engine.advancement;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.advancement.ClassNode;
import dev.mobarena.combat.api.advancement.ClassProfile;
import dev.mobarena.combat.api.advancement.SkillProgress;
import dev.mobarena.combat.api.advancement.SkillSlot;
import dev.mobarena.combat.api.event.ClassAdvancedEvent;
import dev.mobarena.combat.api.event.EventBus;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.Stats;
import dev.mobarena.combat.engine.actor.MutableCombatActor;
import dev.mobarena.combat.engine.stat.DirtyStatBlock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.HashSet;
import dev.mobarena.combat.api.actor.ActorId;
import java.util.Objects;
import java.util.function.Predicate;

/** All validation and migration calculations finish before the old class scope can be disposed. */
public final class AdvancementTransaction {
    public record Result(boolean committed, String rejection, ClassProfile profile, List<RuntimeException> callbackFailures) {}
    private final MainThreadGuard guard;
    private final EventBus events;
    private final HashSet<ActorId> advancing = new HashSet<>();

    public AdvancementTransaction(MainThreadGuard guard) { this(guard, null); }
    public AdvancementTransaction(MainThreadGuard guard, EventBus events) {
        this.guard = Objects.requireNonNull(guard, "guard"); this.events = events;
    }

    public Result advance(MutableCombatActor actor, ClassState state, ClassNode target,
                           Predicate<String> unlocked, long tick) {
        guard.check();
        Objects.requireNonNull(actor, "actor"); Objects.requireNonNull(state, "state");
        Objects.requireNonNull(target, "target"); Objects.requireNonNull(unlocked, "unlocked");
        if (tick < 0) throw new IllegalArgumentException("Negative transaction tick");
        if (!advancing.add(actor.id())) return rejected(state.profile(), "advancement-in-progress");
        try { return advanceInternal(actor, state, target, unlocked, tick); }
        finally { advancing.remove(actor.id()); }
    }

    private Result advanceInternal(MutableCombatActor actor, ClassState state, ClassNode target,
                                    Predicate<String> unlocked, long tick) {
        var beforeProfile = state.profile();
        var oldScope = actor.classScope();
        var lease = oldScope.lease();
        long revision = actor.revision(), stateRevision = state.revision();
        if (!lease.valid() || actor.actorScope().closed()) return rejected(beforeProfile, "scope-closed");
        if (!target.parentId().equals(beforeProfile.classId())) return rejected(beforeProfile, "not-direct-child");
        if (beforeProfile.level() < target.requiredLevel()) return rejected(beforeProfile, "level");
        if (!unlocked.test(target.id())) return rejected(beforeProfile, "locked");
        if (!lease.valid() || actor.revision() != revision || state.revision() != stateRevision) return rejected(beforeProfile, "stale-validation");
        var healthBefore = actor.health().snapshot();
        if (healthBefore.health() <= 0) return rejected(beforeProfile, "actor-dead");

        var migrated = new LinkedHashMap<SkillSlot, SkillProgress>();
        int refund = 0;
        for (var entry : target.skills().entrySet()) {
            var binding = entry.getValue();
            var old = beforeProfile.skills().get(entry.getKey());
            int rank;
            long readyAt, duration;
            switch (binding.policy()) {
                case INHERIT -> {
                    if (old == null || !old.skillId().equals(binding.skillId())) return rejected(beforeProfile, "invalid-inherit");
                    rank = Math.min(old.rank(), binding.maxRank());
                    refund = Math.addExact(refund, Math.max(0, old.rank() - rank));
                    readyAt = old.readyAt(); duration = old.cooldownDuration();
                }
                case EVOLVE -> {
                    if (old == null) return rejected(beforeProfile, "missing-evolve-source");
                    rank = Math.min(old.rank(), binding.maxRank());
                    refund = Math.addExact(refund, Math.max(0, old.rank() - rank));
                    long left = old.remaining(tick);
                    long scaled = old.cooldownDuration() == 0 ? left
                            : (long) Math.ceil((left / (double) old.cooldownDuration()) * binding.cooldownTicks());
                    readyAt = Math.addExact(tick, scaled); duration = binding.cooldownTicks();
                }
                case REPLACE -> {
                    if (old == null) return rejected(beforeProfile, "missing-replace-source");
                    rank = binding.initialRank();
                    refund = Math.addExact(refund, old.investedPoints());
                    readyAt = Math.addExact(tick, old.remaining(tick)); duration = binding.cooldownTicks();
                }
                case UNLOCK -> {
                    if (old != null && old.rank() > 0) return rejected(beforeProfile, "slot-already-unlocked");
                    rank = binding.initialRank(); readyAt = tick; duration = binding.cooldownTicks();
                }
                default -> throw new IllegalStateException("Unknown migration policy");
            }
            migrated.put(entry.getKey(), new SkillProgress(binding.skillId(), rank, duration, readyAt));
        }
        for (var entry : beforeProfile.skills().entrySet()) if (!target.skills().containsKey(entry.getKey())) {
            refund = Math.addExact(refund, entry.getValue().investedPoints());
        }
        var afterProfile = new ClassProfile(target.id(), beforeProfile.level(),
                Math.addExact(beforeProfile.skillPoints(), refund), migrated);
        var oldSource = state.classSource();
        var prospective = new DirtyStatBlock(guard);
        prospective.setBases(target.baseStats());
        for (var modifier : actor.stats().modifiers()) if (!modifier.source().within(oldSource)) prospective.put(modifier);
        double maximum = prospective.value(Stats.HEALTH);
        if (maximum < 1) return rejected(beforeProfile, "invalid-max-health");
        double fraction = healthBefore.health() / healthBefore.maximum();
        double health = Math.min(maximum, Math.max(1, maximum * fraction));
        var nextScope = actor.actorScope().child("class:" + Math.incrementExact(revision) + ":" + target.id());
        var nextSource = new SourceKey(nextScope.id());
        boolean healthCommitted;
        try { healthCommitted = actor.health().commit(healthBefore, health, maximum); }
        catch (RuntimeException failure) {
            nextScope.close();
            return new Result(false, "health-backend-failed", beforeProfile, List.of(failure));
        }
        if (!healthCommitted) {
            nextScope.close(); return rejected(beforeProfile, "health-backend-rejected");
        }
        var failures = new ArrayList<RuntimeException>();
        try { oldScope.close(); }
        catch (RuntimeException failure) { failures.add(failure); }
        actor.stats().clearSourcePrefix(oldSource);
        actor.stats().setBases(target.baseStats());
        actor.replaceClassScope(nextScope);
        state.commit(afterProfile, nextSource);
        nextScope.onClose(() -> actor.stats().clearSourcePrefix(nextSource));
        if (events != null) {
            try { events.publish(new ClassAdvancedEvent(actor.id(), beforeProfile, afterProfile, fraction, tick)); }
            catch (RuntimeException failure) { failures.add(failure); }
        }
        return new Result(true, null, afterProfile, List.copyOf(failures));
    }

    private static Result rejected(ClassProfile profile, String reason) {
        return new Result(false, reason, profile, List.of());
    }
}
