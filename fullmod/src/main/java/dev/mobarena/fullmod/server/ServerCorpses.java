package dev.mobarena.fullmod.server;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.PropertyMap;
import com.mojang.datafixers.util.Pair;
import dev.mobarena.fullmod.CorpsePackets;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.HeroHover;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Pure presentation leases; native death, drops, experience, collision and AI are untouched. */
public final class ServerCorpses {
    private static final Logger LOG = LoggerFactory.getLogger("MobArena/Corpses");
    private static final int MAX_MOBS = 512;
    private static final int MAX_OFFLINE_PLAYERS = 128;
    private static final int MAX_PENDING = 1024;
    private static final int HOLD_TICKS = 40, SINK_TICKS = 24;
    private static final double VIEW_DISTANCE_SQUARED = 96 * 96;
    private static final Map<UUID, Lease> LEASES = new LinkedHashMap<>();
    private static final Map<UUID, PendingEquipment> PENDING = new HashMap<>();
    private static MinecraftServer running;
    private static boolean initialized;
    private static long sequence, nextWarningTick;

    private record PendingEquipment(int entity, long tick, List<Pair<EquipmentSlot, ItemStack>> slots) {}
    private static final class Lease {
        final CorpsePackets.Add snapshot;
        final MatchRoom room;
        final boolean publicDeath;
        final Set<UUID> privateAudience;
        final Set<UUID> audience = new HashSet<>();
        long lastObserved;
        Lease(CorpsePackets.Add snapshot, MatchRoom room, boolean publicDeath, Set<UUID> privateAudience, long rawTick) {
            this.snapshot = snapshot;
            this.room = room;
            this.publicDeath = publicDeath;
            this.privateAudience = Set.copyOf(privateAudience);
            this.lastObserved = rawTick;
        }
        long elapsed(long rawTick) {
            // A dead mob can already have despawned by replay time. Retain the owning clock only.
            return (room == null ? rawTick : room.localTime(rawTick)) - snapshot.deathTick();
        }
    }

    private ServerCorpses() {}

