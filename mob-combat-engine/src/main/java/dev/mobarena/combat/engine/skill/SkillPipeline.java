package dev.mobarena.combat.engine.skill;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.actor.CombatActor;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.scope.ScopeLease;
import dev.mobarena.combat.api.skill.CancelReason;
import dev.mobarena.combat.api.skill.CastResult;
import dev.mobarena.combat.api.skill.CooldownState;
import dev.mobarena.combat.api.skill.ResourcePool;
import dev.mobarena.combat.api.skill.SkillActions;
import dev.mobarena.combat.api.skill.SkillDefinition;
import dev.mobarena.combat.api.skill.SkillExecution;
import dev.mobarena.combat.api.skill.SkillPhase;
import dev.mobarena.combat.api.tick.TickPhase;
import dev.mobarena.combat.engine.tick.CombatTicker;
import java.util.Objects;
import java.util.function.BooleanSupplier;

public final class SkillPipeline {
    private final MainThreadGuard guard;
    private final CombatTicker ticker;
    private long sequence;

    public SkillPipeline(MainThreadGuard guard, CombatTicker ticker) {
        this.guard = Objects.requireNonNull(guard, "guard");
        this.ticker = Objects.requireNonNull(ticker, "ticker");
    }

    public CastResult tryCast(CombatActor actor, SkillDefinition definition, CooldownState cooldown,
                              ResourcePool resource, BooleanSupplier condition, SkillActions actions) {
        guard.check();
        Objects.requireNonNull(actor, "actor"); Objects.requireNonNull(definition, "definition");
        Objects.requireNonNull(cooldown, "cooldown"); Objects.requireNonNull(resource, "resource");
        Objects.requireNonNull(condition, "condition"); Objects.requireNonNull(actions, "actions");
        var source = actor.classScope().lease();
        if (actor.actorScope().closed() || !source.valid()) return new CastResult(null, CastResult.RejectReason.SCOPE_CLOSED);
        long now = ticker.currentTick();
        if (cooldown.remaining(now) > 0) return new CastResult(null, CastResult.RejectReason.COOLDOWN);
        if (!condition.getAsBoolean()) return new CastResult(null, CastResult.RejectReason.CONDITION);
        if (!source.valid()) return new CastResult(null, CastResult.RejectReason.SCOPE_CLOSED);
        Math.addExact(now, definition.cooldownTicks());
        if (!resource.trySpend(definition.cost())) return new CastResult(null, CastResult.RejectReason.RESOURCE);
        cooldown.start(now, definition.cooldownTicks());
        var scope = actor.classScope().child("skill:" + definition.id() + ":" + sequence++);
        var execution = new Execution(actor, definition, cooldown, resource, actions, scope, source, now);
        execution.ownership = scope.onClose(() -> execution.cancel(CancelReason.SCOPE_CLOSED));
        execution.task = ticker.register(TickPhase.SKILL, definition.id(), execution::advance, scope);
        try { execution.enter(SkillPhase.WINDUP, now); execution.instantTransitions(now); }
        catch (RuntimeException failure) { execution.cancel(CancelReason.ERROR); throw failure; }
        return new CastResult(execution, null);
    }

    private final class Execution implements SkillExecution {
        private final CombatActor actor;
        private final SkillDefinition definition;
        private final CooldownState cooldown;
        private final ResourcePool resource;
        private final SkillActions actions;
        private final LifecycleScope scope;
        private final ScopeLease source;
        private final long revision;
        private final long startedAt;
        private final long committedClock;
        private long phaseAt;
        private SkillPhase phase = SkillPhase.WINDUP;
        private Registration task = Registration.EMPTY;
        private Registration ownership = Registration.EMPTY;

        private Execution(CombatActor actor, SkillDefinition definition, CooldownState cooldown,
                           ResourcePool resource, SkillActions actions, LifecycleScope scope,
                           ScopeLease source, long now) {
            this.actor = actor; this.definition = definition; this.cooldown = cooldown;
            this.resource = resource; this.actions = actions; this.scope = scope; this.source = source;
            revision = actor.revision(); startedAt = now; phaseAt = now;
            committedClock = cooldown.readyAt();
        }

        @Override public CombatActor actor() { return actor; }
        @Override public SkillDefinition definition() { return definition; }
        @Override public SkillPhase phase() { return phase; }
        @Override public LifecycleScope scope() { return scope; }
        @Override public long startedAt() { return startedAt; }
        @Override public long phaseStartedAt() { return phaseAt; }

        private boolean finished() { return phase == SkillPhase.FINISHED || phase == SkillPhase.CANCELLED; }

        private void enter(SkillPhase next, long now) {
            if (finished()) return;
            phase = next; phaseAt = now;
            if (next == SkillPhase.FINISHED) {
                try { actions.enter(this, next); }
                finally { dispose(); }
            } else actions.enter(this, next);
        }

        private int duration() {
            return switch (phase) {
                case WINDUP -> definition.windupTicks();
                case ACTIVE -> definition.activeTicks();
                case RECOVERY -> definition.recoveryTicks();
                default -> 0;
            };
        }

        private void next(long now) {
            switch (phase) {
                case WINDUP -> enter(SkillPhase.ACTIVE, now);
                case ACTIVE -> enter(SkillPhase.RECOVERY, now);
                case RECOVERY -> enter(SkillPhase.FINISHED, now);
                default -> { }
            }
        }

        private void instantTransitions(long now) {
            for (int i = 0; i < 3 && !finished() && duration() == 0; i++) next(now);
        }

        private void advance(long now) {
            if (finished()) return;
            if (!source.valid() || actor.revision() != revision) { cancel(CancelReason.SCOPE_CLOSED); return; }
            try {
                if (now - phaseAt >= duration()) { next(now); instantTransitions(now); }
                if (!finished()) actions.tick(this, now);
            } catch (RuntimeException failure) { cancel(CancelReason.ERROR); throw failure; }
        }

        @Override public boolean cancel(CancelReason reason) {
            guard.check();
            Objects.requireNonNull(reason, "reason");
            if (finished()) return false;
            if (reason == CancelReason.CONTROL && (phase == SkillPhase.WINDUP && !definition.windupInterruptible()
                    || phase == SkillPhase.ACTIVE && !definition.activeInterruptible())) return false;
            if (reason == CancelReason.MANUAL && phase == SkillPhase.RECOVERY && !definition.recoveryCancelable()) return false;
            phase = SkillPhase.CANCELLED;
            try {
                if (reason != CancelReason.SCOPE_CLOSED && reason != CancelReason.REPLACED) {
                    resource.refund(definition.cost() * definition.cancelResourceRefund());
                    if (cooldown.readyAt() == committedClock) {
                        long now = ticker.currentTick();
                        long left = cooldown.remaining(now);
                        cooldown.readyAt(Math.addExact(now, (long) Math.ceil(left * definition.cancelCooldownRetained())));
                    }
                }
                actions.cancelled(this, reason);
            }
            finally { dispose(); }
            return true;
        }

        private void dispose() { task.close(); ownership.close(); scope.close(); }
        @Override public void close() { cancel(CancelReason.MANUAL); }
    }
}
