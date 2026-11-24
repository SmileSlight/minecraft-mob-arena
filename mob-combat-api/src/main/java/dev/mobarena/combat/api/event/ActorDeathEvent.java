package dev.mobarena.combat.api.event;

import dev.mobarena.combat.api.damage.DamageResult;

public record ActorDeathEvent(DamageResult result) {}
