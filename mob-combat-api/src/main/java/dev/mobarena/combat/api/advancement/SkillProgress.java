package dev.mobarena.combat.api.advancement;

public record SkillProgress(String skillId, int rank, long cooldownDuration, long readyAt) {
    public SkillProgress {
        if (skillId == null || skillId.isBlank() || rank < 0 || cooldownDuration < 0 || readyAt < 0) throw new IllegalArgumentException("Invalid skill progress");
    }
    public int investedPoints() { return Math.max(0, rank - 1); }
    public long remaining(long tick) { return Math.max(0, readyAt - tick); }
}
