package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.DecoyPackets;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.HeroHover;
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
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Complete hero visuals attached to an existing damageable summon; animated decoys walk & mirror skills. */
public final class ClientDecoys {
    private static final Logger LOG = LoggerFactory.getLogger("MobArena/Decoys");
    private static final int MAX_ENTRIES = 128, MAX_TOTAL_CUBES = 65536;
    private static final Map<UUID, Entry> ENTRIES = new LinkedHashMap<>();
    private static ClientLevel world;
    private static Object connection;
    private static ArenaCatalog.Snapshot catalog;
    private static boolean initialized;
    private static long ticks, nextWarning;

    private static final class Entry {
        final DecoyPackets.Add lease;
        final int visualId;
        final long received;
        LivingEntityRenderState state;
        CorpseCommands commands;
        CompletableFuture<Optional<PlayerSkin>> skin;
        long retryAfter;
        Vec3 prevPos = Vec3.ZERO, currPos = Vec3.ZERO;
        boolean posInit;
        float walkPos, prevWalkPos, walkSpeed, prevWalkSpeed;
        Entry(DecoyPackets.Add lease) {
            this.lease = lease;
            this.visualId = -1 - (int)(lease.appearance().serial() & 0x3fffffffL);
            this.received = ticks;
        }
        boolean expired() { return ticks - received >= lease.remainingTicks(); }
    }
    private ClientDecoys() {}

