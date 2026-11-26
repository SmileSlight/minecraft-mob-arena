package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.CombatFeedback;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.client.mixin.SelectedSlotSync;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import dev.mobarena.fullmod.visual.GpuSkillFx;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.resources.Identifier;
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
    private static int dragSlot;
    private static Vec3 dragOrigin;
    private static long previewStarted;
    private static Vec3 actionDirection;
    private static long actionUntil;
    private static int actionSerial;
    private static boolean attackMoveArmed, leagueLast;
    private static long aimTick = -1;
    private static int inputSequence;
    // A consumed press owns its release, even after a cancel or a change of screen.
    private static final Set<Integer> consumed = new HashSet<>();

    @Override
    public void onInitializeClient() {
        MobaCamera.init();
        ClientPlayNetworking.registerGlobalReceiver(Wire.Appearance.TYPE, (value, context) -> HeroAppearance.set(value.entity(), value.hero()));
        ClientPlayNetworking.registerGlobalReceiver(Wire.HoverState.TYPE, (value, context) -> ClientHover.receive(value));
        ClientPlayNetworking.registerGlobalReceiver(Wire.Catalog.TYPE, (value, context) -> {
            interrupt();
            clearVisuals();
            ArenaCatalog.installClientJson(value.json());
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.Stats.TYPE, (value, context) -> ClientStats.accept(value.json()));
        ClientPlayNetworking.registerGlobalReceiver(Wire.NavPath.TYPE, (value, context) -> ClientNavigation.receive(value));
        ClientPlayNetworking.registerGlobalReceiver(Wire.HeroState.TYPE, (value, context) -> {
            if (heroState != null && !heroState.hero().equals(value.hero())) {
                interrupt();
                ClientMotion.clear();
                if (context.client().player != null) {
                    int actor = context.client().player.getId();
                    clearActorActions(actor);
                    // Appearance and its form state may arrive before the new local hero metadata.
                    ClientHover.appearanceChanged(actor, value.hero());
                }
            }
            heroState = value;
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.State.TYPE, (value, context) -> {
            if (!value.active()) {
                interrupt();
                debuffs = null;
                ClientMotion.clear();
                ClientNavigation.clear(); ClientStats.reset();
                if (context.client().player != null) clearActor(context.client().player.getId());
            }
            state = value;
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.Debuffs.TYPE, (value, context) -> {
            debuffs = value;
            debuffStart = context.client().level == null ? 0 : context.client().level.getGameTime();
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.Fx.TYPE, (effect, context) -> {
            if (effect.kind().equals("clear")) clearActor(effect.owner());
            if (context.client().level != null) BowCycle.effect(effect, context.client().level.getGameTime());
            if (effect.kind().equals("e") && context.client().level != null) {
                charged.put(effect.owner(), context.client().level.getGameTime() + effect.duration());
            }
            SkeletonVisuals.effect(effect);
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.Cue.TYPE, (value, context) -> {
            if (!CueIds.valid(value, ArenaCatalog.clientSnapshot())) return;
            var player = context.client().player;
            if (player != null && value.actor() == player.getId()) acceptFacing(value);
            if (player != null && value.actor() == player.getId() && value.skill() >= 0 && AutoAimPreference.enabled()
                    && !MobaCamera.active() && context.client().screen == null
                    && (value.phase() == Wire.CUE_CAST || value.phase() == Wire.CUE_PROJECTILE)) {
                Vec3 direction = new Vec3(value.dx(), value.dy(), value.dz());
                if (direction.lengthSqr() > .0001) MobaCamera.pointAim(context.client(), player.getEyePosition().add(direction));
            }
            BowCycle.cue(value);
            PlayerActions.cue(value);
            GpuSkillFx.cue(value);
            SkeletonVisuals.cue(value);
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.Region.TYPE, (value, context) -> ClientRegions.receive(value));
        ClientPlayNetworking.registerGlobalReceiver(Wire.ObjectCue.TYPE, (value, context) -> ClientObjects.receive(value));
        ClientPlayNetworking.registerGlobalReceiver(Wire.Control.TYPE, (value, context) -> {
            ClientControl.receive(value);
            if (!ClientControl.allowsCast() || !ClientControl.allowsAttack()) interrupt();
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.Motion.TYPE, (value, context) -> ClientMotion.receive(value));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            MobaCamera.reset(client);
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
            dragSlot = 0; dragOrigin = null; attackMoveArmed = false; leagueLast = false;
            ClientNavigation.clear(); ClientStats.reset();
            firing = false;
            consumed.clear();
        });
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> {
            MobaCamera.reset(client);
            HeroAppearance.clear();
            interrupt();
            consumed.clear();
            charged.clear();
            BowCycle.clear();
            clearVisuals();
            debuffs = null;
            ClientNavigation.clear(); ClientStats.reset();
        });
        ClientTickEvents.START_CLIENT_TICK.register(MobaCamera::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientControl.tick(); ClientMotion.tick(); ClientHover.tick(); ClientRegions.tick(); ClientObjects.tick(); PlayerActions.tick(); GpuSkillFx.tick();
            ClientNavigation.tick(client);
            pointerMoved();
            boolean league = CombatPreferences.leagueControls();
            if (league != leagueLast) { interrupt(); ClientNavigation.clear(); leagueLast = league; }
            if (client.level != null) BowCycle.tick(client.level.getGameTime());
            if (client.level != null && !charged.isEmpty()) charged.values().removeIf(end -> end <= client.level.getGameTime());
            if (preview != 0 || firing || dragSlot != 0 || attackMoveArmed) {
                if (!playable(client) || client.player.getInventory().getSelectedSlot() != 0
                        || dragSlot != 0 && !CombatPanels.visible()) interrupt();
                else if (firing && client.level != null && client.level.getGameTime() - aimTick >= 2) {
                    aimTick = client.level.getGameTime(); sendAim(client);
                }
            }
        });
        ItemTooltipCallback.EVENT.register((stack, context, flags, lines) -> SkeletonGuide.tooltip(model(stack), lines));
        CombatHud.init();
        SkeletonVisuals.init();
        PlayerActions.init(); GpuSkillFx.init(); ClientMotion.init();
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> GpuSkillFx.close());
        ClientLifecycleEvents.CLIENT_STOPPING.register(MobaCamera::reset);
    }

    public static Wire.State state() { return state; }
    public static Wire.HeroState heroState() { return heroState; }
    public static String hero() { return heroState == null ? "skeleton" : heroState.hero(); }
    public static float attackRange() {
        return heroState == null ? (float)ClientRoster.number(ClientRoster.object(ClientRoster.hero(hero()), "stats"), "attack_range", 3)
                : heroState.attackRange();
    }
    public static int previewSlot() {
        return dragSlot != 0 ? dragSlot : preview != 0 ? preview
                : CombatPreferences.leagueControls() ? CombatPanels.hoverSkill() : 0;
    }
    public static boolean attackRangeVisible() {
        var client = Minecraft.getInstance();
        return !CombatPreferences.leagueControls() || playable(client)
                && attackMoveSelected(client);
    }

    private static boolean attackMoveSelected(Minecraft client) {
        return attackMoveArmed || GLFW.glfwGetKey(client.getWindow().handle(), GLFW.GLFW_KEY_A) == GLFW.GLFW_PRESS;
    }
    public static Vec3 previewOrigin() { return dragOrigin; }
    public static int previewChargeTicks() {
        return previewStarted == 0 ? 0 : (int)Math.clamp((System.nanoTime() - previewStarted) / 50_000_000L, 0, Integer.MAX_VALUE);
    }
    public static Vec3 actionFacing() { return System.nanoTime() < actionUntil ? actionDirection : null; }
    private static void acceptFacing(Wire.Cue cue) {
        if (cue.phase() == Wire.CUE_CANCEL) {
            if (cue.serial() == actionSerial) { actionDirection = null; actionUntil = 0; }
            return;
        }
        if (cue.phase() != Wire.CUE_BASIC && cue.phase() != Wire.CUE_CAST && cue.phase() != Wire.CUE_PROJECTILE
                && cue.phase() != Wire.CUE_WINDUP) return;
        Vec3 direction = new Vec3(cue.dx(), cue.dy(), cue.dz());
        if (direction.lengthSqr() < .0001) return;
        int duration = Math.clamp(cue.duration(), 1, cue.phase() == Wire.CUE_PROJECTILE ? 8 : 60);
        long until = System.nanoTime() + duration * 50_000_000L;
        actionUntil = actionSerial == cue.serial() ? Math.max(actionUntil, until) : until;
        actionSerial = cue.serial(); actionDirection = direction.normalize();
    }
    public static Vec3 previewDirection() {
        var client = Minecraft.getInstance();
        if (client.player == null) return Vec3.ZERO;
        Vec3 point = MobaCamera.aimPoint();
        Vec3 origin = dragOrigin == null ? client.player.getEyePosition() : dragOrigin;
        return MobaCamera.active() ? point.subtract(origin).normalize() : client.player.getLookAngle();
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

    public static void send(int action, int slot) {
        send(action, slot, false);
    }

    private static void send(int action, int slot, boolean quickAim) {
        if (!ClientPlayNetworking.canSend(Wire.Input.TYPE)) return;
        boolean attack = action == Wire.BASIC_START || action == Wire.BASIC_TAP;
        boolean cast = action == Wire.CAST || action == Wire.CAST_RELEASE;
        if (cast && !ClientControl.allowsCast() || attack && !ClientControl.allowsAttack()) return;
        Minecraft client = Minecraft.getInstance();
        var player = client.player;
        // GLFW can deliver a release between normal movement updates; use the same aim as the preview.
        if (player != null && (cast || attack)) {
            if (!cast || !AutoAimPreference.enabled() || !AutoCastTarget.aim(client, slot))
                MobaCamera.aim(client);
            sendAimDirection(player.getLookAngle());
            actionDirection = player.getLookAngle(); actionUntil = System.nanoTime() + 250_000_000L; actionSerial = -1;
            player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(),
                    player.onGround(), player.horizontalCollision));
        }
        int sequence = nextSequence();
        ClientPlayNetworking.send(new Wire.Input(action, slot, sequence));
        if (action == Wire.CAST) ClientMotion.predict(sequence, slot);
        if (player != null && (cast || attack)) {
            MobaCamera.restoreFacing(client);
            if (MobaCamera.active() && !CombatPreferences.leagueControls()) player.connection.send(new ServerboundMovePlayerPacket.Rot(
                    player.getYRot(), player.getXRot(), player.onGround(), player.horizontalCollision));
        }
    }

    private static int nextSequence() {
        if (inputSequence == Integer.MAX_VALUE) { inputSequence = 0; ClientMotion.clear(); ClientNavigation.clear(); }
        return ++inputSequence;
    }

    private static void sendAimDirection(Vec3 direction) {
        if (direction.lengthSqr() < .0001 || !ClientPlayNetworking.canSend(Wire.Aim.TYPE)) return;
        ClientPlayNetworking.send(new Wire.Aim(nextSequence(), (float)direction.x, (float)direction.y, (float)direction.z));
    }

    private static void sendAim(Minecraft client) {
        if (client.player == null) return;
        if (MobaCamera.active() && !CombatPanels.pointerOverPanel()) sendAimDirection(previewDirection());
        else if (!MobaCamera.active()) sendAimDirection(client.player.getLookAngle());
    }

    static void choose(String hero) {
        if (ClientPlayNetworking.canSend(Wire.Choose.TYPE)) ClientPlayNetworking.send(new Wire.Choose(hero));
    }

    static boolean ctrl() {
        long window = Minecraft.getInstance().getWindow().handle();
        return GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
    }

    private static boolean playable(Minecraft client) {
        return client.player != null && client.player.isAlive() && !client.player.isSpectator()
                && client.screen == null && client.getOverlay() == null && client.isWindowActive();
    }

    private static void startHeldAttack() {
        if (ClientControl.allowsAttack()) {
            firing = true;
            send(Wire.BASIC_START, 1);
        }
    }

    public static boolean key(long window, int action, KeyEvent event) {
        if (leagueKey(window, action, event)) return true;
        return route(window, event.key(), action, event.modifiers(), binding -> binding.matches(event), false);
    }

    public static boolean mouse(long window, MouseButtonInfo event, int action) {
        Minecraft client = Minecraft.getInstance();
        int code = -1000 - event.button();
        if (action == GLFW.GLFW_RELEASE && firing && event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT && consumed.contains(code)) {
            consumed.remove(code); firing = false; send(Wire.BASIC_STOP, 1); return true;
        }
        if (client.getWindow().handle() == window && playable(client) && active() && MobaCamera.active()) {
            pointerMoved();
            double x = guiX(client), y = guiY(client);
            if (action == GLFW.GLFW_PRESS && CombatPanels.onClick(x, y, event.button())) { consumed.add(code); return true; }
            if (action == GLFW.GLFW_RELEASE && CombatPanels.onRelease(x, y, event.button())) { consumed.remove(code); return true; }
            if (CombatPreferences.leagueControls() && (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT || event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT)) {
                if (action == GLFW.GLFW_RELEASE) { consumed.remove(code); return true; }
                if (action == GLFW.GLFW_PRESS) {
                    boolean right = event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
                    if (dragSlot != 0) {
                        if (right) cancelSkillDrag();
                    } else if (right || attackMoveSelected(client)) {
                        navigate(client, !right);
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

    private static boolean leagueKey(long window, int action, KeyEvent event) {
        var client = Minecraft.getInstance();
        if (client.getWindow().handle() != window || !active() || !CombatPreferences.leagueControls()) return false;
        int code = event.key();
        if (action == GLFW.GLFW_RELEASE && consumed.remove(code)) return true;
        if (action == GLFW.GLFW_REPEAT) return consumed.contains(code);
        if (action != GLFW.GLFW_PRESS || !playable(client)) return false;
        int slot = switch (code) { case GLFW.GLFW_KEY_Q -> 2; case GLFW.GLFW_KEY_W -> 3;
            case GLFW.GLFW_KEY_E -> 4; case GLFW.GLFW_KEY_R -> 5; default -> 0; };
        if (slot != 0) castSkill(slot);
        else if (code == GLFW.GLFW_KEY_D || code == GLFW.GLFW_KEY_F) send(Wire.SUMMONER, code == GLFW.GLFW_KEY_D ? 1 : 2);
        else if (code >= GLFW.GLFW_KEY_1 && code <= GLFW.GLFW_KEY_6) send(Wire.EQUIPMENT, code - GLFW.GLFW_KEY_1 + 1);
        else if (code == GLFW.GLFW_KEY_A) attackMoveArmed = true;
        else if (code == GLFW.GLFW_KEY_C) {
            stopNavigation();
            client.setScreen(new InventoryScreen(client.player));
        } else if (code == GLFW.GLFW_KEY_S) stopNavigation();
        else if (code == GLFW.GLFW_KEY_SPACE) { }
        else return false;
        consumed.add(code);
        return true;
    }

    private static double guiX(Minecraft client) {
        return client.mouseHandler.xpos() * client.getWindow().getGuiScaledWidth() / Math.max(1.0, client.getWindow().getScreenWidth());
    }
    private static double guiY(Minecraft client) {
        return client.mouseHandler.ypos() * client.getWindow().getGuiScaledHeight() / Math.max(1.0, client.getWindow().getScreenHeight());
    }

    public static void pointerMoved() {
        var client = Minecraft.getInstance();
        if (!active() || !MobaCamera.active() || !playable(client)) return;
        CombatPanels.pointerMoved(guiX(client), guiY(client));
        if (dragSlot != 0 && dragOrigin == null && !CombatPanels.pointerOverPanel()) {
            var cursor = MobaCamera.cursorTarget();
            if (cursor.valid()) dragOrigin = cursor.point();
        }
    }

    private static void navigate(Minecraft client, boolean attackMove) {
        var cursor = MobaCamera.cursorTarget();
        if (!cursor.valid() || !ClientPlayNetworking.canSend(Wire.Navigate.TYPE)) return;
        interrupt(); selectWeapon(client);
        int sequence = nextSequence(); ClientNavigation.pending(sequence);
        Vec3 point = cursor.ground();
        ClientPlayNetworking.send(new Wire.Navigate(sequence, cursor.entity(), point.x, point.y, point.z, attackMove));
    }

    private static void stopNavigation() {
        interrupt();
        ClientNavigation.clear();
        send(Wire.NAVIGATION_CANCEL, 0);
    }

    public static void castSkill(int slot) {
        var client = Minecraft.getInstance();
        if (!active() || !playable(client) || slot < 2 || slot > 5) return;
        interrupt(); selectWeapon(client);
        if (ctrl()) send(Wire.UPGRADE, slot);
        else send(Wire.CAST, slot);
    }

    public static void beginSkillDrag(int slot) {
        var client = Minecraft.getInstance();
        if (!active() || !playable(client) || slot < 2 || slot > 5) return;
        if (ctrl()) { send(Wire.UPGRADE, slot); return; }
        if (!ClientControl.allowsCast() || SkeletonGuide.rank(state, slot) < 1) return;
        interrupt(); selectWeapon(client);
        dragSlot = slot; dragOrigin = null;
        previewStarted = System.nanoTime();
        send(Wire.CAST_BEGIN, slot);
    }

    public static void releaseSkillDrag() {
        var client = Minecraft.getInstance();
        int slot = dragSlot;
        if (slot == 0) return;
        Vec3 origin = dragOrigin, end = MobaCamera.aimPoint();
        dragSlot = 0; dragOrigin = null; previewStarted = 0;
        if (!playable(client) || !active() || !ClientControl.allowsCast()) { send(Wire.CAST_CANCEL, slot); return; }
        if (origin != null && ClientPlayNetworking.canSend(Wire.CastIntent.TYPE)) {
            int sequence = nextSequence();
            ClientPlayNetworking.send(new Wire.CastIntent(sequence, slot, Wire.CAST_RELEASE,
                    origin.x, origin.y, origin.z, end.x, end.y, end.z));
        } else send(Wire.CAST_RELEASE, slot);
    }

    public static void cancelSkillDrag() { interrupt(); }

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
            if (preview != 0 && preview == slot) {
                preview = 0;
                previewStarted = 0;
                if (active() && playable(client) && client.player.getInventory().getSelectedSlot() == 0)
                    send(Wire.CAST_RELEASE, slot);
            }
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
            interrupt();
            selectWeapon(client);
        } else if (active() && slot >= 2 && slot <= 5) {
            interrupt();
            selectWeapon(client);
            if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0) send(Wire.UPGRADE, slot);
            else if (SkeletonGuide.rank(state, slot) == 0) {
                if (CombatPreferences.details()) CombatPanels.unlearnedSkill(slot);
                else client.player.displayClientMessage(
                        CombatFeedback.NOTICE.message(SkeletonGuide.learningHint(state, slot)).withColor(0xffda89), true);
            } else {
                preview = slot;
                previewStarted = System.nanoTime();
                send(Wire.CAST_BEGIN, slot);
            }
        } else if (use) {
            switch (ClientRoster.role(model(client.player.getMainHandItem()))) {
                case "select" -> client.setScreen(new SkeletonScreen(false));
                case "upgrade" -> client.setScreen(new SkeletonScreen(true));
                case "exit" -> send(Wire.LEAVE, 9);
                case "basic" -> {
                    if (!active()) return false;
                    selectWeapon(client);
                    if (ClientControl.allowsAttack()) startHeldAttack();
                }
                default -> { return false; }
            }
        } else {
            if (slot != 0) interrupt();
            return false;
        }
        consumed.add(code);
        return true;
    }

    private static void selectWeapon(Minecraft client) {
        client.player.getInventory().setSelectedSlot(0);
        if (client.gameMode != null) ((SelectedSlotSync) client.gameMode).mobarena$syncSlot();
    }

    static void interrupt() {
        int casting = dragSlot != 0 ? dragSlot : preview;
        preview = 0;
        dragSlot = 0; dragOrigin = null; previewStarted = 0; attackMoveArmed = false;
        if (casting != 0) send(Wire.CAST_CANCEL, casting);
        if (firing) {
            firing = false;
            send(Wire.BASIC_CANCEL, 1);
        }
    }
    private static void clearActor(int actor) {
        clearActorActions(actor);
        ClientHover.clear(actor);
    }
    private static void clearActorActions(int actor) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.getId() == actor) { actionDirection = null; actionUntil = 0; actionSerial = 0; }
        BowCycle.clear(actor); PlayerActions.clear(actor); GpuSkillFx.end(actor); ClientRegions.clear(actor); ClientObjects.clear(actor);
    }
    private static void clearVisuals() {
        actionDirection = null; actionUntil = 0; actionSerial = 0;
        ClientNavigation.clear();
        ClientMotion.clear(); ClientControl.clear(); ClientHover.clear(); ClientRegions.clear(); ClientObjects.clear(); PlayerActions.clear();
        GpuSkillFx.clear(); SkeletonVisuals.clear();
    }
}
