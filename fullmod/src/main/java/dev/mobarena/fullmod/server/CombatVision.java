package dev.mobarena.fullmod.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Optional arena visibility rules, in addition to mandatory loaded-chunk and native invisibility checks. */
public final class CombatVision {
    public interface Provider {
        boolean canSee(ServerPlayer viewer, LivingEntity target);
        boolean canExplore(ServerPlayer viewer, Vec3 point);
    }
    private static final Provider DEFAULT = new Provider() {
        @Override public boolean canSee(ServerPlayer viewer, LivingEntity target) { return true; }
        @Override public boolean canExplore(ServerPlayer viewer, Vec3 point) { return true; }
    };
    private static Provider provider = DEFAULT;
    private CombatVision() {}
    public static void install(Provider replacement) { provider = replacement == null ? DEFAULT : replacement; }
    public static boolean entity(ServerPlayer viewer, LivingEntity target) { return !ArenaStealth.hiddenFrom(viewer, target)
            && provider.canSee(viewer, target) && PillagerRuntime.canSee(viewer, target); }
    public static boolean region(ServerPlayer viewer, Vec3 point) { return provider.canExplore(viewer, point) && PillagerRuntime.canExplore(viewer, point); }
    public static void reset() { provider = DEFAULT; }
}
