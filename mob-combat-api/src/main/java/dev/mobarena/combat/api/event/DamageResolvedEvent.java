package dev.mobarena.combat.api.event;

import dev.mobarena.combat.api.damage.DamageResult;

public record DamageResolvedEvent(DamageResult result) {}
