package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import dev.mobarena.fullmod.BattleKeys;
import dev.mobarena.fullmod.match.RecallTiming;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Match-only controls. All requests, even mouse placements in the fog, are validated by the server. */
final class MatchHud {
    private static final int GOLD = 0xfff2cf89, TEXT = 0xffe8f4ef, AQUA = 0xff93e4cf;
    private static final int BLUE = 0xff7bceff, RED = 0xffff8d86, MUTED = 0xff94a9ad;
    private static final int EYE = 0, CONTROL = 1, SHOP = 2, RECALL = 3;
    private static final String[] BINDINGS = {"Z", "X", "P"};
    private static KeyMapping recallKey;
    private static long recallRequest;
    private static final MatchMiniMap MAP = new MatchMiniMap();
    private static List<TeleportTargets.Anchor> teleportMarkers;
    private static boolean draggingMap, movedOnMap;
    private static double pressX, pressY, dragX, dragY;
    private static final Set<Integer> PRESSED = new HashSet<>();
    private static final List<JsonObject> BUFFS = new ArrayList<>();
    private static int placing = -1;
    private static String feedback = "";
    private static long feedbackEnd;
    private static int lastRoom = -1;
    private static String time, blue, red, objectives, gold;
    private static int charges, recharge, controls, respawn, recall, side, wardRange;
    private static boolean atShop, soloExit;
    private static int voteCooldown;
    private static Vote vote;
    private static MatchPauseControl pause = MatchPauseControl.OFF;
    private static String pauseBanner = "";
    private static long pauseRequest;

    private record Vote(int yes, int no, int needed, int voters, int seconds, String mine) {
        static Vote read(JsonObject state) {
            var ballot = ClientRoster.object(state, "vote");
            if (value(ballot, "seconds") <= 0) return null;
            return new Vote(value(ballot, "yes"), value(ballot, "no"), value(ballot, "needed"),
                    value(ballot, "voters"), value(ballot, "seconds"), ClientRoster.string(ballot, "mine", ""));
        }
    }
    record Layout(int left, int top, int size, int buttonHeight, boolean compact) {
        static final int DECISION_HEIGHT = 20;

        static Layout of(int width, int height) {
            int size = Math.clamp(Math.min(width / 5, height / 3), 72, 128);
            // On a short widescreen the equipment panel can reach the map controls from below.
            boolean compact = width >= 480 && height < Math.min(330, width * .55);
            return new Layout(width - size - 7, 7, size, size < 90 ? 22 : 27, compact);
        }
        int row() { return top + size + 3; }
        int decisionX() { return compact ? left - size - 6 : left; }
        int decisionY() { return compact ? row() : row() + buttonHeight + 2; }
        // Keep both controls within the original row, including on short widescreens.
        int pauseWidth() { return size >= 108 ? 43 : 24; }
        boolean pauseButton(double x, double y) {
            return decision(x, y) && x < decisionX() + pauseWidth();
        }
        boolean decision(double x, double y) {
            return x >= decisionX() && x < decisionX() + size && y >= decisionY() && y < decisionY() + DECISION_HEIGHT;
        }
        boolean map(double x, double y) {
            return x >= left && x < left + size && y >= top && y < top + size;
        }
        int button(double x, double y) {
            if (x < left || x >= left + size || y < row() || y >= row() + buttonHeight) return -1;
            return (int)((x - left) * 4 / size);
        }
        boolean contains(double x, double y) {
            return decision(x, y) || x >= left - 2 && x < left + size + 2 && y >= top - 2 && y < row() + buttonHeight;
        }
    }

    private static final MatchBroadcast BROADCAST = new MatchBroadcast();

    private MatchHud() {}

    static void init() {
        if (recallKey == null) recallKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.mobarena.recall", GLFW.GLFW_KEY_H, KeyMapping.Category.GAMEPLAY));
    }

    static boolean playing() { return lastRoom >= 0; }

