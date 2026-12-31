package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.combat.api.tick.TickPhase;
import dev.mobarena.fullmod.Progression;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.TrainingTokens;
import dev.mobarena.fullmod.CombatLayoutToken;
import dev.mobarena.fullmod.CombatFeedback;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.platform.FabricPlatform;
import dev.mobarena.fullmod.platform.ArenaEvents;
import dev.mobarena.fullmod.platform.NativeCombatActor;
import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Fabric adapters own native HP; all heroes share the same clock and state paths. */
public final class ArenaServer {
    private static final Map<UUID, ServerPlayer> ACTORS = new HashMap<>();
    private static final Map<UUID, Mob> DUMMIES = new HashMap<>();
    private static final Map<UUID, Wire.State> LAST = new HashMap<>();
    private static final Map<UUID, Wire.HeroState> META = new HashMap<>();
    private static final Map<UUID, String> EFFECTS = new HashMap<>();
    private static final Map<UUID, String> ATTRIBUTES = new HashMap<>();
    private static final ArrayDeque<Runnable> INPUTS = new ArrayDeque<>();
    private static final Map<UUID, Integer> INPUT_LAST = new HashMap<>();
    private static final Map<UUID, ServerGamePacketListenerImpl> INPUT_OWNER = new HashMap<>();
    private static final Map<UUID, Integer> INPUT_CURRENT = new HashMap<>();
    private record ReadyAppearance(WeakReference<ServerPlayer> body, WeakReference<ServerLevel> world, long revision) {}
    // Values must not strongly reference a player (and therefore their handler).
    private static final Map<ServerGamePacketListenerImpl, ReadyAppearance> READY_APPEARANCES = new WeakHashMap<>();
    private static int cueSequence;
    private static MinecraftServer server;
    private static int reactionDepth;
    private static final ArrayDeque<PreparedNativeHit> PREPARED_HITS = new ArrayDeque<>();
    private static final ArrayDeque<NativeDamageCall> DAMAGE_CALLS = new ArrayDeque<>();

    /** An on-hit or splash may use basic-attack procs without being a weapon contact. */
    enum DamagePath {
        WEAPON, BASIC_EFFECT, SPELL, RIDER;

        static DamagePath effect(boolean basic) { return basic ? BASIC_EFFECT : SPELL; }
        boolean triggersBasic() { return this == WEAPON || this == BASIC_EFFECT; }
        boolean secondary(boolean proc) { return proc || this == RIDER; }
        static boolean directImpact(boolean periodic, boolean proc, boolean siege) {
            return !periodic && !proc && !siege;
        }
        boolean canSiege(String skill, String type, boolean ignoreShield) {
            return !ignoreShield && MatchUnits.Siege.directBasic(this == WEAPON, skill, type);
        }
    }

    static final class PreparedNativeHit {
        final LivingEntity target;
        final DamageSource source;
        final String kind;
        final String skill;
        final boolean ignoreShield;
        final DamagePath path;
        boolean entered;
        PreparedNativeHit(LivingEntity target, DamageSource source, String kind, String skill, boolean ignoreShield, DamagePath path) {
            this.target = target; this.source = source; this.kind = kind;
            this.skill = skill; this.ignoreShield = ignoreShield; this.path = path;
        }
        boolean authorizesSiege(LivingEntity victim, DamageSource incoming) {
            return target == victim && source == incoming && path.canSiege(skill, kind, ignoreShield)
                    && (!entered || ownedDamage(victim, incoming));
        }
    }
    public static final class NativeDamageCall implements AutoCloseable {
        private final LivingEntity target;
        private final DamageSource source;
        private final boolean owned;
        private final String kind;
        private ArenaStatuses.ShieldHit shieldHit;
        private Gear unitDefender;
        private GearHit unitImpact;
        private boolean reflected;
        private boolean fatalIntercepted;
        private final float healthBefore;
        private double actualHealthDelta;
        private boolean closed;
        private NativeDamageCall(LivingEntity target, DamageSource source, boolean owned, String kind) {
            this.target = target; this.source = source; this.owned = owned; this.kind = kind;
            this.healthBefore = target.getHealth();
        }
        public boolean bypassWindow() {
            if (owned) return true;
            for (String kind : new String[]{"physical", "magic", "true"})
                if (source.is(ResourceKey.create(Registries.DAMAGE_TYPE, HeroKit.id("combat_" + kind)))) return true;
            return false;
        }
        public boolean fullyBlocked() {
            return reflected || shieldHit != null && shieldHit.blocked() && shieldHit.remaining() <= 0;
        }
        public boolean finish(boolean accepted, boolean windowAllows) {
            if (reflected) return false;
            boolean blocked = shieldHit != null && (shieldHit.blocked() || shieldHit.absorbed() > 0) && shieldHit.remaining() <= 0
                    && windowAllows && nativeEligible(target, source);
            if (shieldHit != null) {
                if (accepted || blocked) {
                    shieldHit.commit();
                    shieldHit.feedback(source.getEntity() instanceof LivingEntity living ? living : null);
                }
                else shieldHit.close();
            }
            if (!owned && (healthBefore > target.getHealth() || blocked
                    || accepted && shieldHit != null && shieldHit.absorbed() > 0)
                    && source.getEntity() instanceof LivingEntity attacker) recordCombat(attacker, target);
            if (!owned && fullyBlocked()) {
                if (accepted || blocked)
                    shieldHit.notifyAbsorption(source.getEntity() instanceof LivingEntity living ? living : null);
                return accepted || blocked;
            }
            if (!owned && (accepted || blocked) && reactionDepth < 8 && target instanceof ServerPlayer player && player.isAlive()) {
                var combat = combat(player);
                if (combat != null) {
                    reactionDepth++;
                    try {
                        if (healthBefore > target.getHealth()) combat.skills().interruptDamage(now(player));
                        LivingEntity attacker = source.getEntity() instanceof LivingEntity living ? living : null;
                        combat.skills().trigger("hurt", attacker, now(player));
                        if (shieldHit != null) shieldHit.notifyAbsorption(attacker);
                    } finally { reactionDepth--; }
                }
            }
            if (!owned && (accepted || blocked)) {
                if (source.getEntity() instanceof LivingEntity attacker && actualHealthDelta > 0)
                    V19SignatureMechanics.storePandaGrit(attacker, target, actualHealthDelta);
                if (source.getEntity() instanceof LivingEntity attacker && !(source instanceof TransferredDamage)) {
                    double received = actualHealthDelta + (shieldHit == null ? 0 : shieldHit.absorbed());
                    if (received > 0) {
                        onKitHurt(target);
                        if (unitDefender != null && source instanceof MatchUnits.UnitAttack hit) {
                            SeasonGear.landed(null, unitDefender, unitImpact, received);
                            hit.retaliate(unitDefender, attacker);
                        }
                    }
                }
                ArenaHitFeedback.nativeHit(target, source, kind, actualHealthDelta);
                if (shieldHit != null) shieldHit.notifyAbsorption(source.getEntity() instanceof LivingEntity living ? living : null);
            }
            return accepted || blocked;
        }
        @Override public void close() {
            if (closed) return;
            closed = true;
            if (shieldHit != null) shieldHit.close();
            if (DAMAGE_CALLS.peek() != this) throw new IllegalStateException("Native damage call order was violated");
            DAMAGE_CALLS.pop();
        }
    }
    private ArenaServer() {}