    /** Register before ArenaServer's AFTER_DEATH handler, which clears hero form/status state. */
    public static void init() {
        if (initialized) return;
        initialized = true;
        ServerLifecycleEvents.SERVER_STARTED.register(server -> running = server);
        // Snapshot equipment before native death drops clear inventory. This listener
        // always allows death; a lease is only published by the real AFTER_DEATH event.
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            try {
                if (eligible(entity) && entity.level() instanceof ServerLevel level
                        && (PENDING.size() < MAX_PENDING || PENDING.containsKey(entity.getUUID())))
                    PENDING.put(entity.getUUID(), new PendingEquipment(entity.getId(), clock(level.getServer()), equipment(entity)));
            } catch (RuntimeException failure) { warn("equipment capture", failure); }
            return true;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            try { capture(entity); }
            catch (RuntimeException failure) { PENDING.remove(entity.getUUID()); warn("death capture", failure); }
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> remove(player.getUUID(), player.level().getServer()));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            remove(player.getUUID(), destination.getServer());
            forgetViewer(player.getUUID());
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (server.getPlayerList().getPlayer(handler.player.getUUID()) == handler.player && handler.player.isAlive()
                    && !MatchParticipant.waiting(handler.player))
                remove(handler.player.getUUID(), server);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            // A disconnected dead owner retains only the bounded UUID/dimension seed.
            forgetViewer(handler.player.getUUID());
            PENDING.remove(handler.player.getUUID());
            trimOfflinePlayers(server);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            running = server;
            long now = clock(server);
            PENDING.entrySet().removeIf(entry -> entry.getValue().tick < now);
            for (var lease : List.copyOf(LEASES.values()))
                if (expired(lease, server, now)) remove(lease.snapshot.subject(), server);
            if (server.getTickCount() % EngineClock.targetTps() == 0) tick(server, now);
        });
        ArenaCatalog.onChange(snapshot -> reset(running));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> reset(server));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { LEASES.clear(); PENDING.clear(); running = null; nextWarningTick = 0; });
    }

    private static boolean eligible(LivingEntity entity) {
        return !MatchUnits.building(entity) && !MatchVision.isWard(entity)
                && !ArenaSummons.decoy(entity) && (entity instanceof ServerPlayer || entity instanceof Mob);
    }

    static void matchDeath(ServerPlayer player) {
        try { capture(player); }
        catch (RuntimeException failure) { warn("match death capture", failure); }
    }

    /** Bot seats reuse their UUID. Late cleanup must never remove the next body's snapshot. */
    static void removeBot(ServerPlayer bot) {
        if (!(bot instanceof MatchBot)) return;
        UUID subject = bot.getUUID();
        PENDING.computeIfPresent(subject, (id, pending) -> pending.entity() == bot.getId() ? null : pending);
        var lease = LEASES.get(subject);
        if (lease != null && lease.snapshot.entity() == bot.getId()) remove(subject, bot.level().getServer());
    }

    private static void capture(LivingEntity dead) {
        if (!eligible(dead) || !(dead.level() instanceof ServerLevel level)) return;
        MinecraftServer server = level.getServer();
        running = server;
        long now = clock(server);
        UUID subject = dead.getUUID();
        boolean player = dead instanceof ServerPlayer;
        String hero = player && ArenaServer.active((ServerPlayer) dead) ? ArenaServer.heroId((ServerPlayer) dead) : "";
        HeroHover hover = hero.isEmpty() ? null : HeroHover.read(ArenaCatalog.snapshot().hero(hero));
        boolean dragonHover = hover != null && hover.enabled()
                && (hover.requiredBuff().isEmpty() || ArenaStatuses.stacks(dead, hover.requiredBuff()) > 0)
                && (hover.disabledBuff().isEmpty() || ArenaStatuses.stacks(dead, hover.disabledBuff()) == 0);
        boolean dismounted = ArenaStatuses.stacks(dead, "horse_dismounted_v6") > 0;
        var metadata = dead.getEntityData().getNonDefaultValues();
        var values = new ArrayList<SynchedEntityData.DataValue<?>>();
        if (metadata != null) for (var value : metadata) values.add(copy(value));
        PendingEquipment pending = PENDING.remove(subject);
        var slots = pending != null && pending.entity == dead.getId() && pending.tick == now ? pending.slots : equipment(dead);
        MatchRoom room = MatchRooms.arena(dead);
        long deathTick = room == null ? now : room.localTime(now);
        var snapshot = new CorpsePackets.Add(nextSerial(), ArenaCatalog.snapshot().revision(), subject, dead.getId(),
                BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()), level.dimension().identifier(),
                player ? ((ServerPlayer) dead).getGameProfile().name() : "", player, hero, dragonHover, dismounted,
                dead.getX(), dead.getY(), dead.getZ(), ground(level, dead), dead.getYRot(), dead.getXRot(), dead.yBodyRot, dead.yHeadRot,
                deathTick, Math.max(0, dead.tickCount), EngineClock.legacyTicksToEngine(HOLD_TICKS), EngineClock.legacyTicksToEngine(SINK_TICKS), 0,
                new ClientboundSetEntityDataPacket(dead.getId(), List.copyOf(values)),
                new ClientboundSetEquipmentPacket(dead.getId(), slots), player ? profile((ServerPlayer) dead) : null);
        if (!CorpsePackets.fits(snapshot, level.registryAccess())) {
            warn("snapshot budget", null);
            return;
        }
        // Native invisibility is frozen as a privacy decision. Reveals belong only
        // to the original authorized viewer and never make this a public death.
        boolean publicDeath = !dead.isInvisible() && !ArenaStatuses.has(dead, "invisible") && !ArenaStatuses.has(dead, "camouflage");
        var initial = new HashSet<UUID>();
        var tracked = PlayerLookup.tracking(dead);
        for (var viewer : server.getPlayerList().getPlayers()) {
            if (viewer == dead || tracked.contains(viewer) && viewer.level() == level
                    && (!dead.isInvisibleTo(viewer) || PillagerRuntime.revealed(viewer, dead))
                    && CombatVision.entity(viewer, dead)) initial.add(viewer.getUUID());
        }
        remove(subject, server);
        var lease = new Lease(snapshot, room, publicDeath, initial, now);
        LEASES.put(subject, lease);
        trimMobs(server);
        trimOfflinePlayers(server);
        if (LEASES.get(subject) != lease) return;
        for (UUID viewerId : initial) {
            var viewer = server.getPlayerList().getPlayer(viewerId);
            if (viewer != null && visible(viewer, lease)) sendAdd(viewer, lease, now);
        }
    }

    private static <T> SynchedEntityData.DataValue<T> copy(SynchedEntityData.DataValue<T> value) {
        return new SynchedEntityData.DataValue<>(value.id(), value.serializer(), value.serializer().copy(value.value()));
    }

    private static List<Pair<EquipmentSlot, ItemStack>> equipment(LivingEntity entity) {
        var slots = new ArrayList<Pair<EquipmentSlot, ItemStack>>(EquipmentSlot.VALUES.size());
        for (var slot : EquipmentSlot.VALUES) slots.add(Pair.of(slot, entity.getItemBySlot(slot).copy()));
        return List.copyOf(slots);
    }

    private static GameProfile profile(ServerPlayer player) {
        var profile = player.getGameProfile();
        // These are the same public identity/texture properties used by native PlayerInfo.
        return new GameProfile(profile.id(), profile.name(), new PropertyMap(ImmutableMultimap.copyOf(profile.properties())));
    }

    private static double ground(ServerLevel level, LivingEntity entity) {
        Vec3 feet = entity.position();
        if (!level.hasChunkAt(BlockPos.containing(feet))) return feet.y;
        var hit = level.clip(new ClipContext(feet.add(0, .05, 0), feet.add(0, -8, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        return hit.getType() == HitResult.Type.MISS ? feet.y : hit.getLocation().y;
    }

    private static boolean visible(ServerPlayer viewer, Lease lease) {
        var value = lease.snapshot;
        boolean deadSelf = viewer.getUUID().equals(value.subject()) && !viewer.isAlive()
                && viewer.connection != null && viewer.connection.player == viewer
                && viewer.level().getServer().getPlayerList().getPlayer(viewer.getUUID()) == viewer;
        if (viewer.isRemoved() && !deadSelf || viewer.hasDisconnected()
                || !ServerPlayNetworking.canSend(viewer, CorpsePackets.Add.TYPE)
                || !ServerPlayNetworking.canSend(viewer, CorpsePackets.Remove.TYPE)
                || !viewer.level().dimension().identifier().equals(value.dimension())
                || !lease.publicDeath && !lease.privateAudience.contains(viewer.getUUID())) return false;
        Vec3 at = new Vec3(value.x(), value.y(), value.z());
        return viewer.level().hasChunkAt(BlockPos.containing(at)) && viewer.distanceToSqr(at) <= VIEW_DISTANCE_SQUARED
                && (viewer.getUUID().equals(value.subject()) || CombatVision.region(viewer, at));
    }

    /** Called after vanilla's world-ready acknowledgement; replays a complete current visual snapshot. */
    public static void replay(ServerPlayer viewer) {
        MinecraftServer server = viewer.level().getServer();
        if (server.getPlayerList().getPlayer(viewer.getUUID()) != viewer || viewer.connection.player != viewer) return;
        long now = clock(server);
        for (var lease : List.copyOf(LEASES.values())) {
            try {
                if (!expired(lease, server, now) && visible(viewer, lease)) sendAdd(viewer, lease, now);
            } catch (RuntimeException failure) { warn("ready replay", failure); }
        }
    }

    private static void tick(MinecraftServer server, long now) {
        for (var lease : List.copyOf(LEASES.values())) {
            try {
                if (expired(lease, server, now)) { remove(lease.snapshot.subject(), server); continue; }
                for (UUID viewerId : Set.copyOf(lease.audience)) {
                    var viewer = server.getPlayerList().getPlayer(viewerId);
                    if (viewer != null && visible(viewer, lease)) continue;
                    lease.audience.remove(viewerId);
                    if (viewer != null) sendRemove(viewer, lease.snapshot);
                }
                for (var viewer : server.getPlayerList().getPlayers())
                    if (!lease.audience.contains(viewer.getUUID()) && visible(viewer, lease)) sendAdd(viewer, lease, now);
            } catch (RuntimeException failure) {
                remove(lease.snapshot.subject(), server);
                warn("audience update", failure);
            }
        }
        trimOfflinePlayers(server);
    }

    private static boolean expired(Lease lease, MinecraftServer server, long now) {
        var value = lease.snapshot;
        if (value.revision() != ArenaCatalog.snapshot().revision() || lease.room != null && !lease.room.active()) return true;
        if (!value.player()) return lease.elapsed(now) >= value.holdTicks() + value.sinkTicks();
        var owner = MatchRooms.actor(server, value.subject());
        if (owner instanceof MatchBot && owner.getId() != value.entity()) return true;
        return owner != null && (owner.isAlive() && !MatchParticipant.waiting(owner)
                || !owner.level().dimension().identifier().equals(value.dimension()));
    }

    private static void sendAdd(ServerPlayer viewer, Lease lease, long now) {
        try {
            int elapsed = (int)Math.clamp(lease.elapsed(now), 0L, Integer.MAX_VALUE);
            ServerPlayNetworking.send(viewer, lease.snapshot.withElapsedTicks(elapsed));
            lease.audience.add(viewer.getUUID());
            lease.lastObserved = now;
        } catch (RuntimeException failure) { warn("snapshot send", failure); }
    }

    private static void sendRemove(ServerPlayer viewer, CorpsePackets.Add snapshot) {
        try {
            if (!viewer.hasDisconnected() && ServerPlayNetworking.canSend(viewer, CorpsePackets.Remove.TYPE))
                ServerPlayNetworking.send(viewer, new CorpsePackets.Remove(snapshot.subject(), snapshot.serial()));
        } catch (RuntimeException failure) { warn("removal send", failure); }
    }

    private static void remove(UUID subject, MinecraftServer server) {
        Lease lease = LEASES.remove(subject);
        if (lease == null || server == null) return;
        for (UUID viewerId : lease.audience) {
            var viewer = server.getPlayerList().getPlayer(viewerId);
            if (viewer != null) sendRemove(viewer, lease.snapshot);
        }
    }

    private static void forgetViewer(UUID viewer) { for (var lease : LEASES.values()) lease.audience.remove(viewer); }

    private static void trimMobs(MinecraftServer server) {
        long count = LEASES.values().stream().filter(lease -> !lease.snapshot.player()).count();
        if (count <= MAX_MOBS) return;
        for (var lease : List.copyOf(LEASES.values())) {
            if (lease.snapshot.player()) continue;
            remove(lease.snapshot.subject(), server);
            if (--count <= MAX_MOBS) break;
        }
    }

    private static void trimOfflinePlayers(MinecraftServer server) {
        var offline = LEASES.values().stream().filter(lease -> lease.snapshot.player()
                        && MatchRooms.actor(server, lease.snapshot.subject()) == null)
                .sorted(Comparator.comparingLong(lease -> lease.lastObserved)).toList();
        for (int index = 0; index < offline.size() - MAX_OFFLINE_PLAYERS; index++) remove(offline.get(index).snapshot.subject(), server);
    }

    private static void reset(MinecraftServer server) {
        for (UUID subject : List.copyOf(LEASES.keySet())) remove(subject, server);
        PENDING.clear();
    }

    private static long clock(MinecraftServer server) { return server.overworld().getGameTime(); }
    private static long nextSerial() { return sequence = sequence == Long.MAX_VALUE ? 1 : sequence + 1; }

    /** Only failures of this optional visual path are isolated; normal gameplay callbacks run unchanged. */
    private static void warn(String operation, RuntimeException failure) {
        long now = running == null ? 0 : clock(running);
        if (now < nextWarningTick) return;
        nextWarningTick = now + EngineClock.legacyTicksToEngine(200);
        if (failure == null) LOG.warn("Corpse presentation {} skipped; native death is unchanged", operation);
        else LOG.warn("Corpse presentation {} skipped; native death is unchanged", operation, failure);
    }
}
