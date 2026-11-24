package dev.mobarena.combat.api.advancement;

import dev.mobarena.combat.api.stat.StatKey;
import java.util.Map;

/** The skill map is the complete class-owned loadout; universal actor slots live outside it. */
public record ClassNode(String id, String parentId, int requiredLevel, Map<StatKey, Double> baseStats,
                         Map<SkillSlot, SkillBinding> skills) {
    public ClassNode {
        if (id == null || id.isBlank() || parentId == null || parentId.isBlank() || requiredLevel < 1) throw new IllegalArgumentException("Invalid class node");
        baseStats = Map.copyOf(baseStats);
        skills = Map.copyOf(skills);
        for (double value : baseStats.values()) if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite class stat");
    }
}
