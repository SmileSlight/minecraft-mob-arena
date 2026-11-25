package dev.mobarena.fullmod.client;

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
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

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
    private static final long TAP_NANOS = 180_000_000L;
    // Only gestures begun with MOBA auto-aim enabled need to distinguish a tap from a hold.
    private static int tapSlot;
    private static long pressedAt;
    private static int inputSequence;
    // A consumed press owns its release, even after a cancel or a change of screen.
    private static final Set<Integer> consumed = new HashSet<>();

    @Override
    public void onInitializeClient() {
        MobaCamera.init();
        ClientPlayNetworking.registerGlobalReceiver(Wire.Appearance.TYPE, (value, context) -> HeroAppearance.set(value.entity(), value.hero()));
        ClientPlayNetworking.registerGlobalReceiver(Wire.Catalog.TYPE, (value, context) -> {
            interrupt();
            clearVisuals();
            ArenaCatalog.installClientJson(value.json());
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.HeroState.TYPE, (value, context) -> {
            if (heroState != null && !heroState.hero().equals(value.hero())) {
                interrupt();
                ClientMotion.clear();
                if (context.client().player != null) clearActor(context.client().player.getId());
            }
            heroState = value;
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.State.TYPE, (value, context) -> {
            if (!value.active()) {
                interrupt();
                debuffs = null;
                ClientMotion.clear();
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
            tapSlot = 0;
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
        });
        ClientTickEvents.START_CLIENT_TICK.register(MobaCamera::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientControl.tick(); ClientMotion.tick(); ClientRegions.tick(); ClientObjects.tick(); PlayerActions.tick(); GpuSkillFx.tick();
            if (client.level != null) BowCycle.tick(client.level.getGameTime());
            if (client.level != null && !charged.isEmpty()) charged.values().removeIf(end -> end <= client.level.getGameTime());
            if (preview != 0 || firing || tapSlot != 0) {
                if (!playable(client) || client.player.getInventory().getSelectedSlot() != 0) interrupt();
                else if (tapSlot == 1 && !withinTapWindow()) startHeldAttack();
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
        return tapSlot != 0 && tapSlot == preview && withinTapWindow() ? 0 : preview;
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
        if (action == Wire.CAST && !ClientControl.allowsCast() || attack && !ClientControl.allowsAttack()) return;
        Minecraft client = Minecraft.getInstance();
        var player = client.player;
        // GLFW can deliver a release between normal movement updates; use the same aim as the preview.
        if (player != null && (action == Wire.CAST || attack)) {
            if (!quickAim || !autoAimEnabled() || !AutoCastTarget.aim(client, attack ? Wire.BASIC_START : Wire.CAST, slot))
                MobaCamera.aim(client);
            player.connection.send(new ServerboundMovePlayerPacket.Rot(player.getYRot(), player.getXRot(),
                    player.onGround(), player.horizontalCollision));
        }
        if (inputSequence == Integer.MAX_VALUE) { inputSequence = 0; ClientMotion.clear(); }
        int sequence = ++inputSequence;
        ClientPlayNetworking.send(new Wire.Input(action, slot, sequence));
        if (action == Wire.CAST) ClientMotion.predict(sequence, slot);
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

    private static boolean autoAimEnabled() {
        return MobaCamera.active() && AutoAimPreference.enabled();
    }

    private static void armTap(int slot) {
        tapSlot = slot;
        pressedAt = System.nanoTime();
    }

    private static boolean withinTapWindow() {
        return System.nanoTime() - pressedAt < TAP_NANOS;
    }

    private static void startHeldAttack() {
        tapSlot = 0;
        if (ClientControl.allowsAttack()) {
            firing = true;
            send(Wire.BASIC_START, 1);
        }
    }

    public static boolean key(long window, int action, KeyEvent event) {
        return route(window, event.key(), action, event.modifiers(), binding -> binding.matches(event), false);
    }

    public static boolean mouse(long window, MouseButtonInfo event, int action) {
        MouseButtonEvent click = new MouseButtonEvent(0, 0, event);
        return route(window, -1000 - event.button(), action, event.modifiers(), binding -> binding.matchesMouse(click),
                event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT);
    }

    private static boolean route(long window, int code, int action, int modifiers, Predicate<KeyMapping> matches,
                                 boolean rightClick) {
        Minecraft client = Minecraft.getInstance();
        if (client.getWindow().handle() != window) return false;
        int slot = 0;
        for (int i = 0; i < client.options.keyHotbarSlots.length; i++) {
            if (matches.test(client.options.keyHotbarSlots[i])) { slot = i + 1; break; }
        }
        boolean use = matches.test(client.options.keyUse);
        if (action == GLFW.GLFW_RELEASE) {
            if (!consumed.remove(code)) return false;
            if (preview != 0 && preview == slot) {
                boolean quick = tapSlot == slot && withinTapWindow();
                preview = 0;
                tapSlot = 0;
                if (active() && playable(client) && client.player.getInventory().getSelectedSlot() == 0)
                    send(Wire.CAST, slot, quick);
            }
            if (use && tapSlot == 1) {
                boolean quick = withinTapWindow();
                tapSlot = 0;
                if (active() && playable(client) && client.player.getInventory().getSelectedSlot() == 0)
                    send(Wire.BASIC_TAP, 1, quick);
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
            boolean wasAttacking = firing || tapSlot == 1;
            interrupt();
            selectWeapon(client);
            if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0) send(Wire.UPGRADE, slot);
            else if (SkeletonGuide.rank(state, slot) == 0) {
                client.player.displayClientMessage(SkeletonGuide.text(SkeletonGuide.learningHint(state, slot), 0xffda89), true);
            } else if (!wasAttacking) {
                preview = slot;
                if (autoAimEnabled()) armTap(slot);
            }
        } else if (use) {
            switch (ClientRoster.role(model(client.player.getMainHandItem()))) {
                case "select" -> client.setScreen(new SkeletonScreen(false));
                case "upgrade" -> client.setScreen(new SkeletonScreen(true));
                case "exit" -> send(Wire.LEAVE, 9);
                case "basic" -> {
                    if (!active()) return false;
                    selectWeapon(client);
                    if (ClientControl.allowsAttack()) {
                        if (autoAimEnabled()) armTap(1);
                        else startHeldAttack();
                    }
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
        preview = 0;
        tapSlot = 0;
        if (firing) {
            firing = false;
            send(Wire.BASIC_CANCEL, 1);
        }
    }
    private static void clearActor(int actor) {
        BowCycle.clear(actor); PlayerActions.clear(actor); GpuSkillFx.end(actor); ClientRegions.clear(actor); ClientObjects.clear(actor);
    }
    private static void clearVisuals() {
        ClientMotion.clear(); ClientControl.clear(); ClientRegions.clear(); ClientObjects.clear(); PlayerActions.clear();
        GpuSkillFx.clear(); SkeletonVisuals.clear();
    }
}
