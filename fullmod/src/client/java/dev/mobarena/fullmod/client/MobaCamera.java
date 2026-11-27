package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.client.mixin.CameraFovAccess;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** A local follow camera. Combat still aims and checks obstruction from the hero. */
public final class MobaCamera {
    private static final float IDLE_YAW = 0;
    private static KeyMapping toggleKey;
    private static CameraType previousView;
    private static boolean mouseReleased;
    private static Vec3 pan = Vec3.ZERO;
    private static long frameTime;
    private static float renderedYaw = Float.NaN;
    private static float zoomDistance, zoomTarget;
    public record CursorTarget(Vec3 point, boolean valid, int entity) {
        CursorTarget(Vec3 point, boolean valid) { this(point, valid, -1); }
    }
    private static CursorTarget worldTarget;

    private MobaCamera() {}

    static void init() {
        CameraSettings.load();
        zoomDistance = zoomTarget = CameraSettings.distance;
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.mobarena.moba_camera", GLFW.GLFW_KEY_V, KeyMapping.Category.GAMEPLAY));
    }

    public static boolean active() { return previousView != null; }
    public static float pitch() { return CameraSettings.pitch; }
    public static float distance() { return zoomDistance; }
    public static float yaw() { return CombatPreferences.rightSideCamera() ? -90 : 90; }

    public static boolean scrollZoom(long window, double vertical) {
        var client = Minecraft.getInstance();
        if (!active() || window != client.getWindow().handle() || !available(client) || CombatPreferences.cameraUnlocked()
                || client.screen != null || client.getOverlay() != null || !client.isWindowActive()
                || !Double.isFinite(vertical) || vertical == 0 || !SkeletonClient.ctrl()) return false;
        zoomTarget = (float)Math.clamp(zoomTarget * Math.pow(.88, Math.clamp(vertical, -8, 8)),
                CameraSettings.MIN_DISTANCE, CameraSettings.MAX_DISTANCE);
        return true;
    }

    public static void toggle(Minecraft client) {
        if (active()) {
            if (CombatPreferences.leagueControls()) return;
            reset(client);
        } else if (available(client) && client.screen == null && client.getOverlay() == null) {
            SkeletonClient.interrupt();
            previousView = client.options.getCameraType();
            pan = Vec3.ZERO; frameTime = 0; worldTarget = null;
            setView(client, CameraType.THIRD_PERSON_BACK);
            syncCursor(client);
        }
    }

    private static boolean available(Minecraft client) {
        return SkeletonClient.active() && client.level != null && client.player != null
                && client.getCameraEntity() == client.player && client.player.isAlive() && !client.player.isSpectator();
    }

    static void tick(Minecraft client) {
        if (active() && !available(client)) reset(client);
        // F5 hands control back to the vanilla perspective selected by the player.
        if (active() && client.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
            previousView = client.options.getCameraType();
            reset(client);
        }
        while (toggleKey.consumeClick()) toggle(client);
        if (!active() && CombatPreferences.leagueControls() && available(client) && client.screen == null) toggle(client);
        if (active()) {
            syncCursor(client);
            restoreFacing(client);
        }
    }

    static void reset(Minecraft client) {
        if (!active()) return;
        CameraType restore = previousView;
        previousView = null;
        setView(client, restore);
        pan = Vec3.ZERO; frameTime = 0; worldTarget = null;
        syncCursor(client);
        SkeletonClient.interrupt();
    }

    private static void setView(Minecraft client, CameraType view) {
        CameraType old = client.options.getCameraType();
        if (old == view) return;
        client.options.setCameraType(view);
        if (client.level == null) return;
        if (old.isFirstPerson() != view.isFirstPerson())
            client.gameRenderer.checkEntityPostEffect(view.isFirstPerson() ? client.getCameraEntity() : null);
        client.levelRenderer.needsUpdate();
    }

    private static void syncCursor(Minecraft client) {
        long window = client.getWindow().handle();
        boolean worldInput = client.screen == null && client.getOverlay() == null && client.isWindowActive();
        if (active() && worldInput) {
            if (client.mouseHandler.isMouseGrabbed()) { mouseReleased = true; client.mouseHandler.releaseMouse(); }
            GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        } else if (!active() && mouseReleased) {
            if (worldInput) client.mouseHandler.grabMouse();
            mouseReleased = false;
        }
    }

    public static void restoreFacing(Minecraft client) {
        if (active() && client.player != null && client.screen == null) {
            Vec3 facing = SkeletonClient.actionFacing();
            if (facing != null) pointAim(client, client.player.getEyePosition().add(facing));
            else { client.player.setYRot(IDLE_YAW); client.player.setXRot(0); }
        }
    }

