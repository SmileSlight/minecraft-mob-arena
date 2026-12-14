package dev.mobarena.fullmod.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/** Enderman concealment affects enemy targeting, never an ally's knowledge of its own team. */
public final class ArenaStealth {
    private ArenaStealth() {}

    public static boolean hidden(LivingEntity subject) {
        return subject instanceof ServerPlayer player && ArenaServer.active(player)
                && player.isInvisible()
                && (ArenaStatuses.has(player, "invisible") || ArenaStatuses.has(player, "camouflage"));
    }

    public static boolean friendly(LivingEntity viewer, LivingEntity subject) {
        return viewer != null && (viewer == subject || viewer.isAlliedTo(subject)
                || subject instanceof ServerPlayer owner && ArenaSummons.allied(owner, viewer));
    }

    public static boolean hiddenFrom(LivingEntity viewer, LivingEntity subject) {
        return subject != null && hidden(subject) && !friendly(viewer, subject)
                && !(viewer instanceof ServerPlayer player && MatchVision.revealed(player, subject));
    }

    public static void forgetEnemyTargets(LivingEntity subject) {
        if (!hidden(subject)) return;
        for (Mob mob : subject.level().getEntitiesOfClass(Mob.class, subject.getBoundingBox().inflate(96),
                mob -> mob.getTarget() == subject && hiddenFrom(mob, subject))) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
    }
}
