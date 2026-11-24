package dev.mobarena.combat.api.event;

import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.advancement.ClassProfile;

public record ClassAdvancedEvent(ActorId actor, ClassProfile before, ClassProfile after,
                                  double healthFraction, long tick) {}
