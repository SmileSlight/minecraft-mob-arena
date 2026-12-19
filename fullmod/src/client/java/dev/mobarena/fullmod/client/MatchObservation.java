package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.MatchMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/** North-up map navigation and team observation. A fixed lens never changes the player's position. */
final class MatchObservation {
    private record Ally(String uuid, String name, int entity, double x, double z) {
        boolean alive() { return entity >= 0; }
    }
    private static final List<Ally> allies = new ArrayList<>(4);
    private static JsonObject snapshot;
    private static Vec3 focus;
    private static Vec3 center;
    private static boolean waitForPointer;
    private static String followed = "";
    private static String message = "";
    private static long messageUntil;
    private static int room = -1, round = -1;
    private static MatchMap map;
    private static double ground;

    private MatchObservation() {}

    static void clear() {
        allies.clear();
        snapshot = null;
        map = null;
        focus = center = null;
        waitForPointer = false;
        followed = message = "";
        messageUntil = 0;
        room = round = -1;
    }

    private static void update() {
        JsonObject next = MatchClient.state();
        if (next == snapshot) return;
        int id = (int) ClientRoster.number(next, "room", -1);
        int sequence = (int) ClientRoster.number(next, "round", -1);
        MatchMap nextMap = ClientMatchMap.from(next);
        if (room != id || round != sequence || map != nextMap) clear();
        room = id;
        round = sequence;
        snapshot = next;
        map = nextMap;
        ground = map.groundY() + 1.5;
        followed = ClientRoster.string(next, "spectating", "");
        allies.clear();
        if (!next.has("spectating") && ClientRoster.number(next, "respawn", 0) <= 0) return;
        var players = next.getAsJsonArray("players");
        var points = ClientRoster.object(next, "units").getAsJsonArray("points");
        if (players == null || points == null) return;
        String self = ClientRoster.string(next, "self", "");
        int side = (int) ClientRoster.number(next, "side", -1);
        if (side < 0) return;
        // Keep the seat index stable even when an ally dies or disconnects.
        for (var element : players) {
            var seat = element.getAsJsonObject();
            String uuid = ClientRoster.string(seat, "id", "");
            if (uuid.isEmpty() || uuid.equals(self) || ClientRoster.number(seat, "side", -1) != side) continue;
            String name = ClientRoster.string(seat, "name", "");
            Ally ally = new Ally(uuid, name, -1, 0, 0);
            for (var raw : points) {
                var point = raw.getAsJsonObject();
                if (!uuid.equals(ClientRoster.string(point, "uuid", "")) || ClientRoster.number(point, "side", -1) != side
                        || !"hero".equals(ClientRoster.string(point, "k", ""))) continue;
                ally = new Ally(uuid, name, (int) ClientRoster.number(point, "id", -1),
                        ClientRoster.number(point, "x", 0), ClientRoster.number(point, "z", 0));
                break;
            }
            allies.add(ally);
            if (allies.size() == 4) break;
        }
    }

    static String caption() {
        update();
        if (System.nanoTime() < messageUntil) return message;
        for (Ally ally : allies) {
            if (focus == null && ally.uuid().equals(followed) && ally.alive())
                return "跟随 " + ally.name() + "  ·  1–4 切换  ·  空格回原地";
        }
        return "1–4 观战队友  ·  空格回原地  ·  拖动小地图";
    }

    static int shortcut(String uuid) {
        update();
        for (int i = 0; i < allies.size(); i++) if (allies.get(i).uuid().equals(uuid)) return i + 1;
        return 0;
    }

    private static void hint(String text) {
        message = text;
        messageUntil = System.nanoTime() + 1_500_000_000L;
    }

    static boolean key(int key, int action) {
        if (key != GLFW.GLFW_KEY_SPACE && (key < GLFW.GLFW_KEY_1 || key > GLFW.GLFW_KEY_4)) return false;
        if (action != GLFW.GLFW_PRESS) return true;
        update();
        if (key == GLFW.GLFW_KEY_SPACE) {
            recenter();
            MatchClient.send("spectate", "");
        } else {
            int index = key - GLFW.GLFW_KEY_1;
            if (index >= allies.size() || !allies.get(index).alive()) hint("这名队友当前无法观战");
            else follow(allies.get(index));
        }
        return true;
    }

