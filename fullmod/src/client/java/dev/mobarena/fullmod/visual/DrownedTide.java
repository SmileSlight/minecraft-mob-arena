package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientStatusCounts;
import dev.mobarena.fullmod.data.DrownedTideRules;
import net.minecraft.world.entity.LivingEntity;

/** Shared by aim, previews and the costume. Only authoritative combat state empowers the tide. */
public final class DrownedTide {
    private DrownedTide() {}

    public static boolean active(LivingEntity actor) {
        return ClientStatusCounts.count(actor.getId(), DrownedTideRules.SURGE) > 0
                || ClientRegions.insideOwnFixedField(actor, "drowned", DrownedTideRules.POOL);
    }
}
