package dev.mobarena.combat.engine.damage;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.actor.CombatActor;
import dev.mobarena.combat.api.actor.HealthBackend;
import dev.mobarena.combat.api.damage.CombatHook;
import dev.mobarena.combat.api.damage.DamageCommit;
import dev.mobarena.combat.api.damage.DamageFrame;
import dev.mobarena.combat.api.damage.DamagePhase;
import dev.mobarena.combat.api.damage.DamageRequest;
import dev.mobarena.combat.api.damage.DamageResult;
import dev.mobarena.combat.api.damage.DamageType;
import dev.mobarena.combat.api.damage.PreparedDamage;
import dev.mobarena.combat.api.event.ActorDeathEvent;
import dev.mobarena.combat.api.event.DamageResolvedEvent;
import dev.mobarena.combat.api.event.EventBus;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.scope.ScopeLease;
import dev.mobarena.combat.api.stat.Stats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** Native adapters may preview calculations and later acknowledge damage without applying HP twice. */
public final class DamagePipeline {
    private final MainThreadGuard guard;
    private final EventBus events;
    private final Consumer<Throwable> failureHandler;
    private final HitIntervals intervals;
    private final HashMap<ActorId, ShieldStack> shields = new HashMap<>();
    private final HashMap<ActorId, ActorLifetime> actorLifetimes = new HashMap<>();
    private final HashMap<ActorId, DeathGeneration> deaths = new HashMap<>();
    private final EnumMap<DamagePhase, List<HookEntry>> hooks = new EnumMap<>(DamagePhase.class);
    private long sequence;
    private int preparingDepth;
    private int committingDepth;

    private record DeathGeneration(ActorLifetime lifetime, long revision) {}
    private static final class ActorLifetime {
        private final ScopeLease lease;
        private Registration ownership = Registration.EMPTY;
        private ActorLifetime(ScopeLease lease) { this.lease = lease; }
    }

    public DamagePipeline(MainThreadGuard guard) {
        this(guard, null, failure -> { throw new IllegalStateException("Combat hook failed", failure); });
    }

    public DamagePipeline(MainThreadGuard guard, EventBus events) {
        this(guard, events, failure -> { throw new IllegalStateException("Combat hook failed", failure); });
    }

    public DamagePipeline(MainThreadGuard guard, EventBus events, Consumer<Throwable> failureHandler) {
        this.guard = Objects.requireNonNull(guard, "guard");
        this.events = events;
        this.failureHandler = Objects.requireNonNull(failureHandler, "failureHandler");
        this.intervals = new HitIntervals(guard);
        for (DamagePhase phase : DamagePhase.values()) hooks.put(phase, List.of());
    }

    /** Compatibility preview: negative effective resistance is clamped like the existing mob rules. */
    public static double previewDamage(double amount, DamageType type, double resistance, double penetration) {
        Objects.requireNonNull(type, "type");
        if (!Double.isFinite(amount) || amount < 0 || !Double.isFinite(resistance) || !Double.isFinite(penetration)) {
            throw new IllegalArgumentException("Invalid damage preview");
        }
        return type == DamageType.TRUE || type == DamageType.ENVIRONMENT ? amount
                : amount * DamageMath.resistanceMultiplier(Math.max(0, resistance - Math.max(0, penetration)));
    }

    public ShieldStack shields(ActorId target) {
        guard.check();
        return shields.computeIfAbsent(Objects.requireNonNull(target, "target"), ignored -> new ShieldStack(guard));
    }

    public HitIntervals hitIntervals() { return intervals; }

    public void removeActor(ActorId id) {
        guard.check();
        var lifetime = actorLifetimes.remove(id);
        var stack = shields.remove(id);
        if (stack != null) stack.clear();
        intervals.removeActor(id);
        deaths.remove(id);
        if (lifetime != null) lifetime.ownership.close();
    }

    private ActorLifetime track(CombatActor actor) {
        var lease = actor.actorScope().lease();
        var known = actorLifetimes.get(actor.id());
        if (known != null && known.lease.scope() == lease.scope() && known.lease.revision() == lease.revision()) return known;
        if (known != null) removeActor(actor.id());
        var lifetime = new ActorLifetime(lease);
        if (!lease.valid()) return lifetime;
        actorLifetimes.put(actor.id(), lifetime);
        lifetime.ownership = actor.actorScope().onClose(() -> {
            if (actorLifetimes.get(actor.id()) == lifetime) removeActor(actor.id());
        });
        return lifetime;
    }

