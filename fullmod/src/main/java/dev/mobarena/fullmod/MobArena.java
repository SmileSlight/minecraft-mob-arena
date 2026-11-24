package dev.mobarena.fullmod;

import dev.mobarena.fullmod.server.SkeletonServer;
import net.fabricmc.api.ModInitializer;

public final class MobArena implements ModInitializer {
    @Override
    public void onInitialize() {
        Wire.init();
        SkeletonServer.init();
    }
}
