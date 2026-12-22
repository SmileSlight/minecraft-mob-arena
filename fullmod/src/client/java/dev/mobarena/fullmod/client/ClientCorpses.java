package dev.mobarena.fullmod.client;

import com.mojang.math.Axis;
import dev.mobarena.fullmod.CorpsePackets;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.visual.MatchDistantUnits;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Cosmetic render recipes only. No corpse is added to ClientLevel, ticked, selected, damaged or collided with. */
public final class ClientCorpses {
    private static final Logger LOG = LoggerFactory.getLogger("MobArena/Corpses");
    private static final int MAX_MOBS = 64, MAX_PLAYERS = 256;
    private static final int MAX_TOTAL_CUBES = 65536;
    private static final Map<UUID, Entry> ENTRIES = new LinkedHashMap<>();
    private static final HeroRevival REVIVAL = new HeroRevival();
    private static ClientLevel world;
    private static Object connection;
    private static ArenaCatalog.Snapshot catalog;
    private static long ticks, nextWarning;
    private static boolean initialized;

    private static final class Entry {
        final CorpsePackets.Add seed;
        final int visualId;
        final long started;
        final String outfit;
        String motion;
        MotionPose settled;
        boolean submitted;
        long received;
        LivingEntityRenderState state;
        MatchDistantUnits.Appearance unit;
        CorpseCommands commands;
        CompletableFuture<Optional<PlayerSkin>> skin;
        boolean failed;
        long retryAfter;
        Entry(CorpsePackets.Add value) {
            seed = value; visualId = -1 - (int)(value.serial() & 0x3fffffffL); received = ticks;
            started = MatchClient.visualNanos(System.nanoTime());
            if (value.player() && !value.hero().isEmpty() && !value.mountDismounted())
                motion = value.hero().equals("ender_dragon") && !value.dragonHover()
                        ? "ender_dragon_grounded" : value.hero();
            outfit = motion == null ? null : HeroSkins.skin(value.entity());
        }
        double elapsed() { return seed.elapsedTicks() + Math.max(0, ticks - received); }
    }
    private ClientCorpses() {}

