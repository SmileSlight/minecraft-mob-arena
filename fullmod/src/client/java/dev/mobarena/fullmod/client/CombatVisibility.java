package dev.mobarena.fullmod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Native visibility plus optional providers and the server-authorized Pillager smoke regions. */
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
        return entity.isAlive() && feedback(client, entity);
    }

    /** A settled final hit may draw over a visible death animation without revealing a hidden entity. */
    public static boolean feedback(Minecraft client, LivingEntity entity) {
        return client.player != null && client.level != null && entity.level() == client.level
                && !entity.isRemoved() && !entity.isSpectator()
                && (!entity.isInvisibleTo(client.player) || PillagerClient.revealed(client, entity))
                && client.level.hasChunkAt(entity.blockPosition()) && provider.entityVisible(client, entity)
                && (entity == client.player || PillagerClient.visible(client, entity.position(), entity));
    }

    public static boolean region(Minecraft client, Vec3 point) {
        return client.level != null && client.level.hasChunkAt(BlockPos.containing(point))
                && overviewVisible(client, point);
    }

    /** Read-only map projection. Never grant aiming, damage or interaction against unloaded chunks. */
    public static boolean overviewVisible(Minecraft client, Vec3 point) {
        return overviewVisible(client, point, -1);
    }

    /** Only the matching point in the server's live unit snapshot may bypass the terrain veil. */
    public static boolean overviewVisible(Minecraft client, Vec3 point, int actorId) {
        return client.level != null && client.player != null
                && client.level.getWorldBorder().isWithinBounds(BlockPos.containing(point))
                && (provider.regionVisible(client, point) || actorId >= 0 && MatchFog.revealedPoint(actorId, point))
                && PillagerClient.visible(client, point, null);
    }
}
