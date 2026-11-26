package dev.mobarena.fullmod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Extension point for future arena visibility. It does not implement or claim war fog. */
public final class CombatVisibility {
    public interface Provider {
        boolean entityVisible(Minecraft client, LivingEntity entity);
        boolean regionVisible(Minecraft client, Vec3 point);
    }

    private static final Provider DEFAULT = new Provider() {
        @Override public boolean entityVisible(Minecraft client, LivingEntity entity) { return true; }
        @Override public boolean regionVisible(Minecraft client, Vec3 point) { return true; }
    };
    private static Provider provider = DEFAULT;

    private CombatVisibility() {}

    public static void install(Provider value) { provider = value == null ? DEFAULT : value; }

    public static boolean entity(Minecraft client, LivingEntity entity) {
        return client.player != null && client.level != null && entity.level() == client.level
                && entity.isAlive() && !entity.isRemoved() && !entity.isSpectator() && !entity.isInvisibleTo(client.player)
                && client.level.hasChunkAt(entity.blockPosition()) && provider.entityVisible(client, entity);
    }

    public static boolean region(Minecraft client, Vec3 point) {
        return client.level != null && client.level.hasChunkAt(BlockPos.containing(point))
                && client.level.getWorldBorder().isWithinBounds(BlockPos.containing(point)) && provider.regionVisible(client, point);
    }
}
