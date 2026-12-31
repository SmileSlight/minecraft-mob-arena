package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.BattleKeys;
import dev.mobarena.fullmod.CombatFeedback;
import dev.mobarena.fullmod.SceneStatusPackets;
import dev.mobarena.fullmod.PillagerPackets;
import dev.mobarena.fullmod.FeedbackPackets;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.data.SkillAimProfile;
import dev.mobarena.fullmod.client.mixin.SelectedSlotSync;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import dev.mobarena.fullmod.visual.GpuSkillFx;
import dev.mobarena.fullmod.visual.MatchStructureArt;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

public final class SkeletonClient implements ClientModInitializer {
    private static Wire.State state;
    private static Wire.HeroState heroState;
    private static Wire.Debuffs debuffs;
    private static long debuffStart;
    private static final Map<Integer, Long> charged = new HashMap<>();
    private static int preview;
    private static boolean firing;
    private static final BasicTargetOrder basicOrder = new BasicTargetOrder();
    private static boolean cannonPressHeld;
    private static int dragSlot;
    private static Vec3 dragOrigin;
    private static int vectorTargetEntity = -1;
    private static int pendingVectorTarget = -1;
    private static long previewStarted;
    private static Vec3 actionDirection;
    private static long actionUntil;
    private static int actionSerial;
    private static boolean leagueLast, classicLast;
    private static boolean detailedInventoryHeld;
    private static long aimTick = -1;
    private static int inputSequence;
    // A consumed press owns its release, even after a cancel or a change of screen.
    private static final Set<Integer> consumed = new HashSet<>();
    private static final Set<Integer> pausedKeys = new HashSet<>();
    private static KeyMapping prevHeroKey;
    private static KeyMapping nextHeroKey;

