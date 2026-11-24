package dev.mobarena.combat.engine.stat;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.StatBlock;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.api.stat.StatModifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class DirtyStatBlock implements StatBlock {
    private record ModifierId(SourceKey source, StatModifier.Operation operation) {}
    private final MainThreadGuard guard;
    private final LinkedHashMap<StatKey, Double> bases = new LinkedHashMap<>();
    private final LinkedHashMap<StatKey, LinkedHashMap<ModifierId, StatModifier>> modifiers = new LinkedHashMap<>();
    private final HashMap<StatKey, Double> cache = new HashMap<>();
    private final HashSet<StatKey> dirty = new HashSet<>();
    private long recomputations;

    public DirtyStatBlock(MainThreadGuard guard) { this.guard = Objects.requireNonNull(guard, "guard"); }

    @Override public double base(StatKey key) { guard.check(); return bases.getOrDefault(key, 0d); }

    @Override
    public double value(StatKey key) {
        guard.check();
        Objects.requireNonNull(key, "key");
        if (!dirty.contains(key) && cache.containsKey(key)) return cache.get(key);
        double flat = 0, percent = 0, multiply = 1;
        var bySource = modifiers.get(key);
        if (bySource != null) for (StatModifier modifier : bySource.values()) {
            switch (modifier.operation()) {
                case FLAT -> flat += modifier.value();
                case ADD_PERCENT -> percent += modifier.value();
                case MULTIPLY -> multiply *= modifier.value();
            }
        }
        double value = (bases.getOrDefault(key, 0d) + flat) * (1 + percent) * multiply;
        if (!Double.isFinite(value)) throw new IllegalStateException("Stat overflow: " + key.value());
        cache.put(key, value);
        dirty.remove(key);
        recomputations++;
        return value;
    }

    @Override
    public void setBase(StatKey key, double value) {
        guard.check();
        Objects.requireNonNull(key, "key");
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite base stat");
        Double before = bases.put(key, value);
        if (before == null || Double.compare(before, value) != 0) dirty.add(key);
    }

    @Override
    public void setBases(Map<StatKey, Double> values) {
        guard.check();
        var next = new LinkedHashMap<StatKey, Double>();
        values.forEach((key, value) -> {
            Objects.requireNonNull(key, "key");
            if (value == null || !Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite base stat");
            next.put(key, value);
        });
        dirty.addAll(bases.keySet());
        dirty.addAll(next.keySet());
        bases.clear(); bases.putAll(next);
    }

    @Override
    public void put(StatModifier modifier) {
        guard.check();
        Objects.requireNonNull(modifier, "modifier");
        var group = modifiers.computeIfAbsent(modifier.stat(), ignored -> new LinkedHashMap<>());
        var id = new ModifierId(modifier.source(), modifier.operation());
        if (!modifier.equals(group.put(id, modifier))) dirty.add(modifier.stat());
    }

    @Override public int removeSource(SourceKey source) { return remove(source, false); }
    @Override public int clearSourcePrefix(SourceKey source) { return remove(source, true); }

    private int remove(SourceKey source, boolean prefix) {
        guard.check();
        Objects.requireNonNull(source, "source");
        int count = 0;
        var iterator = modifiers.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            int before = entry.getValue().size();
            entry.getValue().entrySet().removeIf(e -> prefix ? e.getKey().source.within(source) : e.getKey().source.equals(source));
            int removed = before - entry.getValue().size();
            if (removed > 0) dirty.add(entry.getKey());
            count += removed;
            if (entry.getValue().isEmpty()) iterator.remove();
        }
        return count;
    }

    @Override public Map<StatKey, Double> bases() { guard.check(); return Map.copyOf(bases); }

    @Override public List<StatModifier> modifiers() {
        guard.check();
        var result = new ArrayList<StatModifier>();
        for (var group : modifiers.values()) result.addAll(group.values());
        return List.copyOf(result);
    }

    @Override public Map<StatKey, Double> snapshot() {
        guard.check();
        var keys = new LinkedHashSet<>(bases.keySet()); keys.addAll(modifiers.keySet());
        var values = new LinkedHashMap<StatKey, Double>();
        for (var key : keys) values.put(key, value(key));
        return Map.copyOf(values);
    }

    public long recomputations() { guard.check(); return recomputations; }
}