    static void update(JsonObject state) {
        if (!"playing".equals(ClientRoster.string(state, "phase", ""))) {
            if (playing()) clear();
            return;
        }
        int room = value(state, "room");
        if (lastRoom != room) {
            clear();
            lastRoom = room;
        }
        BROADCAST.update(state, MatchClient.visualNanos(System.nanoTime()));
        MAP.update(state);
        teleportMarkers = null;
        side = value(state, "side");
        blue = Integer.toString(value(state, "blueKills"));
        red = Integer.toString(value(state, "redKills"));
        time = clock(value(state, "time"));
        gold = value(state, "gold") + " 金";
        atShop = ClientRoster.flag(state, "atShop");
        soloExit = ClientRoster.flag(state, "soloExit");
        voteCooldown = value(state, "voteCooldown");
        vote = Vote.read(state);
        pause = MatchPauseControl.read(state);
        pauseBanner = pause.banner();
        if (pause.paused()) {
            placing = -1;
            if (Minecraft.getInstance().screen instanceof MatchShopScreen shop) shop.onClose();
        }
        charges = value(state, "wardCharges");
        wardRange = (int)ClientRoster.number(state, "wardRange", 9);
        recharge = value(state, "wardSeconds");
        controls = value(state, "controlWards");
        respawn = value(state, "respawn");
        recall = (int)ClientRoster.number(state, "recall", -1);
        if (respawn > 0 || placing >= 0 && count(placing) == 0) placing = -1;
        JsonObject units = ClientRoster.object(state, "units");
        String mode = !ClientRoster.flag(state, "bots") ? "玩家对战" : switch (ClientRoster.string(state, "difficulty", "normal")) {
            case "easy" -> "人机 · 简单";
            case "hard" -> "人机 · 困难";
            default -> "人机 · 普通";
        };
        objectives = objectives(units, mode, ClientMatchMap.from(state).singleLane());
        BUFFS.clear();
        var buffs = state.getAsJsonArray("buffs");
        if (buffs != null) for (var raw : buffs) {
            if (raw.isJsonObject()) BUFFS.add(raw.getAsJsonObject());
        }
        if (Minecraft.getInstance().screen instanceof MatchShopScreen shop) shop.update(state);
    }

    static void clear() {
        cancelMapDrag();
        lastRoom = -1;
        teleportMarkers = null;
        placing = -1;
        feedbackEnd = 0;
        recallRequest = 0;
        pauseRequest = 0;
        pause = MatchPauseControl.OFF;
        pauseBanner = "";
        vote = null;
        BUFFS.clear();
        PRESSED.clear();
        BROADCAST.clear();
        MAP.clear();
        if (Minecraft.getInstance().screen instanceof MatchShopScreen shop) shop.onClose();
    }

    private static int value(JsonObject row, String name) {
        return (int)ClientRoster.number(row, name, 0);
    }

    static String objectives(JsonObject units, String mode, boolean singleLane) {
        String title = singleLane ? "春日深渊  ·  " + mode : mode;
        if (!units.has("wave")) return title;
        String line = title + "   兵线 " + value(units, "wave") + "   下波 " + clock(value(units, "nextWave"));
        if (singleLane) return line;
        String upper = units.has("herald") ? "先锋 " + objective(units, "herald") : "大龙 " + objective(units, "baron");
        return line + "   小龙 " + objective(units, "dragon") + "   " + upper;
    }

    private static String objective(JsonObject row, String key) {
        int seconds = value(row, key);
        return seconds > 0 ? clock(seconds) : MAP.visible(key) ? "在场" : "未见";
    }

    private static String clock(int seconds) {
        int minutes = Math.max(0, seconds) / 60, remainder = Math.max(0, seconds) % 60;
        return (minutes < 10 ? "0" : "") + minutes + ":" + (remainder < 10 ? "0" : "") + remainder;
    }

    private static int count(int ward) { return ward == CONTROL ? controls : charges; }

    static void openShop() {
        if (!playing() || pause.paused()) return;
        placing = -1;
        if (respawn == 0) SkeletonClient.interrupt();
        Minecraft.getInstance().setScreen(new MatchShopScreen());
    }

    static void pauseAction() {
        if (!playing() || !pause.allowed()) return;
        placing = -1;
        if (!pause.direct()) {
            MatchDecision.openPause();
            return;
        }
        // A double click must not immediately undo a successful solo pause.
        long now = System.nanoTime();
        if (pauseRequest != 0 && now - pauseRequest < 400_000_000L) return;
        pauseRequest = now;
        MatchClient.send(pause.action(), "yes");
    }

    private static boolean interactive() {
        Minecraft mc = Minecraft.getInstance();
        return playing() && mc.player != null && mc.level != null && mc.isWindowActive()
                && mc.screen == null && mc.getOverlay() == null;
    }

