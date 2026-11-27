package dev.mobarena.fullmod;

import dev.mobarena.fullmod.server.ArenaServer;
import dev.mobarena.fullmod.server.mixin.AttributeLimits;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.fabricmc.api.ModInitializer;

public final class MobArena implements ModInitializer {
    @Override
    public void onInitialize() {
        // Expand both peers' caps before native player-save loading; ordinary base HP stays unchanged.
        ((AttributeLimits) (Object) Attributes.MAX_HEALTH.value()).mobarena$setMaximum(1_000_000);
        ((AttributeLimits) (Object) Attributes.MAX_ABSORPTION.value()).mobarena$setMaximum(1_000_000);
        Wire.init();
        SceneStatusPackets.register();
        ArenaGeometryPackets.register();
        FeedbackPackets.register();
        PillagerPackets.register();
        ArenaServer.init();
    }
}
