package dev.mobarena.combat.api.skill;

public record CastResult(SkillExecution execution, RejectReason rejection) {
    public enum RejectReason { SCOPE_CLOSED, COOLDOWN, RESOURCE, CONDITION, ERROR }
    public boolean accepted() { return execution != null; }
}
