package dev.mobarena.combat.engine.damage;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.scope.ScopeLease;
import dev.mobarena.combat.api.stat.SourceKey;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** Point shields are consumed by expiry then insertion order; preparing does not reserve capacity. */
public final class ShieldStack {
    public record Use(long id, double amount) {
        public Use {
            if (id < 1 || !Double.isFinite(amount) || amount <= 0) throw new IllegalArgumentException("Invalid shield use");
        }
    }
    public record Plan(long revision, long tick, double total, List<Use> uses) {
        public Plan {
            uses = List.copyOf(uses);
            if (revision < 0 || tick < 0 || !Double.isFinite(total) || total < 0) throw new IllegalArgumentException("Invalid shield plan");
            var ids = new HashSet<Long>();
            double sum = 0;
            for (Use use : uses) {
                if (!ids.add(use.id)) throw new IllegalArgumentException("Duplicate shield layer");
                sum += use.amount;
            }
            if (Math.abs(sum - total) > 1e-9 * Math.max(1, total)) throw new IllegalArgumentException("Shield plan total mismatch");
        }
    }
    private final MainThreadGuard guard;
    private final LinkedHashMap<Long, Layer> layers = new LinkedHashMap<>();
    private long sequence;
    private long revision;

    public ShieldStack(MainThreadGuard guard) { this.guard = Objects.requireNonNull(guard, "guard"); }

    public Registration add(SourceKey source, double amount, long expiresAt, LifecycleScope scope) {
        guard.check();
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(scope, "scope");
        if (!Double.isFinite(amount) || amount <= 0 || expiresAt < 0) throw new IllegalArgumentException("Invalid shield");
        if (scope.closed()) return Registration.EMPTY;
        var layer = new Layer(++sequence, source, amount, expiresAt, scope.lease());
        layers.put(layer.id, layer);
        revision++;
        layer.ownership = scope.onClose(() -> remove(layer.id));
        return () -> { guard.check(); remove(layer.id); };
    }

    public double available(long tick) {
        guard.check();
        double total = 0;
        for (var layer : layers.values()) if (layer.expiresAt > tick && layer.lease.valid()) total += layer.amount;
        return total;
    }

    public Plan prepare(double damage, long tick) {
        guard.check();
        if (!Double.isFinite(damage) || damage < 0 || tick < 0) throw new IllegalArgumentException("Invalid shield preview");
        var ordered = new ArrayList<Layer>();
        for (var layer : layers.values()) if (layer.expiresAt > tick && layer.lease.valid()) ordered.add(layer);
        ordered.sort(Comparator.comparingLong((Layer layer) -> layer.expiresAt).thenComparingLong(layer -> layer.id));
        double left = damage;
        var uses = new ArrayList<Use>();
        for (var layer : ordered) {
            if (left <= 0) break;
            double used = Math.min(left, layer.amount);
            uses.add(new Use(layer.id, used));
            left -= used;
        }
        return new Plan(revision, tick, damage - left, List.copyOf(uses));
    }

    public boolean valid(Plan plan, long tick) {
        guard.check();
        if (plan.revision != revision || tick < plan.tick) return false;
        for (Use use : plan.uses) {
            var layer = layers.get(use.id);
            if (layer == null || layer.amount < use.amount || layer.expiresAt <= tick || !layer.lease.valid()) return false;
        }
        return true;
    }

    public boolean commit(Plan plan, double amount, long tick) {
        guard.check();
        if (!Double.isFinite(amount) || amount < 0 || amount > plan.total || !valid(plan, tick)) return false;
        double left = amount;
        for (Use use : plan.uses) {
            if (left <= 0) break;
            var layer = layers.get(use.id);
            double taken = Math.min(left, use.amount);
            layer.amount -= taken;
            left -= taken;
            if (layer.amount <= 0) remove(layer.id);
        }
        if (amount > 0) revision++;
        return true;
    }

    public void prune(long tick) {
        guard.check();
        var expired = new ArrayList<Long>();
        for (var layer : layers.values()) if (layer.expiresAt <= tick || !layer.lease.valid()) expired.add(layer.id);
        for (long id : expired) remove(id);
    }

    public int removeSource(SourceKey source) {
        guard.check();
        var removed = new ArrayList<Long>();
        for (var layer : layers.values()) if (layer.source.equals(source)) removed.add(layer.id);
        for (long id : removed) remove(id);
        return removed.size();
    }

    public void clear() {
        guard.check();
        for (long id : new ArrayList<>(layers.keySet())) remove(id);
    }

    private void remove(long id) {
        var layer = layers.remove(id);
        if (layer == null) return;
        revision++;
        layer.ownership.close();
    }

    private static final class Layer {
        private final long id;
        private final SourceKey source;
        private double amount;
        private final long expiresAt;
        private final ScopeLease lease;
        private Registration ownership = Registration.EMPTY;

        private Layer(long id, SourceKey source, double amount, long expiresAt, ScopeLease lease) {
            this.id = id; this.source = source; this.amount = amount;
            this.expiresAt = expiresAt; this.lease = lease;
        }
    }
}