    public static void init() {
        ServerCorpses.init();
        NativeCombatActor.register(); HeroProfile.register(); Wardrobe.register(); OpTraining.register(); ArenaCatalog.register();
        CombatSettings.register(); ArenaSummons.register();
        HubServer.register();
        MatchRooms.register();
        HeroInspection.register();
        ServerPlayNetworking.registerGlobalReceiver(Wire.Input.TYPE, (request, context) -> {
            var player = context.player();
            // The rotation packet immediately before this input belongs to this release.
            float yaw = player.getYRot(), pitch = player.getXRot();
            queue(player, request, () -> input(player, request, yaw, pitch));
        });
        ServerPlayNetworking.registerGlobalReceiver(Wire.Choose.TYPE, (choice, context) -> queue(context.player(), null, () -> select(context.player(), choice.hero())));
        ServerPlayNetworking.registerGlobalReceiver(Wire.BasicTarget.TYPE, (request, context) -> {
            var player = context.player();
            queue(player, new Wire.Input(Wire.BASIC_TAP, 1, request.sequence()), () -> {
                if (!claim(player, request.sequence()) || !ready(player) || player.containerMenu != player.inventoryMenu
                        || request.entity() < 0) return;
                MatchRooms.cancelRecall(player);
                MatchEconomy.interruptSpell(player);
                HeroKit.selectWeapon(player, 0);
                var entity = player.level().getEntity(request.entity());
                Vec3 fallback = new Vec3(request.dx(), request.dy(), request.dz());
                if (!request.manualFallback() || !Double.isFinite(fallback.lengthSqr())
                        || fallback.lengthSqr() < .0001 || fallback.lengthSqr() > 4) fallback = null;
                var activeCombat = combat(player);
                if (activeCombat != null && activeCombat.skills().hasJumpChainWaiting()) {
                    Vec3 clickDest = entity instanceof LivingEntity target && CombatVision.entity(player, target) ? target.position()
                            : (fallback != null ? player.position().add(fallback.multiply(1, 0, 1).normalize().scale(5.5)) : null);
                    if (activeCombat.skills().jumpChainClick(clickDest, now(player))) { sync(player); return; }
                }
                activeCombat.tapTarget(now(player), entity instanceof LivingEntity target ? target : null, fallback);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(Wire.TargetCast.TYPE, (request, context) -> {
            var player = context.player();
            Vec3 direction = new Vec3(request.dx(), request.dy(), request.dz());
            if (!TargetCastRules.releasePhase(request.phase()) || request.slot() < 2 || request.slot() > 5
                    || request.entity() < 0 || !TargetCastRules.validDirection(direction)) return;
            queue(player, new Wire.Input(request.phase(), request.slot(), request.sequence()), () -> {
                if (!claim(player, request.sequence())) return;
                if (!ready(player)) { ServerMotion.reject(player, request.sequence()); return; }
                var entity = player.level().getEntity(request.entity());
                if (entity instanceof LivingEntity target)
                    castInput(player, request.slot() - 2, request.sequence(), request.phase(), player.getYRot(), player.getXRot(),
                            null, null, target, direction.normalize());
                else {
                    var combat = combat(player);
                    if (combat != null) combat.skills().cancelCast(request.slot()-2,now(player));
                    ServerMotion.reject(player,request.sequence());
                }
                sync(player);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(Wire.TeleportAnchor.TYPE, (request, context) -> {
            if (!request.valid()) return;
            var player = context.player();
            var action = new Wire.Input(Wire.SUMMONER, request.slot(), request.sequence());
            queue(player, action, () -> input(player, action, 0, 0, null, request.entity()));
        });
        ServerPlayNetworking.registerGlobalReceiver(Wire.GroundCast.TYPE, (request, context) -> {
            var player = context.player();
            Vec3 point = new Vec3(request.x(), request.y(), request.z());
            if (!dev.mobarena.fullmod.movement.MotionCurve.finite(point)) return;
            if (request.loadout()) {
                var action = new Wire.Input(request.phase(), request.slot(), request.sequence());
                queue(player, action, () -> input(player, action, 0, 0, point));
                return;
            }
            if (!TargetCastRules.releasePhase(request.phase()) || request.slot() < 2 || request.slot() > 5) return;
            queue(player, new Wire.Input(request.phase(), request.slot(), request.sequence()), () -> {
                if (!claim(player, request.sequence())) return;
                if (!ready(player)) { ServerMotion.reject(player, request.sequence()); return; }
                castInput(player, request.slot() - 2, request.sequence(), request.phase(), player.getYRot(), player.getXRot(), point, null);
                sync(player);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(Wire.Aim.TYPE, (request, context) -> {
            var player = context.player();
            queue(player, new Wire.Input(Wire.AIM_UPDATE, 1, request.sequence()), () -> {
                if (claim(player, request.sequence()) && ready(player))
                    ServerAimIntent.accept(player, new Vec3(request.dx(), request.dy(), request.dz()));
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(Wire.CastIntent.TYPE, (request, context) -> {
            var player = context.player();
            float yaw = player.getYRot(), pitch = player.getXRot();
            if (!java.util.Set.of(Wire.CAST_BEGIN, Wire.CAST_RELEASE, Wire.CAST_CANCEL, Wire.CAST_RELEASE_MANUAL).contains(request.phase())) return;
            queue(player, new Wire.Input(request.phase(), request.slot(), request.sequence()), () -> {
                if (!claim(player, request.sequence()) || !ready(player)) return;
                var origin = new Vec3(request.x(), request.y(), request.z());
                var end = new Vec3(request.tx(), request.ty(), request.tz());
                if (!dev.mobarena.fullmod.movement.MotionCurve.finite(origin) || !dev.mobarena.fullmod.movement.MotionCurve.finite(end)) return;
                castInput(player, request.slot() - 2, request.sequence(), request.phase(), yaw, pitch, origin, end);
                sync(player);
            });
        });
        ServerLifecycleEvents.SERVER_STARTING.register(s -> {
            server = s; FabricPlatform.start(s);
            MatchRooms.start(s);
            var platform = FabricPlatform.get();
            var ticker = platform.ticker(); var scope = platform.rootScope();
            ticker.register(TickPhase.INPUT, "fabric-input", tick -> {
                int count = 0;
                while (!INPUTS.isEmpty() && count++ < 4096) INPUTS.removeFirst().run();
            }, scope);
            ticker.register(TickPhase.STATUS, "fabric-status", tick -> {
                ArenaStatuses.tick(now());
                ServerMotion.tick(server);
                ArenaUnitPush.tick(server);
            }, scope);
            ticker.register(TickPhase.PROJECTILE, "fabric-attacks", tick -> {
                for (var combat : combats())
                    if (!MatchRooms.paused(combat.owner) && current(combat)) combat.tickAttack(now(combat.owner));
            }, scope);
            ticker.register(TickPhase.SKILL, "fabric-skills", tick -> {
                ArenaFields.tick(now());
                for (var combat : combats()) {
                    if (MatchRooms.paused(combat.owner)) continue;
                    if (current(combat)) combat.tickSkills(now(combat.owner));
                    else combat.sampleSneakState();
                }
            }, scope);
            ticker.register(TickPhase.RESOURCE, "fabric-resources", tick -> {
                for (var combat : combats())
                    if (!MatchRooms.paused(combat.owner) && current(combat)) combat.tickResource(now(combat.owner));
            }, scope);
            ticker.register(TickPhase.NETWORK_FLUSH, "fabric-hud", tick -> {
                ArenaHitFeedback.tick(now());
                if (now() % EngineClock.legacyTicksToEngine(4) == 0) {
                    for (var player : server.getPlayerList().getPlayers()) sync(player);
                    ArenaGeometrySync.flush(server);
                }
            }, scope);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            s.tickRateManager().setTickRate(EngineClock.targetTickRate());
            ArenaFields.init(s);
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (s.getTickCount() % EngineClock.targetTps() == 0) pruneInputOwners(s);
            for (var player : s.getPlayerList().getPlayers()) {
                if (!active(player) || !player.isAlive() || MatchParticipant.waiting(player) || MatchRooms.paused(player)) continue;
                var combat = combat(player);
                boolean permissionLost = HeroProfile.get(player).beforeTraining().isPresent() && !OpTraining.allowed(player);
                if (combat == null || combat.owner != player || world(player) != player.level() || permissionLost) {
                    clear(player); resume(player, false); combat = combat(player);
                }
                if (combat == null) continue;
                player.setSprinting(false);
                player.getFoodData().setFoodLevel(20);
                if (now() % EngineClock.legacyTicksToEngine(10) == 0) HeroKit.repair(player);
            }
            FabricPlatform.get().tick();
            MatchRooms.tick(s);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> {
            var player = handler.player;
            if (!ServerPlayNetworking.canSend(player, Wire.Catalog.TYPE) || !ServerPlayNetworking.canSend(player, Wire.HeroState.TYPE)
                    || !ServerPlayNetworking.canSend(player, Wire.Cue.TYPE) || !ServerPlayNetworking.canSend(player, Wire.Motion.TYPE)
                    || !ServerPlayNetworking.canSend(player, Wire.Control.TYPE) || !ServerPlayNetworking.canSend(player, Wire.Stats.TYPE)) {
                player.connection.disconnect(Component.literal("请在客户端和服务器安装支持协议 v" + Wire.PROTOCOL + " 的 MobArena Fabric 模组。"));
                return;
            }
            bindInputOwner(player);
            sendCatalog(player);
            if (!MatchRooms.joined(player)) {
                if (active(player)) resume(player, false); else HeroKit.giveSelector(player);
            }
            MatchRooms.welcome(player);
            sync(player);
            for (var other : player.level().players()) sendAppearance(player, other);
        });
        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            if (entity instanceof LivingEntity living) {
                ArenaGeometrySync.track(viewer, living);
                ArenaStatuses.replayPresentation(living, viewer);
                ArenaShields.replay(living, viewer);
                ArenaSummons.replay(living, viewer);
                ArenaFields.replayTerrain(living, viewer);
            }
            if (entity instanceof ServerPlayer owner) {
                sendAppearance(viewer, owner);
                var combat = combat(owner); if (combat != null) combat.skills().replay(viewer);
            }
        });
        EntityTrackingEvents.STOP_TRACKING.register((entity, viewer) -> {
            if (entity instanceof LivingEntity living) ArenaGeometrySync.untrack(viewer, living);
            if (entity instanceof ServerPlayer owner) {
                var combat = combat(owner);
                if (combat != null && combat.pillager() != null) combat.pillager().untrack(viewer, now(owner));
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, s) -> {
            // Sequence ownership must be released before gameplay cleanup can fail.
            // A late callback from an old handler cannot erase a newer connection.
            forgetInputOwner(handler);
            MatchRooms.disconnected(handler.player);
            READY_APPEARANCES.remove(handler);
            PillagerRuntime.forgetSmoke(handler.player);
            clear(handler.player); removeDummy(handler.player); forget(handler.player);
            ArenaGeometrySync.forget(handler.player);
            ServerAimIntent.forget(handler.player);
            ServerControl.forget(handler.player);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((old, player, alive) -> {
            clear(old); ArenaStatuses.clear(old); forget(old); sendCatalog(player);
            ArenaGeometrySync.forget(old);
            if (!MatchRooms.joined(player) && active(player)) resume(player, !alive);
            sync(player);
            // The catalog reset clears all client form states, including already tracked peers.
            for (var other : player.level().players()) sendAppearance(player, other);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((dead, source) -> {
            try {
                // MatchRooms.death removes the lane/jungle participant and its team links.
                V19SignatureMechanics.onDefeat(dead);
                if (!MatchUnits.building(dead)) {
                    SixHeroReworkMechanics.onEntityDeath(dead, source);
                    EngineV2Mechanics.onEntityDeath(dead, source);
                }
                boolean objective = MatchRooms.death(dead, source);
                if (source.getEntity() instanceof ServerPlayer player && active(player) && player != dead) {
                    if (!objective && !MatchParticipant.saved(player))
                        gain(player, integer(obj(definition(player), "progression"), "killXp", 12));
                    if (!MatchUnits.building(dead)) onKill(player, dead, source);
                }
            } finally {
                if (dead instanceof ServerPlayer player) clear(player);
                ArenaStatuses.clear(dead);
                NativeCombatActor.remove(dead);
            }
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target, source, amount) ->
                MatchRooms.allowDamage(target, source)
                        && (!source.is(DamageTypeTags.IS_FIRE) || !ArenaSummons.fireImmune(target))
                        && (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !ArenaStatuses.immune(target, damageKind(target, source))));
        // NativeDamageCall.finish already owns the native hurt reaction. AFTER_DAMAGE runs
        // inside the same hurtServer call and would dispatch it a second time.
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof ItemEntity item && HeroKit.isKit(item.getItem())) item.discard();
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof LivingEntity living) {
                ArenaCombatLayers.forget(living);
                if (living instanceof ServerPlayer player) { clear(player); ServerControl.remove(player); ServerMotion.cancel(player); }
                ArenaStatuses.clear(living);
                NativeCombatActor.remove(living);
            }
        });
        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) ->
                player instanceof ServerPlayer p && (active(p) || !ArenaStatuses.canAttack(p)) ? InteractionResult.FAIL : InteractionResult.PASS);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            MatchRooms.stop();
            READY_APPEARANCES.clear();
            INPUT_OWNER.clear();
            for (var combat : combats()) clear(combat.owner);
            ArenaFields.reset(); ArenaStatuses.reset(); INPUTS.clear();
            ArenaHitFeedback.reset();
            CombatSounds.reset();
            PillagerRuntime.resetSmoke();
            V19SignatureMechanics.reset();
            SixHeroReworkMechanics.reset();
            EngineV2Mechanics.reset();
            ArenaCombatLayers.clear();
            ArenaGeometrySync.clear();
            ServerMotion.clear(); ServerControl.reset(); NativeCombatActor.reset();
            ServerAimIntent.clear();
            ServerHeroHover.clear();
            FabricPlatform.get().closeAll();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            READY_APPEARANCES.clear();
            ACTORS.clear(); DUMMIES.clear(); LAST.clear(); META.clear(); EFFECTS.clear(); ATTRIBUTES.clear(); INPUT_LAST.clear(); INPUT_OWNER.clear(); INPUT_CURRENT.clear();
            PREPARED_HITS.clear(); DAMAGE_CALLS.clear(); server = null;
            ServerHeroHover.clear();
        });
        ArenaCatalog.onChange(snapshot -> {
            if (server == null) return;
            for (var combat : combats()) clear(combat.owner);
            ArenaFields.reset(); ArenaStatuses.reset();
            ArenaHitFeedback.reset();
            CombatSounds.reset();
            PillagerRuntime.resetSmoke();
            V19SignatureMechanics.reset();
            SixHeroReworkMechanics.reset();
            EngineV2Mechanics.reset();
            ServerMotion.clear(); ServerControl.clear(); NativeCombatActor.reset();
            ServerAimIntent.clear();
            ServerHeroHover.clear();
            // Every observer must know the new revision before resumed actors broadcast visual state.
            for (var player : server.getPlayerList().getPlayers()) sendCatalog(player);
            for (var player : server.getPlayerList().getPlayers()) {
                if (active(player) && !MatchParticipant.waiting(player)) resume(player, false);
                sync(player);
            }
            for (var level : server.getAllLevels()) for (var player : level.players()) {
                if (MatchBot.isBot(player) && active(player) && !MatchParticipant.waiting(player)) resume(player, false);
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(
                Commands.literal("mobarena")
                        .then(Commands.literal("kit").requires(s -> s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                                .executes(c -> { HeroKit.giveSelector(c.getSource().getPlayerOrException()); return 1; }))
                        .then(Commands.literal("select").requires(s -> s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                                .executes(c -> { select(c.getSource().getPlayerOrException(), "skeleton"); return 1; })
                                .then(Commands.argument("hero", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .executes(c -> { select(c.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.StringArgumentType.getString(c, "hero")); return 1; })))
                        .then(Commands.literal("leave").requires(s -> s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                                .executes(c -> { requestDebugLeave(c.getSource().getPlayerOrException()); return 1; }))
                        .then(Commands.literal("level").requires(s -> s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                                .executes(c -> { levelUp(c.getSource().getPlayerOrException()); return 1; }))
                        .then(Commands.literal("dummy").requires(s -> s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                                .executes(c -> { dummy(c.getSource().getPlayerOrException()); return 1; }))));
    }
    static String killingSkill(LivingEntity dead, DamageSource source) {
        var hit = PREPARED_HITS.peek();
        return hit != null && hit.target == dead && hit.source == source ? hit.skill : null;
    }
    static void onKill(ServerPlayer player, LivingEntity dead, DamageSource source) {
        var combat = combat(player);
        if (combat != null) {
            combat.skills().trigger("kill", dead, now(player), killingSkill(dead, source));
        }
        CombatSounds.basic(player, "kill");
        fx(player, "kill:" + heroId(player), dead.position(), Vec3.ZERO, EngineClock.legacyTicksToEngine(16));
    }

    private static void queue(ServerPlayer player, Wire.Input request, Runnable input) {
        var room = MatchRooms.room(player);
        int epoch = room == null ? 0 : room.pauseEpoch();
        if (room != null && room.paused() || INPUTS.size() >= 4096) { if (request != null && casting(request.action())) ServerMotion.reject(player, request.sequence()); return; }
        ServerLevel world = player.level();
        long generation = ArenaCatalog.snapshot().revision();
        boolean inMatch = MatchParticipant.saved(player);
        var actor = NativeCombatActor.peek(player);
        var lease = request != null && request.action() != Wire.SELECT && actor != null ? actor.classScope().lease() : null;
        ArenaCombat expected = request == null || request.action() == Wire.SELECT ? null : combat(player);
        INPUTS.addLast(() -> {
            if (player.isRemoved() || player.connection == null || player.hasDisconnected() || server == null
                    || server.getPlayerList().getPlayer(player.getUUID()) != player) return;
            boolean stale = room != null && (room.paused() || room.pauseEpoch() != epoch)
                    || player.level() != world || inMatch != MatchParticipant.saved(player)
                    || ArenaCatalog.snapshot().revision() != generation
                    || lease != null && !lease.valid() || request != null && request.action() != Wire.SELECT && combat(player) != expected;
            if (stale) { if (request != null && casting(request.action())) ServerMotion.reject(player, request.sequence()); return; }
            input.run();
        });
    }
    private static boolean current(ArenaCombat combat) {
        return combat(combat.owner) == combat && combat.owner.isAlive() && !combat.owner.isSpectator() && active(combat.owner)
                && combat.owner.level() == combat.world;
    }
    private static ArenaCombat[] combats() {
        return ACTORS.values().stream().map(ArenaServer::combat).filter(java.util.Objects::nonNull).toArray(ArenaCombat[]::new);
    }
    private static void onKitHurt(LivingEntity target) {
        if (target instanceof ServerPlayer player && !MatchParticipant.waiting(player) && player.isAlive()) {
            EngineV2ArtilleryPlanes.onIncomingDamage(player);
            long tick = now(player);
            TerrorStormRework.hurt(player, tick);
            SunPrismRework.onHurt(player, tick);
        }
    }

    public static long now(net.minecraft.world.entity.Entity subject) { return MatchRooms.localTime(subject, now()); }
    public static long now() { return server == null ? 0 : server.overworld().getGameTime(); }
    public static boolean active(ServerPlayer player) { return HeroProfile.get(player).active(); }
    public static String heroId(ServerPlayer player) { return HeroProfile.get(player).hero(); }
    public static ArenaCombat combat(ServerPlayer player) {
        var actor = NativeCombatActor.peek(player);
        return actor == null ? null : actor.combat();
    }
    public static int inputSequence(ServerPlayer player) { return INPUT_CURRENT.getOrDefault(player.getUUID(), 0); }
    /** Delayed accepted casts retain their original motion sequence without claiming a new input. */
    static boolean withInputSequence(ServerPlayer player, int sequence, java.util.function.BooleanSupplier work) {
        Integer previous = INPUT_CURRENT.put(player.getUUID(), sequence);
        try { return work.getAsBoolean(); }
        finally {
            if (previous == null) INPUT_CURRENT.remove(player.getUUID());
            else INPUT_CURRENT.put(player.getUUID(), previous);
        }
    }
    public static NativeDamageCall beginNativeDamage(LivingEntity target, DamageSource source) {
        PreparedNativeHit expected = PREPARED_HITS.peek();
        boolean owned = expected != null && !expected.entered && expected.target == target && expected.source == source;
        if (owned) expected.entered = true;
        NativeDamageCall call = new NativeDamageCall(target, source, owned, owned ? expected.kind : nativeKind(source));
        DAMAGE_CALLS.push(call);
        return call;
    }
    public static boolean ownedDamage(LivingEntity target, DamageSource source) {
        NativeDamageCall call = DAMAGE_CALLS.peek();
        return call != null && call.owned && call.target == target && call.source == source;
    }
    // Fabric's ALLOW_DAMAGE can run before the native damage wrapper has entered the call.
    static boolean preparedStrike(LivingEntity target, DamageSource source) {
        var hit = PREPARED_HITS.peek();
        return hit != null && hit.authorizesSiege(target, source);
    }
    public static boolean ignoreNativeAbsorption(LivingEntity target) {
        NativeDamageCall call = DAMAGE_CALLS.peek();
        PreparedNativeHit hit = PREPARED_HITS.peek();
        return call != null && call.owned && call.target == target && hit != null && hit.target == target && hit.ignoreShield;
    }
    private static String damageKind(LivingEntity target, DamageSource source) {
        NativeDamageCall call = DAMAGE_CALLS.peek();
        return call != null && call.target == target && call.source == source ? call.kind : nativeKind(source);
    }
    public static ServerLevel world(ServerPlayer player) { var combat = combat(player); return combat == null ? player.level() : combat.world; }
    public static JsonObject definition(ServerPlayer player) { return ArenaCatalog.snapshot().hero(heroId(player)); }
    public static int rank(ServerPlayer player, int slot) { return HeroProfile.get(player).rank(slot); }
    public static int level(ServerPlayer player) { return HeroProfile.get(player).level(); }
    public static double resource(ServerPlayer player) { var combat = combat(player); return combat == null ? 0 : combat.resource(); }
    public static void resource(ServerPlayer player, double delta) { var combat = combat(player); if (combat != null) combat.resource(delta); }
    static boolean hostilePair(ServerPlayer owner, LivingEntity other) {
        return other != null && other != owner && owner.level() == other.level()
                && !owner.isAlliedTo(other) && !ArenaSummons.allied(owner, other);
    }
    private static void recordCombat(LivingEntity attacker, LivingEntity defender) {
        if (attacker instanceof ServerPlayer player && hostilePair(player, defender)) {
            ArenaCombat active = combat(player);
            if (active != null) active.recordCombat(now(player));
        }
        if (defender instanceof ServerPlayer player && hostilePair(player, attacker)) {
            ArenaCombat active = combat(player);
            if (active != null) active.recordCombat(now(player));
        }
    }
    public static double stat(ServerPlayer player, String key) {
        var combat = combat(player);
        return combat == null ? 0 : combat.stat(key);
    }
    public static void tip(ServerPlayer player, String message) { combatTip(player, message); }
    static void combatTip(ServerPlayer player, String message) {
        player.displayClientMessage(CombatFeedback.NOTICE.message(message), true);
    }
    static void resourceShortage(ServerPlayer player) {
        player.displayClientMessage(CombatFeedback.RESOURCE_SHORTAGE.message("资源不足"), true);
    }
    static void unlearnedSkill(ServerPlayer player, int slot) {
        player.displayClientMessage(CombatFeedback.unlearnedSkill(slot, CombatSettings.classic(player)), true);
    }
    private static boolean casting(int action) { return action == Wire.CAST || action == Wire.CAST_RELEASE || action == Wire.CAST_RELEASE_MANUAL; }
    private static boolean ready(ServerPlayer player) {
        var combat = combat(player);
        return player.isAlive() && !player.isSpectator() && active(player) && combat != null && current(combat);
    }
    static boolean hoverReady(ServerPlayer player) { return ACTORS.get(player.getUUID()) == player && ready(player); }
    private static boolean currentInputPlayer(ServerPlayer player) {
        return player != null && server != null && !player.isRemoved() && player.connection != null
                && !player.hasDisconnected() && player.connection.player == player
                && server.getPlayerList().getPlayer(player.getUUID()) == player;
    }
    private static boolean bindInputOwner(ServerPlayer player) {
        if (!currentInputPlayer(player)) return false;
        UUID uuid = player.getUUID();
        if (INPUT_OWNER.get(uuid) != player.connection) {
            INPUT_OWNER.put(uuid, player.connection);
            INPUT_LAST.remove(uuid);
            INPUT_CURRENT.remove(uuid);
        }
        return true;
    }
    private static void forgetInputOwner(ServerGamePacketListenerImpl connection) {
        UUID uuid = connection.player.getUUID();
        if (INPUT_OWNER.get(uuid) == connection) {
            INPUT_OWNER.remove(uuid);
            INPUT_LAST.remove(uuid);
            INPUT_CURRENT.remove(uuid);
        }
    }
    private static void pruneInputOwners(MinecraftServer runningServer) {
        for (var entries = INPUT_OWNER.entrySet().iterator(); entries.hasNext();) {
            var entry = entries.next();
            UUID uuid = entry.getKey();
            ServerGamePacketListenerImpl owner = entry.getValue();
            var current = runningServer.getPlayerList().getPlayer(uuid);
            // A respawn or dimension change may replace the body while retaining
            // this handler. Only connection ownership and disconnection matter.
            if (current != null && current.connection == owner && !current.hasDisconnected()) continue;
            if (INPUT_OWNER.get(uuid) != owner) continue;
            entries.remove();
            INPUT_LAST.remove(uuid);
            INPUT_CURRENT.remove(uuid);
        }
    }
    private static boolean claim(ServerPlayer player, int sequence) {
        if (sequence <= 0 || !bindInputOwner(player)) return false;
        int last = INPUT_LAST.getOrDefault(player.getUUID(), 0);
        if (sequence <= last && !(last == Integer.MAX_VALUE && sequence == 1)) return false;
        INPUT_LAST.put(player.getUUID(), sequence); return true;
    }
    private static void input(ServerPlayer player, Wire.Input input, float yaw, float pitch) {
        input(player, input, yaw, pitch, null);
    }
    private static void input(ServerPlayer player, Wire.Input input, float yaw, float pitch, Vec3 cursor) {
        input(player, input, yaw, pitch, cursor, -1);
    }
    private static void input(ServerPlayer player, Wire.Input input, float yaw, float pitch, Vec3 cursor, int anchor) {
        int sequence = input.sequence();
        if (!claim(player, sequence)) return;
        if (!player.isAlive() || player.isSpectator()) { if (casting(input.action())) ServerMotion.reject(player, sequence); return; }
        if (input.action() == Wire.SELECT) { select(player, "skeleton"); return; }
        var combat = combat(player);
        if (!active(player) || combat == null || !current(combat)) { if (casting(input.action())) ServerMotion.reject(player, sequence); return; }
        int index = input.slot() - 2;
        if (input.action() == Wire.BASIC_TAP || input.action() == Wire.BASIC_START
                || input.action() == Wire.PILLAGER_FIRE || input.action() == Wire.EQUIPMENT)
            MatchEconomy.interruptSpell(player);
        if (input.action() == Wire.BASIC_TAP || input.action() == Wire.BASIC_START
                || input.action() == Wire.PILLAGER_FIRE)
            MatchRooms.cancelRecall(player);
        switch (input.action()) {
            case Wire.BASIC_START -> {
                if (V19SignatureMechanics.tryInteractTunnel(player, now(player))) { sync(player); break; }
                if (combat.skills().hasJumpChainWaiting()) {
                    Vec3 aimGround = ArenaFields.ground(player, 8);
                    if (aimGround == null) {
                        Vec3 dir = Vec3.directionFromRotation(pitch, yaw).multiply(1, 0, 1);
                        if (dir.lengthSqr() > 1e-5) aimGround = player.position().add(dir.normalize().scale(5.5));
                    }
                    if (combat.skills().jumpChainClick(aimGround, now(player))) { sync(player); break; }
                }
                // Overhead attacks use a validated BasicTarget packet.
            }
            case Wire.BASIC_TAP -> {
                if (V19SignatureMechanics.tryInteractTunnel(player, now(player))) { sync(player); break; }
                if (combat.skills().hasJumpChainWaiting()) {
                    Vec3 aimDir = Vec3.directionFromRotation(pitch, yaw);
                    float prevYaw = player.getYRot(), prevPitch = player.getXRot();
                    player.setYRot(yaw); player.setXRot(pitch);
                    Vec3 aimGround = ArenaFields.ground(player, 8);
                    player.setYRot(prevYaw); player.setXRot(prevPitch);
                    if (aimGround == null) {
                        Vec3 flat = aimDir.multiply(1, 0, 1);
                        if (flat.lengthSqr() > 1e-5) aimGround = player.position().add(flat.normalize().scale(5.5));
                    }
                    if (combat.skills().jumpChainClick(aimGround, now(player))) { sync(player); break; }
                }
                if (input.slot() == 1
                        && player.containerMenu == player.inventoryMenu && player.getInventory().getSelectedSlot() == 0)
                    combat.tap(now(player), Vec3.directionFromRotation(pitch, yaw));
            }
            case Wire.BASIC_STOP -> combat.releaseHold();
            case Wire.BASIC_CANCEL -> combat.stop();
            case Wire.PILLAGER_FIRE -> {
                if (combat.pillager() != null && input.slot() == 5 && player.containerMenu == player.inventoryMenu
                        && player.getInventory().getSelectedSlot() == 0)
                    combat.pillager().fire(now(player), Vec3.directionFromRotation(pitch, yaw));
            }
            case Wire.CAST, Wire.CAST_BEGIN, Wire.CAST_RELEASE, Wire.CAST_CANCEL, Wire.CAST_RELEASE_MANUAL -> {
                if (input.action() == Wire.CAST_CANCEL && EngineV2ArtilleryPlanes.artilleryRooted(player)) {
                    EngineV2ArtilleryPlanes.cancelArtillery(player, combat.skills(), now(player));
                    sync(player);
                    break;
                }
                castInput(player, index, sequence, input.action(), yaw, pitch, null, null);
            }
            case Wire.UPGRADE -> {
                if (index < 0 || index > 3) return;
                upgrade(player, index); HeroKit.selectWeapon(player, 0);
            }
            case Wire.LEAVE -> { if (input.slot() == 9) requestDebugLeave(player); }
            case Wire.LEVEL_UP -> { if (OpTraining.allowed(player)) levelUp(player); }
            case Wire.TOGGLE_LAYOUT -> {
                if (input.slot() == CombatLayoutToken.SLOT) CombatSettings.toggleLayout(player);
            }
            case Wire.EQUIPMENT, Wire.SUMMONER -> {
                boolean used = withInputSequence(player, sequence, () -> input.action() == Wire.EQUIPMENT
                        ? BattleLoadout.useEquipment(player, input.slot() - 1, cursor)
                        : BattleLoadout.useSummoner(player, input.slot() - 1, yaw, pitch, cursor, anchor));
                if (used) {
                    MatchRooms.cancelRecall(player);
                    combat.skills().interruptChannelByAction(now(player));
                    combat.pauseForSkill();
                }
            }
            case Wire.TEST_COOLDOWN, Wire.TEST_LEVEL, Wire.TEST_RESOURCE -> {
                var token = input.action() == Wire.TEST_COOLDOWN ? TrainingTokens.COOLDOWN
                        : input.action() == Wire.TEST_LEVEL ? TrainingTokens.LEVEL : TrainingTokens.RESOURCE;
                if (input.slot() == token.index && player.containerMenu == player.inventoryMenu) OpTraining.use(player, token);
            }
            default -> { return; }
        }
        sync(player);
    }
    private static void castInput(ServerPlayer player, int index, int sequence, int phase, float yaw, float pitch, Vec3 origin, Vec3 end) {
        castInput(player, index, sequence, phase, yaw, pitch, origin, end, null, null);
    }
    private static void castInput(ServerPlayer player, int index, int sequence, int phase, float yaw, float pitch,
                                  Vec3 origin, Vec3 end, LivingEntity selectedTarget, Vec3 selectedDirection) {
        var combat = combat(player);
        if (index < 0 || index > 3 || combat == null || player.containerMenu != player.inventoryMenu) {
            if (casting(phase)) ServerMotion.reject(player, sequence); return;
        }
        if (phase == Wire.CAST_CANCEL) { combat.skills().cancelCast(index, now(player)); return; }
        MatchEconomy.interruptSpell(player);
        MatchRooms.cancelRecall(player);
        if (phase == Wire.CAST_BEGIN) {
            // A range preview alone does not replace a clicked attack order. Starting a real
            // charge is a gameplay action, however, and must not be interrupted by the next shot.
            if (combat.skills().beginCast(index, now(player), sequence)) {
                var skill = obj(obj(combat.hero, "skills"), combat.skills().activeSkill(index));
                if (!obj(skill, "charge").isEmpty()) combat.pauseForSkill();
            }
            return;
        }
        boolean manual = phase == Wire.CAST_RELEASE_MANUAL;
        // A ground cursor has one point. The separate drag intent carries a start and an end.
        boolean groundPicked = origin != null && end == null;
        // New clients can attach the release point to a directional skill. Re-evaluate from the
        // live hero position even when a previous recovery buffered the command for a few ticks.
        boolean aimed = manual && groundPicked && TargetCastRules.directionalCursor(
                obj(obj(combat.hero, "skills"), combat.skills().activeSkill(index)));
        boolean fixedDrag = origin != null && end != null;
        Vec3 aim = aimed ? TargetCastRules.cursorHeading(player.position(), origin)
                : selectedDirection != null ? selectedDirection : groundPicked ? origin.subtract(player.getEyePosition())
                : ServerAimIntent.direction(player);
        if (aimed && aim == null) {
            combat.skills().cancelCast(index, now(player));
            ServerMotion.reject(player, sequence);
            return;
        }
        if (aimed) ServerAimIntent.accept(player, aim);
        if (aim == null || aim.lengthSqr() < .00001) aim = Vec3.directionFromRotation(pitch, yaw);
        Vec3 direction = fixedDrag ? end.subtract(player.getEyePosition()) : aim;
        if ((combat.skills().castBlocksBasic(now(player)) || combat.skills().hasQueuedCharge(index))
                && combat.skills().bufferCastInput(now(player), index, () -> {
            if (ready(player) && combat(player) == combat) {
                castInput(player, index, sequence, phase, yaw, pitch, origin, end, selectedTarget, direction);
                sync(player);
            } else ServerMotion.reject(player, sequence);
        }, () -> ServerMotion.reject(player, sequence))) return;
        boolean accepted = false;
        INPUT_CURRENT.put(player.getUUID(), sequence);
        float latestYaw = player.getYRot(), latestPitch = player.getXRot();
        try {
            if (direction.lengthSqr() > .00001) {
                player.setYRot((float)Math.toDegrees(Math.atan2(-direction.x, direction.z)));
                player.setXRot((float)-Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance())));
            }
            if (groundPicked && !aimed) accepted = combat.skills().castGround(index, now(player), origin, phase);
            else if (selectedTarget != null)
                accepted = phase == Wire.CAST ? combat.skills().castTarget(index, now(player), selectedTarget)
                        : combat.skills().releaseTargetCast(index, now(player), selectedTarget);
            else if (fixedDrag)
                accepted = combat.skills().castAt(index, now(player), origin, end.subtract(origin));
            else accepted = phase == Wire.CAST ? combat.skills().cast(index, now(player)) : combat.skills().releaseCast(index, now(player));
            if (accepted) {
                combat.skills().finishStingAction();
                combat.pauseForSkill();
            }
            HeroKit.selectWeapon(player, 0);
        } finally {
            player.setYRot(latestYaw); player.setXRot(latestPitch);
            INPUT_CURRENT.remove(player.getUUID()); ServerMotion.finishInput(player, sequence, accepted);
        }
    }
    private static void select(ServerPlayer player, String id) {
        if (MatchParticipant.saved(player)) return;
        if (HubTraining.enrolled(player)) { HubServer.choose(player, id); return; }
        if (HubProfile.saved(player)) { HubServer.open(player, "training"); return; }
        if (!HeroKit.op(player)) { tip(player, "职业进入/退出流程尚未开放；仅管理员可调试选职。"); return; }
        if (!player.isAlive() || player.isSpectator() || player.containerMenu != player.inventoryMenu) return;
        var hero = ArenaCatalog.snapshot().hero(id);
        if (hero == null || bool(hero, "hidden", false) && !HeroKit.op(player)) { tip(player, "职业不存在或已隐藏"); return; }
        if (!ServerPlayNetworking.canSend(player, Wire.Catalog.TYPE)) { tip(player, "请使用同版本 MobArena Fabric 客户端"); return; }
        var before = HeroProfile.get(player);
        if (before.active() && before.hero().equals(id)) return;
        clear(player); ArenaStatuses.clearSource(player);
        HeroProfile.get(player).choose(id).save(player);
        if (HeroKit.op(player)) OpTraining.enableAllDefaults(player);
        if (!before.active()) HeroKit.equip(player); else HeroKit.repair(player);
        resume(player, true);
        if (HeroKit.op(player)) OpTraining.ensure(player);
        tip(player, "已选择 " + str(hero, "name", id)); sync(player);
    }
    static void resume(ServerPlayer player, boolean full) {
        var profile = HeroProfile.get(player);
        var hero = ArenaCatalog.snapshot().hero(profile.hero());
        if (hero == null) { leave(player); return; }
        if (profile.beforeTraining().isPresent() && !OpTraining.allowed(player)) profile.restoreTraining().save(player);
        HeroProfile.get(player).reconcile().save(player);
        var combat = new ArenaCombat(player, profile.hero(), hero);
        var actor = NativeCombatActor.get(player);
        actor.bind(combat);
        ACTORS.put(player.getUUID(), player);
        actor.actorScope().onClose(() -> {
            ACTORS.remove(player.getUUID(), player);
            forget(player);
        });
        attributes(player, full); HeroKit.repair(player); forget(player);
        for (var viewer : player.level().players()) sendAppearance(viewer, player);
    }
    static void clear(ServerPlayer player) {
        var indexed = ACTORS.get(player.getUUID());
        if (indexed != null && indexed != player) return;
        ACTORS.remove(player.getUUID(), player);
        ArenaHitFeedback.clear(player);
        ServerHeroHover.forget(player);
        ServerAimIntent.forget(player);
        var combat = combat(player);
        if (combat != null) combat.close(now(player));
        ServerMotion.cancel(player); ServerControl.remove(player);
        fx(player, "clear", player.position(), Vec3.ZERO, 0);
        NativeCombatActor.remove(player); forget(player);
    }
    private static void requestDebugLeave(ServerPlayer player) {
        if (MatchParticipant.saved(player)) return;
        if (HubProfile.saved(player)) { HubServer.open(player, "home"); return; }
        if (!HeroKit.op(player)) { tip(player, "职业进入/退出流程尚未开放；仅管理员可调试退出。"); return; }
        leave(player);
    }
    static void leave(ServerPlayer player) {
        if (!active(player)) return;
        clear(player); ArenaStatuses.clearSource(player); ArenaStatuses.clear(player);
        HeroProfile.get(player).restoreTraining().save(player);
        float fraction = player.getHealth() / player.getMaxHealth();
        player.getAttribute(Attributes.MAX_HEALTH).removeModifier(HeroKit.id("health"));
        clearMovementSpeed(player);
        modifier(player, Attributes.STEP_HEIGHT, "step_height", 0);
        modifier(player, Attributes.ARMOR, "native_armor", 0);
        modifier(player, Attributes.MAX_ABSORPTION, "shields", 0);
        player.setHealth(Math.max(1, player.getMaxHealth() * fraction));
        HeroKit.restore(player); HeroKit.giveSelector(player); sync(player);
        for (var viewer : player.level().players()) sendAppearance(viewer, player);
    }
    public static void modifier(LivingEntity target, Holder<Attribute> key, String name, double value) {
        var attribute = target.getAttribute(key); if (attribute == null) return;
        if (value == 0) attribute.removeModifier(HeroKit.id(name));
        else attribute.addOrUpdateTransientModifier(new AttributeModifier(HeroKit.id(name), value, AttributeModifier.Operation.ADD_VALUE));
    }
    static void clearMovementSpeed(ServerPlayer player) {
        modifier(player, Attributes.MOVEMENT_SPEED, "speed", 0);
        modifier(player, Attributes.MOVEMENT_SPEED, "equipment_speed", 0);
        modifier(player, Attributes.MOVEMENT_SPEED, "burst_speed", 0);
    }
    static void attributes(ServerPlayer player, boolean full) {
        var combat = combat(player); if (combat == null) return;
        float fraction = player.getHealth() / player.getMaxHealth();
        var health = player.getAttribute(Attributes.MAX_HEALTH);
        health.addOrReplacePermanentModifier(new AttributeModifier(HeroKit.id("health"), Math.clamp(combat.base("health"), 1, 1_000_000)
                - health.getBaseValue(), AttributeModifier.Operation.ADD_VALUE));
        player.setHealth(full ? player.getMaxHealth() : Math.max(1, player.getMaxHealth() * fraction));
        var speed = MatchEconomy.movementSpeed(player, combat.statBlock());
        modifier(player, Attributes.MOVEMENT_SPEED, "speed", speed.base() - player.getAttributeBaseValue(Attributes.MOVEMENT_SPEED));
        modifier(player, Attributes.MOVEMENT_SPEED, "equipment_speed", speed.equipment());
        modifier(player, Attributes.MOVEMENT_SPEED, "burst_speed", speed.burst());
        modifier(player, Attributes.STEP_HEIGHT, "step_height", 1.0 - player.getAttributeBaseValue(Attributes.STEP_HEIGHT));
        neutralizeNativeArmor(player);
        modifier(player, Attributes.MAX_ABSORPTION, "shields", 1_000_000);
    }
    static void gain(ServerPlayer player, int amount) {
        var before = HeroProfile.get(player); var next = before.gain(amount); next.save(player);
        if (next.level() != before.level()) {
            var combat = combat(player); if (combat != null) combat.rebuildStats();
            attributes(player, false); HeroKit.repair(player);
        }
        sync(player);
    }
    private static void levelUp(ServerPlayer player) {
        if (MatchParticipant.saved(player)) return;
        if (!active(player) || !OpTraining.allowed(player)) return;
        var profile = HeroProfile.get(player);
        if (profile.need() <= 0) { tip(player, "英雄已满级"); sync(player); return; }
        gain(player, Math.max(1, profile.need() - profile.xp()));
    }
    static void toggleTrainingLevel(ServerPlayer player) {
        if (MatchParticipant.saved(player)) return;
        if (!active(player) || !OpTraining.allowed(player)) return;
        clear(player); HeroProfile.get(player).toggleTraining().save(player); resume(player, true);
        tip(player, "训练等级 " + level(player) + " · 退出英雄后恢复真实养成"); sync(player);
    }
    private static void upgrade(ServerPlayer player, int slot) {
        var profile = HeroProfile.get(player); int required = profile.requiredLevel(slot, profile.rank(slot) + 1);
        if (profile.rank(slot) >= profile.maxRank(slot)) combatTip(player, "技能已满阶");
        else if (profile.level() < required) combatTip(player, "需要英雄 " + required + " 级");
        else if (profile.points() < 1) combatTip(player, "技能点不足");
        else { profile.learn(slot).save(player); combatTip(player, "技能升阶成功"); }
    }
    public static boolean damage(ServerPlayer source, LivingEntity target, double raw, String type, boolean basic) {
        return damage(source, target, raw, type, basic, null);
    }
    public static boolean damage(ServerPlayer source, LivingEntity target, double raw, String type, boolean basic, String skill) {
        return damage(source, target, raw, type, basic, skill, false);
    }
    public static boolean damage(ServerPlayer source, LivingEntity target, double raw, String type, boolean basic, String skill, boolean ignoreShield) {
        return damage(source, target, raw, type, basic, skill, ignoreShield, DamageOrigin.of(source));
    }
    public static boolean damage(ServerPlayer source, LivingEntity target, double raw, String type, boolean basic,
                                 String skill, boolean ignoreShield, Vec3 incomingOrigin) {
        return resolveDamage(source, target, raw, type, DamagePath.effect(basic), skill, ignoreShield, incomingOrigin);
    }
    /** Only the melee release and the server's basic projectile resolvers have a direct contact. */
    static boolean weaponHit(ServerPlayer source, LivingEntity target, double raw, String type, Vec3 incomingOrigin) {
        return resolveDamage(source, target, raw, type, DamagePath.WEAPON, null, false, incomingOrigin);
    }
    /** One attack may deal several kinds of damage, but only the original contact starts a hit chain. */
    static boolean riderDamage(ServerPlayer source, LivingEntity target, double raw, String type, String skill) {
        return resolveDamage(source, target, raw, type, DamagePath.RIDER, skill, false, DamageOrigin.of(source));
    }
    private static boolean resolveDamage(ServerPlayer source, LivingEntity target, double raw, String type, DamagePath path,
                                         String skill, boolean ignoreShield, Vec3 incomingOrigin) {
        if (MatchRooms.paused(source) || MatchRooms.paused(target)) return false;
        // A previously applied Ignite keeps its original owner during the respawn timer.
        // Regular target, party and match checks below still apply to each pulse.
        boolean lingeringIgnite = "summoner".equals(skill) && "true_execute_periodic".equals(type)
                && MatchParticipant.waiting(source) && MatchRooms.arena(source) != null;
        if (reactionDepth >= 8 || !Double.isFinite(raw) || raw <= 0 || source.level() != target.level()
                || !source.isAlive() || (source.isSpectator() && !lingeringIgnite) || !ArenaCombat.target(source, target)) return false;
        boolean periodic = type.endsWith("_periodic");
        boolean basic = !periodic && path.triggersBasic();
        if (MatchVision.isWard(target)) return MatchVision.strike(source, target, basic);
        boolean siege = MatchUnits.building(target);
        if (siege && !path.canSiege(skill, type, ignoreShield)) return false;
        reactionDepth++;
        try (var feedbackImpact = ArenaHitFeedback.impact(source, target, skill)) {
        String kind = type.startsWith("magic") ? "magic" : type.startsWith("true") ? "true" : "physical";
        if (ArenaStatuses.immune(target, kind)) return false;
        Gear gear = SeasonGear.get(source);
        Gear defenderGear = target instanceof ServerPlayer holder ? SeasonGear.get(holder) : null;
        boolean proc = SeasonGear.PROC.equals(skill) || "summoner".equals(skill);
        boolean secondary = path.secondary(proc);
        boolean fixedCritical = type.contains("_critical_fixed");
        boolean critical = !siege && (fixedCritical || basic && (SeasonGear.crit(gear,target)
                || source.getRandom().nextDouble() < Math.clamp(stat(source, "crit_chance"), 0, 1)));
        double amount = type.contains("_execute") ? raw
                : raw * (critical && !fixedCritical ? Math.max(1, stat(source, "crit_multiplier")) : 1) * ArenaStatuses.outgoing(source)
                * ArenaStatuses.incoming(target, kind);
        boolean projectile = !type.contains("_area") && (type.contains("_projectile")
                || basic && (combat(source) != null ? combat(source).rangedWeapon()
                        : str(obj(definition(source), "weapon"), "mode", "melee").equals("ranged")));
        if (!Double.isFinite(amount) || amount <= 0) return false;
        var key = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath("mobarena", "combat_" + kind));
        DamageSource damage = new DamageSource(source.level().registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(key), source, source);
        if (!nativeEligible(target, damage) || target instanceof ServerPlayer p && MatchParticipant.waiting(p)
                || !siege && !MatchRooms.allowDamage(target, damage)) return false;
        GearHit contact = gear == null && defenderGear == null ? null
                : new GearHit(source,target,kind,skill,basic,periodic,critical,siege,secondary);
        if (defenderGear != null && defenderGear.block(contact)) return false;
        if (!siege && !proc && EngineV2PhysicsBailout.guarding(target)) return false;
        boolean spell = !basic && !periodic && path != DamagePath.RIDER && skill != null;
        // A failed hit must not spend a rune or apply Serpent's Fang before a parry.
        if (!ignoreShield && !siege) {
            try (var block = ArenaShields.planBlock(target, amount, kind, spell, projectile, periodic ? null : source)) {
                if (block != null) {
                    block.commit();
                    block.feedback(source);
                    recordCombat(source, target);
                    if (!periodic) block.notifyAbsorption(source);
                    return false;
                }
            }
        }
        if (contact != null) amount = SeasonGear.modifyUnblocked(gear,defenderGear,contact,amount);
        if (siege) amount *= MatchUnits.siegeScale(target);
        if (!siege && !proc) {
            amount = V19SignatureMechanics.modifyIncomingDamage(source, target, amount, kind, projectile, periodic, skill);
            if (amount > 0) amount = EngineV2Mechanics.modifyIncomingDamage(source, target, amount, kind, projectile, periodic, skill);
        }
        if (!Double.isFinite(amount) || amount <= 0) return false;
        float before = target.getHealth() + target.getAbsorptionAmount();
        float feedbackHealthBefore = target.getHealth();
        JsonObject impactCounts = periodic ? null : StatusCountSync.snapshot(target);
        NativeCombatActor.get(source); NativeCombatActor.get(target);
        double absorbed;
        // A DoT has an owner for damage attribution, but no direct attacker for Charcoal Parry.
        boolean periodicParry = periodic && target instanceof ServerPlayer defender && heroId(defender).equals("wither_skeleton");
        var shield = ArenaStatuses.planShield(target, amount, kind, spell,
                projectile, ignoreShield, periodicParry ? null : source, incomingOrigin);
        try (shield) {
            amount = shield.remaining();
            // A consumed parry is a successful defence, not a landed attack. Capacity shields
            // are different: damage to them counts toward ordinary on-hit mechanics.
            if (shield.blocked() && amount <= 0) {
                shield.commit();
                shield.feedback(source);
                recordCombat(source, target);
                if (!periodic) shield.notifyAbsorption(source);
                return false;
            }
            if (projectile && target instanceof ServerPlayer player && kind.equals("physical"))
                amount *= 1 - Math.clamp(stat(player, "projectile_resist"), 0, .95);
            if (!kind.equals("true")) {
                double resistance = target instanceof ServerPlayer player && active(player)
                        ? stat(player, kind.equals("magic") ? "magic_resist" : "armor")
                        : kind.equals("physical") ? target.getAttributeValue(Attributes.ARMOR) : 0;
                resistance += MatchUnits.hullResistance(target);
                String penetration = kind.equals("magic") ? "magic_penetration" : "armor_penetration";
                if (kind.equals("physical")) resistance = FighterGear.armor(target,resistance);
                if (resistance > 0 && gear != null)
                    resistance *= 1 - Math.clamp(stat(source,penetration + "_percent"),0,1);
                amount *= FabricPlatform.get().damageMultiplier(resistance - Math.max(0,stat(source,penetration)));
            }
            if (contact != null) amount = SeasonGear.afterArmor(gear,defenderGear,contact,amount);
            if (type.equals("magic_poison_periodic")) amount = Math.min(amount,
                    Math.max(0, target.getHealth() - 1) + target.getAbsorptionAmount());
            boolean result = shield.absorbed() > 0 && shield.remaining() <= 0;
            if (amount > 0 && !siege && (V19SignatureMechanics.interceptFatalDamage(damage, target, amount, ignoreShield)
                    || EngineV2Mechanics.interceptFatalDamage(damage, target, amount, ignoreShield)
                    || SeasonGear.prevent(defenderGear,amount))) {
                shield.commit(); shield.feedback(source);
                recordCombat(source, target);
                MatchRooms.damaged(target, damage);
                return true;
            }
            if (amount > 0) result = hurtPrepared(source.level(), target, damage, amount, kind, skill, ignoreShield, path);
            if (!result) return false;
            shield.commit(); shield.feedback(source); absorbed = shield.absorbed();
        }
        // MatchParticipant.down revives the vanilla body at 1 HP during hurtServer.
        // It has zero remaining combat health, even if the victim started at exactly 1.
        boolean downed = target instanceof ServerPlayer p && MatchParticipant.waiting(p);
        float remainingHealth = downed ? 0 : target.getHealth();
        double healthDealt = Math.max(0, before - remainingHealth - (downed ? 0 : target.getAbsorptionAmount()));
        float hpLoss = Math.max(0, feedbackHealthBefore - remainingHealth);
        ArenaHitFeedback.hit(source, target, skill, basic, kind, hpLoss,
                critical, type.contains("_execute"), periodic);
        double dealt = healthDealt + absorbed;
        if (dealt <= 0) return false;
        if (!siege) onKitHurt(target);
        // Damage over time retains its owner but must not reapply the hit that inflicted it.
        if (DamagePath.directImpact(periodic, secondary, siege)) {
            SixHeroReworkMechanics.onDamageDealt(source, target, dealt, kind, basic, skill);
            EngineV2Mechanics.onDamageDealt(source, target, dealt, hpLoss, kind, basic, critical, skill);
            if (hpLoss > 0) V19SignatureMechanics.onDamageDealt(source, target, hpLoss, kind, basic, skill);
        }
        if (!proc && !siege) {
            EngineV2PhysicsBailout.healRiders(target, dealt, now(source));
            if (hpLoss > 0) V19SignatureMechanics.storePandaGrit(source, target, hpLoss);
        }
        recordCombat(source, target);
        if (!secondary) CombatSounds.hit(source, target, skill, basic, critical);
        if (!periodic && !secondary && hpLoss > 0 && target instanceof ServerPlayer hurtPlayer)
            CombatSounds.hurt(hurtPlayer,hurtPlayer.position());
        if (contact != null) SeasonGear.landed(gear,defenderGear,contact,dealt);
        if (!periodic) {
            int serial = nextCueSerial();
            StatusCountSync.confirmed(source, serial, target, impactCounts);
            int impactFlags = critical ? Wire.CUE_CRITICAL : 0;
            if ("sonic".equals(skill) && "warden".equals(heroId(source)))
                impactFlags |= WardenEcho.tierFlags(impactCounts);
            // Only settled direct spell damage can activate a passive accent. Never treat a DoT,
            // gear proc, siege hit or the triggering basic as a second passive activation.
            var caster = !basic && !proc && !siege && skill != null ? combat(source) : null;
            String visualSkill = caster == null ? skill : caster.skills().damagePresentation(skill, target, now(source));
            cue(source, visualSkill, Wire.CUE_IMPACT, serial, target.getBoundingBox().getCenter(),
                    source.getLookAngle(), EngineClock.legacyTicksToEngine("passive".equals(skill) ? 8 : 6), impactFlags);
        }
        if (!basic) fx(source, "hit:" + heroId(source), target.getBoundingBox().getCenter(), new Vec3(dealt, 0, 0), EngineClock.legacyTicksToEngine(8));
        if (!periodic) ArenaStatuses.wake(target);
        FabricPlatform.get().events().publish(new ArenaEvents.DamageApplied(source.getUUID(), target.getUUID(), heroId(source), dealt, kind, critical));
        // Keep siege feedback, rewards and combat visibility, but never proc on-hit skills or vamp.
        if (siege) return true;
        if (basic) {
            var combat = combat(source);
            if (combat != null) {
                ArenaSkills skills = combat.skills();
                if (path == DamagePath.WEAPON && combat.heroId.equals("cave_spider"))
                    skills.caveFangHit(target, now(source));
                if (path == DamagePath.WEAPON && combat.heroId.equals("zombie"))
                    skills.zombieRushHit(target, now(source));
                skills.v9BBasicHit(target,now(source));
                if (skills.earlyOffensiveHit()) skills.offensiveHit(target, now(source));
                skills.trigger("attack", target, now(source));
                if (!skills.earlyOffensiveHit()) skills.offensiveHit(target, now(source));
            }
        }
        if (!periodic && path != DamagePath.RIDER && !downed && target instanceof ServerPlayer player && target.isAlive()) {
            var combat = combat(player); if (combat != null) {
                if (healthDealt > 0) combat.skills().interruptDamage(now(target));
                combat.skills().trigger("hurt", source, now(target));
            }
        }
        double vamp = "summoner".equals(skill) ? 0 : stat(source, basic ? "life_steal" : "spell_vamp");
        if (type.equals("magic_wither_periodic") && !ArenaStatuses.has(source, "break_passive")) {
            JsonObject sustain = obj(definition(source), "periodicHealing");
            double range = num(sustain, "range", 0);
            if (str(sustain, "mechanic", "").equals("wither") && range > 0 && source.distanceToSqr(target) <= range * range)
                vamp += num(sustain, "fraction", 0);
        }
        if (vamp > 0 && healthDealt > 0) {
            double fraction = Math.clamp(vamp, 0, 1);
            if (!basic && skill != null && !(target instanceof ServerPlayer))
                fraction *= num(ArenaCatalog.snapshot().skill(heroId(source), skill), "nonHeroVampMultiplier", 1);
            if (basic && gear != null) gear.effect(MarksmanGear.class).lifesteal(gear,healthDealt*fraction);
            heal(source, source, healthDealt * fraction);
        }
        if (!periodic) shield.notifyAbsorption(source);
        return true;
        } finally { reactionDepth--; }
    }
    public static void heal(ServerPlayer source, LivingEntity target, double raw) {
        if (MatchRooms.paused(source) || MatchRooms.paused(target)) return;
        if (MatchUnits.building(target) || MatchVision.isWard(target)) return;
        if (!Double.isFinite(raw) || raw <= 0 || !target.isAlive()) return;
        float before = target.getHealth();
        double boosted = raw * (1 + Math.max(0, stat(source, "heal_shield_power") + RuneEffects.aidBonus(source, target)));
        double recovery = ArenaStatuses.recovery(target);
        double effective = boosted * recovery;
        double prevented = Math.max(0, boosted - effective);
        effective = EngineV2Mechanics.modifyHeal(source, target, effective, prevented);
        target.heal((float) Math.min(1_000_000, effective));
        ArenaHitFeedback.heal(source, target, before);
        SeasonGear.aid(source,target,target.getHealth()-before,false);
    }
    static boolean trueSelfDamage(ServerPlayer player, double amount) {
        if (MatchRooms.paused(player)) return false;
        if (!Double.isFinite(amount) || amount <= 0 || ArenaStatuses.immune(player, "true")) return false;
        var key = ResourceKey.create(Registries.DAMAGE_TYPE, HeroKit.id("combat_true"));
        var source = new DamageSource(player.level().registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(key));
        return nativeEligible(player, source) && hurtPrepared(player.level(), player, source, amount, "true", null, true, DamagePath.SPELL);
    }
    private static boolean hurtPrepared(ServerLevel world, LivingEntity target, DamageSource source, double amount,
                                        String kind, String skill, boolean ignoreShield, DamagePath path) {
        PREPARED_HITS.push(new PreparedNativeHit(target, source, kind, skill, ignoreShield, path));
        try { return target.hurtServer(world, source, (float)Math.min(amount, 1_000_000)); }
        finally { PREPARED_HITS.pop(); }
    }
    private static String nativeKind(DamageSource source) {
        for (String kind : new String[]{"physical", "magic", "true"})
            if (source.is(ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath("mobarena", "combat_" + kind)))) return kind;
        return source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_LIGHTNING) || source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.INDIRECT_MAGIC) || source.is(DamageTypes.WITHER) || source.is(DamageTypes.DRAGON_BREATH) ? "magic" : "physical";
    }
    private static boolean nativeEligible(LivingEntity target, DamageSource source) {
        return target.isAlive() && !target.isRemoved() && target.level() instanceof ServerLevel level
                && !target.isInvulnerableTo(level, source)
                && !(source.is(DamageTypeTags.IS_FIRE) && target.hasEffect(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE));
    }
    /** The transfer has already paid the attacker's multipliers. Use the guardian's ordinary
     * shield and resistance pipeline, keeping the attacker for credit but never reflecting or
     * sharing the transfer again, even when two guardians protect one another. */
    private static final class TransferredDamage extends DamageSource {
        TransferredDamage(ServerPlayer guardian, LivingEntity attacker, String kind) {
            super(guardian.level().registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
                    .getOrThrow(ResourceKey.create(Registries.DAMAGE_TYPE, HeroKit.id("combat_" + kind))), attacker, attacker);
        }
        @Override public boolean scalesWithDifficulty() { return false; }
    }
    static boolean transferDamage(ServerPlayer guardian, LivingEntity attacker, String kind, double amount) {
        if (!Double.isFinite(amount) || amount <= 0 || MatchParticipant.waiting(guardian)) return false;
        if (ArenaStatuses.immune(guardian, kind)) return true;
        return guardian.hurtServer(guardian.level(), new TransferredDamage(guardian, attacker, kind),
                (float)Math.min(1_000_000, amount));
    }
    public static float nativeDamage(LivingEntity target, DamageSource source, float raw) {
        if (MatchRooms.paused(target) || MatchRooms.paused(source.getEntity())) return 0;
        // Revalidate at the actual HP write, including bypass damage and nested native callbacks.
        if (MatchUnits.building(target) && !MatchRooms.allowDamage(target, source)) return 0;
        if (!ownedDamage(target, source) && ArenaSummons.nativeDamageSource(source)) return 0;
        if (ownedDamage(target, source) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !Float.isFinite(raw) || raw <= 0) return raw;
        NativeCombatActor.get(target);
        String kind = nativeKind(source);
        double amount = raw * ArenaStatuses.incoming(target, kind);
        var attacker = source.getEntity();
        if (attacker instanceof ServerPlayer player && source.is(DamageTypes.PLAYER_ATTACK) && !ArenaStatuses.canAttack(player)) return 0;
        if (!(source instanceof TransferredDamage) && attacker instanceof LivingEntity living) amount *= ArenaStatuses.outgoing(living);
        if (!nativeEligible(target, source) || ArenaStatuses.immune(target, kind)) return 0;
        NativeDamageCall call = DAMAGE_CALLS.peek();
        boolean projectile = source instanceof MatchUnits.UnitAttack unit
                ? unit.projectile() : source.is(DamageTypeTags.IS_PROJECTILE);
        if (!(source instanceof TransferredDamage) && !MatchUnits.building(target)) {
            boolean missile = projectile || source instanceof MatchUnits.UnitAttack && attacker instanceof LivingEntity living
                    && MatchUnits.tower(living);
            if (missile && attacker instanceof LivingEntity shooter && V19SignatureMechanics.reflectProjectile(shooter, target)) {
                if (call != null && call.target == target && call.source == source) call.reflected = true;
                return 0;
            }
            amount = V19SignatureMechanics.modifyIncomingDamage(attacker instanceof LivingEntity living ? living : null,
                    target, amount, kind, false, false, null);
            if (amount > 0) amount = EngineV2Mechanics.modifyIncomingDamage(attacker instanceof LivingEntity living ? living : null,
                    target, amount, kind, projectile, false, null);
            if (!Double.isFinite(amount) || amount <= 0) return 0;
        }
        Gear defender = null;
        GearHit impact = null;
        if (source instanceof MatchUnits.UnitAttack hit && target instanceof ServerPlayer player) {
            defender = SeasonGear.get(player);
            if (defender != null) {
                impact = SeasonGear.environment(player, hit.gearBasic());
                if (defender.block(impact)) return 0;
                if (call != null && call.target == target && call.source == source) {
                    var guard = ArenaShields.planBlock(target, amount, kind, !hit.basic() && !projectile, projectile,
                            attacker instanceof LivingEntity living ? living : null);
                    if (guard != null) {
                        call.shieldHit = new ArenaStatuses.ShieldHit(guard);
                        return 0;
                    }
                }
                amount = SeasonGear.modifyUnblocked(null, defender, impact, hit.mitigate(defender, amount));
                if (!Double.isFinite(amount) || amount <= 0) return 0;
                if (call != null && call.target == target && call.source == source) {
                    call.unitDefender = defender;
                    call.unitImpact = impact;
                }
            }
        }
        if (call != null && call.target == target && call.source == source) {
            boolean spell = !(source instanceof TransferredDamage) && attacker != null && !source.is(DamageTypes.PLAYER_ATTACK) && !projectile
                    && !(source instanceof MatchUnits.UnitAttack unit && unit.basic());
            call.shieldHit = ArenaStatuses.planShield(target, amount, kind, spell, projectile, false,
                    attacker instanceof LivingEntity living ? living : null,
                    source.getDirectEntity() == null ? null : source.getDirectEntity().position());
            amount = call.shieldHit.remaining();
        }
        if (target instanceof ServerPlayer player && active(player)) {
            neutralizeNativeArmor(player);
            if (ArenaStatuses.immune(player, kind)) return 0;
            double penetration = attacker instanceof ServerPlayer owner
                    ? stat(owner, kind.equals("magic") ? "magic_penetration" : "armor_penetration") : 0;
            boolean combatPhysical = source.is(ResourceKey.create(Registries.DAMAGE_TYPE, HeroKit.id("combat_physical")));
            if (kind.equals("magic") || kind.equals("physical") && (!source.is(DamageTypeTags.BYPASSES_ARMOR) || combatPhysical)) {
                double resistance = kind.equals("magic") ? stat(player, "magic_resist") : FighterGear.armor(player, stat(player, "armor"));
                amount *= FabricPlatform.get().damageMultiplier(resistance - Math.max(0, penetration));
            }
            if (kind.equals("physical") && projectile)
                amount *= 1 - Math.clamp(stat(player, "projectile_resist"), 0, .95);
        }
        if (!kind.equals("true")) {
            int bonus = MatchUnits.hullResistance(target);
            if (bonus > 0) amount *= FabricPlatform.get().damageMultiplier(bonus);
        }
        // Delay or redirect damage before testing lethality. Hero passives take priority over Guardian Angel.
        if (defender != null) amount = SeasonGear.afterArmor(null, defender, impact, amount);
        if (amount > 0 && (V19SignatureMechanics.interceptFatalDamage(source, target, amount, false)
                || EngineV2Mechanics.interceptFatalDamage(source, target, amount, false)
                || target instanceof ServerPlayer p && SeasonGear.prevent(SeasonGear.get(p), amount))) {
            if (call != null && call.target == target && call.source == source) call.fatalIntercepted = true;
            return 0;
        }
        return (float) Math.clamp(amount, 0, 1_000_000);
    }
    /** Captured at the native health write, before hurt reactions can heal or deal additional damage. */
    public static void nativeHealthDelta(LivingEntity target, DamageSource source, double delta) {
        if (delta > 0) HubServer.damage(target, source, (float)delta);
        var call = DAMAGE_CALLS.peek();
        if (delta > 0 || call != null && call.target == target && call.source == source && call.fatalIntercepted)
            MatchRooms.damaged(target, source);
        if (call != null && call.target == target && call.source == source && Double.isFinite(delta))
            call.actualHealthDelta += Math.max(0, delta);
    }
    private static void neutralizeNativeArmor(ServerPlayer player) {
        var armor = player.getAttribute(Attributes.ARMOR);
        armor.removeModifier(HeroKit.id("native_armor"));
        modifier(player, Attributes.ARMOR, "native_armor", -Math.max(0, armor.getValue()));
    }
    public static void fx(ServerPlayer source, String kind, Vec3 position, Vec3 direction, int duration) {
        fxOn(source, source, kind, position, direction, duration);
    }
    public static void fxOn(ServerPlayer source, LivingEntity target, String kind, Vec3 position, Vec3 direction, int duration) {
        var message = new Wire.Fx(kind, target.getId(), position.x, position.y, position.z,
                (float) direction.x, (float) direction.y, (float) direction.z, duration);
        boolean concealedTrap = kind.equals("visual:v23_cave_venom_box_stealth");
        for (var viewer : source.level().players())
            if ((!concealedTrap || viewer == source || source.isAlliedTo(viewer))
                    && viewer.distanceToSqr(position) <= 96 * 96 && MatchVision.allowEffect(viewer, target.getId(), position)
                    && ServerPlayNetworking.canSend(viewer, Wire.Fx.TYPE)) ServerPlayNetworking.send(viewer, message);
    }
    public static int nextCueSerial() { return cueSequence = cueSequence == Integer.MAX_VALUE ? 1 : cueSequence + 1; }
    public static void cue(ServerPlayer source, String skill, int phase, int serial, Vec3 origin, Vec3 direction, int duration, int flags) {
        cueAs(source, source, skill, phase, serial, origin, direction, duration, flags);
    }
    public static void cueAs(LivingEntity actor, ServerPlayer source, String skill, int phase, int serial, Vec3 origin, Vec3 direction, int duration, int flags) {
        var snapshot = ArenaCatalog.snapshot();
        String hero = heroId(source);
        int heroIndex = CueIds.hero(snapshot, hero), skillIndex = skill == null ? -1 : CueIds.skill(snapshot, hero, skill);
        if (heroIndex < 0 || skill != null && skillIndex < 0) return;
        if (actor == source) ArenaHitFeedback.cue(source, skill, phase, serial, origin, direction, flags);
        Vec3 dir = direction.lengthSqr() < .00001 ? Vec3.ZERO : direction.normalize();
        var message = new Wire.Cue(snapshot.revision(), actor.getId(), heroIndex, skillIndex, phase, serial, now(source),
                origin.x, origin.y, origin.z, (float)dir.x, (float)dir.y, (float)dir.z, Math.clamp(duration, 0, 12000), flags);
        for (var viewer : source.level().players())
            if (viewer.distanceToSqr(source) <= 96 * 96 || viewer.distanceToSqr(origin) <= 96 * 96 || viewer.distanceToSqr(actor) <= 96 * 96)
                sendCue(viewer, message);
    }
    public static void sendCue(ServerPlayer viewer, Wire.Cue message) {
        if (!MatchVision.allowEffect(viewer, message.actor(), new Vec3(message.x(), message.y(), message.z()))) return;
        if (ServerPlayNetworking.canSend(viewer, Wire.Cue.TYPE)) ServerPlayNetworking.send(viewer, message);
    }
    static void basicLock(ServerPlayer source, int serial, LivingEntity target) {
        var message = new Wire.BasicLock(source.getId(), serial, target.getId());
        for (var viewer : source.level().players())
            if (viewer.distanceToSqr(source) <= 96 * 96 && MatchVision.allowEffect(viewer, source.getId(), source.position())
                    && CombatVision.entity(viewer, target) && ServerPlayNetworking.canSend(viewer, Wire.BasicLock.TYPE))
                ServerPlayNetworking.send(viewer, message);
    }
    public static void region(ServerPlayer source, Wire.Region message) {
        Vec3 at = new Vec3(message.x(), message.y(), message.z());
        for (var viewer : source.level().players())
            if (viewer.distanceToSqr(source) <= 96 * 96 || viewer.distanceToSqr(at) <= 96 * 96) sendRegion(viewer, message);
    }
    public static void sendRegion(ServerPlayer viewer, Wire.Region message) {
        if (!MatchVision.allowEffect(viewer, message.actor(), new Vec3(message.x(), message.y(), message.z()))) return;
        if (ServerPlayNetworking.canSend(viewer, Wire.Region.TYPE)) ServerPlayNetworking.send(viewer, message);
    }
    private static void sendCatalog(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, Wire.Catalog.TYPE)) {
            ServerPlayNetworking.send(player, new Wire.Catalog(ArenaCatalog.snapshot().wireJson()));
            ArenaFields.replayTerrain(player);
        }
    }
    static void sendAppearance(ServerPlayer viewer, ServerPlayer owner) {
        if (MatchBot.isBot(viewer)) return;
        if (!MatchVision.allowTracking(viewer, owner)) return;
        HubServer.appearance(viewer, owner);
        if (ServerPlayNetworking.canSend(viewer, Wire.Appearance.TYPE))
            ServerPlayNetworking.send(viewer, new Wire.Appearance(owner.getId(), active(owner) ? heroId(owner) : ""));
        ServerHeroHover.replay(viewer, owner);
        EngineV2SpatialAnchors.replayBlazeOrbit(viewer, owner);
        ArenaStatuses.replayPresentationStatus(owner, viewer, "horse_dismounted_v6");
        var combat = combat(owner);
        if (combat != null && combat.pillager() != null && (viewer == owner
                || net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(owner).contains(viewer)))
            combat.pillager().sendState(viewer, now(owner), true);
    }
    /** Vanilla's client-loaded acknowledgement follows the client world lifecycle reset. */
    public static void replayReadyAppearance(ServerGamePacketListenerImpl connection) {
        var player = connection.player;
        if (player.connection != connection || !currentInputPlayer(player)
                || !ServerPlayNetworking.canSend(player, Wire.Appearance.TYPE)) return;
        long revision = ArenaCatalog.snapshot().revision();
        var before = READY_APPEARANCES.get(connection);
        if (before != null && before.body.get() == player && before.world.get() == player.level()
                && before.revision == revision) return;
        // The same world reset clears client selection circles. Re-snapshot currently authorized
        // units at the next geometry flush, including stationary mobs with unchanged radii.
        ArenaGeometrySync.forget(player);
        // Self is authorized even while hidden. Peers still require native tracking
        // and the same visibility gates as combat, including source-owned reveals.
        sendAppearance(player, player);
        player.level().players().stream()
                .filter(owner -> owner != player && !owner.isRemoved() && !owner.hasDisconnected()
                        && owner.level() == player.level() && player.distanceToSqr(owner) <= 96 * 96
                        && player.level().hasChunkAt(owner.blockPosition())
                        && net.fabricmc.fabric.api.networking.v1.PlayerLookup.tracking(owner).contains(player)
                        && (!owner.isInvisibleTo(player) || PillagerRuntime.revealed(player, owner))
                        && CombatVision.entity(player, owner))
                .sorted(java.util.Comparator.comparingDouble((ServerPlayer owner) -> player.distanceToSqr(owner))
                        .thenComparingInt(ServerPlayer::getId))
                .forEach(owner -> sendAppearance(player, owner));
        ServerCorpses.replay(player);
        READY_APPEARANCES.put(connection, new ReadyAppearance(new WeakReference<>(player),
                new WeakReference<>(player.level()), revision));
    }
    static void forget(ServerPlayer player) { LAST.remove(player.getUUID()); META.remove(player.getUUID()); EFFECTS.remove(player.getUUID()); ATTRIBUTES.remove(player.getUUID()); ServerHeroHover.forget(player); }
    public static void sync(ServerPlayer player) {
        PillagerRuntime.syncSmoke(player, now(player));
        ServerHeroHover.refresh(player);
        if (!ServerPlayNetworking.canSend(player, Wire.State.TYPE)) return;
        if (ServerPlayNetworking.canSend(player, Wire.Stats.TYPE)) {
            String stats = CombatStats.snapshot(player);
            if (!stats.equals(ATTRIBUTES.put(player.getUUID(), stats))) ServerPlayNetworking.send(player, new Wire.Stats(stats));
        }
        var profile = HeroProfile.get(player); var combat = combat(player); boolean on = profile.active() && combat != null;
        if (ServerPlayNetworking.canSend(player, Wire.Statuses.TYPE)) {
            var rows = ArenaStatuses.reading(player);
            for (var row : rows) { row.getAsJsonObject().remove("name"); row.getAsJsonObject().remove("description"); }
            String json = rows.toString();
            if (!json.equals(EFFECTS.put(player.getUUID(), json))) ServerPlayNetworking.send(player, new Wire.Statuses(json));
        }
        if (on && ServerPlayNetworking.canSend(player, Wire.HeroState.TYPE)) {
            var skills = combat.skills();
            var meta = new Wire.HeroState(profile.hero(), (float) stat(player, "attack_range"), (float) stat(player, "attack_speed"),
                    str(obj(combat.hero, "resource"), "type", "none"), skills.activeSkill(0), skills.activeSkill(1), skills.activeSkill(2), skills.activeSkill(3));
            if (!meta.equals(META.put(player.getUUID(), meta))) ServerPlayNetworking.send(player, meta);
        }
        boolean cooldowns = on && !OpTraining.freeCooldown(player);
        int q = cooldowns ? combat.skills().cooldownTicks(0, now(player)) : 0, w = cooldowns ? combat.skills().cooldownTicks(1, now(player)) : 0;
        int e = cooldowns ? combat.skills().cooldownTicks(2, now(player)) : 0, r = cooldowns ? combat.skills().cooldownTicks(3, now(player)) : 0;
        var state = new Wire.State(on, profile.level(), profile.xp(), profile.need(), profile.points(), player.getHealth(), player.getMaxHealth(),
                on ? (float) combat.resource() : 0, on ? (float) combat.maximumResource() : 0, (float) ArenaStatuses.shieldAmount(player),
                profile.rank(0), profile.rank(1), profile.rank(2), profile.rank(3), q, w, e, r, 0, 0, 0);
        if (!state.equals(LAST.put(player.getUUID(), state))) ServerPlayNetworking.send(player, state);
    }
    private static void removeDummy(ServerPlayer player) { var dummy = DUMMIES.remove(player.getUUID()); if (dummy != null) dummy.discard(); }
    private static void dummy(ServerPlayer player) {
        if (MatchParticipant.saved(player)) return;
        var position = ArenaFields.ground(player, 12);
        if (position == null) { tip(player, "请瞄准地面"); return; }
        var dummy = EntityType.HUSK.create(player.level(), EntitySpawnReason.COMMAND); if (dummy == null) return;
        dummy.snapTo(position); if (!player.level().noCollision(dummy)) return;
        removeDummy(player); dummy.setNoAi(true);
        dummy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        dummy.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1); dummy.setHealth(1000);
        dummy.setCustomName(Component.literal("训练傀儡 · 1000生命")); dummy.setCustomNameVisible(true);
        if (player.level().addFreshEntity(dummy)) DUMMIES.put(player.getUUID(), dummy);
    }
}
