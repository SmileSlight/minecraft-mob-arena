package dev.mobarena.fullmod.data;

import dev.mobarena.fullmod.MobArena;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.entity.monster.Enemy;

/** Shared by cast previews and authoritative target selection after team and visibility checks. */
public final class AutoTargetRules {
    private AutoTargetRules() {}

    public static boolean monsterOrDummy(LivingEntity target) {
        return target instanceof Enemy || monsterOrDummy(target.getType(),
                target instanceof SnowGolem && target.getAttachedOrElse(MobArena.TRAINING_DUMMY, false));
    }

    static boolean monsterOrDummy(EntityType<?> type, boolean trainingDummy) {
        return type.getCategory() == MobCategory.MONSTER || type == EntityType.SNOW_GOLEM && trainingDummy;
    }
}
