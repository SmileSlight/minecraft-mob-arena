package dev.mobarena.fullmod.server;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerPlayer;

/** Rules for the second set of actives. MatchEconomy owns the slot and cooldown checks. */
final class MatchEquipmentEffects {
    private MatchEquipmentEffects() {}

    static boolean activate(MatchRoom room, ServerPlayer source, String id, long now) {
        if ("bloodmoon".equals(id) || "eclipse".equals(id)) {
            boolean blood = "bloodmoon".equals(id);
            if (!buff(source, source, blood ? "lifesteal" : "spellvamp", blood ? .22 : .18, 80, now))
                return false;
            burst(room, source, blood ? ParticleTypes.CRIMSON_SPORE : ParticleTypes.ENCHANT);
            return true;
        }
        boolean hostile = "frostguard".equals(id);
        boolean shield = "lantern".equals(id);
        if (!hostile && !shield && !"drums".equals(id)) return false;
        int radius = hostile ? 5 : shield ? 6 : 7;
        boolean applied = false;
        for (var target : room.players()) {
            if (target.level() != source.level() || !target.isAlive() || target.isSpectator()
                    || MatchParticipant.waiting(target) || !ArenaGeometry.centerInRange(source, target, radius, false)) continue;
            if (hostile) {
                if (room.side(target) == room.side(source) || !ArenaCombat.target(source, target)
                        || !CombatVision.entity(source, target)
                        || !ArenaFields.sight(source, source.getEyePosition(), ArenaGeometry.actorCenter(source, target))) continue;
                if (!buff(source, target, "attack_slow", .30, 60, now)) continue;
                burst(room, target, ParticleTypes.SNOWFLAKE);
            } else {
                if (room.side(target) != room.side(source)) continue;
                if (shield) {
                    if (!ArenaStatuses.shield(source, target, 80 + .20 * ArenaServer.stat(source, "ability_power"),
                            60, "timed", 0, 0, now, "", "match_lantern", "universal", "replace", false)) continue;
                    burst(room, target, ParticleTypes.END_ROD);
                } else {
                    if (!buff(source, target, "attack_haste", .22, 80, now)) continue;
                    burst(room, target, ParticleTypes.ELECTRIC_SPARK);
                }
            }
            applied = true;
        }
        return applied;
    }

    private static boolean buff(ServerPlayer source, ServerPlayer target, String id, double value, int duration, long now) {
        return ArenaStatuses.apply(source, target, id, value, duration, 1, "", 1, false, now);
    }

    private static void burst(MatchRoom room, ServerPlayer target, SimpleParticleType type) {
        var center = target.getBoundingBox().getCenter();
        for (var viewer : room.humans()) {
            if (viewer.distanceToSqr(center) > 32 * 32 || viewer != target && !CombatVision.entity(viewer, target)) continue;
            room.level().sendParticles(viewer, type, false, false,
                    center.x, center.y, center.z, 16, .36, .56, .36, .04);
        }
    }
}