    @Override
    public void onInitializeClient() {
        dev.mobarena.fullmod.vfx.presets.HeroRecipeVfx.preloadAsync();
        MobaCamera.init();
        prevHeroKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.mobarena.prev_hero", GLFW.GLFW_KEY_UP, KeyMapping.Category.GAMEPLAY));
        nextHeroKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.mobarena.next_hero", GLFW.GLFW_KEY_DOWN, KeyMapping.Category.GAMEPLAY));
        ClientCorpses.init();
        ClientArenaGeometry.init();
        dev.mobarena.fullmod.server.ArenaFields.setClientWallPass(ClientTerrain::ownWallPassThrough);
        ClientPlayNetworking.registerGlobalReceiver(Wire.Appearance.TYPE, (value, context) -> {
            HeroAppearance.set(value.entity(), value.hero());
            dev.mobarena.fullmod.vfx.presets.HeroRecipeVfx.warmupHero(value.hero());
            MotionRenderer.warmup(value.hero());
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.HoverState.TYPE, (value, context) -> ClientHover.receive(value));
        ClientPlayNetworking.registerGlobalReceiver(Wire.Catalog.TYPE, (value, context) -> {
            interrupt();
            clearVisuals();
            ArenaCatalog.installClientJson(value.json());
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.Stats.TYPE, (value, context) -> ClientStats.accept(value.json()));
        ClientPlayNetworking.registerGlobalReceiver(PillagerPackets.State.TYPE, (value, context) -> PillagerClient.receive(value));
        ClientPlayNetworking.registerGlobalReceiver(PillagerPackets.Smoke.TYPE, (value, context) -> PillagerClient.receive(value));
        ClientPlayNetworking.registerGlobalReceiver(FeedbackPackets.Event.TYPE, (value, context) -> ClientHitFeedback.receive(value, context.client()));
        ClientPlayNetworking.registerGlobalReceiver(Wire.BasicLock.TYPE, (value, context) -> SkeletonVisuals.basicLock(value));
        ClientPlayNetworking.registerGlobalReceiver(Wire.HeroState.TYPE, (value, context) -> {
            if (heroState != null && !heroState.hero().equals(value.hero())) {
                interrupt();
                ClientMotion.clear();
                ClientStatusCounts.clearPrivate();
                if (context.client().player != null) {
                    int actor = context.client().player.getId();
                    clearActorActions(actor);
                    // Appearance and its form state may arrive before the new local hero metadata.
                    ClientHover.appearanceChanged(actor, value.hero());
                }
            }
            heroState = value;
            dev.mobarena.fullmod.vfx.presets.HeroRecipeVfx.warmupHero(value.hero());
            MotionRenderer.warmup(value.hero());
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.State.TYPE, (value, context) -> {
            if (!value.active()) {
                TrainingHeroPanel.clear();
                interrupt();
                debuffs = null;
                ClientMotion.clear();
                ClientStats.reset();
                ClientStatusCounts.clearPrivate();
                if (context.client().player != null) clearActor(context.client().player.getId());
            }
            state = value;
            if (value.active()) SkillBadges.observeState(value);
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.Debuffs.TYPE, (value, context) -> {
            debuffs = value;
            debuffStart = context.client().level == null ? 0 : MatchClient.gameTime(context.client().level.getGameTime());
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.Fx.TYPE, (effect, context) -> {
            if (effect.kind().equals("clear")) clearActor(effect.owner());
            if (context.client().level != null) BowCycle.effect(effect, context.client().level.getGameTime());
            if (effect.kind().equals("e") && context.client().level != null) {
                charged.put(effect.owner(), MatchClient.gameTime(context.client().level.getGameTime()) + effect.duration());
            }
            SkeletonVisuals.effect(effect);
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.Cue.TYPE, (value, context) -> {
            if (!CueIds.valid(value, ArenaCatalog.clientSnapshot())) return;
            if (value.phase() == Wire.CUE_IMPACT && (value.flags() & Wire.CUE_FIELD_CONTACT) != 0) {
                GpuSkillFx.fieldContact(value);
                return;
            }
            if (value.phase()==Wire.CUE_IMPACT && (value.flags() & Wire.CUE_PASSIVE_FX)!=0) {
                dev.mobarena.fullmod.vfx.presets.RosterVfx.passive(value);
                return;
            }
            var player = context.client().player;
            if (player != null && value.actor() == player.getId() && controlsAim(value)) {
                acceptFacing(value);
            }
            BowCycle.cue(value);
            PlayerActions.cue(value);
            GpuSkillFx.cue(value);
            SkeletonVisuals.cue(value);
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.ChargeEnd.TYPE, (value, context) -> {
            if (chargePress == value.press() && (preview != 0 || dragSlot != 0)) clearHeldPreview();
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.Region.TYPE, (value, context) -> ClientRegions.receive(value));
        ClientPlayNetworking.registerGlobalReceiver(Wire.ObjectCue.TYPE, (value, context) -> ClientObjects.receive(value));
        ClientPlayNetworking.registerGlobalReceiver(SceneStatusPackets.Counts.TYPE, (value, context) -> ClientStatusCounts.receive(value));
        ClientPlayNetworking.registerGlobalReceiver(SceneStatusPackets.Target.TYPE, (value, context) -> ClientStatusCounts.receive(value));
        ClientPlayNetworking.registerGlobalReceiver(SceneStatusPackets.PrivateMarks.TYPE, (value, context) -> ClientStatusCounts.receive(value));
        ClientPlayNetworking.registerGlobalReceiver(SceneStatusPackets.Terrain.TYPE, (value, context) -> ClientTerrain.receive(value));
        ClientPlayNetworking.registerGlobalReceiver(Wire.Control.TYPE, (value, context) -> {
            ClientControl.receive(value);
            int slot = dragSlot != 0 ? dragSlot : preview;
            if (slot != 0 && (!ClientControl.allowsCast() || !ClientControl.canKeepTarget())
                    && !ClientControl.canCleanseCast(slot)) cancelPreview();
            if (!ClientControl.canKeepTarget() || firing && !ClientControl.allowsAttack()) stopAttacking();
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.Motion.TYPE, (value, context) -> {
            ClientMotion.receive(value);
            dev.mobarena.fullmod.vfx.presets.RosterPaths.motion(value);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            TrainingHeroPanel.clear();
            state = null;
            heroState = null;
            ArenaCatalog.clearClient();
            HeroAppearance.clear();
            debuffs = null;
            charged.clear();
            BowCycle.clear();
            clearVisuals();
            inputSequence = 0;
            preview = 0;
            dragSlot = 0; dragOrigin = null; vectorTargetEntity = -1; pendingVectorTarget = -1; leagueLast = classicLast = false;
            ClientStats.reset();
            firing = false;
            basicOrder.clear();
            cannonPressHeld = false;
            consumed.clear();
            pausedKeys.clear();
            detailedInventoryHeld = false;
            MobaCamera.reset(client);
        }));
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> {
            GpuSkillFx.requestWarmup();
            TrainingHeroPanel.clear();
            MobaCamera.reset(client);
            HeroAppearance.clear();
            interrupt();
            consumed.clear();
            cannonPressHeld = false;
            detailedInventoryHeld = false;
            charged.clear();
            BowCycle.clear();
            clearVisuals();
            debuffs = null;
            ClientStats.reset();
        });
        ClientTickEvents.START_CLIENT_TICK.register(MobaCamera::tick);
        ClientTickEvents.END_CLIENT_TICK.register(MobaCamera::finishMovementFacing);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientControl.tick(); ClientMotion.tick(); ClientHover.tick(); ClientRegions.tick(); ClientObjects.tick(); ClientTerrain.tick(); ClientStatusCounts.tick(); PillagerClient.tick(); ClientHitFeedback.tick(client); PlayerActions.tick(); GpuSkillFx.tick();
            dev.mobarena.fullmod.client.rig.ActorAnimatorStore.tick(client.level);
            dev.mobarena.fullmod.client.rig.RigSocketRegistry.tick(client.level);
            if (prevHeroKey != null) while (prevHeroKey.consumeClick()) cycleHero(client, -1);
            if (nextHeroKey != null) while (nextHeroKey.consumeClick()) cycleHero(client, 1);
            if (detailedInventoryHeld && (!client.isWindowActive()
                    || GLFW.glfwGetKey(client.getWindow().handle(), BattleKeys.inventoryKey(true)) != GLFW.GLFW_PRESS))
                detailedInventoryHeld = false;
            pointerMoved();
            if (basicOrder.active() && !validBasicOrder(client)) stopAttacking();
            boolean league = CombatPreferences.leagueControls();
            boolean classic = league && CombatPreferences.classic();
            if (league != leagueLast || classic != classicLast) {
                interrupt();
                consumed.clear();
                cannonPressHeld = false;
                if (league) {
                    // Do not interpret a W/D held across the change as movement or a fresh cast.
                    for (var key : new KeyMapping[]{client.options.keyUp, client.options.keyLeft,
                            client.options.keyDown, client.options.keyRight}) key.setDown(false);
                }
                leagueLast = league;
                classicLast = classic;
            }
            if (client.level != null) BowCycle.tick(client.level.getGameTime());
            if (client.level != null && !charged.isEmpty()) {
                long now = MatchClient.gameTime(client.level.getGameTime());
                charged.values().removeIf(end -> end <= now);
            }
            if (preview != 0 || firing || dragSlot != 0 || isTurnableChargeHeld()) {
                if ((preview != 0 || firing || dragSlot != 0) && (!playable(client) || client.player.getInventory().getSelectedSlot() != 0
                        || dragSlot != 0 && !CombatPanels.visible())) {
                    interrupt();
                } else if (playable(client) && client.level != null) {
                    boolean turningCharge = isTurnableChargeHeld();
                    if (turningCharge) {
                        Vec3 live = previewDirection();
                        if (live.horizontalDistanceSqr() > 1e-5) {
                            actionDirection = live;
                            actionUntil = Math.max(actionUntil, MatchClient.visualNanos(System.nanoTime()) + 150_000_000L);
                        }
                        if (client.level.getGameTime() != aimTick) {
                            aimTick = client.level.getGameTime();
                            sendAim(client);
                            float yaw = client.player.getYRot();
                            if (Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - lastSentChargeYaw)) > 0.35f) {
                                lastSentChargeYaw = yaw;
                                client.player.connection.send(new ServerboundMovePlayerPacket.Rot(
                                        yaw, client.player.getXRot(), client.player.onGround(), client.player.horizontalCollision));
                            }
                        }
                    } else if (firing && client.level.getGameTime() - aimTick >= 2) {
                        aimTick = client.level.getGameTime();
                        sendAim(client);
                    }
                }
            }
        });
        ItemTooltipCallback.EVENT.register((stack, context, flags, lines) -> SkeletonGuide.tooltip(model(stack), lines));
        CombatHud.init();
        MatchClient.init();
        ClientDecoys.init();
        ClientHitFeedback.init();
        SkeletonVisuals.init();
        PlayerActions.init(); GpuSkillFx.init(); ClientMotion.init();
        dev.mobarena.fullmod.vfx.command.VfxTestCommand.init();
        dev.mobarena.fullmod.anim.command.AnimTestCommand.init();
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> GpuSkillFx.close());
        ClientLifecycleEvents.CLIENT_STOPPING.register(MobaCamera::reset);
    }

    public static Wire.State state() { return state; }
    public static Wire.HeroState heroState() { return heroState; }
    public static String hero() { return heroState == null ? RespawnHud.heroOrDefault() : heroState.hero(); }
    public static float attackRange() {
        return heroState == null ? (float)ClientRoster.number(ClientRoster.object(ClientRoster.hero(hero()), "stats"), "attack_range", 3)
                : heroState.attackRange();
    }
    /** A passive icon hover can show range, but only a held key or a dragged skill owns the cursor. */
    static boolean skillInputHeld() { return preview != 0 || dragSlot != 0; }

    private static boolean ghastArtilleryActive(Minecraft client) {
        return client != null && client.player != null && "ghast".equals(hero())
                && (SkeletonVisuals.hasStatus(client.player.getId(), "ghast_artillery_v23")
                || ClientStatusCounts.count(client.player.getId(), "ghast_artillery_v23") > 0);
    }

    public static int previewSlot() {
        if (MatchClient.paused()) return 0;
        if (dragSlot != 0 || preview != 0) return dragSlot != 0 ? dragSlot : preview;
        if (ghastArtilleryActive(Minecraft.getInstance())) return 5;
        int hover = CombatPreferences.leagueControls() ? CombatPanels.hoverSkill() : 0;
        return hover != 0 && canBeginPreview(hover) ? hover : 0;
    }

    private static boolean canBeginPreview(int slot) {
        var skill = ClientRoster.skill(hero(), ClientRoster.skillId(hero(), slot, true));
        return TargetCastRules.canBeginPreview(skill, SkillBadges.remainingTicks(state, slot));
    }
    public static boolean attackRangeVisible() {
        if (MatchClient.paused()) return false;
        var client = Minecraft.getInstance();
        return !CombatPreferences.leagueControls() || playable(client)
                && !CombatPanels.pointerOverPanel()
                && GLFW.glfwGetMouseButton(client.getWindow().handle(), MobaCamera.active()
                        ? GLFW.GLFW_MOUSE_BUTTON_LEFT : GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
    }
    public static Vec3 previewOrigin() { return dragOrigin; }
    public static int vectorTargetEntity() { return (preview != 0 || dragSlot != 0) ? vectorTargetEntity : -1; }

    private static boolean isVectorEllipseLock(com.google.gson.JsonObject skill) {
        if (skill == null || !TargetCastRules.pointTarget(skill)) return false;
        return ClientRoster.string(ClientRoster.object(skill, "area"), "shape", "").equals("ellipse");
    }

    /** Vector-cast ellipse orientation: cursor angle around the locked target center sets the major axis. */
    public static Vec3 vectorEllipseDirection(net.minecraft.world.entity.player.Player player, net.minecraft.world.entity.Entity target) {
        if (target == null) return player == null ? new Vec3(0, 0, 1) : player.getLookAngle().multiply(1, 0, 1).normalize();
        Vec3 center = target.position();
        Vec3 cursor = MobaCamera.active() ? MobaCamera.skillGround() : null;
        if (cursor != null) {
            Vec3 delta = cursor.subtract(center).multiply(1, 0, 1);
            if (delta.lengthSqr() > 0.04) return delta.normalize();
        }
        if (player != null) {
            Vec3 toTarget = center.subtract(player.position()).multiply(1, 0, 1);
            if (toTarget.lengthSqr() > 0.0001) return toTarget.normalize();
            Vec3 look = player.getLookAngle().multiply(1, 0, 1);
            if (look.lengthSqr() > 0.0001) return look.normalize();
        }
        return new Vec3(0, 0, 1);
    }
    public static int previewChargeTicks() {
        return previewStarted == 0 ? 0 : (int)Math.clamp((System.nanoTime() - previewStarted) / 50_000_000L, 0, Integer.MAX_VALUE);
    }
    public static Vec3 actionFacing() { return MatchClient.visualNanos(System.nanoTime()) < actionUntil ? actionDirection : null; }
    public static int lockedBasicTarget() { return basicOrder.target(); }

    private static float lastSentChargeYaw;

    /** True while the local player is actively charging or channeling a skill that allows turning aim direction. */
    public static boolean isTurnableChargeHeld() {
        if (MatchClient.paused() || !active()) return false;
        int held = dragSlot != 0 ? dragSlot : preview;
        if (held >= 2 && held <= 5) {
            String skillId = ClientRoster.skillId(hero(), held, true);
            if (!skillId.isEmpty()) {
                var skill = ClientRoster.skill(hero(), skillId);
                if (ClientRoster.flag(ClientRoster.object(skill, "charge"), "allowTurn")
                        || ClientRoster.flag(ClientRoster.object(skill, "channel"), "allowTurn")) return true;
            }
        }
        var mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        if (PlayerActions.isTurnableChannelActive(mc.player.getId())) return true;
        if ("guardian".equals(hero())) {
            if (dev.mobarena.fullmod.visual.NativeSkillScenes.hasActorFx(mc.player.getId(), "visual:v23_guardian_fusion")) {
                return true;
            }
            var prog = ClientStats.currentProgress();
            if (prog != null && "channel".equals(prog.kind()) && "prism".equals(prog.skill())) {
                return true;
            }
        }
        return false;
    }

    public static Vec3 liveAimDirection(net.minecraft.world.entity.Entity actor, float partial) {
        if (actor == null) return Vec3.ZERO;
        var mc = Minecraft.getInstance();
        if (actor == mc.player && !MatchClient.paused()) {
            return MobaCamera.active() ? previewDirection() : actor.getViewVector(partial);
        }
        return actor.getViewVector(partial);
    }
    static boolean controlsAim(Wire.Cue cue) {
        // A delayed detonation carries the old firing bearing, even after the player has turned.
        return switch (cue.phase()) {
            case Wire.CUE_CANCEL, Wire.CUE_BASIC, Wire.CUE_WINDUP, Wire.CUE_PROJECTILE -> true;
            case Wire.CUE_CAST -> (cue.flags() & Wire.CUE_TERMINAL) == 0;
            default -> false;
        };
    }
    private static void acceptFacing(Wire.Cue cue) {
        if (cue.phase() == Wire.CUE_CANCEL) {
            if (cue.serial() == actionSerial) { actionDirection = null; actionUntil = 0; }
            return;
        }
        Vec3 direction = new Vec3(cue.dx(), cue.dy(), cue.dz());
        if (direction.lengthSqr() < .0001) return;
        var level = Minecraft.getInstance().level;
        int scale = dev.mobarena.fullmod.engine.EngineClock.scale(level);
        // Cap basic-attack facing lock to ~260ms (the actual windup + strike arc) so WASD orb-walking / kiting
        // snaps crisply to face the enemy on each swing/shot and faces movement cleanly in between!
        int maxTicks = (cue.phase() == Wire.CUE_BASIC ? 16 : (cue.phase() == Wire.CUE_PROJECTILE ? 8 : 60)) * scale;
        int duration = Math.clamp(cue.duration(), 1, maxTicks);
        long until = MatchClient.visualNanos(System.nanoTime()) + duration * dev.mobarena.fullmod.engine.EngineClock.nanosPerTick(level);
        actionUntil = actionSerial == cue.serial() ? Math.max(actionUntil, until) : until;
        actionSerial = cue.serial(); actionDirection = direction.normalize();
    }
    public static int recastTime(int slot) {
        return SkillBadges.recastTicks(SkillBadges.skillState(slot));
    }

    public static double stageMovement(int slot, com.google.gson.JsonObject skill) {
        return skill != null && skill.has("recast") ? SkillAimProfile.stageMovement(hero(), skill, recastTime(slot)) : 0;
    }

    public static Vec3 previewDirection() {
        var client = Minecraft.getInstance();
        if (client.player == null) return Vec3.ZERO;
        if (!MobaCamera.active()) return client.player.getLookAngle();
        int slot = previewSlot();
        var skill = slot < 2 || slot > 5 ? null : ClientRoster.skill(hero(), ClientRoster.skillId(hero(), slot, true));
        if (dragOrigin == null && (TargetCastRules.directionalCursor(skill) || stageMovement(slot, skill) != 0 || isTurnableChargeHeld())) {
            Vec3 heading = TargetCastRules.cursorHeading(client.player.position(), MobaCamera.skillGround());
            return heading == null ? Vec3.ZERO : heading;
        }
        Vec3 point = dragOrigin != null ? ClientArenaGeometry.groundCursor(skill) : MobaCamera.aimPoint();
        if (point == null) return Vec3.ZERO;
        Vec3 origin = dragOrigin == null ? client.player.getEyePosition() : dragOrigin;
        return point.subtract(origin).normalize();
    }
    public static boolean active() { return state != null && state.active(); }
    static Wire.Debuffs debuffs() { return debuffs; }
    static int debuffAge(long now) { return (int)Math.clamp(now - debuffStart, 0, Integer.MAX_VALUE); }
    public static boolean charged(int entityId) {
        var client = Minecraft.getInstance();
        if (client.player != null && client.player.getId() == entityId) return active() && state.hasteTicks() > 0;
        return charged.containsKey(entityId);
    }

    public static String model(ItemStack stack) {
        Identifier id = stack.get(DataComponents.ITEM_MODEL);
        return id != null && id.getNamespace().equals("mobarena") ? id.getPath() : "";
    }

    private static int chargePress;

    public static void send(int action, int slot) {
        if (MatchClient.paused() || MobaCamera.observing() || !ClientPlayNetworking.canSend(Wire.Input.TYPE)) return;
        boolean cannon = action == Wire.PILLAGER_FIRE;
        boolean attack = action == Wire.BASIC_START || action == Wire.BASIC_TAP || cannon;
        boolean manual = action == Wire.CAST_RELEASE_MANUAL;
        boolean cast = action == Wire.CAST || action == Wire.CAST_RELEASE || manual;
        boolean castInput = cast || action == Wire.CAST_BEGIN;
        boolean cancellingSalvo = cast && slot == PillagerClient.SALVO_SLOT && PillagerClient.deployed();
        if (castInput && !cancellingSalvo && !ClientControl.allowsCast(slot) || attack && !ClientControl.allowsAttack()) return;
        if (action == Wire.CAST_BEGIN && slot >= 2 && slot <= 5
                && preview == 0 && dragSlot == 0 && !canBeginPreview(slot)) return;
        if (attack || castInput || action == Wire.SUMMONER || action == Wire.EQUIPMENT) MatchWalk.cancel();
        Minecraft client = Minecraft.getInstance();
        if (action == Wire.BASIC_TAP && slot == 1) {
            if (MobaCamera.active() && movingForAttack(client)) return;
            if (MobaCamera.active() ? hoverAttack(client, true) : crosshairAttack(client, true)) return;
        }
        if ((action == Wire.BASIC_TAP && slot == 1) || action == Wire.BASIC_START) {
            basicOrder.clear();
        }
        if (action == Wire.CAST_BEGIN && slot >= 2 && slot <= 5 && preview == 0 && dragSlot == 0) {
            preview = slot;
            previewStarted = System.nanoTime();
        } else if ((action == Wire.CAST_RELEASE || action == Wire.CAST_RELEASE_MANUAL || action == Wire.CAST_CANCEL) && preview == slot) {
            preview = 0;
            previewStarted = 0;
        }
        var player = client.player;
        int lockedVector = pendingVectorTarget;
        pendingVectorTarget = -1;
        var releasedSkill = cast && !cancellingSalvo && slot >= 2 && slot <= 5
                ? ClientRoster.skill(hero(), ClientRoster.skillId(hero(), slot, true)) : null;
        boolean steer = stageMovement(slot, releasedSkill) != 0;
        // Dismount and decoy retreat target a heading, never another unit under the cursor.
        if (steer && action == Wire.CAST_RELEASE) {
            action = Wire.CAST_RELEASE_MANUAL;
            manual = true;
        }
        MobaCamera.CursorTarget selectedCast = releasedSkill != null && !steer
                ? cursorTargetCast(client, slot, lockedVector) : null;
        Vec3 vectorEllipseDir = null;
        if (selectedCast != null && client.level != null && player != null) {
            var skill = ClientRoster.skill(hero(), ClientRoster.skillId(hero(), slot, true));
            if (isVectorEllipseLock(skill)) {
                var targetEntity = client.level.getEntity(selectedCast.entity());
                if (targetEntity != null) vectorEllipseDir = vectorEllipseDirection(player, targetEntity);
            }
        }
        boolean landing = player != null && TargetCastRules.cursorLanding(releasedSkill);
        boolean groundCast = landing || MobaCamera.active() && TargetCastRules.groundPoint(releasedSkill);
        Vec3 ground = landing ? ClientArenaGeometry.landingCursor(player, releasedSkill)
                : groundCast ? ClientArenaGeometry.groundCursor(releasedSkill) : null;
        boolean turnableBegin = action == Wire.CAST_BEGIN && slot >= 2 && slot <= 5 && isTurnableChargeHeld();
        boolean flash = action == Wire.SUMMONER && SummonerHud.directional(SummonerHud.id(slot));
        boolean directional = TargetCastRules.directionalCursor(releasedSkill);
        Vec3 heading = null;
        if (player != null && MobaCamera.active() && (flash || directional || steer || turnableBegin || cannon)) {
            Vec3 point = MobaCamera.skillGround();
            heading = TargetCastRules.cursorHeading(player.position(), point);
            if (heading == null) {
                if (cast || turnableBegin) send(Wire.CAST_CANCEL, slot);
                return;
            }
            // The pointer and the action travel together. A later WASD turn cannot replace the cast.
            // Older v9 servers omit the flag and continue receiving Aim + Input below.
            if ((flash || directional && manual) && MatchClient.playing() && ClientRoster.flag(MatchClient.state(), "cursorAim")
                    && ClientPlayNetworking.canSend(Wire.GroundCast.TYPE)) {
                actionDirection = heading;
                actionUntil = MatchClient.visualNanos(System.nanoTime()) + 250_000_000L;
                actionSerial = -1;
                ClientPlayNetworking.send(new Wire.GroundCast(nextSequence(), slot, action, point.x, point.y, point.z));
                return;
            }
        }
        // GLFW can deliver a release between normal movement updates; use the same aim as the preview.
        boolean skipIronGolemR = cast && "iron_golem".equals(hero()) && releasedSkill != null && releasedSkill.has("effects")
                && releasedSkill.getAsJsonArray("effects").asList().stream()
                .anyMatch(e -> e.isJsonObject() && "golem_hero_drop".equals(ClientRoster.string(e.getAsJsonObject(), "type", "")))
                && !hasNearbyFriendlyPlayer(client, 22.0);
        if (player != null && !skipIronGolemR && (cast || attack || turnableBegin || action == Wire.SUMMONER)) {
            if (selectedCast != null) MobaCamera.pointAim(client, selectedCast.point());
            else if (groundCast) {
                if (ground == null) { send(Wire.CAST_CANCEL, slot); return; }
                if (MobaCamera.active()) MobaCamera.pointAim(client, ground.add(0, -.012, 0));
            } else if (heading != null) MobaCamera.pointAim(client, player.getEyePosition().add(heading));
            else if (MobaCamera.active() && cast && !cancellingSalvo && !TargetCastRules.instantSelf(releasedSkill)
                    && !TargetCastRules.previewSelf(releasedSkill)) {
                Vec3 target = MobaCamera.aimPoint();
                if (target == null) { send(Wire.CAST_CANCEL, slot); return; }
                MobaCamera.pointAim(client, target);
            } else MobaCamera.aim(client);
            if (action != Wire.BASIC_TAP) sendAimDirection(player.getLookAngle());
            actionDirection = player.getLookAngle(); actionUntil = MatchClient.visualNanos(System.nanoTime()) + 250_000_000L; actionSerial = -1;
            lastSentChargeYaw = player.getYRot();
            player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(),
                    player.onGround(), player.horizontalCollision));
        }
        int sequence = nextSequence();
        if (action == Wire.CAST_BEGIN) chargePress = sequence;
        if (selectedCast != null) {
            Vec3 direction = vectorEllipseDir != null ? vectorEllipseDir : player.getLookAngle();
            ClientPlayNetworking.send(new Wire.TargetCast(sequence, slot, action, selectedCast.entity(),
                    (float)direction.x, (float)direction.y, (float)direction.z));
        } else if (ground != null && ClientPlayNetworking.canSend(Wire.GroundCast.TYPE)) {
            ClientPlayNetworking.send(new Wire.GroundCast(sequence, slot, action, ground.x, ground.y, ground.z));
        } else ClientPlayNetworking.send(new Wire.Input(action, slot, sequence));
        if (action == Wire.CAST || action == Wire.CAST_RELEASE) ClientMotion.predict(sequence, slot);
        if (player != null && !skipIronGolemR && (cast || attack || turnableBegin || action == Wire.SUMMONER)) {
            MobaCamera.restoreFacing(client);
            if (MobaCamera.active() && !CombatPreferences.leagueControls()) player.connection.send(new ServerboundMovePlayerPacket.Rot(
                    player.getYRot(), player.getXRot(), player.onGround(), player.horizontalCollision));
        }
    }

    static void clearPendingActionFacing() {
        if (actionSerial == -1) {
            actionDirection = null;
            actionUntil = 0;
            actionSerial = 0;
        }
    }

    private static boolean hasNearbyFriendlyPlayer(Minecraft client, double radius) {
        if (client.player == null || client.level == null) return false;
        double maxSq = radius * radius;
        for (var other : client.level.players()) {
            if (other == client.player || !other.isAlive() || other.isSpectator()) continue;
            if (client.player.isAlliedTo(other) && other.distanceToSqr(client.player) <= maxSq) return true;
        }
        return false;
    }

    private static MobaCamera.CursorTarget cursorTargetCast(Minecraft client, int slot, int lockedVectorEntity) {
        if (client.player == null || !MobaCamera.active() || slot < 2 || slot > 5
                || !ClientPlayNetworking.canSend(Wire.TargetCast.TYPE)) return null;
        var skill = ClientRoster.skill(hero(), ClientRoster.skillId(hero(), slot, true));
        if (!TargetCastRules.pointTarget(skill)) return null;
        if (lockedVectorEntity >= 0 && isVectorEllipseLock(skill) && client.level != null) {
            var entity = client.level.getEntity(lockedVectorEntity);
            if (entity instanceof LivingEntity living && ClientArenaGeometry.hostileAimCandidate(client.player, living)) {
                return new MobaCamera.CursorTarget(living.position(), true, lockedVectorEntity, living.position());
            }
        }
        var selected = MobaCamera.hostileSkillTarget();
        return selected.valid() && selected.entity() >= 0 ? selected : null;
    }

    private static int nextSequence() {
        if (inputSequence == Integer.MAX_VALUE) { inputSequence = 0; ClientMotion.clear(); }
        return ++inputSequence;
    }

    private static void sendAimDirection(Vec3 direction) {
        if (MatchClient.paused() || direction.lengthSqr() < .0001 || !ClientPlayNetworking.canSend(Wire.Aim.TYPE)) return;
        ClientPlayNetworking.send(new Wire.Aim(nextSequence(), (float)direction.x, (float)direction.y, (float)direction.z));
    }

    private static void sendAim(Minecraft client) {
        if (client.player == null) return;
        if (MobaCamera.active()) sendAimDirection(previewDirection());
        else if (!MobaCamera.active()) sendAimDirection(client.player.getLookAngle());
    }

    static void choose(String hero) {
        if (!MatchClient.paused() && ClientPlayNetworking.canSend(Wire.Choose.TYPE)) ClientPlayNetworking.send(new Wire.Choose(hero));
    }

    private static void cycleHero(Minecraft client, int delta) {
        if (client.player == null || !client.player.isCreative() || !client.player.isAlive()
                || client.player.isSpectator() || client.screen != null || client.getOverlay() != null) return;
        java.util.List<String> heroes = ClientRoster.visibleHeroes();
        if (heroes.isEmpty()) return;
        String current = active() ? hero() : "";
        int index = heroes.indexOf(current);
        int next = index < 0 ? (delta >= 0 ? 0 : heroes.size() - 1) : Math.floorMod(index + delta, heroes.size());
        choose(heroes.get(next));
    }

    public static boolean ctrl() {
        long window = Minecraft.getInstance().getWindow().handle();
        return GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
    }

    private static boolean playable(Minecraft client) {
        return !MatchClient.paused() && client.player != null && client.player.isAlive() && !client.player.isSpectator() && !MobaCamera.observing()
                && client.screen == null && client.getOverlay() == null && client.isWindowActive();
    }

    /** Discard gestures at both edges of a pause. Never turn a pre-pause press into a cast on resume. */
    static void pauseChanged(Minecraft client) {
        MatchWalk.cancel();
        MobaCamera.recenterKey(GLFW.GLFW_RELEASE);
        clearHeldPreview();
        firing = cannonPressHeld = detailedInventoryHeld = false;
        basicOrder.clear();
        SummonerHud.cancelAim();
        if (MatchClient.paused()) pausedKeys.addAll(consumed);
        consumed.clear();
        var options = client.options;
        for (var key : new KeyMapping[]{options.keyUp, options.keyDown, options.keyLeft, options.keyRight,
                options.keyJump, options.keyShift, options.keySprint, options.keyAttack, options.keyUse,
                options.keyPickItem, options.keyDrop, options.keySwapOffhand, options.keyInventory,
                options.keyTogglePerspective, prevHeroKey, nextHeroKey}) discardPausedPress(key);
        for (var key : options.keyHotbarSlots) discardPausedPress(key);
        if (client.player != null) {
            client.player.input.keyPresses = net.minecraft.world.entity.player.Input.EMPTY;
            client.player.setSprinting(false);
        }
        if (!MatchClient.playing()) pausedKeys.clear();
    }

    private static void discardPausedPress(KeyMapping key) {
        if (key == null) return;
        if (key.isDown()) pausedKeys.add(KeyBindingHelper.getBoundKeyOf(key).getValue());
        key.setDown(false);
        // A toggle-mode sneak/sprint binding ignores key-up, so toggle it off explicitly.
        if (key.isDown() && key instanceof net.minecraft.client.ToggleKeyMapping) key.setDown(true);
        while (key.consumeClick()) { /* Includes use/attack presses queued before the snapshot. */ }
    }

    static void enterObservation(Minecraft client) {
        interrupt();
        basicOrder.clear();
        cannonPressHeld = detailedInventoryHeld = false;
        consumed.clear();
        for (var key : new KeyMapping[]{client.options.keyAttack, client.options.keyUse,
                client.options.keyPickItem, client.options.keyJump, client.options.keyTogglePerspective}) {
            key.setDown(false);
            while (key.consumeClick()) { /* Discard the press that crossed the death event. */ }
        }
        for (var key : client.options.keyHotbarSlots) {
            key.setDown(false);
            while (key.consumeClick()) { /* A queued hotbar click opens vanilla spectator teleport. */ }
        }
        client.player.setDeltaMovement(Vec3.ZERO);
        client.player.setSprinting(false);
    }

    private static void startHeldAttack() {
        if (ClientControl.allowsAttack()) {
            firing = true;
            send(Wire.BASIC_START, 1);
        }
    }

    public static boolean key(long window, int action, KeyEvent event) {
        var mc = Minecraft.getInstance();
        if (action != GLFW.GLFW_REPEAT) pausedKeys.remove(event.key());
        if (MatchClient.playing() && mc.getWindow().handle() == window && mc.screen == null
                && mc.getOverlay() == null) {
            if (action == GLFW.GLFW_REPEAT && pausedKeys.contains(event.key())) return true;
            if (MatchClient.paused()) {
                if (MatchHud.key(event, action)) return true;
                if (action == GLFW.GLFW_RELEASE || event.key() == GLFW.GLFW_KEY_ESCAPE
                        || mc.options.keyPlayerList.matches(event) || mc.options.keyChat.matches(event)
                        || mc.options.keyCommand.matches(event) || mc.options.keyScreenshot.matches(event)
                        || mc.options.keyFullscreen.matches(event) || mc.options.keyToggleGui.matches(event)) return false;
                pausedKeys.add(event.key());
                return true;
            }
            boolean observing = MobaCamera.observing();
            if (observing && MatchObservation.key(event.key(), action)) return true;
            if (!observing && event.key() == GLFW.GLFW_KEY_SPACE && MobaCamera.recenterKey(action)) return true;
            if (MatchHud.key(event, action)) return true;
            if (observing) {
                for (var key : mc.options.keyHotbarSlots) if (key.matches(event)) return true;
                return mc.options.keyAttack.matches(event) || mc.options.keyUse.matches(event)
                        || mc.options.keyPickItem.matches(event) || mc.options.keyTogglePerspective.matches(event);
            }
        }
        if (MatchClient.paused()) return false; // The current screen owns typing, menu and chat events.
        if (event.key() == GLFW.GLFW_KEY_ESCAPE && action == GLFW.GLFW_PRESS
                && window == Minecraft.getInstance().getWindow().handle()) {
            if (SummonerHud.cancelAim()) return true;
            if (mc.screen == null && TrainingHeroPanel.collapse()) return true;
            var prog = ClientStats.currentProgress();
            var level = Minecraft.getInstance().level;
            if (prog != null && prog.kind().equals("channel") && level != null
                    && (prog.serverTick() + (MatchClient.gameTime(level.getGameTime()) - prog.receivedGameTime()) - prog.startedTick()) < dev.mobarena.fullmod.engine.EngineClock.legacyTicksToEngine(10, level)) {
                return true;
            }
            if (committedChargeHeld()) {
                cancelPreview();
                return true;
            }
        }
        var game = Minecraft.getInstance();
        if (action == GLFW.GLFW_PRESS && window == game.getWindow().handle() && playable(game)
                && game.options.keyAttack.matches(event) && committedChargeHeld()) {
            cancelPreview();
            selectWeapon(game);
            if (ClientControl.allowsAttack()) send(Wire.BASIC_TAP, 1);
            return true;
        }
        if (detailedInventoryKey(window, action, event)) return true;
        if (leagueKey(window, action, event)) return true;
        if (route(window, event.key(), action, event.modifiers(), binding -> binding.matches(event), false)) return true;
        var client = Minecraft.getInstance();
        // Keep the user's vanilla binding intact; detailed HUD owns inventory input only while active.
        if (client.getWindow().handle() == window && active() && CombatPreferences.details()
                && playable(client) && client.options.keyInventory.matches(event)) {
            if (action == GLFW.GLFW_PRESS) consumed.add(event.key());
            return true;
        }
        return false;
    }

    private static boolean detailedInventoryKey(long window, int action, KeyEvent event) {
        var client = Minecraft.getInstance();
        int code = event.key();
        if (client.getWindow().handle() != window || code != BattleKeys.inventoryKey(true)) return false;
        if (action == GLFW.GLFW_RELEASE) {
            boolean owned = detailedInventoryHeld;
            detailedInventoryHeld = false;
            return owned;
        }
        if (action == GLFW.GLFW_REPEAT) return detailedInventoryHeld;
        if (action != GLFW.GLFW_PRESS) return false;
        // Only this helper's accepted press owns M through screen or mode changes.
        detailedInventoryHeld = false;
        if (!active() || !CombatPreferences.details()
                || client.player == null || !client.isWindowActive() || client.getOverlay() != null) return false;
        if (playable(client)) {
            interrupt();
            client.setScreen(new InventoryScreen(client.player));
        } else if (client.screen instanceof InventoryScreen || client.screen instanceof CreativeModeInventoryScreen) {
            client.screen.onClose();
        } else return false;
        detailedInventoryHeld = true;
        return true;
    }

    public static boolean mouse(long window, MouseButtonInfo event, int action) {
        Minecraft client = Minecraft.getInstance();
        if (window == client.getWindow().handle() && action == GLFW.GLFW_PRESS && MatchScoreboard.visible()
                && (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT || event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT))
            return true;
        if (MatchClient.paused()) {
            if (window != client.getWindow().handle() || client.screen != null || client.getOverlay() != null) return false;
            MatchHud.mouse(guiX(client), guiY(client), event.button(), action);
            return true;
        }
        if (window == client.getWindow().handle() && MatchClient.playing()
                && MatchHud.recallMouse(event.button(), action)) return true;
        if (window == client.getWindow().handle() && MobaCamera.observing()
                && client.screen == null && client.getOverlay() == null) {
            double x = guiX(client), y = guiY(client);
            CombatPanels.pointerMoved(x, y);
            if (!MatchHud.mouse(x, y, event.button(), action) && action == GLFW.GLFW_PRESS
                    && !HeroInspection.click(x, y, event.button()) && !MatchShopInteraction.open(client, event.button())
                    && event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT)
                HeroInspection.select(client);
            return true;
        }
        int code = -1000 - event.button();
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (action == GLFW.GLFW_RELEASE && cannonPressHeld) {
                cannonPressHeld = false; consumed.remove(code); return true;
            }
            if (action == GLFW.GLFW_PRESS) cannonPressHeld = false;
        }
        if (action == GLFW.GLFW_RELEASE && firing && event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT && consumed.contains(code)) {
            consumed.remove(code); firing = false; send(Wire.BASIC_STOP, 1); return true;
        }
        if (client.getWindow().handle() == window && playable(client) && active()) {
            if (MobaCamera.active()) pointerMoved();
            // Capture this before a committed charge can consume its cancellation click.
            boolean shopPress = action == GLFW.GLFW_PRESS && preview == 0 && dragSlot == 0 && MatchClient.playing();
            if (action == GLFW.GLFW_PRESS && committedChargeHeld()
                    && (!MobaCamera.active() || event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT)
                    && (!MobaCamera.active() || !CombatPanels.pointerOverPanel())
                    && (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT || event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT)) {
                cancelPreview();
                selectWeapon(client);
            }
            if (MobaCamera.active()) {
                double x = guiX(client), y = guiY(client);
                if (action == GLFW.GLFW_PRESS && SummonerHud.press(event.button(), x, y)) {
                    consumed.add(code);
                    return true;
                }
                if (MatchClient.playing() && MatchHud.mouse(x, y, event.button(), action)) return true;
                if (action == GLFW.GLFW_PRESS && CombatPanels.onClick(x, y, event.button())) { consumed.add(code); return true; }
                if (action == GLFW.GLFW_RELEASE && CombatPanels.onRelease(x, y, event.button())) { consumed.remove(code); return true; }
                if (action == GLFW.GLFW_RELEASE && consumed.remove(code)) return true;
            }
            if (shopPress && MatchShopInteraction.open(client, event.button())) {
                consumed.add(code);
                return true;
            }
            if (MobaCamera.active()) {
                if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && action == GLFW.GLFW_PRESS
                        && PillagerClient.leftClick(client)) { cannonPressHeld = true; consumed.add(code); return true; }
                if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT && action == GLFW.GLFW_PRESS
                        && PillagerClient.deployed()) {
                    send(Wire.CAST_RELEASE_MANUAL, PillagerClient.SALVO_SLOT);
                    consumed.add(code);
                    return true;
                }
                // #4b Ghast R: Left-click directly drops next mortar shell at cursor (like Pillager R); Right-click cancels!
                if (ghastArtilleryActive(client) && action == GLFW.GLFW_PRESS && !CombatPanels.pointerOverPanel()) {
                    if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                        selectWeapon(client);
                        send(Wire.CAST_RELEASE_MANUAL, 5);
                        cannonPressHeld = true;
                        consumed.add(code);
                        return true;
                    }
                    if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                        send(Wire.CAST_CANCEL, 5);
                        consumed.add(code);
                        return true;
                    }
                }
                // Own both clicks here, including misses. Falling through to vanilla use or
                // the first-person weapon handler would turn an inspection into a shot.
                if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT || event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    if (action == GLFW.GLFW_PRESS) {
                        consumed.add(code);
                        overheadPress(client, event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT,
                                (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0);
                    }
                    return true;
                }
            }
            if (!MobaCamera.active() && action == GLFW.GLFW_PRESS && preview == 0 && dragSlot == 0
                    && (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT || event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT)
                    && (CombatPreferences.leagueControls() || client.player.getInventory().getSelectedSlot() == 0)
                    && crosshairAttack(client, event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT)) {
                consumed.add(code);
                return true;
            }
            if (!MobaCamera.active() && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT
                    && action == GLFW.GLFW_PRESS && PillagerClient.leftClick(client)) {
                cannonPressHeld = true; consumed.add(code); return true;
            }
            if (!MobaCamera.active() && event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT
                    && action == GLFW.GLFW_PRESS && PillagerClient.deployed()) {
                send(Wire.CAST_RELEASE_MANUAL, PillagerClient.SALVO_SLOT);
                consumed.add(code);
                return true;
            }
            if (!MobaCamera.active() && ghastArtilleryActive(client) && action == GLFW.GLFW_PRESS) {
                if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    selectWeapon(client);
                    send(Wire.CAST_RELEASE_MANUAL, 5);
                    cannonPressHeld = true;
                    consumed.add(code);
                    return true;
                }
                if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    send(Wire.CAST_CANCEL, 5);
                    consumed.add(code);
                    return true;
                }
            }
            if (!MobaCamera.active() && client.player.getInventory().getSelectedSlot() == 0
                    && client.player.getMainHandItem().isEmpty()
                    && dev.mobarena.fullmod.data.BasicAttackRules.unarmed(ClientRoster.hero(hero()))
                    && (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT || event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT)) {
                if (action == GLFW.GLFW_PRESS) { startHeldAttack(); consumed.add(code); }
                else if (action == GLFW.GLFW_RELEASE && consumed.remove(code)) {
                    firing = false; send(Wire.BASIC_STOP,1);
                }
                return true;
            }
            if (!MobaCamera.active() && CombatPreferences.leagueControls() && (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT || event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT)) {
                if (action == GLFW.GLFW_RELEASE) { consumed.remove(code); return true; }
                if (action == GLFW.GLFW_PRESS) {
                    boolean right = event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
                    if (right) {
                        if (dragSlot != 0 || preview != 0) { cancelPreview(); selectWeapon(client); }
                        else if (MobaCamera.cursorTarget().valid()) {
                            selectWeapon(client);
                            send(Wire.BASIC_TAP, 1);
                        }
                    }
                    consumed.add(code);
                }
                return true;
            }
        }
        MouseButtonEvent click = new MouseButtonEvent(0, 0, event);
        return route(window, -1000 - event.button(), action, event.modifiers(), binding -> binding.matchesMouse(click),
                event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT);
    }

    private static void overheadPress(Minecraft client, boolean right, boolean shift) {
        if (preview != 0 || dragSlot != 0) {
            if (right) {
                cancelPreview();
                selectWeapon(client);
            }
            return;
        }
        boolean classic = CombatPreferences.classic();
        if (right && (!classic || shift)) {
            if (HeroInspection.select(client) || classic) return;
        } else if (!right && hoverAttack(client, false)) {
            return;
        }

        // Classic right-click always targets the ground, even when a unit covers the cursor.
        if (classic ? right : MobaCamera.mapDetached()) {
            var destination = MobaCamera.walkDestination(client);
            if (destination != null) {
                if (MatchWalk.go(destination)) {
                    if (BasicTargetOrder.movementInterrupts(hero(), true, false, false, false, false)) stopAttacking();
                } else MatchHud.unreachable();
            }
        } else if (!right && "mutant_zombie".equals(hero())
                && MobaCamera.cursorTarget().valid() && ClientControl.allowsAttack()) {
            // Slot zero permits a jump-chain recast only. The server's weapon fallback
            // requires slot one, so a miss or friendly click cannot trigger an unaimed hit.
            selectWeapon(client);
            send(Wire.BASIC_TAP, 0);
        }
    }

    private static boolean validBasicOrder(Minecraft client) {
        if (!playable(client) || client.level == null || !ClientControl.canKeepTarget()
                || !(client.level.getEntity(basicOrder.target()) instanceof LivingEntity target)
                || !ClientArenaGeometry.hostileAimCandidate(client.player, target)
                || !CombatVisibility.entity(client, target)) return false;
        // A skill can pass through a wall. Check the landing location, not a blocked point along the arc.
        if (ClientMotion.driving()) return true;
        var swing = PlayerActions.basicView(client.player.getId());
        double tolerance = BasicTargetOrder.allowance(MobaCamera.active(), !ClientRoster.ranged(hero(), client.player.getId()),
                swing != null && !swing.released());
        return inBasicRange(client, target, tolerance)
                && (!MobaCamera.active() || ClientArenaGeometry.basicSight(client.player, target));
    }

    private static boolean inBasicRange(Minecraft client, LivingEntity target, double tolerance) {
        var self = ClientArenaGeometry.actor(client.player);
        var other = ClientArenaGeometry.actor(target);
        double a = self != null ? self.hitRadius() : .65;
        double b = other != null ? other.hitRadius() : Math.max(.5, target.getBbWidth() * .5);
        double max = MatchThreats.basicReach(client, target, attackRange() + a + b + tolerance);
        return ClientArenaGeometry.centerDistanceSquared(client.player, target) <= max * max;
    }

    private static boolean hoverAttack(Minecraft client, boolean manualFallback) {
        if (!ClientPlayNetworking.canSend(Wire.BasicTarget.TYPE) || client.player == null || client.level == null) return false;
        var cursor = MobaCamera.attackCursor(client);
        if (MatchClient.playing()) MatchThreats.click(client, cursor.entity());
        if (!cursor.valid()) return false;
        int entityId = cursor.entity();
        Vec3 aimPt = cursor.point();
        // The selection disc can assist a click but never extend the attack's reach.
        if (entityId < 0 && cursor.ground() != null) {
            double bestSq = 0.85 * 0.85;
            for (var cand : client.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                    new net.minecraft.world.phys.AABB(cursor.ground(), cursor.ground()).inflate(1.35),
                    e -> ClientArenaGeometry.hostileAimCandidate(client.player, e) && !MatchStructureArt.anchor(e)
                            && CombatVisibility.entity(client, e))) {
                if (!inBasicRange(client, cand, 0)) continue;
                double dSq = cand.position().multiply(1, 0, 1).distanceToSqr(cursor.ground().multiply(1, 0, 1));
                if (dSq < bestSq) {
                    bestSq = dSq;
                    entityId = cand.getId();
                    aimPt = ClientArenaGeometry.aimPoint(cand);
                }
            }
        }
        if (entityId < 0) return false;
        var tgt = client.level.getEntity(entityId);
        if (!(tgt instanceof LivingEntity living) || !ClientArenaGeometry.hostileAimCandidate(client.player, living)) return false;
        boolean inRange = inBasicRange(client, living, 0);
        if (!inRange && !manualFallback) return false;
        if (!ClientControl.allowsAttack()) return true;
        if (movingForAttack(client)) {
            // A jump-chain recast is a skill order. Slot zero cannot produce an ordinary attack.
            if ("mutant_zombie".equals(hero())) send(Wire.BASIC_TAP, 0);
            return true;
        }
        MatchWalk.cancel();
        selectWeapon(client);
        Vec3 direction = aimPt.subtract(client.player.getEyePosition()).normalize();
        ClientPlayNetworking.send(new Wire.BasicTarget(nextSequence(), entityId, manualFallback,
                (float)direction.x, (float)direction.y, (float)direction.z));
        basicOrder.select(entityId, inRange);
        return true;
    }

    private static boolean crosshairAttack(Minecraft client, boolean manualFallback) {
        if (!ClientPlayNetworking.canSend(Wire.BasicTarget.TYPE) || client.player == null || client.level == null) return false;
        var selfFoot = ClientArenaGeometry.actor(client.player);
        double rSelf = selfFoot != null ? selfFoot.hitRadius() : 0.65;
        double reach = Math.max(4.5, attackRange() + rSelf + 2.15);
        Vec3 from = client.player.getEyePosition();
        Vec3 look = client.player.getLookAngle();
        Vec3 end = from.add(look.scale(reach));
        net.minecraft.world.entity.Entity picked = null;
        if (client.crosshairPickEntity instanceof net.minecraft.world.entity.LivingEntity cross
                && ClientArenaGeometry.hostileAimCandidate(client.player, cross) && !MatchStructureArt.anchor(cross)
                && CombatVisibility.entity(client, cross)
                && ClientArenaGeometry.centerDistanceSquared(client.player, cross) <= reach * reach) {
            picked = cross;
        }
        if (picked == null) {
            var hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(
                    client.level, client.player, from, end, new net.minecraft.world.phys.AABB(from, end).inflate(0.65),
                    e -> e instanceof LivingEntity le && ClientArenaGeometry.hostileAimCandidate(client.player, le)
                            && !MatchStructureArt.anchor(le)
                            && CombatVisibility.entity(client, le), 0.35F);
            if (hit != null) picked = hit.getEntity();
        }
        if (MatchClient.playing()) {
            if (picked == null) {
                Vec3 stop = CameraOcclusion.clipCursor(client, from, from.add(look.scale(48))).getLocation();
                picked = MatchStructureTargets.pick(client, from, stop);
            }
            MatchThreats.click(client, picked == null ? -1 : picked.getId());
        }
        if (!(picked instanceof net.minecraft.world.entity.LivingEntity living)) return false;
        if (MatchStructureArt.anchor(living) && (client.player.isAlliedTo(living)
                || ClientArenaGeometry.centerDistanceSquared(client.player, living) > reach * reach)) return false;
        var tgtFoot = ClientArenaGeometry.actor(living);
        double rTgt = tgtFoot != null ? tgtFoot.hitRadius() : Math.max(0.5, living.getBbWidth() * 0.5);
        double maxR = MatchThreats.basicReach(client, living, attackRange() + rSelf + rTgt + 0.85);
        boolean inRange = ClientArenaGeometry.centerDistanceSquared(client.player, living) <= maxR * maxR;
        if (!inRange && !manualFallback) return false;
        if (!ClientControl.allowsAttack()) return true;
        MatchWalk.cancel();
        selectWeapon(client);
        Vec3 direction = ClientArenaGeometry.aimPoint(living).subtract(from).normalize();
        ClientPlayNetworking.send(new Wire.BasicTarget(nextSequence(), living.getId(), manualFallback,
                (float)direction.x, (float)direction.y, (float)direction.z));
        basicOrder.select(living.getId(), inRange);
        return true;
    }

    private static boolean leagueKey(long window, int action, KeyEvent event) {
        var client = Minecraft.getInstance();
        if (client.getWindow().handle() != window || !active() || !CombatPreferences.leagueControls()) return false;
        int code = event.key();
        boolean classic = CombatPreferences.classic();
        int skill = BattleKeys.skillSlot(code, classic);
        if (action == GLFW.GLFW_RELEASE && consumed.remove(code)) {
            finishSkillPreview(client, skill);
            return true;
        }
        if (action == GLFW.GLFW_REPEAT) return consumed.contains(code);
        if (action != GLFW.GLFW_PRESS || !playable(client)) return false;
        int summoner = BattleKeys.summonerSlot(code, classic);
        int equipment = BattleKeys.equipmentSlot(code, classic);
        if (skill != 0) {
            SummonerHud.cancelAim();
            beginSkillPreview(client, skill, (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0);
        }
        else if (summoner != 0) {
            if ((event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0 && SummonerHud.hasBook())
                SpellSwapScreen.open(summoner - 1);
            else loadoutKey(Wire.SUMMONER, summoner);
        }
        else if (equipment != 0) loadoutKey(Wire.EQUIPMENT, equipment);
        else if (classic && code == GLFW.GLFW_KEY_S) {
            MatchWalk.cancel();
            stopAttacking();
        } else return false;
        consumed.add(code);
        return true;
    }

    /** Keyboard casts sample the current world ray. Clicking the HUD icon itself has no world aim. */
    static void loadoutKey(int action, int slot) {
        SummonerHud.cancelAim();
        boolean teleport = action == Wire.SUMMONER && "teleport".equals(SummonerHud.id(slot));
        if ((MobaCamera.active() || teleport) && MatchClient.playing() && ClientRoster.flag(MatchClient.state(), "gearAim")
                && (ClientPlayNetworking.canSend(Wire.GroundCast.TYPE)
                    || teleport && ClientPlayNetworking.canSend(Wire.TeleportAnchor.TYPE))) {
            var state = ClientStats.current();
            if (state != null) {
                boolean equipment = action == Wire.EQUIPMENT;
                var slots = equipment ? state.equipment() : state.summoners();
                if (slot >= 1 && slot <= slots.size()) {
                    String id = slots.get(slot - 1).id();
                    Vec3 point;
                    if (teleport) {
                        if (slots.get(slot - 1).cooldownTicks() > 0 || SummonerHud.progress() != null) return;
                        var anchor = TeleportTargets.pick(Minecraft.getInstance());
                        if (anchor == null) {
                            if (MobaCamera.active()) SummonerHud.click(slot, id);
                            else MatchHud.spellAim("请对准友方防御塔、小兵或守卫，再按传送键");
                            return;
                        }
                        stopAttacking();
                        if (ClientPlayNetworking.canSend(Wire.TeleportAnchor.TYPE)) {
                            MatchWalk.cancel();
                            ClientPlayNetworking.send(new Wire.TeleportAnchor(nextSequence(), slot, anchor.id()));
                            return;
                        }
                        point = anchor.foot();
                    } else point = equipment ? loadoutPoint(id) : SummonerHud.point(id);
                    if (point == null && !equipment && SummonerHud.targeted(id) && !"heal".equals(id)) return;
                    if (point != null) {
                        MatchWalk.cancel();
                        ClientPlayNetworking.send(new Wire.GroundCast(nextSequence(), slot, action, point.x, point.y, point.z));
                        return;
                    }
                }
            }
        }
        // Self casts, native camera input and older rooms use plain input.
        send(action, slot);
    }

    private static Vec3 loadoutPoint(String id) {
        var aim = BattleKeys.gearAim(id);
        if (aim == BattleKeys.GearAim.NONE) return null;
        if (aim == BattleKeys.GearAim.DIRECTION) return MobaCamera.skillGround();
        var hovered = MobaCamera.skillTarget();
        return hovered.valid() && hovered.entity() >= 0 && hovered.ground() != null
                ? hovered.ground() : MobaCamera.skillGround();
    }

    private static double guiX(Minecraft client) {
        return client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth() / Math.max(1.0, client.getWindow().getScreenWidth());
    }
    private static double guiY(Minecraft client) {
        return client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight() / Math.max(1.0, client.getWindow().getScreenHeight());
    }

    public static void pointerMoved() {
        if (!MobaCamera.active() && !MatchHud.draggingMap()) return;
        var client = Minecraft.getInstance();
        if (MatchHud.draggingMap() && MatchHud.dragMap(guiX(client), guiY(client))) return;
        if (!active() || !MobaCamera.active() || !playable(client)) return;
        CombatPanels.pointerMoved(guiX(client), guiY(client));
        int heldSlot = dragSlot != 0 ? dragSlot : preview;
        if (heldSlot != 0 && (dragSlot == 0 || !CombatPanels.pointerOverPanel())) {
            var skill = ClientRoster.skill(hero(), ClientRoster.skillId(hero(), heldSlot, true));
            if (dragOrigin == null && skill != null && skill.has("drag")) dragOrigin = ClientArenaGeometry.groundCursor(skill);
            if (vectorTargetEntity < 0 && isVectorEllipseLock(skill)) {
                var selected = MobaCamera.hostileSkillTarget();
                if (selected.valid() && selected.entity() >= 0) vectorTargetEntity = selected.entity();
            }
        }
    }

    private static void beginSkillPreview(Minecraft client, int slot, boolean upgrade) {
        // A rejected key press must not cancel another held skill or pause the current attack.
        if (!upgrade && !canBeginPreview(slot)) return;
        cancelPreview();
        pauseAttackForSkill();
        selectWeapon(client);
        if (upgrade) { send(Wire.UPGRADE, slot); return; }
        if (SkeletonGuide.rank(state, slot) == 0) {
            if (CombatPreferences.details()) CombatPanels.unlearnedSkill(slot);
            else client.player.displayClientMessage(
                    CombatFeedback.NOTICE.message(SkeletonGuide.learningHint(state, slot)).withColor(0xffda89), true);
            return;
        }
        if (PillagerClient.toggle(slot)) return;
        if (!ClientControl.allowsCast(slot)) return;
        var skill = ClientRoster.skill(hero(), ClientRoster.skillId(hero(), slot, true));
        if (TargetCastRules.instantSelf(skill)) {
            send(Wire.CAST_BEGIN, slot);
            send(Wire.CAST_RELEASE, slot);
            return;
        }
        preview = slot;
        previewStarted = System.nanoTime();
        vectorTargetEntity = -1;
        if (MobaCamera.active() && skill != null) {
            if (skill.has("drag")) dragOrigin = ClientArenaGeometry.groundCursor(skill);
            if (isVectorEllipseLock(skill)) {
                var selected = MobaCamera.hostileSkillTarget();
                if (selected.valid() && selected.entity() >= 0) vectorTargetEntity = selected.entity();
            }
        }
        send(Wire.CAST_BEGIN, slot);
    }

    private static void finishSkillPreview(Minecraft client, int slot) {
        if (preview == 0 || preview != slot) return;
        // In MOBA cursor view, even fast <200ms smart-cast taps MUST cast toward the live mouse cursor (never hijacked by auto-target)!
        boolean manual = MobaCamera.active() || previewChargeTicks() >= 4;
        Vec3 origin = dragOrigin;
        int lockedVector = vectorTargetEntity;
        preview = 0; dragOrigin = null; vectorTargetEntity = -1; previewStarted = 0;
        if (!playable(client) || !active() || !ClientControl.allowsCast(slot) || client.player.getInventory().getSelectedSlot() != 0) {
            pendingVectorTarget = -1;
            send(Wire.CAST_CANCEL, slot);
            return;
        }
        pendingVectorTarget = lockedVector;
        if (manual) releaseManualSkill(slot, origin);
        else send(Wire.CAST_RELEASE, slot);
        pendingVectorTarget = -1;
    }

    public static void beginSkillDrag(int slot) {
        var client = Minecraft.getInstance();
        if (!active() || !playable(client) || slot < 2 || slot > 5) return;
        if (ctrl()) { send(Wire.UPGRADE, slot); return; }
        if (!canBeginPreview(slot)
                || (!ClientControl.allowsCast(slot) && !(slot == PillagerClient.SALVO_SLOT && PillagerClient.deployed()))
                || SkeletonGuide.rank(state, slot) < 1) return;
        cancelPreview();
        pauseAttackForSkill();
        selectWeapon(client);
        if (PillagerClient.toggle(slot)) return;
        dragSlot = slot; dragOrigin = null; vectorTargetEntity = -1;
        previewStarted = System.nanoTime();
        var skill = ClientRoster.skill(hero(), ClientRoster.skillId(hero(), slot, true));
        if (MobaCamera.active() && isVectorEllipseLock(skill) && !CombatPanels.pointerOverPanel()) {
            var selected = MobaCamera.hostileSkillTarget();
            if (selected.valid() && selected.entity() >= 0) vectorTargetEntity = selected.entity();
        }
        send(Wire.CAST_BEGIN, slot);
    }

    public static void releaseSkillDrag() {
        var client = Minecraft.getInstance();
        int slot = dragSlot;
        if (slot == 0) return;
        Vec3 origin = dragOrigin;
        int lockedVector = vectorTargetEntity;
        dragSlot = 0; dragOrigin = null; vectorTargetEntity = -1; previewStarted = 0;
        if (!playable(client) || !active() || !ClientControl.allowsCast(slot)) {
            pendingVectorTarget = -1;
            send(Wire.CAST_CANCEL, slot);
            return;
        }
        pendingVectorTarget = lockedVector;
        releaseManualSkill(slot, origin);
        pendingVectorTarget = -1;
    }

    private static void releaseManualSkill(int slot, Vec3 origin) {
        if (origin != null && ClientPlayNetworking.canSend(Wire.CastIntent.TYPE)) {
            var skill = ClientRoster.skill(hero(), ClientRoster.skillId(hero(), slot, true));
            Vec3 end = ClientArenaGeometry.groundCursor(skill);
            if (end == null) { send(Wire.CAST_CANCEL, slot); return; }
            if (ClientPlayNetworking.canSend(Wire.GroundCast.TYPE)) {
                if (ClientArenaGeometry.drag(Minecraft.getInstance().player, skill, origin, end) == null) {
                    send(Wire.CAST_CANCEL, slot);
                    return;
                }
            }
            int sequence = nextSequence();
            ClientPlayNetworking.send(new Wire.CastIntent(sequence, slot, Wire.CAST_RELEASE_MANUAL,
                    origin.x, origin.y, origin.z, end.x, end.y, end.z));
        } else send(Wire.CAST_RELEASE_MANUAL, slot);
    }

    public static void cancelSkillDrag() { cancelPreview(); }

    private static boolean route(long window, int code, int action, int modifiers, Predicate<KeyMapping> matches,
                                 boolean rightClick) {
        Minecraft client = Minecraft.getInstance();
        if (client.getWindow().handle() != window) return false;
        int slot = 0;
        for (int i = 0; i < client.options.keyHotbarSlots.length; i++) {
            if (matches.test(client.options.keyHotbarSlots[i])) { slot = i + 1; break; }
        }
        boolean use = rightClick || matches.test(client.options.keyUse);
        if (action == GLFW.GLFW_RELEASE) {
            if (!consumed.remove(code)) return false;
            finishSkillPreview(client, slot);
            if (use && firing) {
                firing = false;
                send(Wire.BASIC_STOP, 1);
            }
            return true;
        }
        if (action == GLFW.GLFW_REPEAT) return consumed.contains(code);
        if (action != GLFW.GLFW_PRESS || !playable(client)) return false;
        // Focus loss may swallow a release on some window systems. A fresh PRESS starts a new gesture.
        consumed.remove(code);
        if (state == null && (!use || !ClientPlayNetworking.canSend(Wire.Input.TYPE)
                || !model(client.player.getMainHandItem()).equals("select"))) return false;
        if (active() && preview != 0 && (rightClick || use)) {
            cancelPreview();
            selectWeapon(client);
        } else if (active() && !CombatPreferences.leagueControls() && slot >= 2 && slot <= 5) {
            beginSkillPreview(client, slot, (modifiers & GLFW.GLFW_MOD_CONTROL) != 0);
        } else if (use) {
            var held = client.player.getMainHandItem();
            if (!ControlItemActions.activate(held)) {
                switch (ClientRoster.role(model(held))) {
                    case "basic" -> {
                        if (!active()) return false;
                        selectWeapon(client);
                        if (ClientControl.allowsAttack()) startHeldAttack();
                    }
                    default -> { return false; }
                }
            }
        } else {
            if (slot != 0) interrupt();
            return false;
        }
        consumed.add(code);
        return true;
    }

    static void selectWeapon(Minecraft client) {
        client.player.getInventory().setSelectedSlot(0);
        if (client.gameMode != null) ((SelectedSlotSync) client.gameMode).mobarena$syncSlot();
    }

    static void interrupt() {
        MatchWalk.cancel();
        SummonerHud.cancelAim();
        cancelPreview();
        stopAttacking();
    }

    private static void cancelPreview() {
        int casting = dragSlot != 0 ? dragSlot : preview;
        clearHeldPreview();
        if (casting != 0) send(Wire.CAST_CANCEL, casting);
    }

    private static void clearHeldPreview() {
        CombatPanels.clearSkillDrag();
        preview = 0; dragSlot = 0; dragOrigin = null; vectorTargetEntity = -1; pendingVectorTarget = -1; previewStarted = 0; chargePress = 0;
    }

    private static boolean committedChargeHeld() {
        int slot = dragSlot != 0 ? dragSlot : preview;
        if (slot == 0) return false;
        var skill = ClientRoster.skill(hero(), ClientRoster.skillId(hero(), slot, true));
        return ClientRoster.flag(ClientRoster.object(skill, "charge"), "cooldownOnCancel");
    }

    private static void pauseAttackForSkill() {
        // The server suspends the clicked order for the actual cast and validates it before resuming.
        if (basicOrder.cancelForSkill(MobaCamera.active())) send(Wire.BASIC_CANCEL, 1);
        if (firing) { firing = false; send(Wire.BASIC_STOP, 1); }
    }

    /** Check live bindings: a click can arrive after key-up but before KeyboardInput.tick. */
    private static boolean movingForAttack(Minecraft client) {
        if (CombatPreferences.classic()) return false;
        var keys = client.options;
        if (ClientControl.locksMove() || ClientMotion.driving() || !BasicTargetOrder.movementInterrupts(hero(),
                keys.keyUp.isDown(), keys.keyDown.isDown(), keys.keyLeft.isDown(), keys.keyRight.isDown(),
                keys.keyJump.isDown() && !ClientControl.locksJump())) return false;
        stopAttacking();
        CombatPanels.walkingAttack();
        return true;
    }

    /** Receives only player movement after dash prediction and control locks have been applied. */
    public static void movement(net.minecraft.world.entity.player.Input keys) {
        if (basicOrder.active() && BasicTargetOrder.movementInterrupts(hero(), keys.forward(), keys.backward(),
                keys.left(), keys.right(), keys.jump())) stopAttacking();
    }

    private static void stopAttacking() {
        if (basicOrder.clear() || firing) {
            firing = false;
            send(Wire.BASIC_CANCEL, 1);
        }
    }
    private static void clearActor(int actor) {
        clearActorActions(actor);
        ClientHover.clear(actor);
    }
    static void lostSight(int actor) {
        charged.remove(actor);
        ClientMotion.untrack(actor);
        ClientHover.clear(actor);
        if (HeroAppearance.all().containsKey(actor)) HeroAppearance.set(actor, "");
        SkeletonVisuals.clearActor(actor);
        clearActorActions(actor, true);
    }
    private static void clearActorActions(int actor) {
        clearActorActions(actor, false);
    }
    private static void clearActorActions(int actor, boolean lostSight) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.getId() == actor) { actionDirection = null; actionUntil = 0; actionSerial = 0; }
        // A wall, web or smoke cloud can remain in sight when the caster leaves it.
        if (!lostSight) { PillagerClient.clear(actor); ClientTerrain.clear(actor); }
        BowCycle.clear(actor); ClientHitFeedback.clear(actor); PlayerActions.clear(actor); MotionAnimBridge.clearActor(actor);
        GpuSkillFx.end(actor); ClientRegions.clear(actor); ClientObjects.clear(actor); ClientStatusCounts.clear(actor);
    }
    private static void clearVisuals() {
        actionDirection = null; actionUntil = 0; actionSerial = 0;
        ClientMotion.clear(); ClientControl.clear(); ClientHover.clear(); ClientRegions.clear(); ClientObjects.clear(); ClientTerrain.clear(); ClientStatusCounts.clear(); PillagerClient.clear(); ClientHitFeedback.clear(); PlayerActions.clear(); MotionAnimBridge.clear();
        dev.mobarena.fullmod.anim.command.AnimTestCommand.clear();
        GpuSkillFx.clear(); SkeletonVisuals.clear();
    }
}
