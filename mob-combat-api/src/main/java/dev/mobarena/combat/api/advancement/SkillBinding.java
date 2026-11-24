package dev.mobarena.combat.api.advancement;

public record SkillBinding(String skillId, MigrationPolicy policy, int maxRank, long cooldownTicks,
                            int initialRank) {
    public SkillBinding {
        if (skillId == null || skillId.isBlank() || policy == null || maxRank < 1 || cooldownTicks < 0
                || initialRank < 0 || initialRank > maxRank) throw new IllegalArgumentException("Invalid skill binding");
    }
}
