package dev.mobarena.combat.api.skill;

public record SkillDefinition(String id, int windupTicks, int activeTicks, int recoveryTicks,
                               long cooldownTicks, double cost, boolean windupInterruptible,
                               boolean activeInterruptible, boolean recoveryCancelable,
                               double cancelResourceRefund, double cancelCooldownRetained) {
    public SkillDefinition {
        if (id == null || id.isBlank() || windupTicks < 0 || activeTicks < 0 || recoveryTicks < 0
                || cooldownTicks < 0 || !Double.isFinite(cost) || cost < 0
                || !Double.isFinite(cancelResourceRefund) || cancelResourceRefund < 0 || cancelResourceRefund > 1
                || !Double.isFinite(cancelCooldownRetained) || cancelCooldownRetained < 0 || cancelCooldownRetained > 1) {
            throw new IllegalArgumentException("Invalid skill definition");
        }
    }

    public SkillDefinition(String id, int windupTicks, int activeTicks, int recoveryTicks,
                            long cooldownTicks, double cost) {
        this(id, windupTicks, activeTicks, recoveryTicks, cooldownTicks, cost, true, true, true, 0, 1);
    }
}