    public static void init() {
        if (initialized) return;
        initialized = true;
        ClientPlayNetworking.registerGlobalReceiver(DecoyPackets.Add.TYPE, (value, context) -> receive(context.client(), value));
        ClientPlayNetworking.registerGlobalReceiver(DecoyPackets.Remove.TYPE, (value, context) -> remove(context.client(), value));
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, level) -> reset(client, level));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> reset(client, null)));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            bind(client);
            if (MatchClient.paused()) return;
            ticks++;
            ENTRIES.values().removeIf(Entry::expired);
            if (world != null) {
                for (Entry entry : ENTRIES.values()) {
                    Entity target = world.getEntity(entry.lease.entity());
                    if (target == null || !target.isAlive()) continue;
                    Vec3 p = target.position();
                    if (!entry.posInit) {
                        entry.prevPos = entry.currPos = p;
                        entry.posInit = true;
                    } else {
                        entry.prevPos = entry.currPos;
                        entry.currPos = p;
                    }
                    double dist = Math.hypot(entry.currPos.x - entry.prevPos.x, entry.currPos.z - entry.prevPos.z);
                    var av = PlayerActions.actionView(target.getId());
                    boolean leaping = av != null && av.skill().equals("pounce");
                    float targetSpeed = !leaping && dist > 0.01 && dist < 1.5 ? (float) Math.clamp(dist * 4.2, 0.0, 1.0) : 0.0F;
                    entry.prevWalkSpeed = entry.walkSpeed;
                    entry.walkSpeed += (targetSpeed - entry.walkSpeed) * 0.45F;
                    entry.prevWalkPos = entry.walkPos;
                    entry.walkPos += (float) (dist * 3.4);
                }
            }
        });
        WorldRenderEvents.BEFORE_ENTITIES.register(ClientDecoys::render);
    }

    public static String decoyHero(int entityId) {
        if (world == null || ENTRIES.isEmpty()) return null;
        for (Entry entry : ENTRIES.values()) {
            if (entry.lease.entity() == entityId && !entry.expired()) return entry.lease.appearance().hero();
        }
        return null;
    }

    /** Read from the visible player's wardrobe without persisting a second unlock on the summon. */
    static String decoySkin(int entityId) {
        if (world != null) for (Entry entry : ENTRIES.values()) {
            if (entry.lease.entity() != entityId || entry.expired()) continue;
            var owner = world.getPlayerByUUID(entry.lease.appearance().profile().id());
            if (owner != null) return HeroSkins.skin(owner.getId());
        }
        return HeroSkins.skin(entityId);
    }

    /** Returns true if {@code entityId} is an active decoy owned by {@code viewer} or an ally of {@code viewer}. */
    public static boolean isAlliedDecoy(net.minecraft.world.entity.player.Player viewer, int entityId) {
        if (viewer == null || world == null || ENTRIES.isEmpty()) return false;
        for (Entry entry : ENTRIES.values()) {
            if (entry.lease.entity() == entityId && !entry.expired()) {
                UUID ownerId = entry.lease.appearance().profile().id();
                if (viewer.getUUID().equals(ownerId)) return true;
                var ownerPlayer = world.getPlayerByUUID(ownerId);
                return ownerPlayer != null && viewer.isAlliedTo(ownerPlayer);
            }
        }
        return false;
    }

    /**
     * Returns true if the local viewer is the decoy's owner, an ally of the owner, or a spectator
     * (so translucent phantom anchors and tether threads are hidden from enemy players).
     */
    public static boolean canViewerSeePhantomAnchor(UUID ownerUuid) {
        Minecraft client = Minecraft.getInstance();
        if (world == null || client.player == null || ownerUuid == null) return false;
        if (client.player.getUUID().equals(ownerUuid) || client.player.isSpectator()) return true;
        var ownerPlayer = world.getPlayerByUUID(ownerUuid);
        return ownerPlayer != null && client.player.isAlliedTo(ownerPlayer);
    }

    /** A volley originates from every tracked, living mirror owned by this caster. */
    public static List<Vec3> volleyOrigins(UUID owner, Vec3 caster, float partial) {
        if (world == null || owner == null || ENTRIES.isEmpty()) return List.of();
        var origins = new java.util.ArrayList<Vec3>();
        for (Entry entry : ENTRIES.values()) {
            if (entry.expired() || !owner.equals(entry.lease.appearance().profile().id())) continue;
            Entity target = world.getEntity(entry.lease.entity());
            if (target == null || !target.isAlive() || target.position().subtract(caster).horizontalDistanceSqr() > 22 * 22) continue;
            origins.add(target.getPosition(partial));
        }
        return origins;
    }

    /** A missing or dead swap anchor must never fall back to a later, unrelated clone. */
    public static Vec3 swapPosition(UUID owner, String skill, float partial) {
        var snapshot = ClientStats.current();
        var window = snapshot == null ? null : snapshot.skillState(skill);
        if (world == null || owner == null || window == null || window.swapEntity() < 0
                || window.recastTicks(MatchClient.gameTime(world.getGameTime())) <= 0) return null;
        Entity target = world.getEntity(window.swapEntity());
        if (target == null || !target.isAlive()) return null;
        Entry entry = ENTRIES.get(target.getUUID());
        if (entry == null || entry.expired() || entry.lease.entity() != target.getId()
                || !owner.equals(entry.lease.appearance().profile().id())) return null;
        return target.getPosition(partial);
    }

    /** Returns the live interpolated world position of the newest active decoy owned by {@code ownerUuid}, or null. */
    public static Vec3 latestDecoyPosition(UUID ownerUuid, float partial) {
        if (world == null || ownerUuid == null || ENTRIES.isEmpty()) return null;
        Entry newest = null;
        for (Entry entry : ENTRIES.values()) {
            if (!entry.expired() && ownerUuid.equals(entry.lease.appearance().profile().id())) {
                if (newest == null || entry.received >= newest.received) newest = entry;
            }
        }
        if (newest == null) return null;
        Entity target = world.getEntity(newest.lease.entity());
        if (target == null || !target.isAlive()) return null;
        return newest.posInit && newest.currPos.distanceToSqr(newest.prevPos) < 6.25
                ? newest.prevPos.lerp(newest.currPos, partial)
                : target.getPosition(partial);
    }

    private static void reset(Minecraft client, ClientLevel level) {
        ENTRIES.clear(); world = level; connection = client.getConnection(); catalog = ArenaCatalog.clientSnapshot();
    }
    private static void bind(Minecraft client) {
        if (world != client.level || connection != client.getConnection() || catalog != ArenaCatalog.clientSnapshot()) reset(client, client.level);
    }
    private static void receive(Minecraft client, DecoyPackets.Add lease) {
        bind(client);
        if (world == null || !world.dimension().identifier().equals(lease.appearance().dimension())
                || catalog.revision() != lease.appearance().revision()) return;
        Entry prior = ENTRIES.get(lease.subject());
        if (prior != null && prior.lease.appearance().serial() >= lease.appearance().serial()) return;
        ENTRIES.put(lease.subject(), new Entry(lease));
        while (ENTRIES.size() > MAX_ENTRIES) ENTRIES.remove(ENTRIES.keySet().iterator().next());
    }
    private static void remove(Minecraft client, DecoyPackets.Remove lease) {
        bind(client);
        Entry prior = ENTRIES.get(lease.subject());
        if (prior != null && prior.lease.appearance().serial() <= lease.serial()) {
            if (world != null && "spider".equals(prior.lease.appearance().hero())) {
                Vec3 p = prior.posInit ? prior.currPos : new Vec3(prior.lease.appearance().x(), prior.lease.appearance().y(), prior.lease.appearance().z());
                for (int i = 0; i < 18; i++) {
                    double ang = i * (Math.PI * 2.0 / 18.0);
                    double spd = 0.06 + (i % 3) * 0.035;
                    world.addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD,
                            p.x + Math.cos(ang) * 0.35, p.y + 0.35 + (i % 4) * 0.16, p.z + Math.sin(ang) * 0.35,
                            Math.cos(ang) * spd, 0.045, Math.sin(ang) * spd);
                }
            } else if (world != null && "enderman".equals(prior.lease.appearance().hero())) {
                Vec3 p = prior.posInit ? prior.currPos : new Vec3(prior.lease.appearance().x(), prior.lease.appearance().y(), prior.lease.appearance().z());
                for (int i = 0; i < 22; i++) {
                    double ang = i * (Math.PI * 2.0 / 22.0);
                    double spd = 0.07 + (i % 3) * 0.04;
                    world.addParticle(i % 2 == 0
                                    ? net.minecraft.core.particles.ParticleTypes.REVERSE_PORTAL
                                    : net.minecraft.core.particles.ParticleTypes.PORTAL,
                            p.x + Math.cos(ang) * 0.32, p.y + 0.45 + (i % 5) * 0.34, p.z + Math.sin(ang) * 0.32,
                            Math.cos(ang) * spd, 0.04, Math.sin(ang) * spd);
                }
            }
            ENTRIES.remove(lease.subject());
        }
    }

    /** Hide immediately after the authorized lease arrives, including while the player skin is loading. */
    public static boolean hideNative(Entity target) {
        Entry entry = ENTRIES.get(target.getUUID());
        return target.level() == world && entry != null && entry.lease.entity() == target.getId() && !entry.expired();
    }
    public static void resourceReload() {
        for (Entry entry : ENTRIES.values()) {
            entry.commands = null; entry.state = null; entry.skin = null; entry.retryAfter = ticks + 1;
        }
    }

    private static void prepare(Minecraft client, Entry entry) {
        if (entry.state != null || world == null) return;
        var value = entry.lease.appearance();
        if (!DefaultCostumes.available(value.hero())) return;
        if (entry.skin == null) entry.skin = client.getSkinManager().get(value.profile());
        if (!entry.skin.isDone()) return;
        PlayerSkin skin = (entry.skin.isCompletedExceptionally() ? Optional.<PlayerSkin>empty() : entry.skin.getNow(Optional.empty()))
                .orElseGet(() -> client.getSkinManager().createLookup(value.profile(), false).get());
        RemotePlayer proxy = new RemotePlayer(world, value.profile()) {
            @Override public PlayerSkin getSkin() { return skin; }
        };
        // The native extractor sees a detached living player and the exact
        // captured public metadata/equipment. It never reads a later owner form.
        proxy.setId(value.entity()); proxy.setUUID(value.subject());
        proxy.setPos(value.x(), value.y(), value.z());
        proxy.setYRot(value.yaw()); proxy.setXRot(value.pitch());
        proxy.yBodyRot = proxy.yBodyRotO = value.bodyYaw();
        proxy.yHeadRot = proxy.yHeadRotO = value.headYaw();
        proxy.tickCount = value.age(); proxy.setSilent(true);
        proxy.getEntityData().assignValues(value.metadata().packedItems());
        for (var item : value.equipment().getSlots()) proxy.setItemSlot(item.getFirst(), item.getSecond().copy());
        try (var scope = CorpseCaptureScope.enter(value, entry.visualId)) {
            var extracted = client.getEntityRenderDispatcher().extractEntity(proxy, 0);
            if (!(extracted instanceof LivingEntityRenderState state)) return;
            // Reuse the detached submission mechanism, not its corpse pose.
            state.deathTime = 0; state.hasRedOverlay = false; state.walkAnimationSpeed = 0;
            state.ageInTicks = value.age(); state.isAutoSpinAttack = false;
            state.isInvisible = false; state.isInvisibleToPlayer = false;
            state.nameTag = null; state.nameTagAttachment = null; state.leashStates = null;
            state.shadowPieces.clear(); state.shadowRadius = 0;
            state.displayFireAnimation = false; state.outlineColor = 0; state.passengerOffset = null;
            if (state instanceof AvatarRenderState avatar) { avatar.id = entry.visualId; avatar.arrowCount = 0; avatar.stingerCount = 0; }
            entry.state = state;
        }
    }

    private static int cubeCount() {
        int result = 0;
        for (Entry entry : ENTRIES.values()) if (entry.commands != null) result += entry.commands.cubeCount();
        return result;
    }
    private static double lift(Entry entry) {
        var value = entry.lease.appearance();
        if (!value.dragonHover()) return 0;
        HeroHover hover = HeroHover.read(catalog.hero(value.hero()));
        return hover.height() + Math.sin(value.age() * Math.PI * 2 / hover.bobPeriodTicks()) * hover.bobAmplitude();
    }
    private static void render(WorldRenderContext context) {
        Minecraft client = Minecraft.getInstance(); bind(client);
        if (world == null || client.player == null) return;
        Vec3 camera = context.worldState().cameraRenderState.pos;
        float partial = MatchClient.paused() ? 0 : client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        for (Entry entry : List.copyOf(ENTRIES.values())) {
            if (entry.expired()) continue;
            Entity target = world.getEntity(entry.lease.entity());
            if (target == null || !target.getUUID().equals(entry.lease.subject()) || !target.isAlive()) continue;
            Vec3 position = entry.posInit && entry.currPos.distanceToSqr(entry.prevPos) < 6.25
                    ? entry.prevPos.lerp(entry.currPos, partial) : target.getPosition(partial);
            if (position.distanceToSqr(camera) > 96 * 96) continue;
            String hero = entry.lease.appearance().hero();
            if ("spider".equals(hero) && DefaultCostumes.isMonster(hero) && target instanceof LivingEntity living) {
                float bodyYaw = Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot);
                float headYaw = Mth.wrapDegrees(Mth.rotLerp(partial, living.yHeadRotO, living.yHeadRot) - bodyYaw);
                float headPitch = Mth.rotLerp(partial, living.xRotO, living.getXRot());
                float age = living.tickCount + partial;
                float stride = Mth.lerp(partial, entry.prevWalkPos, entry.walkPos);
                float speed = Mth.lerp(partial, entry.prevWalkSpeed, entry.walkSpeed);
                UUID ownerId = entry.lease.appearance().profile().id();
                boolean phantomHusk = canViewerSeePhantomAnchor(ownerId);
                if (DefaultCostumes.submitMonsterDecoy(context, hero, target.getId(), position,
                        bodyYaw, headPitch, headYaw, age, stride, speed, phantomHusk)) {
                    continue;
                }
            }
            if (dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig.enabled(hero) && target instanceof LivingEntity living) {
                float bodyYaw = Mth.rotLerp(partial, living.yBodyRotO, living.yBodyRot);
                float headYaw = Mth.wrapDegrees(Mth.rotLerp(partial, living.yHeadRotO, living.yHeadRot) - bodyYaw);
                float headPitch = Mth.rotLerp(partial, living.xRotO, living.getXRot());
                float age = living.tickCount + partial;
                float stride = Mth.lerp(partial, entry.prevWalkPos, entry.walkPos);
                float speed = Mth.lerp(partial, entry.prevWalkSpeed, entry.walkSpeed);
                UUID ownerId = entry.lease.appearance().profile().id();
                boolean phantomHusk = canViewerSeePhantomAnchor(ownerId);
                if (DefaultCostumes.submitHumanoidDecoy(context, hero, target.getId(), position, living.getScale(),
                        bodyYaw, headPitch, headYaw, age, stride, speed, phantomHusk)) {
                    continue;
                }
            }
            try {
                if (entry.commands == null && ticks >= entry.retryAfter) {
                    entry.retryAfter = ticks + 20;
                    prepare(client, entry);
                    if (entry.state == null) continue;
                    var captured = new CorpseCommands();
                    try (var scope = CorpseCaptureScope.enter(entry.lease.appearance(), entry.visualId)) {
                        client.getEntityRenderDispatcher().submit(entry.state, context.worldState().cameraRenderState,
                                0, 0, 0, new com.mojang.blaze3d.vertex.PoseStack(), captured);
                    }
                    if (captured.empty() || cubeCount() + captured.cubeCount() > MAX_TOTAL_CUBES) continue;
                    entry.commands = captured; entry.state = null;
                }
                if (entry.commands != null) entry.commands.submit(context.commandQueue(), context.matrices(),
                        position.x - camera.x, position.y - camera.y + lift(entry), position.z - camera.z);
            } catch (RuntimeException failure) {
                entry.state = null; entry.commands = null;
                if (ticks >= nextWarning) {
                    nextWarning = ticks + 200;
                    LOG.warn("A complete hero decoy visual could not be captured; its server hitbox is unchanged", failure);
                }
            }
        }
    }
}
