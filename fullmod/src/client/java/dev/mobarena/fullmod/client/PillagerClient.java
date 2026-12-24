package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.PillagerPackets;
import dev.mobarena.fullmod.ArenaGeometryPackets;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Pillager input reads the server resource projection; it never predicts ammunition or earns a round. */
public final class PillagerClient {
    static final int SALVO_SLOT = 5;
    static final String MAGAZINE = "pillager_magazine", SALVO = "pillager_salvo";
    private record Tracked(PillagerPackets.State state, double received) {}
    private record MaskLease(PillagerPackets.Mask mask, double until) {}
    private static final Map<Integer, Tracked> TRACKED = new LinkedHashMap<>();
    private static ClientLevel world;
    private static long revision;
    private static long smokeTick = -1;
    private static List<MaskLease> smokeMasks = List.of();

    private PillagerClient() {}

    static void receive(PillagerPackets.State state) {
        sameWorld();
        if (world == null || state.revision() != revision || state.tick() < 0 || state.entity() <= 0
                || state.uuid() == null || !Float.isFinite(state.nextShotBoost()) || state.nextShotBoost() < 0 || state.nextShotBoost() > 16) return;
        if (state.active() && (state.capacity() < 1 || state.capacity() > 4 || state.remaining() < 0 || state.remaining() > state.capacity()
                || state.reloadTicksLeft() < 0 || state.reloadTicksLeft() > 12000 || state.reloadTicks() < 0 || state.reloadTicks() > 12000
                || state.salvoCapacity() < 1 || state.salvoCapacity() > 4 || state.salvoRounds() < 0 || state.salvoRounds() > state.salvoCapacity()
                || state.salvoTicksLeft() < 0 || state.salvoTicksLeft() > 12000)) return;
        var entity = world.getEntity(state.entity());
        if (entity != null && !entity.getUUID().equals(state.uuid())) return;
        var previous = TRACKED.get(state.entity());
        if (previous != null && previous.state().uuid().equals(state.uuid()) && previous.state().tick() > state.tick()) return;
        if (TRACKED.size() >= 1024 && previous == null) TRACKED.remove(TRACKED.keySet().iterator().next());
        TRACKED.put(state.entity(), new Tracked(state, MatchClient.gameTime(world.getGameTime())));
    }

    static void receive(PillagerPackets.Smoke smoke) {
        sameWorld();
        var client = Minecraft.getInstance();
        if (world == null || client.player == null || smoke.revision() != revision || smoke.tick() < smokeTick
                || smoke.tick() < 0 || smoke.viewer() != client.player.getId() || !client.player.getUUID().equals(smoke.uuid())
                || smoke.masks().size() > 256) return;
        for (var mask : smoke.masks()) if (mask.actor() <= 0 || mask.serial() <= 0
                || !Double.isFinite(mask.x()) || Math.abs(mask.x()) > 30_000_000
                || !Double.isFinite(mask.y()) || Math.abs(mask.y()) > 30_000_000
                || !Double.isFinite(mask.z()) || Math.abs(mask.z()) > 30_000_000
                || !Float.isFinite(mask.radius()) || mask.radius() <= 0 || mask.radius() > 128
                || mask.remainingTicks() < 0 || mask.remainingTicks() > 12000) return;
        smokeTick = smoke.tick();
        smokeMasks = smoke.masks().stream().map(mask -> new MaskLease(mask, MatchClient.gameTime(world.getGameTime()) + mask.remainingTicks())).toList();
    }

    static void tick() {
        sameWorld();
        if (world == null) return;
        double now = MatchClient.gameTime(world.getGameTime());
        TRACKED.entrySet().removeIf(entry -> {
            var entity = world.getEntity(entry.getKey());
            return entity == null ? now - entry.getValue().received() > 200
                    : !entity.getUUID().equals(entry.getValue().state().uuid()) || !entity.isAlive();
        });
    }

