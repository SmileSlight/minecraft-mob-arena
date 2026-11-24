package dev.mobarena.combat.api.stat;

import java.util.List;
import java.util.Map;

public interface StatBlock {
    double value(StatKey key);
    double base(StatKey key);
    void setBase(StatKey key, double value);
    void setBases(Map<StatKey, Double> bases);
    void put(StatModifier modifier);
    int removeSource(SourceKey source);
    int clearSourcePrefix(SourceKey prefix);
    Map<StatKey, Double> bases();
    List<StatModifier> modifiers();
    Map<StatKey, Double> snapshot();
}