    /** Preserve the six item keys and both attack buttons even if a conflicting mapping is saved. */
    private static boolean recallBound() {
        if (recallKey == null || recallKey.isUnbound()) return false;
        var key = KeyBindingHelper.getBoundKeyOf(recallKey);
        int code = key.getValue();
        if (key.getType() == InputConstants.Type.MOUSE) return code > GLFW.GLFW_MOUSE_BUTTON_RIGHT;
        if (key.getType() != InputConstants.Type.KEYSYM) return true;
        return code != GLFW.GLFW_KEY_P && code != GLFW.GLFW_KEY_X && code != GLFW.GLFW_KEY_Z
                && code != GLFW.GLFW_KEY_ESCAPE && code != BattleKeys.inventoryKey(CombatPreferences.details())
                && !BattleKeys.actionKey(code, CombatPreferences.classic())
                && (!CombatPreferences.classic() || code != GLFW.GLFW_KEY_S);
    }

    private static String recallLabel() {
        return recallBound() ? recallKey.getTranslatedKeyMessage().getString() : "点击";
    }

    static boolean key(KeyEvent event, int action) {
        int key = event.key();
        if (action == GLFW.GLFW_RELEASE) return PRESSED.remove(key);
        if (action == GLFW.GLFW_REPEAT) return PRESSED.contains(key);
        if (action != GLFW.GLFW_PRESS || !interactive()) return false;
        if (pause.paused() && (key == GLFW.GLFW_KEY_Z || key == GLFW.GLFW_KEY_X || key == GLFW.GLFW_KEY_P
                || recallBound() && recallKey.matches(event))) {
            PRESSED.add(key);
            return true;
        }
        if (respawn > 0 && (key == GLFW.GLFW_KEY_Z || key == GLFW.GLFW_KEY_X)) {
            PRESSED.add(key);
            return true;
        }
        if (key == GLFW.GLFW_KEY_Z || key == GLFW.GLFW_KEY_X) SummonerHud.cancelAim();
        if (key == GLFW.GLFW_KEY_ESCAPE && placing >= 0) placing = -1;
        else if (key == GLFW.GLFW_KEY_P) openShop();
        else if (recallBound() && recallKey.matches(event)) recall();
        else if (key == GLFW.GLFW_KEY_Z || key == GLFW.GLFW_KEY_X) {
            if (MobaCamera.active() && (overOverlay() || CombatPanels.pointerOverPanel())) {
                hint("将鼠标移到地面，再按守卫键");
            } else place(key == GLFW.GLFW_KEY_Z ? EYE : CONTROL);
        } else return false;
        PRESSED.add(key);
        return true;
    }

    static boolean recallMouse(int button, int action) {
        if (button <= GLFW.GLFW_MOUSE_BUTTON_RIGHT || !interactive() || !recallBound()) return false;
        var key = KeyBindingHelper.getBoundKeyOf(recallKey);
        if (key.getType() != InputConstants.Type.MOUSE || key.getValue() != button) return false;
        if (action == GLFW.GLFW_PRESS) recall();
        return true;
    }

    static boolean draggingMap() { return draggingMap; }

    static void validateMapDrag() {
        // A screen or a focus change can consume the release event while the pointer is still.
        if (draggingMap && (!interactive() || !MobaCamera.active()
                || Minecraft.getInstance().options.hideGui || MatchScoreboard.visible())) cancelMapDrag();
    }

    static void cancelMapDrag() {
        draggingMap = movedOnMap = false;
    }

    /** Keep ownership until release, even when the cursor slides off the map onto the world. */
    static boolean dragMap(double x, double y) {
        validateMapDrag();
        if (!draggingMap) return false;
        var mc = Minecraft.getInstance();
        if (x == dragX && y == dragY) return true;
        dragX = x;
        dragY = y;
        movedOnMap |= Math.abs(x - pressX) > 1.5 || Math.abs(y - pressY) > 1.5;
        var window = mc.getWindow();
        pointOnMap(Layout.of(window.getGuiScaledWidth(), window.getGuiScaledHeight()), x, y, false);
        return true;
    }

    private static void pointOnMap(Layout layout, double x, double y, boolean allowFollow) {
        MobaCamera.mapInput((x - layout.left()) / (layout.size() - 1),
                (y - layout.top()) / (layout.size() - 1), allowFollow);
    }

