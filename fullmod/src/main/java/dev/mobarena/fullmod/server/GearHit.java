package dev.mobarena.fullmod.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Source is null for unit and structure attacks. Item procs never start a second attack chain. */
record GearHit(ServerPlayer source, LivingEntity target, String kind, String skill,
               boolean basic, boolean periodic, boolean critical, boolean siege, boolean proc) {
    boolean spell() { return !proc && !basic && !siege && skill != null && !skill.isBlank(); }
    boolean hero() { return target instanceof ServerPlayer; }
}