    static void clear() {
        TRACKED.clear(); smokeMasks = List.of(); smokeTick = -1;
        world = Minecraft.getInstance().level; revision = ArenaCatalog.clientSnapshot().revision();
    }
    static void clear(int actor) {
        TRACKED.remove(actor);
        var player = Minecraft.getInstance().player;
        smokeMasks = player != null && player.getId() == actor ? List.of()
                : smokeMasks.stream().filter(lease -> lease.mask().actor() != actor).toList();
    }
    private static void sameWorld() {
        var next = Minecraft.getInstance().level;
        if (world != next || revision != ArenaCatalog.clientSnapshot().revision()) clear();
    }

    /** Renderer selection may animate an accepted shot, but never decrements the packet's ammunition. */
    public static String weaponSelector(int actor, int frame) { return weaponSelector(actor, frame, PlayerActions.shotEmpowered(actor)); }
    public static String weaponSelector(int actor, int frame, boolean empowered) {
        sameWorld();
        if (frame >= 0) {
            String prefix = PlayerActions.shotCannon(actor) ? empowered ? "cannon_finale_attack_" : "cannon_attack_"
                    : empowered ? "charged_attack_" : "attack_";
            return "weapon/pillager/" + prefix + Math.clamp(frame, 0, 5);
        }
        var tracked = TRACKED.get(actor);
        var entity = world == null ? null : world.getEntity(actor);
        if (tracked != null && tracked.state().active() && entity != null && entity.getUUID().equals(tracked.state().uuid())) {
            var state = tracked.state();
            if (state.salvo()) return "weapon/pillager/" + (state.salvoRounds() == 1 ? "cannon_finale" : "cannon");
            return "weapon/pillager/" + (state.remaining() == 0 ? "empty" : state.remaining() == 1 ? "finale" : "loaded");
        }
        var client = Minecraft.getInstance();
        var snapshot = client.player != null && client.player.getId() == actor ? ClientStats.current() : null;
        if (snapshot != null && snapshot.hero().equals("pillager")) for (var entry : snapshot.heroResources()) {
            if (entry.id().equals(SALVO)) return "weapon/pillager/" + (entry.value() == 1 ? "cannon_finale" : "cannon");
        }
        if (snapshot != null && snapshot.hero().equals("pillager")) for (var entry : snapshot.heroResources()) {
            if (entry.id().equals(MAGAZINE)) return "weapon/pillager/" + (entry.value() == 0 ? "empty" : entry.value() == 1 ? "finale" : "loaded");
        }
        return "weapon/pillager/idle";
    }

    public record AmmoView(int remaining, int capacity, boolean reloading, float reloadProgress, boolean salvo, boolean boosted) {}

    /** Server-synchronized overhead ammo display (4 chambers or 4 salvo shells) for any visible Pillager. */
    public static AmmoView ammoView(int actor) {
        return ammoView(actor, 0);
    }

    static AmmoView ammoView(int actor, float partial) {
        sameWorld();
        var tracked = TRACKED.get(actor);
        var entity = world == null ? null : world.getEntity(actor);
        if (tracked != null && tracked.state().active() && entity != null && entity.getUUID().equals(tracked.state().uuid())) {
            var s = tracked.state();
            if (s.salvo() && MatchClient.gameTime(world.getGameTime()) < tracked.received() + s.salvoTicksLeft()) {
                return new AmmoView(Math.clamp(s.salvoRounds(), 0, s.salvoCapacity()), Math.clamp(s.salvoCapacity(), 1, 4),
                        false, 0f, true, s.salvoRounds() == 1);
            }
            boolean reloading = s.remaining() == 0 && s.reloadTicks() > 0;
            float elapsed = (float) Math.max(0.0, MatchClient.gameTime(world.getGameTime()) - tracked.received()
                    + (MatchClient.paused() ? 0 : Math.clamp(partial, 0, 1)));
            float left = Math.max(0f, s.reloadTicksLeft() - elapsed);
            float progress = reloading ? Math.clamp(1f - left / Math.max(1f, s.reloadTicks()), 0f, 1f) : 0f;
            return new AmmoView(Math.clamp(s.remaining(), 0, s.capacity()), Math.clamp(s.capacity(), 1, 4),
                    reloading, progress, false, s.nextShotBoost() > 0.001f);
        }
        var client = Minecraft.getInstance();
        var snapshot = client.player != null && client.player.getId() == actor ? ClientStats.current() : null;
        if (snapshot != null && snapshot.hero().equals("pillager")) {
            for (var entry : snapshot.heroResources()) {
                if (entry.id().equals(SALVO) && entry.enabled() && entry.remainingTicks() > 0) {
                    int cap = Math.clamp(entry.segmentCount(), 1, 4);
                    return new AmmoView(Math.clamp((int) Math.round(entry.value()), 0, cap), cap, false, 0f, true, entry.value() <= 1.01);
                }
            }
            for (var entry : snapshot.heroResources()) {
                if (entry.id().equals(MAGAZINE)) {
                    int cap = Math.clamp(entry.segmentCount(), 1, 4);
                    int rem = Math.clamp((int) Math.round(entry.value()), 0, cap);
                    boolean reloading = entry.state().equals("reload") && entry.durationTicks() > 0;
                    float progress = reloading ? Math.clamp(1f - entry.remainingTicks() / (float) entry.durationTicks(), 0f, 1f) : 0f;
                    return new AmmoView(rem, cap, reloading, progress, false, entry.ready());
                }
            }
        }
        return null;
    }