    private static void follow(Ally ally) {
        recenter();
        if (!ally.uuid().equals(followed)) MatchClient.send("spectate", ally.uuid());
    }

    static void recenter() {
        MatchHud.cancelMapDrag();
        focus = center = null;
        // A space press at the screen edge should not immediately pan away a second time.
        waitForPointer = true;
        messageUntil = 0;
    }

    /** Only a dead player's explicit ally selection asks the server to track an allied seat. */
    static void mapClick(double unitX, double unitZ, boolean observing) {
        update();
        if (!snapshot.has("centerX") || !snapshot.has("centerZ") || !snapshot.has("groundY")) return;
        double x = ClientMatchMap.world(unitX, map.centerX());
        double z = ClientMatchMap.world(unitZ, map.centerZ());
        if (observing) {
            Ally nearest = null;
            double best = 8;
            for (Ally ally : allies) {
                if (!ally.alive()) continue;
                double distance = Math.hypot(x - ally.x(), z - ally.z());
                if (distance <= best) { best = distance; nearest = ally; }
            }
            if (nearest != null) { follow(nearest); return; }
        }
        // Releasing the drag near a screen edge must leave the selected location still.
        waitForPointer = true;
        fixAt(x, z);
        messageUntil = 0;
    }

    /** Terrain and fog are rendered by the match layers. Visibility still gates targeting separately. */
    private static void fixAt(double x, double z) {
        double limit = MatchMap.HALF - .5;
        double originX = map.centerX() + .5, originZ = map.centerZ() + .5;
        center = focus = new Vec3(Math.clamp(x, originX - limit, originX + limit), ground,
                Math.clamp(z, originZ - limit, originZ + limit));
    }

    private static Vec3 anchor(Minecraft mc, float partial) {
        for (var ally : allies) {
            if (!ally.alive() || !ally.uuid().equals(followed)) continue;
            var entity = mc.level.getEntity(ally.entity());
            if (entity instanceof LivingEntity living && ally.uuid().equals(living.getUUID().toString())
                    && CombatVisibility.entity(mc, living)) return living.getPosition(partial).add(0, 1.5, 0);
            return new Vec3(ally.x(), ground, ally.z());
        }
        var player = mc.player;
        if (followed.isEmpty() && snapshot.has("deathX") && snapshot.has("deathZ"))
            return new Vec3(snapshot.get("deathX").getAsDouble(), ground, snapshot.get("deathZ").getAsDouble());
        return player.getEyePosition(partial);
    }

    static Vec3 center() { update(); return center; }
    static boolean detached() { update(); return focus != null; }

    static Vec3 pivot(Minecraft mc, float partial, double elapsed, float yaw, boolean observing) {
        update();
        center = focus != null ? focus : observing ? anchor(mc, partial) : mc.player.getEyePosition(partial);
        if (MatchHud.draggingMap() || MatchScoreboard.visible()) return center;
        if (elapsed <= 0 || mc.screen != null || mc.getOverlay() != null || !mc.isWindowActive()) return center;
        if (!observing && ((focus == null && !CombatPreferences.cameraUnlocked()) || CombatPanels.pointerOverPanel())) return center;
        var window = mc.getWindow();
        double x = mc.mouseHandler.xpos(), y = mc.mouseHandler.ypos();
        int width = window.getScreenWidth(), height = window.getScreenHeight();
        if (width <= 0 || height <= 0 || x < 0 || y < 0 || x > width || y > height
                || MatchHud.contains(x * window.getGuiScaledWidth() / width, y * window.getGuiScaledHeight() / height)) return center;
        double margin = CameraSettings.edgeMargin;
        double horizontal = x < margin ? -1 : x > width - margin ? 1 : 0;
        double vertical = y < margin ? -1 : y > height - margin ? 1 : 0;
        if (horizontal == 0 && vertical == 0) {
            waitForPointer = false;
            return center;
        }
        if (waitForPointer) return center;
        Vec3 velocity = new Vec3(-horizontal, 0, -vertical).yRot((float) Math.toRadians(-yaw));
        Vec3 requested = center.add(velocity.normalize().scale(CameraSettings.panSpeed * elapsed));
        fixAt(requested.x, requested.z);
        return center;
    }
}
