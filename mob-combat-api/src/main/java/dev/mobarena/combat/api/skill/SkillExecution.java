package dev.mobarena.combat.api.skill;

import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.actor.CombatActor;
import dev.mobarena.combat.api.scope.LifecycleScope;

public interface SkillExecution extends Registration {
    CombatActor actor();
    SkillDefinition definition();
    SkillPhase phase();
    LifecycleScope scope();
    long startedAt();
    long phaseStartedAt();
    boolean cancel(CancelReason reason);
}