    private boolean wasDead(Preparation prepared) {
        var death = deaths.get(prepared.request.target().id());
        return death != null && death.lifetime == prepared.targetLifetime && death.revision == prepared.targetRevision;
    }

    public Registration register(DamagePhase phase, int priority, CombatHook hook, LifecycleScope scope) {
        guard.check();
        Objects.requireNonNull(phase, "phase");
        Objects.requireNonNull(hook, "hook");
        Objects.requireNonNull(scope, "scope");
        if (scope.closed()) return Registration.EMPTY;
        var entry = new HookEntry(phase, priority, hook, scope.lease(), sequence++);
        var next = new ArrayList<>(hooks.get(phase));
        next.add(entry);
        next.sort(Comparator.comparingInt((HookEntry e) -> e.priority).thenComparingLong(e -> e.sequence));
        hooks.put(phase, List.copyOf(next));
        entry.ownership = scope.onClose(entry);
        return entry;
    }

    public PreparedDamage prepare(DamageRequest request) {
        guard.check();
        Objects.requireNonNull(request, "request");
        if (preparingDepth >= 64) throw new IllegalStateException("Damage preparation recursion limit exceeded");
        preparingDepth++;
        try { return prepareInternal(request); }
        finally { preparingDepth--; }
    }

    private PreparedDamage prepareInternal(DamageRequest request) {
        var prepared = new Preparation(request, sequence);
        var frame = prepared.frame;
        if (!prepared.alive()) frame.cancel("stale-actor-or-source");
        else if (prepared.before.health() <= 0 || wasDead(prepared)) frame.cancel("target-dead");
        else if (!intervals.ready(request, request.tick())) frame.cancel("hit-interval");
        runPrepare(DamagePhase.VALIDATE, prepared);
        if (frame.cancelled()) return prepared;
        if (request.type() != DamageType.ENVIRONMENT && request.canCrit() && request.attacker() != null) {
            double chance = Math.clamp(request.attacker().stats().value(Stats.CRIT_CHANCE), 0d, 1d);
            if (request.critRoll() < chance) {
                frame.critical(true);
                frame.damage(frame.damage() * Math.max(1, request.attacker().stats().value(Stats.CRIT_MULTIPLIER)));
            }
        }
        runPrepare(DamagePhase.ATTACKER_MODIFIERS, prepared);
        if (frame.cancelled()) return prepared;
        if (request.type() == DamageType.PHYSICAL || request.type() == DamageType.MAGIC) {
            double resistance = request.type() == DamageType.MAGIC
                    ? request.target().stats().value(Stats.MAGIC_RESIST) : request.target().stats().value(Stats.ARMOR);
            double penetration = request.attacker() == null ? 0 : request.attacker().stats().value(
                    request.type() == DamageType.MAGIC ? Stats.MAGIC_PENETRATION : Stats.ARMOR_PENETRATION);
            frame.damage(previewDamage(frame.damage(), request.type(), resistance, penetration));
        }
        runPrepare(DamagePhase.MITIGATION, prepared);
        runPrepare(DamagePhase.SHIELD_ABSORPTION, prepared);
        if (frame.cancelled()) return prepared;
        prepared.shieldPlan = prepared.stack.prepare(request.bypassShields() ? 0 : frame.damage(), request.tick());
        previewHealth(prepared);
        runPrepare(DamagePhase.HEALTH, prepared);
        if (!frame.cancelled()) previewHealth(prepared);
        frame.seal();
        return prepared;
    }

    private void previewHealth(Preparation prepared) {
        double absorbed = prepared.shieldPlan.total();
        double damage = Math.min(Math.max(0, prepared.frame.damage() - absorbed),
                Math.max(0, prepared.before.health() - prepared.frame.minimumHealth()));
        prepared.frame.preview(absorbed, damage, prepared.before.health() - damage);
    }

