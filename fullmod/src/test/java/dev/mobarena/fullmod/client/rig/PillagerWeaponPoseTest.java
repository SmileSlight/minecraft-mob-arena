package dev.mobarena.fullmod.client.rig;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.junit.Assert.*;

public class PillagerWeaponPoseTest {
    @Test public void theTriggerStaysInTheHandAndTheMuzzlePointsOutThroughAllSixClips() throws IOException {
        var grip = authoredGrip("loaded");
        var samples = new HashMap<String, BoneTransform>();
        for (String name : List.of("attack", "attack_finale", "powder_bolt", "quick_slide", "smokescreen", "curtain_salvo")) {
            var clip = AnimationClip.fromJson(name, read("animations/pillager/" + name));
            for (int i = 0; i <= 80; i++) {
                samples.clear();
                clip.sample(clip.durationMs() * i / 80, samples);
                var wrist = RigSocketRegistry.wrist(new Matrix4f(), samples, false);
                var palm = wrist.transformPosition(new Vector3f(0, .5F / 16, -1.5F / 16));
                for (float aim : new float[] { 0, .5F, 1 }) {
                    var pose = PillagerWeaponPose.solve(wrist, "weapon/pillager/charged_attack_0", aim);
                    var item = pose.itemTransform();
                    assertEquals(0, palm.distance(item.transformPosition(new Vector3f(grip))), 1e-5F);
                    var forward = item.transformDirection(new Vector3f(0, 0, 1)).normalize();
                    assertTrue(name, forward.z < (aim == 1 ? -.99F : -.72F));
                    assertTrue(name, item.transformDirection(new Vector3f(0, 1, 0)).y < 0);
                    assertMuzzle(item, pose, 11.62F, 21.51F);
                }
            }
        }
    }

    @Test public void salvoBarrelIsLevelAndIndependentOfTheRecoilingArm() {
        for (String frame : List.of("cannon", "cannon_attack_0", "cannon_finale_attack_4")) {
            var pose = PillagerWeaponPose.solve(new Matrix4f().rotateX(-2.1F), "weapon/pillager/" + frame, 1);
            var item = pose.itemTransform();
            var direction = item.transformDirection(new Vector3f(0, 0, 1)).normalize();
            assertEquals(-1, direction.z, 1e-5F);
            assertEquals(0, direction.y, 1e-5F);
            assertMuzzle(item, pose, 10.44F, 28.4F);
        }
    }

    @Test public void firstPersonUsesTheNativeForwardAxisForBothHandsAndAll31Frames() throws IOException {
        var models = new ArrayList<>(List.of("idle", "empty", "loaded", "finale", "charged", "cannon", "cannon_finale"));
        for (String prefix : List.of("", "charged_", "cannon_", "cannon_finale_"))
            for (int i = 0; i < 6; i++) models.add(prefix + "attack_" + i);
        for (String model : models) {
            var display = read("models/item/weapon/pillager/" + model).getAsJsonObject("display");
            for (String hand : List.of("right", "left")) {
                var angles = vector(display.getAsJsonObject("firstperson_" + hand + "hand").getAsJsonArray("rotation"));
                angles.mul((float) Math.PI / 180);
                float side = hand.equals("right") ? 1 : -1;
                var axis = new Matrix4f().rotateXYZ(angles.x, side * angles.y, side * angles.z)
                        .transformDirection(new Vector3f(0, 0, 1));
                assertTrue(model + " " + hand, axis.z < -.99F);
            }
        }
    }

    private static void assertMuzzle(Matrix4f item, PillagerWeaponPose pose, float y, float z) {
        var muzzle = item.transformPosition(new Vector3f(0, (y - 8) / 16, (z - 8) / 16));
        var socket = pose.grip().transformPosition(new Vector3f(0, pose.muzzleY(), pose.muzzleZ()));
        assertEquals(0, muzzle.distance(socket), 1e-5F);
    }

    private static Vector3f authoredGrip(String shape) throws IOException {
        var grip = read("models/item/weapon/pillager/" + shape + "_shape").getAsJsonArray("elements").get(0).getAsJsonObject();
        return vector(grip.getAsJsonArray("from")).add(vector(grip.getAsJsonArray("to"))).div(32).sub(.5F, .5F, .5F);
    }

    private static Vector3f vector(JsonArray a) {
        return new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }

    private static JsonObject read(String name) throws IOException {
        try (var stream = PillagerWeaponPoseTest.class.getResourceAsStream("/assets/mobarena/" + name + ".json")) {
            assertNotNull(name, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
