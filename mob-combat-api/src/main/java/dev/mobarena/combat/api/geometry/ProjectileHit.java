package dev.mobarena.combat.api.geometry;

import dev.mobarena.combat.api.actor.ActorId;

/** A geometric contact is not proof that a protection-aware damage commit succeeded. */
public record ProjectileHit(ActorId target, Vec3 position, double fraction, long tick) {}
