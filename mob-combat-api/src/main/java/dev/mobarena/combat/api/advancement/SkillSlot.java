package dev.mobarena.combat.api.advancement;

public record SkillSlot(String value) {
    public SkillSlot {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Skill slot is blank");
    }
}