    public static Vec3 pivot(Minecraft client, float partialTick) {
        float yaw = yaw();
        if (yaw != renderedYaw) {
            renderedYaw = yaw;
            frameTime = 0;
            pan = Vec3.ZERO;
            worldTarget = null;
        }
        long now = System.nanoTime();
        double elapsed = frameTime == 0 ? 0 : Math.clamp((now - frameTime) / 1_000_000_000.0, 0, .05);
        frameTime = now;
        zoomDistance += (zoomTarget - zoomDistance) * (float)(-Math.expm1(-16 * elapsed));
        if (!CombatPreferences.cameraUnlocked()) pan = Vec3.ZERO;
        else if (client.screen == null && client.getOverlay() == null && client.isWindowActive() && !CombatPanels.pointerOverPanel()) {
            double x = client.mouseHandler.xpos(), y = client.mouseHandler.ypos();
            int width = client.getWindow().getScreenWidth(), height = client.getWindow().getScreenHeight();
            double margin = CameraSettings.edgeMargin;
            double horizontal = x < margin ? -1 : x > width - margin ? 1 : 0;
            double vertical = y < margin ? -1 : y > height - margin ? 1 : 0;
            Vec3 velocity = new Vec3(-horizontal, 0, -vertical).yRot((float)Math.toRadians(-yaw));
            if (velocity.lengthSqr() > 0 && x >= 0 && y >= 0 && x <= width && y <= height) {
                Vec3 requested = pan.add(velocity.normalize().scale(CameraSettings.panSpeed * elapsed));
                if (requested.length() > CameraSettings.panLimit) requested = requested.normalize().scale(CameraSettings.panLimit);
                if (CombatVisibility.region(client, client.player.position().add(requested))) pan = requested;
            }
        }
        return client.player.getEyePosition(partialTick).add(pan);
    }

    public static Vec2 movement(Vec2 input, float playerYaw) {
        double angle = Math.toRadians(yaw() - playerYaw);
        double c = Math.cos(angle), s = Math.sin(angle);
        return new Vec2((float)(input.x*c - input.y*s), (float)(input.y*c + input.x*s));
    }

    /** Project the cursor through the rendered lens, including aspect ratio and current FOV. */
    public static void aim(Minecraft client) {
        var cursor = cursorTarget(client);
        if (!cursor.valid()) return;
        pointAim(client, cursor.point());
    }

    public static Vec3 aimPoint() { return cursorTarget(Minecraft.getInstance()).point(); }
    public static CursorTarget cursorTarget() { return cursorTarget(Minecraft.getInstance()); }

    public static void pointAim(Minecraft client, Vec3 target) {
        if (client.player == null || target == null) return;
        Vec3 delta = target.subtract(client.player.getEyePosition());
        if (delta.lengthSqr() < .0001) return;
        if (delta.horizontalDistanceSqr() > .0025)
            client.player.setYRot((float)Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        client.player.setXRot((float)Math.toDegrees(Math.atan2(-delta.y, delta.horizontalDistance())));
    }

    private static CursorTarget cursorTarget(Minecraft client) {
        Vec3 fallback = client.player == null ? Vec3.ZERO : client.player.getEyePosition().add(client.player.getLookAngle().scale(16));
        if (!active() || !available(client) || client.screen != null || client.getOverlay() != null || !client.isWindowActive())
            return new CursorTarget(fallback, false);
        if (CombatPanels.pointerOverPanel()) return worldTarget != null
                ? new CursorTarget(worldTarget.point(), CombatVisibility.region(client, worldTarget.point()))
                : new CursorTarget(fallback, CombatVisibility.region(client, fallback));
        var camera = client.gameRenderer.getMainCamera();
        if (!camera.isInitialized() || !camera.isDetached() || camera.entity() != client.player) return new CursorTarget(fallback, false);
        var window = client.getWindow();
        int width = window.getScreenWidth(), height = window.getScreenHeight();
        if (width <= 0 || height <= 0) return new CursorTarget(fallback, false);
        double x = client.mouseHandler.xpos(), y = client.mouseHandler.ypos();
        if (x < 0 || x > width || y < 0 || y > height) return new CursorTarget(fallback, false);
        float fov = ((CameraFovAccess)client.gameRenderer).mobarena$fov(camera, camera.getPartialTickTime(), true);
        Vector3f ray = new Vector3f((float)(2*x/width-1), (float)(1-2*y/height), -1);
        client.gameRenderer.getProjectionMatrix(fov).invert().transformProject(ray);
        ray.normalize().rotate(camera.rotation());
        Vec3 origin = camera.position(), end = origin.add(new Vec3(ray).scale(96));
        Vec3 hit = client.level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player)).getLocation();
        LivingEntity selected = ClientArenaGeometry.actor(client.player) == null
                ? nativeCursorEntity(client, origin, hit) : ClientArenaGeometry.pickThroughCursor(client, origin, hit);
        Vec3 point = selected == null ? hit : ClientArenaGeometry.aimPoint(selected);
        worldTarget = new CursorTarget(point, CombatVisibility.region(client, point), selected == null ? -1 : selected.getId());
        return worldTarget;
    }

    private static LivingEntity nativeCursorEntity(Minecraft client, Vec3 origin, Vec3 hit) {
        double closest = origin.distanceToSqr(hit);
        LivingEntity selected = null;
        for (LivingEntity candidate : client.level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, hit).inflate(.1),
                entity -> entity != client.player && entity.isPickable() && CombatVisibility.entity(client, entity))) {
            var entry = candidate.getBoundingBox().clip(origin, hit);
            if (entry.isEmpty()) continue;
            double distance = origin.distanceToSqr(entry.get());
            if (distance < closest) {
                closest = distance;
                selected = candidate;
            }
        }
        return selected;
    }
}