    private void runPrepare(DamagePhase phase, Preparation prepared) {
        if (prepared.frame.cancelled()) return;
        prepared.frame.phase(phase);
        for (HookEntry entry : hooks.get(phase)) {
            if (!entry.active || !entry.lease.valid() || entry.sequence >= prepared.hookSequence) continue;
            try { entry.hook.apply(prepared.frame); }
            catch (RuntimeException failure) { prepared.frame.cancel("hook-failed:" + phase); failureHandler.accept(failure); }
            if (!prepared.alive()) prepared.frame.cancel("stale-actor-or-source");
            if (prepared.frame.cancelled()) break;
        }
    }

    public DamageResult commit(PreparedDamage candidate, DamageCommit commit) {
        guard.check();
        Objects.requireNonNull(commit, "commit");
        if (!(candidate instanceof Preparation prepared) || prepared.owner() != this) {
            throw new IllegalArgumentException("Preparation belongs to another damage pipeline");
        }
        if (committingDepth >= 64) return rejected(prepared, "damage-chain-limit");
        committingDepth++;
        try { return commitInternal(prepared, commit); }
        finally { committingDepth--; }
    }

    private DamageResult commitInternal(Preparation prepared, DamageCommit commit) {
        if (!prepared.valid()) return rejected(prepared, "cancelled-or-stale");
        if (wasDead(prepared)) return rejected(prepared, "target-already-dead");
        var request = prepared.request;
        if (commit.tick() < request.tick() || !intervals.ready(request, commit.tick())) return rejected(prepared, "hit-interval-or-time");
        if (!request.bypassShields() && !prepared.stack.valid(prepared.shieldPlan, commit.tick())) return rejected(prepared, "shield-plan-stale");
        double healthDamage = commit.mode() == DamageCommit.Mode.OWNED_HEALTH ? prepared.frame.healthDamage() : commit.healthDamage();
        double absorbed = commit.mode() == DamageCommit.Mode.OWNED_HEALTH ? prepared.frame.absorbedDamage() : commit.absorbedDamage();
        double remaining = commit.mode() == DamageCommit.Mode.OWNED_HEALTH ? prepared.frame.remainingHealth() : commit.remainingHealth();
        if (!request.bypassShields() && absorbed > prepared.shieldPlan.total()) return rejected(prepared, "shield-observation-exceeds-plan");
        if (request.hitInterval() > Long.MAX_VALUE - commit.tick()) return rejected(prepared, "hit-interval-overflow");
        if (commit.mode() == DamageCommit.Mode.OWNED_HEALTH && !request.target().health().snapshot().equals(prepared.before)) {
            return rejected(prepared, "health-backend-stale");
        }
        prepared.consumed = true;
        if (commit.mode() == DamageCommit.Mode.OWNED_HEALTH && healthDamage > 0 && !request.target().health().commit(
                prepared.before, remaining, prepared.before.maximum())) return rejected(prepared, "health-backend-stale");
        if (!request.bypassShields() && !prepared.stack.commit(prepared.shieldPlan, absorbed, commit.tick())) {
            throw new IllegalStateException("HealthBackend.commit must not reenter combat state");
        }
        prepared.frame.commit(absorbed, healthDamage, remaining);
        var result = result(prepared, commit.tick(), null);
        if (!result.landed()) return result;
        intervals.record(request, commit.tick());
        if (result.killed()) deaths.put(request.target().id(), new DeathGeneration(prepared.targetLifetime, prepared.targetRevision));
        ArrayList<Throwable> failures = new ArrayList<>();
        runCommitted(DamagePhase.POST_DAMAGE, prepared, failures);
        if (events != null) {
            try { events.publish(new DamageResolvedEvent(result)); }
            catch (RuntimeException failure) { failures.add(failure); }
        }
        if (result.killed()) {
            runCommitted(DamagePhase.DEATH, prepared, failures);
            if (events != null) {
                try { events.publish(new ActorDeathEvent(result)); }
                catch (RuntimeException failure) { failures.add(failure); }
            }
        }
        for (Throwable failure : failures) failureHandler.accept(failure);
        return result;
    }

    private void runCommitted(DamagePhase phase, Preparation prepared, List<Throwable> failures) {
        prepared.frame.phase(phase);
        for (HookEntry entry : hooks.get(phase)) {
            if (!prepared.alive()) break;
            if (!entry.active || !entry.lease.valid() || entry.sequence >= prepared.hookSequence) continue;
            try { entry.hook.apply(prepared.frame); }
            catch (RuntimeException failure) { failures.add(failure); }
        }
    }

