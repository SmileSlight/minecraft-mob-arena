package dev.mobarena.fullmod.client;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MobaPointerTest {
    private static final Vec3 HERO = new Vec3(-16330.5, 276, 5538.5);

    private static Vec3 project(int yaw, float fov, int distance, int width, int height, double u, double v) {
        // Camera.setRotation, CameraFxMixin and MobaCameraFollow.lanePivot.
        var rotation = new Quaternionf().rotationYXZ((float)Math.toRadians(180 - yaw), (float)Math.toRadians(-56), 0);
        var projection = new Matrix4f().perspective((float)Math.toRadians(fov), (float)width / height, .05F, 1024F);
        var saved = new Matrix4f(projection);
        Vec3 origin = HERO.add(0, 1.5, 0).subtract(Vec3.directionFromRotation(56, yaw).scale(distance));
        var ray = MobaPointer.ray(width, height, u * width, v * height, projection, rotation);
        assertEquals("reading a pointer must not change the renderer's lens", saved, projection);
        return MobaPointer.ground(origin, ray, HERO.y);
    }

    @Test public void switchingFromTopToBottomHotbarFollowsThePointerInEveryCamera() {
        for (int yaw : new int[]{180, 90, -90}) {
            Vec3 ahead = Vec3.directionFromRotation(0, yaw);
            Vec3 right = new Vec3(-ahead.z, 0, ahead.x);
            for (int width : new int[]{1440, 1920, 2560}) for (int distance : new int[]{6, 12, 24})
                for (float fov : new float[]{40, 42, 45}) {
                    var top = project(yaw, fov, distance, width, 1080, .5, .08).subtract(HERO);
                    var leftBar = project(yaw, fov, distance, width, 1080, .35, .92).subtract(HERO);
                    var bar = project(yaw, fov, distance, width, 1080, .5, .96).subtract(HERO);
                    var rightBar = project(yaw, fov, distance, width, 1080, .65, .92).subtract(HERO);
                    assertTrue(top.dot(ahead) > 0);
                    assertTrue(bar.dot(ahead) < 0);
                    assertEquals(0, bar.dot(right), .005);
                    assertEquals(0, bar.y, 0);
                    assertTrue(leftBar.dot(ahead) < 0 && leftBar.dot(right) < 0);
                    assertTrue(rightBar.dot(ahead) < 0 && rightBar.dot(right) > 0);
                }
        }
    }

    @Test public void panningPreservesTheWorldDestinationRatherThanRecenteringOnTheHero() {
        Vec3 camera = new Vec3(55, 68, 15);
        Vec3 direction = new Vec3(1, -2, 3).normalize();
        assertEquals(new Vec3(57, 64, 21), MobaPointer.ground(camera, direction, 64));
        assertEquals(new Vec3(37, 64, 38), MobaPointer.ground(camera.add(-20, 0, 17), direction, 64));
    }

    @Test public void onlySkillsCanReadThroughThePanel() {
        assertTrue(MobaCamera.CursorUse.SKILL.readsWorld(true));
        assertTrue(MobaCamera.CursorUse.HOSTILE_SKILL.readsWorld(true));
        assertFalse(MobaCamera.CursorUse.ATTACK.readsWorld(true));
        assertFalse(MobaCamera.CursorUse.INTERACT.readsWorld(true));
        for (var use : MobaCamera.CursorUse.values()) assertTrue(use.readsWorld(false));
    }

    @Test public void enemyLocksAndBasicShotsIgnoreAlliesWhileInspectionAndSupportCanSelectThem() {
        assertTrue(MobaCamera.CursorUse.ATTACK.enemiesOnly());
        assertTrue(MobaCamera.CursorUse.HOSTILE_SKILL.enemiesOnly());
        assertFalse(MobaCamera.CursorUse.SKILL.enemiesOnly());
        assertFalse(MobaCamera.CursorUse.INTERACT.enemiesOnly());
    }

    @Test public void invalidSamplesNeverReuseAnOlderTarget() {
        var view = new Matrix4f();
        var rotation = new Quaternionf();
        assertNull(MobaPointer.ray(0, 900, 0, 0, view, rotation));
        assertNull(MobaPointer.ray(640, 480, 320, -1, view, rotation));
        assertNull(MobaPointer.ray(640, 480, Double.NaN, 0, view, rotation));
        assertNull(MobaPointer.ground(HERO, null, 0));
        assertNull(MobaPointer.ground(HERO, Vec3.ZERO, 0));
        assertNull(MobaPointer.ground(HERO, new Vec3(1, 1, 0), 0));
        assertNull(MobaPointer.ground(HERO, new Vec3(1, -1, 0), HERO.y + 4));
    }
}
