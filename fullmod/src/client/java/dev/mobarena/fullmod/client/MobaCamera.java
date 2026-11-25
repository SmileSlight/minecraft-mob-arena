package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.client.mixin.CameraFovAccess;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** A local follow camera. Combat still aims and checks obstruction from the hero. */
public final class MobaCamera {
    public static final float YAW = 0, PITCH = 55, DISTANCE = 21;
    private static KeyMapping toggleKey;
    private static CameraType previousView;
    private static boolean cursorShown;

    private MobaCamera() {}

    static void init() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.mobarena.moba_camera", GLFW.GLFW_KEY_V, KeyMapping.Category.GAMEPLAY));
    }

    public static boolean active() { return previousView != null; }

    public static void toggle(Minecraft client) {
        if (active()) {
            reset(client);
        } else if (available(client) && client.screen == null && client.getOverlay() == null) {
            SkeletonClient.interrupt();
            previousView = client.options.getCameraType();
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
        if (active()) {
            syncCursor(client);
            aim(client);
        }
    }

    static void reset(Minecraft client) {
        if (!active()) return;
        setView(client, previousView);
        previousView = null;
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
        boolean ownsMouse = client.screen == null && client.getOverlay() == null
                && client.isWindowActive() && client.mouseHandler.isMouseGrabbed();
        if (active() && ownsMouse) {
            if (GLFW.glfwGetInputMode(window, GLFW.GLFW_CURSOR) != GLFW.GLFW_CURSOR_NORMAL)
                GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
            cursorShown = true;
        } else if (cursorShown) {
            if (ownsMouse) {
                GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
                client.mouseHandler.setIgnoreFirstMove();
            }
            cursorShown = false;
        }
    }

    public static Vec2 movement(Vec2 input, float playerYaw) {
        double angle = Math.toRadians(YAW - playerYaw);
        double c = Math.cos(angle), s = Math.sin(angle);
        return new Vec2((float)(input.x*c - input.y*s), (float)(input.y*c + input.x*s));
    }

    /** Project the cursor through the rendered lens, including aspect ratio and current FOV. */
    public static void aim(Minecraft client) {
        if (!active() || !available(client) || client.screen != null || client.getOverlay() != null || !client.isWindowActive()) return;
        var camera = client.gameRenderer.getMainCamera();
        if (!camera.isInitialized() || !camera.isDetached() || camera.entity() != client.player) return;
        var window = client.getWindow();
        int width = window.getScreenWidth(), height = window.getScreenHeight();
        if (width <= 0 || height <= 0) return;
        double x = client.mouseHandler.xpos(), y = client.mouseHandler.ypos();
        if (x < 0 || x > width || y < 0 || y > height) return;
        float fov = ((CameraFovAccess)client.gameRenderer).mobarena$fov(camera, camera.getPartialTickTime(), true);
        Vector3f ray = new Vector3f((float)(2*x/width-1), (float)(1-2*y/height), -1);
        client.gameRenderer.getProjectionMatrix(fov).invert().transformProject(ray);
        ray.normalize().rotate(camera.rotation());
        Vec3 origin = camera.position(), end = origin.add(new Vec3(ray).scale(96));
        Vec3 hit = client.level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player)).getLocation();
        double closest = origin.distanceToSqr(hit);
        Vec3 target = hit;
        for (var mob : client.level.getEntities(client.player, new AABB(origin, hit).inflate(.1),
                entity -> entity instanceof LivingEntity && entity.isPickable() && entity.isAlive()
                        && !entity.isSpectator() && !entity.isInvisibleTo(client.player))) {
            var box = mob.getBoundingBox();
            var entry = box.clip(origin, hit);
            if (entry.isEmpty()) continue;
            double distance = origin.distanceToSqr(entry.get());
            if (distance < closest) {
                closest = distance;
                target = box.getCenter();
            }
        }
        Vec3 delta = target.subtract(client.player.getEyePosition());
        if (delta.lengthSqr() < .0001) return;
        if (delta.horizontalDistanceSqr() > .0025)
            client.player.setYRot((float)Math.toDegrees(Math.atan2(-delta.x, delta.z)));
        client.player.setXRot((float)Math.toDegrees(Math.atan2(-delta.y, delta.horizontalDistance())));
    }
}
