package dev.mobarena.fullmod.vfx.presets;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.vfx.core.VfxInstance;
import dev.mobarena.fullmod.vfx.core.VfxManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One emitter per affected target, refreshed only by the server's passive wither layers. */
public final class WitherSoot {
    private static final int MAX_WISPS = 4;
    private static final Map<Integer, WitherSoot> ACTIVE = new HashMap<>();
    private final List<VfxInstance> wisps = new ArrayList<>(MAX_WISPS);
    private LivingEntity anchor;
    private long until, next;
    private int sequence;

    private WitherSoot() {}

    public static boolean fx(Wire.Fx fx) {
        if (fx.kind().equals("status_end:wither_skeleton_soot")) {
            endActor(fx.owner());
            return true;
        }
        if (!fx.kind().equals("status:wither_skeleton_soot")) return false;
        var level = Minecraft.getInstance().level;
        if (level == null || fx.duration() <= 0) endActor(fx.owner());
        else ACTIVE.computeIfAbsent(fx.owner(), ignored -> new WitherSoot()).until =
                MatchClient.gameTime(level.getGameTime()) + fx.duration();
        return true;
    }

    public static void tick() {
        if (ACTIVE.isEmpty()) return;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            clear();
            return;
        }
        long clock = MatchClient.gameTime(client.level.getGameTime());
        ACTIVE.forEach((id, smoke) -> {
            var entity = client.level.getEntity(id);
            if (clock >= smoke.until || !(entity instanceof LivingEntity target)
                    || !CombatVisibility.entity(client, target)
                    || target == client.getCameraEntity() && client.options.getCameraType().isFirstPerson()) {
                // A replay may precede the entity spawn. Never draw at the packet's last position.
                smoke.cancel();
                return;
            }
            if (smoke.anchor != target) {
                smoke.cancel();
                smoke.anchor = target;
            }
            if (clock >= smoke.next) {
                smoke.wisps.removeIf(wisp -> !wisp.isAlive());
                float remaining = (float) EngineClock.ticksToSeconds(smoke.until - clock, client.level);
                if (remaining >= 0.16F || smoke.wisps.isEmpty()) smoke.emit(target, Math.min(remaining, WitherSkeletonVfx.seconds("smokeLife")));
                smoke.next = clock + EngineClock.msToTicks(Math.round(1000 * WitherSkeletonVfx.seconds("smokeInterval")), client.level);
            }
        });
        ACTIVE.values().removeIf(smoke -> clock >= smoke.until);
    }

    private void emit(LivingEntity target, float duration) {
        if (wisps.size() >= MAX_WISPS) wisps.removeFirst().cancel();
        int index = sequence++;
        double angle = target.getId() * 0.83 + index * 2.40;
        double radius = Math.clamp(target.getBbWidth() * 0.58, 0.28, 0.78);
        double height = target.getBbHeight() * (0.38 + 0.09 * (index % 3));
        VfxInstance wisp = new VfxInstance("wither_skeleton_soot", target.position(), 0, 0,
                List.of(WitherSkeletonVfx.sootWisp(duration, index))).withOwner(target.getId());
        wisp.withDynamicAnchor(() -> {
            if (Minecraft.getInstance().level != target.level() || !target.isAlive()
                    || !CombatVisibility.entity(Minecraft.getInstance(), target)) {
                wisp.cancel();
                return null;
            }
            float partial = MatchClient.paused() ? 0 : Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            double age = wisp.ageSeconds() + EngineClock.ticksToSeconds(partial, target.level());
            double curl = angle + 0.38 * Math.sin(age * 5 + index);
            Vec3 at = target.getPosition(partial).add(Math.cos(curl) * radius, height + age * 1.18, Math.sin(curl) * radius);
            return new VfxInstance.AnchorPose(at, 0, 0);
        });
        wisps.add(VfxManager.getInstance().spawn(wisp));
    }

    private void cancel() {
        wisps.forEach(VfxInstance::cancel);
        wisps.clear();
        anchor = null;
        next = 0;
    }

    public static void endActor(int targetId) {
        var smoke = ACTIVE.remove(targetId);
        if (smoke != null) smoke.cancel();
    }

    public static void clear() {
        ACTIVE.values().forEach(WitherSoot::cancel);
        ACTIVE.clear();
    }
}