    /** Clicking the eye first arms a placement. Its map button is never interpreted as a world point. */
    static boolean mouse(double x, double y, int button, int action) {
        int code = -100 - button;
        if (action == GLFW.GLFW_RELEASE) {
            if (draggingMap && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                var window = Minecraft.getInstance().getWindow();
                Layout layout = Layout.of(window.getGuiScaledWidth(), window.getGuiScaledHeight());
                // Following a teammate sends a request, so only do it on a click, never on drag.
                if (dragMap(x, y) && !movedOnMap && layout.map(x, y) && MobaCamera.observing())
                    pointOnMap(layout, x, y, true);
                cancelMapDrag();
            }
            return PRESSED.remove(code);
        }
        if (action != GLFW.GLFW_PRESS || !interactive() || respawn == 0 && !MobaCamera.active()) return false;
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT && button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) return false;
        // A GUI opened on the preceding press may have received its release.
        PRESSED.remove(code);
        if (draggingMap && button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            PRESSED.add(code);
            return true;
        }
        var window = Minecraft.getInstance().getWindow();
        Layout layout = Layout.of(window.getGuiScaledWidth(), window.getGuiScaledHeight());
        if (placing >= 0 && button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            placing = -1;
        } else if (contains(x, y)) {
            int slot = layout.button(x, y);
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                if (pause.allowed() && layout.pauseButton(x, y)) {
                    pauseAction();
                } else if (layout.decision(x, y)) {
                    placing = -1;
                    if (!pause.allowed() || x >= layout.decisionX() + layout.pauseWidth() + 2) MatchDecision.open();
                } else if (pause.paused() && slot >= 0) {
                    placing = -1;
                } else if (slot == SHOP) openShop();
                else if (layout.map(x, y)) {
                    placing = -1;
                    draggingMap = true;
                    movedOnMap = false;
                    pressX = dragX = x;
                    pressY = dragY = y;
                    pointOnMap(layout, x, y, false);
                } else if (slot == RECALL) recall();
                else if (respawn == 0 && (slot == EYE || slot == CONTROL)) {
                    if (count(slot) <= 0) unavailable(slot);
                    else placing = placing == slot ? -1 : slot;
                }
            }
        } else if (placing >= 0 && button == GLFW.GLFW_MOUSE_BUTTON_LEFT && !CombatPanels.pointerOverPanel()) {
            place(placing);
        } else return false;
        PRESSED.add(code);
        return true;
    }

    private static void recall() {
        placing = -1;
        if (pause.paused() || respawn > 0 || MobaCamera.observing()) return;
        long now = System.nanoTime();
        // Keyboard repeat never reaches this method. Guard the toggle against a double-click as well.
        if (recallRequest != 0 && now - recallRequest < 250_000_000L) return;
        recallRequest = now;
        MatchWalk.cancel();
        if (recall < 0) SkeletonClient.interrupt();
        MatchClient.send("recall", "");
    }

    private static void unavailable(int ward) {
        placing = -1;
        hint(ward == CONTROL ? "按 P 在泉水购买探隐守卫" : "侦察守卫还需 " + recharge + " 秒充能");
    }

    private static void place(int ward) {
        if (count(ward) <= 0) { unavailable(ward); return; }
        var mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.isAlive() || respawn > 0) return;
        // A ward can illuminate an unexplored brush. A clear ray is enough to propose its ground point.
        Vec3 ground = MobaCamera.active() ? MobaCamera.cursorTarget().ground()
                : mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS ? mc.hitResult.getLocation() : null;
        if (ground == null || !Double.isFinite(ground.x) || !Double.isFinite(ground.z)) {
            hint("请指向地面");
            return;
        }
        var map = ClientMatchMap.from(MatchClient.state());
        if (map.singleLane() && (ground.y < map.groundY() - .5 || !map.inside(ground) || map.wall(ground))) {
            hint("请在桥面或桥边草丛放置守卫");
            return;
        }
        double dx = ground.x - mc.player.getX(), dz = ground.z - mc.player.getZ();
        if (dx * dx + dz * dz > wardRange * wardRange) { hint("请在 " + wardRange + " 格内放置守卫"); return; }
        MatchClient.send(ward == CONTROL ? "control" : "ward", ground.x + "," + ground.z);
        placing = -1;
    }

    static void spellAim(String hint) {
        placing = -1;
        if (hint.isEmpty()) feedbackEnd = 0;
        else hint(hint);
    }

    private static void hint(String message) {
        feedback = message;
        feedbackEnd = System.nanoTime() + 1_600_000_000L;
    }

    static void unreachable() { hint("无法到达，请选择其他落点"); }

    private static boolean overOverlay() {
        Minecraft mc = Minecraft.getInstance();
        var window = mc.getWindow();
        return contains(mc.mouseHandler.xpos() * window.getGuiScaledWidth() / Math.max(1, window.getScreenWidth()),
                mc.mouseHandler.ypos() * window.getGuiScaledHeight() / Math.max(1, window.getScreenHeight()));
    }

    static boolean contains(double x, double y) {
        if (!playing()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || respawn == 0 && !MobaCamera.active()) return false;
        var window = mc.getWindow();
        int width = window.getGuiScaledWidth();
        if (Layout.of(width, window.getGuiScaledHeight()).contains(x, y)) return true;
        int top = HeroInspection.ownBuffTop();
        return x >= 6 && y >= top && x < 6 + Math.min(buffColumns(width), BUFFS.size()) * 24
                && y < top + ((BUFFS.size() + buffColumns(width) - 1) / buffColumns(width)) * 31;
    }

    static void draw(GuiGraphics g) {
        var mc = Minecraft.getInstance();
        if (!playing() || mc.options.hideGui || mc.player == null || mc.screen instanceof MatchShopScreen
                || mc.screen instanceof MatchDecision) return;
        Font font = mc.font;
        Layout layout = Layout.of(g.guiWidth(), g.guiHeight());
        int mx = -1, my = -1;
        if (CombatPanels.cursorAvailable() || respawn > 0 && interactive() && !mc.mouseHandler.isMouseGrabbed()) {
            mx = (int)(mc.mouseHandler.xpos() * g.guiWidth() / Math.max(1, mc.getWindow().getScreenWidth()));
            my = (int)(mc.mouseHandler.ypos() * g.guiHeight() / Math.max(1, mc.getWindow().getScreenHeight()));
        }
        int center = Math.min(g.guiWidth() / 2, layout.left() - 8 - Math.min(115, font.width(objectives) / 2));
        center = Math.max(62, center);
        g.fill(center - 58, 4, center + 58, 22, 0xf00c1820);
        g.fill(center - 57, 21, center - 24, 22, BLUE);
        g.fill(center + 24, 21, center + 57, 22, RED);
        label(g, font, blue, center - 41, 9, BLUE);
        label(g, font, red, center + 41, 9, RED);
        label(g, font, time, center, 9, TEXT);
        // The notch identifies the local side independently of the map orientation.
        int own = center + (side == 1 ? 41 : -41);
        g.fill(own - 3, 4, own + 3, 6, GOLD);
        boolean banner = pauseBanner.isEmpty() && BROADCAST.draw(g, font, center, layout.left() - 4,
                MatchClient.visualNanos(System.nanoTime()));
        if (!pauseBanner.isEmpty()) {
            int span = Math.min(Math.min(center - 4, layout.left() - center - 5) * 2, font.width(pauseBanner) + 24);
            int x = center - span / 2;
            int edge = pause.voting() ? GOLD : AQUA;
            g.fillGradient(x, 24, x + span, 39, 0xf120394b, 0xf1081724);
            g.fill(x, 24, x + 2, 39, edge);
            g.fill(x + span - 2, 24, x + span, 39, edge);
            CombatHud.centerFit(g, font, pauseBanner, center, 27, span - 8);
        } else if (!banner && !objectives.isBlank()) {
            int span = Math.min(layout.left() - 10, Math.min(2 * center - 4, font.width(objectives) + 12));
            g.fill(center - span / 2, 24, center + span / 2, 38, 0xc70c1820);
            CombatHud.centerFit(g, font, objectives, center, 27, span - 6);
        }
        g.pose().pushMatrix();
        if (banner) g.pose().translate(0, 26);
        if (respawn > 0) {
            notification(g, font, center, "复活  " + respawn + " 秒" + (atShop ? "  ·  P 商店" : ""), GOLD);
            if (MobaCamera.observing()) {
                String caption = MatchObservation.caption();
                int left = 10 + Math.min(buffColumns(g.guiWidth()), BUFFS.size()) * 24;
                int right = layout.left() - 6;
                int span = Math.min(right - left, font.width(caption) + 14);
                if (!caption.isBlank() && span > 14) {
                    int x = Math.clamp(center - span / 2, left, right - span);
                    g.fill(x, 60, x + span, 75, 0xd00c1820);
                    CombatHud.centerFit(g, font, caption, x + span / 2, 63, span - 10);
                }
            }
        } else if (recall >= 0) drawRecall(g, font, center, layout);
        else if (SummonerHud.choosingTeleport()) notification(g, font, center,
                "传送 · 左键选己方塔、小兵或守卫（含小地图） · 右键取消", AQUA);
        else if (System.nanoTime() < feedbackEnd) notification(g, font, center, feedback, GOLD);
        else if (placing >= 0) notification(g, font, center,
                (placing == EYE ? "侦察守卫" : "探隐守卫") + " · 左键放置，右键取消", AQUA);

        g.pose().popMatrix();
        String description = MAP.draw(g, layout.left(), layout.top(), layout.size(), mx, my);
        if (draggingMap) description = null;
        else if (SummonerHud.choosingTeleport() && layout.map(mx, my)) {
            // The map is targeting a spell here. Camera and movement tooltips would be misleading.
            description = null;
            var map = ClientMatchMap.from(MatchClient.state());
            if (teleportMarkers == null)
                teleportMarkers = TeleportTargets.anchors(MatchClient.state(), MatchFog.wards(), map.groundY());
            var win = mc.getWindow();
            var target = TeleportTargets.minimap(teleportMarkers, layout, map,
                    mc.mouseHandler.xpos() * g.guiWidth() / Math.max(1, win.getScreenWidth()),
                    mc.mouseHandler.ypos() * g.guiHeight() / Math.max(1, win.getScreenHeight()));
            if (target != null) {
                int px = ClientMatchMap.screen(layout.left(), layout.size(), target.foot().x, map.centerX());
                int pz = ClientMatchMap.screen(layout.top(), layout.size(), target.foot().z, map.centerZ());
                g.renderOutline(px - 4, pz - 4, 9, 9, AQUA);
                description = switch (target.kind()) {
                    case "tower" -> "传送至己方防御塔";
                    case "ward" -> "传送至己方守卫";
                    default -> "传送至己方小兵";
                };
            }
        } else if (description == null && layout.map(mx, my)) description = respawn > 0
                ? "按住左键拖动镜头，点击队友跟随，空格返回阵亡位置"
                : CombatPreferences.classic() ? "按住左键拖动镜头，右键点击地面前往，空格返回英雄"
                : "按住左键拖动镜头，左键或右键点击远景地面前往，空格返回英雄";
        boolean pauseHover = pause.allowed() && layout.pauseButton(mx, my);
        int offset = pause.allowed() ? layout.pauseWidth() + 2 : 0;
        boolean decision = layout.decision(mx, my) && mx >= layout.decisionX() + offset;
        if (pause.allowed()) drawPause(g, font, layout, pauseHover);
        drawDecision(g, font, layout, offset, decision);
        if (pauseHover) description = pause.hint();
        else if (decision) description = decisionHint();
        int hovered = layout.button(mx, my);
        for (int slot = 0; slot < 4; slot++) drawAction(g, font, layout, slot, hovered == slot);
        if (hovered >= 0) description = pause.paused() ? "对局恢复后可用" :
                respawn > 0 && hovered != SHOP ? "复活后可用" : switch (hovered) {
            case EYE -> "侦察守卫 · Z  在鼠标处插下隐形守卫，范围 " + wardRange + " 格。剩余 " + charges + " 枚"
                    + (recharge > 0 ? "，下次充能 " + recharge + " 秒。" : "。");
            case CONTROL -> "探隐守卫 · X  侦测并压制附近的侦察守卫。可在泉水购买，剩余 " + controls + " 枚。";
            case SHOP -> "泉水商店 · P  " + gold + (atShop ? "，可购买或出售装备。" : "，回到己方泉水或等待复活时可交易。");
            default -> "回城 · " + (recallBound() ? recallLabel() : "点击此处，可在按键设置中另选快捷键")
                    + "  引导 8 秒回到己方泉水。再次触发、移动或受到伤害会中断回城。";
        };
        drawBuffs(g, font, draggingMap ? -1 : mx, my);
        if (!draggingMap && description != null && mx >= 0) {
            var tooltip = HeroResourceBars.components(List.of(Component.literal(description)), font, g.guiWidth());
            g.nextStratum();
            g.renderTooltip(font, tooltip, mx, my, DefaultTooltipPositioner.INSTANCE, null);
        }
    }

    private static String decisionHint() {
        if (vote != null) return "本队投降表决 · " + vote.yes + " 票赞成，" + vote.no + " 票反对，"
                + vote.voters + " 人中需 " + vote.needed + " 票赞成。点击" + (vote.mine.isEmpty() ? "参与投票。" : "查看进度。");
        if (soloExit) return "退出对局 · 点击查看退出选项。";
        return voteCooldown > 0 ? "还需 " + clock(voteCooldown) + " 可再次发起投降。" : "发起投降 · 点击打开队内投票界面。";
    }

    private static void drawPause(GuiGraphics g, Font font, Layout layout, boolean hover) {
        int x = layout.decisionX(), y = layout.decisionY(), width = layout.pauseWidth();
        int bottom = y + Layout.DECISION_HEIGHT;
        int ink = pause.voting() && pause.mine().isEmpty() ? GOLD : pause.paused() ? AQUA : BLUE;
        g.fillGradient(x, y, x + width, bottom, hover ? 0xff31556c : 0xf219394c, 0xf0091721);
        g.renderOutline(x, y, width, Layout.DECISION_HEIGHT, hover ? TEXT : ink);
        int cx = x + (width > 24 ? 9 : width / 2);
        int cy = y + (pause.voting() ? 8 : 10);
        if (pause.paused()) {
            for (int i = 0; i < 5; i++) g.fill(cx - 3, cy - 5 + i, cx - 1 + i * 2, cy + 5 - i, ink);
        } else {
            g.fill(cx - 4, cy - 5, cx - 1, cy + 5, ink);
            g.fill(cx + 1, cy - 5, cx + 4, cy + 5, ink);
        }
        if (width > 24) CombatHud.centerFit(g, font, pause.voting() ? "投票" : pause.verb(),
                x + 28, cy - 5, width - 18);
        if (pause.voting()) {
            g.fill(x + 3, bottom - 5, x + width - 3, bottom - 3, 0xff48637b);
            g.fill(x + 3, bottom - 5, x + 3 + (width - 6) * pause.yes() / Math.max(1, pause.needed()), bottom - 3, ink);
        }
    }

    private static void drawDecision(GuiGraphics g, Font font, Layout layout, int offset, boolean hover) {
        int x = layout.decisionX() + offset, y = layout.decisionY(), width = layout.size() - offset;
        int bottom = y + Layout.DECISION_HEIGHT;
        boolean invited = vote != null && vote.mine.isEmpty();
        int trim = invited || hover ? GOLD : vote != null ? AQUA : 0xff536971;
        g.fillGradient(x, y, x + width, bottom, invited ? 0xff674a26 : hover ? 0xff38515d : 0xed1c303d, 0xef08141e);
        g.renderOutline(x, y, width, Layout.DECISION_HEIGHT, trim);
        if (vote == null) {
            String text = soloExit ? "退出对局" : voteCooldown > 0
                    ? (width < 90 ? "投降 " : "发起投降  ") + clock(voteCooldown) : "发起投降";
            CombatHud.centerFit(g, font, text, x + width / 2, y + 5, width - 8);
            return;
        }
        String prompt = switch (vote.mine) {
            case "yes" -> "已赞成";
            case "no" -> "已反对";
            default -> "参与投票";
        };
        String tally = vote.yes + "/" + vote.needed;
        String caption = width < 90 ? "投降 " + tally : prompt + "  " + tally + "  " + vote.seconds + "s";
        CombatHud.centerFit(g, font, caption,
                x + width / 2, y + 3, width - 6);
        int total = Math.clamp(vote.voters, 1, 5);
        for (int i = 0; i < total; i++) {
            int color = i < vote.yes ? AQUA : i < vote.yes + vote.no ? RED : 0xff47606c;
            g.fill(x + 4 + (width - 7) * i / total, bottom - 6, x + 3 + (width - 7) * (i + 1) / total, bottom - 3, color);
        }
    }

    private static void drawAction(GuiGraphics g, Font font, Layout layout, int slot, boolean hover) {
        int x = layout.left() + slot * layout.size() / 4;
        int end = layout.left() + (slot + 1) * layout.size() / 4;
        int y = layout.row(), center = (x + end) / 2;
        int color = pause.paused() || respawn > 0 && slot != SHOP ? MUTED : switch (slot) {
            case EYE -> charges > 0 ? AQUA : MUTED;
            case CONTROL -> controls > 0 ? 0xffff9dbe : MUTED;
            case SHOP -> atShop ? GOLD : TEXT;
            default -> BLUE;
        };
        g.fill(x, y, end - 1, y + layout.buttonHeight(), hover || placing == slot ? 0xff375661 : 0xe70a1821);
        g.fill(x, y, end - 1, y + 1, placing == slot ? GOLD : color);
        if (slot == EYE || slot == CONTROL) {
            int cx = center - 3, cy = y + 7;
            g.fill(cx - 5, cy - 1, cx + 5, cy + 1, color);
            g.fill(cx - 3, cy - 2, cx + 3, cy + 2, color);
            g.fill(cx - 1, cy - 1, cx + 1, cy + 1, 0xff07121e);
            if (slot == CONTROL) g.fill(cx - 1, cy - 4, cx + 1, cy - 2, color);
            g.drawString(font, Integer.toString(count(slot)), center + 2, y + 3, color, false);
        } else {
            CombatHud.centerFit(g, font, slot == SHOP ? "商店" : recall >= 0 ? "取消" : "回城", center, y + 3, end - x - 2);
        }
        String key = slot == RECALL ? recallLabel() : slot == EYE && charges == 0 && recharge > 0 ? "Z " + recharge : BINDINGS[slot];
        CombatHud.centerFit(g, font, key, center, y + layout.buttonHeight() - 10, end - x - 3);
    }

    private static void drawRecall(GuiGraphics g, Font font, int center, Layout layout) {
        double left = RecallTiming.remaining(recall, RecallVisuals.age());
        int tenths = (int)Math.ceil(left / 2);
        int start = 10 + Math.min(buffColumns(g.guiWidth()), BUFFS.size()) * 24;
        int end = layout.left() - 6;
        int width = Math.min(170, end - start);
        if (width < 16) return;
        int x = Math.clamp(center - width / 2, start, end - width);
        int fill = (int)((width - 6) * (1 - left / RecallTiming.CHANNEL));
        g.fill(x, 42, x + width, 64, 0xec0a1821);
        g.fill(x + 3, 57, x + width - 3, 61, 0xff284954);
        g.fillGradient(x + 3, 57, x + 3 + fill, 61, AQUA, 0xff2794ac);
        CombatHud.centerFit(g, font, "回城  " + tenths / 10 + "." + tenths % 10 + " 秒  ·  "
                + recallLabel() + " 取消", x + width / 2, 45, width - 10);
    }

    private static int buffColumns(int screenWidth) { return screenWidth < 430 ? 2 : 4; }

    private static void drawBuffs(GuiGraphics g, Font font, int mx, int my) {
        int y = 6;
        if (!CombatPanels.visible() && !RespawnHud.details()) {
            g.fill(6, y, font.width(gold) + 16, y + 14, 0xd00c1820);
            g.drawString(font, gold, 11, y + 3, GOLD, false);
        }
        int columns = buffColumns(g.guiWidth());
        for (int i = 0; i < BUFFS.size(); i++) {
            var effect = BUFFS.get(i);
            int x = 6 + i % columns * 24;
            y = HeroInspection.ownBuffTop() + i / columns * 31;
            g.fill(x, y, x + 22, y + 29, 0xd00c1820);
            g.fill(x, y, x + 22, y + 1, AQUA);
            if (mx >= x && mx < x + 22 && my >= y && my < y + 29) {
                g.renderOutline(x, y, 22, 29, GOLD);
                BuffHover.effect(BuffHover.Panel.MATCH, "self", i, effect, mx, my);
            }
            MatchScoreboard.effectIcon(g, effect, x + 3, y + 2);
            int seconds = value(effect, "seconds");
            CombatHud.centerFit(g, font, seconds <= 0 ? "常驻" : seconds + "s", x + 11, y + 19, 20);
        }
    }

    private static void notification(GuiGraphics g, Font font, int center, String text, int color) {
        int radius = font.width(text) / 2 + 6;
        g.fill(center - radius, 42, center + radius, 58, 0xe8122026);
        label(g, font, text, center, 46, color);
    }

    private static void label(GuiGraphics g, Font font, String text, int x, int y, int color) {
        g.drawString(font, text, x - font.width(text) / 2, y, color, true);
    }
}