    public static boolean pillager() {
        return SkeletonClient.active() && SkeletonClient.hero().equals("pillager");
    }

    public static boolean deployed() {
        if (!pillager()) return false;
        sameWorld();
        var client = Minecraft.getInstance();
        var tracked = client.player == null ? null : TRACKED.get(client.player.getId());
        if (tracked != null && tracked.state().active() && tracked.state().uuid().equals(client.player.getUUID()))
            return tracked.state().salvo() && MatchClient.gameTime(world.getGameTime()) < tracked.received() + tracked.state().salvoTicksLeft();
        var snapshot = ClientStats.current();
        return snapshot != null && snapshot.synced() && snapshot.heroResources().stream()
                .anyMatch(entry -> entry.id().equals(SALVO) && entry.enabled() && entry.remainingTicks() > 0);
    }

    /** Exact private cloud leases already include server-side source, layer, status and spell-block checks. */
    static boolean visible(Minecraft client, Vec3 point, LivingEntity target) {
        sameWorld();
        if (!SkeletonClient.active() || client.player == null || client.level == null || smokeMasks.isEmpty()) return true;
        double tick = MatchClient.gameTime(client.level.getGameTime());
        var viewer = ClientArenaGeometry.actor(client.player);
        double viewerSurface = viewer == null ? client.player.getY() : viewer.surfaceY();
        for (var lease : smokeMasks) {
            if (lease.until() <= tick) continue;
            var cloud = lease.mask();
            var center = new Vec3(cloud.x(), cloud.y(), cloud.z());
            double radius = cloud.radius();
            if (Math.abs(viewerSurface - cloud.y()) > ArenaGeometryPackets.LAYER_TOLERANCE
                    || client.player.position().subtract(center).horizontalDistanceSqr() > radius * radius) continue;
            if (point.subtract(center).horizontalDistanceSqr() > radius * radius) return false;
            if (target != null) {
                var projection = ClientArenaGeometry.actor(target);
                if (projection != null && Math.abs(projection.surfaceY() - cloud.y()) > ArenaGeometryPackets.LAYER_TOLERANCE) return false;
            }
        }
        return true;
    }

    /** Both reveals are connection-private and are revoked as soon as their server projection expires. */
    public static boolean revealed(Minecraft client, LivingEntity target) {
        return SkeletonClient.active() && (MatchFog.revealed(target) || ClientStatusCounts.privateOmenAuthorized(target))
                && visible(client, target.position(), target);
    }

    static boolean toggle(int slot) {
        if (!pillager() || slot != SALVO_SLOT) return false;
        // This is a key-press toggle, with no held preview or release that could accidentally fire twice.
        if (deployed() || ClientControl.allowsCast()) SkeletonClient.send(Wire.CAST_RELEASE_MANUAL, slot);
        return true;
    }

    static boolean leftClick(Minecraft client) {
        if (!deployed()) return false;
        if (ClientControl.allowsAttack()
                && (!MobaCamera.active() || !CombatPanels.pointerOverPanel())) {
            SkeletonClient.selectWeapon(client);
            SkeletonClient.send(Wire.PILLAGER_FIRE, SALVO_SLOT);
        }
        return true;
    }
}