    static void init() {
        if (initialized) return;
        initialized = true;
        ClientPlayNetworking.registerGlobalReceiver(CorpsePackets.Add.TYPE, (value, context) -> receive(context.client(), value));
        ClientPlayNetworking.registerGlobalReceiver(CorpsePackets.Remove.TYPE, (value, context) -> remove(context.client(), value));
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, level) -> reset(client, level));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> reset(client, null)));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            bind(client);
            if (MatchClient.paused()) return;
            ticks++;
            if (world != null) REVIVAL.update(MatchClient.state(), MatchClient.visualNanos(System.nanoTime()), id -> {
                var player = world.getPlayerByUUID(id);
                if (player == null || !CombatVisibility.entity(client, player)
                        || !HeroAppearance.all().containsKey(player.getId())) return false;
                MotionLocomotion.revive(player.getId(), id);
                return true;
            });
            ENTRIES.values().removeIf(entry -> !entry.seed.player() && entry.elapsed() >= entry.seed.holdTicks() + entry.seed.sinkTicks());
        });
        WorldRenderEvents.BEFORE_ENTITIES.register(ClientCorpses::render);
    }

    private static void reset(Minecraft client, ClientLevel level) {
        ENTRIES.clear();
        REVIVAL.clear();
        world = level; connection = client.getConnection(); catalog = ArenaCatalog.clientSnapshot();
    }
    private static void bind(Minecraft client) {
        if (world != client.level || connection != client.getConnection() || catalog != ArenaCatalog.clientSnapshot()) reset(client, client.level);
    }

    private static void receive(Minecraft client, CorpsePackets.Add value) {
        bind(client);
        if (world == null || !world.dimension().identifier().equals(value.dimension()) || value.revision() != catalog.revision()) return;
        var before = ENTRIES.get(value.subject());
        if (before != null && before.seed.serial() >= value.serial()) return;
        var entry = new Entry(value);
        ENTRIES.put(value.subject(), entry);
        trim(value.player());
        try { prepareState(client, entry); }
        catch (RuntimeException failure) { warn(failure); }
    }
    private static void remove(Minecraft client, CorpsePackets.Remove value) {
        bind(client);
        // The reliable play stream is ordered. Remove also hides out-of-range
        // leases; do not tombstone a serial which is valid again after re-entry.
        var before = ENTRIES.get(value.subject());
        if (before != null && before.seed.serial() <= value.serial()) {
            ENTRIES.remove(value.subject());
            // A match lease can leave the observer's range before its owner
            // respawns. Only the scoreboard can confirm that transition.
            if (!MatchClient.state().has("room") && before.seed.player() && !before.seed.hero().isEmpty()) {
                var player = world.getPlayerByUUID(value.subject());
                if (player != null && CombatVisibility.entity(client, player)
                        && before.seed.hero().equals(HeroAppearance.all().get(player.getId())))
                    MotionLocomotion.revive(player.getId(), value.subject());
            }
        }
    }
    private static void trim(boolean players) {
        int count = 0;
        for (var value : ENTRIES.values()) if (value.seed.player() == players) count++;
        int maximum = players ? MAX_PLAYERS : MAX_MOBS;
        for (var iterator = ENTRIES.values().iterator(); count > maximum && iterator.hasNext();) {
            var value = iterator.next();
            if (value.seed.player() == players) { iterator.remove(); count--; }
        }
    }

    /** Keep the authorized seed across a resource reload; rebuild all atlas/model-dependent recipes. */
    public static void resourceReload() {
        for (var entry : ENTRIES.values()) {
            entry.commands = null;
            entry.state = null;
            entry.settled = null;
            entry.failed = false;
            entry.skin = null;
            entry.retryAfter = ticks + 1;
        }
    }

    public static boolean hideNative(Entity entity) {
        var entry = ENTRIES.get(entity.getUUID());
        return world == entity.level() && entry != null && entry.seed.entity() == entity.getId()
                && (entry.commands != null || entry.submitted) && !entity.isAlive();
    }

    private static void prepareState(Minecraft client, Entry entry) {
        if (entry.state != null || entry.unit != null || entry.motion != null || world == null) return;
        var value = entry.seed;
        LivingEntity proxy;
        if (value.player()) {
            if (entry.skin == null) entry.skin = client.getSkinManager().get(value.profile());
            if (!entry.skin.isDone()) return;
            PlayerSkin skin = (entry.skin.isCompletedExceptionally() ? Optional.<PlayerSkin>empty() : entry.skin.getNow(Optional.empty()))
                    .orElseGet(() -> client.getSkinManager().createLookup(value.profile(), false).get());
            proxy = new RemotePlayer(world, value.profile()) {
                @Override public PlayerSkin getSkin() { return skin; }
            };
        } else {
            var type = BuiltInRegistries.ENTITY_TYPE.getValue(value.entityType());
            if (type == null || !(type.create(world, EntitySpawnReason.LOAD) instanceof LivingEntity living)) return;
            proxy = living;
        }
        // Detached, unticked data source for native extraction, never a world/combat entity.
        proxy.setSilent(true);
        proxy.setId(value.entity()); proxy.setUUID(value.subject());
        proxy.setPos(value.x(), value.y(), value.z());
        proxy.setYRot(value.yaw()); proxy.setXRot(value.pitch());
        proxy.yBodyRot = proxy.yBodyRotO = value.bodyYaw();
        proxy.yHeadRot = proxy.yHeadRotO = value.headYaw();
        proxy.tickCount = value.age();
        proxy.getEntityData().assignValues(value.metadata().packedItems());
        // Recover the match look from death metadata even if the host mob is no longer tracked.
        if (!value.player() && (entry.unit = MatchDistantUnits.appearance(proxy)) != null) return;
        for (var item : value.equipment().getSlots()) proxy.setItemSlot(item.getFirst(), item.getSecond().copy());
        try (var scope = CorpseCaptureScope.enter(value, entry.visualId)) {
            var extracted = client.getEntityRenderDispatcher().extractEntity(proxy, 0);
            if (!(extracted instanceof LivingEntityRenderState state)) return;
            state.deathTime = 20; state.hasRedOverlay = false;
            state.ageInTicks = value.age(); state.walkAnimationSpeed = 0;
            state.isAutoSpinAttack = false; state.isInvisible = false; state.isInvisibleToPlayer = false;
            state.nameTag = null; state.nameTagAttachment = null; state.leashStates = null;
            state.shadowPieces.clear(); state.shadowRadius = 0;
            state.displayFireAnimation = false; state.outlineColor = 0; state.passengerOffset = null;
            if (state instanceof AvatarRenderState avatar) { avatar.id = entry.visualId; avatar.arrowCount = 0; avatar.stingerCount = 0; }
            entry.state = state;
        }
    }

    private static int cubeCount() {
        int count = 0;
        for (var value : ENTRIES.values()) if (value.commands != null) count += value.commands.cubeCount();
        return count;
    }

    /** Play the hero death take at its own frame rate. The native death roll
     * would rotate the whole already-posed skeleton a second time. */
    private static boolean renderHero(WorldRenderContext context, Entry entry, Vec3 eye) {
        var seed = entry.seed;
        double age = seed.elapsedTicks() / (double)EngineClock.tickRate(world)
                + Math.max(0L, MatchClient.visualNanos(System.nanoTime()) - entry.started) / 1_000_000_000d;
        var pose = entry.settled != null ? entry.settled : MotionPose.sampleDeath(entry.motion, (float)age);
        if (pose == null) return false;
        // All authored deaths are shorter than three seconds. Reuse the
        // terminal skeleton until the server removes this body at respawn.
        if (age >= 3) entry.settled = pose;
        // Bring an airborne victim to its captured ground while it collapses.
        double y = seed.y() + (seed.groundY() - seed.y()) * Math.min(1, age * 2);
        float scale = MotionRenderer.worldScale(entry.motion);
        int light = LevelRenderer.getLightColor(world, BlockPos.containing(seed.x(), y + .5, seed.z()));
        var poses = context.matrices();
        poses.pushPose();
        try {
            poses.translate(seed.x() - eye.x, y - eye.y, seed.z() - eye.z);
            poses.mulPose(Axis.YP.rotationDegrees(180F - seed.bodyYaw()));
            poses.scale(-scale, -scale, scale);
            poses.translate(0, -1.501, 0);
            return MotionRenderer.submit(context.commandQueue(), poses, pose, entry.outfit, light,
                    OverlayTexture.NO_OVERLAY, -1, 0, 0, false);
        } finally {
            poses.popPose();
        }
    }

    private static void render(WorldRenderContext context) {
        var client = Minecraft.getInstance();
        bind(client);
        if (world == null || client.player == null) return;
        var eye = context.worldState().cameraRenderState.pos;
        for (var entry : List.copyOf(ENTRIES.values())) {
            var value = entry.seed;
            double elapsed = entry.elapsed();
            if (!value.player() && elapsed >= value.holdTicks() + value.sinkTicks()) continue;
            Vec3 origin = new Vec3(value.x(), value.y(), value.z());
            if (origin.distanceToSqr(eye) > 96 * 96) continue;
            try {
                if (entry.motion != null) {
                    try {
                        entry.submitted = renderHero(context, entry, eye);
                        if (entry.submitted) continue;
                    } catch (RuntimeException failure) {
                        warn(failure);
                    }
                    // Preserve detached vanilla rendering for unsupported
                    // costumes, unmounted riders and unavailable assets.
                    entry.motion = null;
                    entry.submitted = false;
                }
                if (entry.unit != null) {
                    double fall = Math.min(1, elapsed / 10);
                    double sink = Math.clamp((elapsed - value.holdTicks()) / value.sinkTicks(), 0, 1);
                    MatchDistantUnits.fallen(context, entry.unit,
                            origin.add(0, (value.groundY() - value.y()) * fall, 0), value.yaw(), fall, sink);
                    continue;
                }
                if (entry.commands == null && !entry.failed && ticks >= entry.retryAfter) {
                    entry.retryAfter = ticks + 20;
                    prepareState(client, entry);
                    if (entry.state == null) continue;
                    var captured = new CorpseCommands();
                    try (var scope = CorpseCaptureScope.enter(value, entry.visualId)) {
                        client.getEntityRenderDispatcher().submit(entry.state, context.worldState().cameraRenderState,
                                0, 0, 0, new com.mojang.blaze3d.vertex.PoseStack(), captured);
                    }
                    if (captured.empty()) { entry.failed = true; continue; }
                    // Prefer persistent player bodies over short-lived monster geometry.
                    if (value.player() && cubeCount() + captured.cubeCount() > MAX_TOTAL_CUBES)
                        for (var other : ENTRIES.values()) {
                            if (other.seed.player() || other.commands == null) continue;
                            other.commands = null; other.retryAfter = ticks + 40;
                            if (cubeCount() + captured.cubeCount() <= MAX_TOTAL_CUBES) break;
                        }
                    if (cubeCount() + captured.cubeCount() > MAX_TOTAL_CUBES) continue;
                    entry.commands = captured;
                    entry.state = null;
                }
                if (entry.commands == null) continue;
                double fall = Math.min(1, elapsed / 10);
                double y = value.y() + (value.groundY() - value.y()) * fall;
                if (!value.player()) {
                    double sinking = Math.clamp((elapsed - value.holdTicks()) / value.sinkTicks(), 0, 1);
                    y -= sinking * 4;
                }
                entry.commands.submit(context.commandQueue(), context.matrices(), value.x() - eye.x, y - eye.y, value.z() - eye.z);
            } catch (RuntimeException failure) { entry.failed = true; entry.state = null; entry.commands = null; warn(failure); }
        }
    }

    private static void warn(RuntimeException failure) {
        if (ticks < nextWarning) return;
        nextWarning = ticks + 200;
        LOG.warn("A cosmetic corpse could not be detached; native gameplay is unchanged", failure);
    }
}
