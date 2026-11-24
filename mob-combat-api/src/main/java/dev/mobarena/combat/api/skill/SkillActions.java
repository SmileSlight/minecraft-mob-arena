package dev.mobarena.combat.api.skill;

public interface SkillActions {
    default void enter(SkillExecution execution, SkillPhase phase) {}
    default void tick(SkillExecution execution, long tick) {}
    default void cancelled(SkillExecution execution, CancelReason reason) {}
}