    private DamageResult rejected(Preparation prepared, String reason) {
        prepared.consumed = true;
        return new DamageResult(prepared.request.attacker() == null ? null : prepared.request.attacker().id(),
                prepared.request.target().id(), prepared.request.source(), prepared.request.type(),
                prepared.request.tick(), prepared.request.amount(), 0, 0, prepared.before.health(), false,
                prepared.frame.cancellation() == null ? reason : prepared.frame.cancellation());
    }

    private DamageResult result(Preparation prepared, long tick, String cancellation) {
        return new DamageResult(prepared.request.attacker() == null ? null : prepared.request.attacker().id(),
                prepared.request.target().id(), prepared.request.source(), prepared.request.type(), tick,
                prepared.request.amount(), prepared.frame.healthDamage(), prepared.frame.absorbedDamage(),
                prepared.frame.remainingHealth(), prepared.frame.critical(), cancellation);
    }

    private final class Preparation implements PreparedDamage {
        private final DamageRequest request;
        private final DamageFrame frame;
        private final HealthBackend.Snapshot before;
        private final ScopeLease targetLease;
        private final ScopeLease targetClassLease;
        private final ScopeLease attackerLease;
        private final ActorLifetime targetLifetime;
        private final ActorLifetime attackerLifetime;
        private final long targetRevision;
        private final long attackerRevision;
        private final long hookSequence;
        private final ShieldStack stack;
        private ShieldStack.Plan shieldPlan;
        private boolean consumed;

        private Preparation(DamageRequest request, long hookSequence) {
            this.request = request;
            targetLifetime = track(request.target());
            attackerLifetime = request.attacker() == null ? null : track(request.attacker());
            before = request.target().health().snapshot();
            frame = new DamageFrame(request, before.health());
            targetLease = request.target().actorScope().lease();
            targetClassLease = request.target().classScope().lease();
            attackerLease = request.attacker() == null ? null : request.attacker().actorScope().lease();
            targetRevision = request.target().revision();
            attackerRevision = request.attacker() == null ? 0 : request.attacker().revision();
            this.hookSequence = hookSequence;
            stack = shields(request.target().id());
            shieldPlan = stack.prepare(0, request.tick());
        }

        private DamagePipeline owner() { return DamagePipeline.this; }
        private boolean alive() {
            return targetLease.valid() && targetClassLease.valid() && request.target().revision() == targetRevision
                    && actorLifetimes.get(request.target().id()) == targetLifetime
                    && (attackerLifetime == null || actorLifetimes.get(request.attacker().id()) == attackerLifetime)
                    && (attackerLease == null || attackerLease.valid() && request.attacker().revision() == attackerRevision)
                    && (request.sourceLease() == null || request.sourceLease().valid());
        }

        @Override public DamageRequest request() { return request; }
        @Override public double previewDamage() { return frame.damage(); }
        @Override public double healthDamage() { return frame.healthDamage(); }
        @Override public double absorbedDamage() { return frame.absorbedDamage(); }
        @Override public double minimumHealth() { return frame.minimumHealth(); }
        @Override public boolean critical() { return frame.critical(); }
        @Override public boolean valid() { guard.check(); return !consumed && !frame.cancelled() && alive(); }
        @Override public String cancellation() { return frame.cancellation(); }
        @Override public void cancel(String reason) { guard.check(); if (!consumed) frame.cancel(reason); }
    }

    private final class HookEntry implements Registration {
        private final DamagePhase phase;
        private final int priority;
        private final CombatHook hook;
        private final ScopeLease lease;
        private final long sequence;
        private Registration ownership = Registration.EMPTY;
        private boolean active = true;

        private HookEntry(DamagePhase phase, int priority, CombatHook hook, ScopeLease lease, long sequence) {
            this.phase = phase; this.priority = priority; this.hook = hook; this.lease = lease; this.sequence = sequence;
        }

        @Override public void close() {
            guard.check();
            if (!active) return;
            active = false;
            var next = new ArrayList<>(hooks.get(phase)); next.remove(this); hooks.put(phase, List.copyOf(next));
            ownership.close();
        }
    }
}
