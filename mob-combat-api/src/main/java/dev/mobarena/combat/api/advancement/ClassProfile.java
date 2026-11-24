package dev.mobarena.combat.api.advancement;

import java.util.Map;

public record ClassProfile(String classId, int level, int skillPoints, Map<SkillSlot, SkillProgress> skills) {
    public ClassProfile {
        if (classId == null || classId.isBlank() || level < 1 || skillPoints < 0) throw new IllegalArgumentException("Invalid class profile");
        skills = Map.copyOf(skills);
    }
}
