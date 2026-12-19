package dev.mobarena.fullmod.client.rig;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.Test;

import static org.junit.Assert.*;

public class RecallPoseTest {
    @Test public void barClearsLiftAndRaisedWeaponsWithoutOscillation() {
        assertEquals(0, RecallPose.barLift(-1), 0);
        double previous = 0;
        for (int i=0; i<=160; i++) {
            double lift = RecallPose.barLift(i / 160F);
            assertTrue(lift >= previous);
            previous = lift;
        }
        assertTrue(RecallPose.barLift(.9F) > 1.2);
        assertTrue(previous >= 1.6 && previous < 1.8);
    }

    @Test public void cancellationReturnsUnmodifiedIdleAndDoesNotAccumulateBetweenRenderPasses() {
        var idle = Map.of("head", BoneTransform.ofRotation(.2F, 0, 0));
        assertSame(idle, RecallPose.layer(idle, "skeleton", false, 0));
        var dip = RecallPose.layer(idle, "skeleton", false, .1F);
        var hold = RecallPose.layer(idle, "skeleton", false, .5F);
        var lift = RecallPose.layer(idle, "skeleton", false, 1);
        assertTrue(dip.get("pelvis").ty() > 1);
        assertTrue(dip.get("shin_l").rx() > 1);
        assertTrue(hold.get("root").ty() < -2);
        assertTrue(hold.get("upper_arm_l").rz() < -1);
        assertTrue(lift.get("root").ty() < -9);
        assertTrue(lift.get("upper_arm_r").rx() < -2);
        assertEquals(hold, RecallPose.layer(idle, "skeleton", false, .5F));
        assertSame(idle, RecallPose.layer(idle, "skeleton", false, -1));
    }

    @Test public void riderStaysInSaddleThroughTheLift() {
        var seated = BoneTransform.ofRotation(-.78F, .35F, .14F);
        for (String hero : List.of("skeleton_horse_rider", "spider_jockey")) {
            float mountScale = hero.equals("spider_jockey") ? 1 : 1.26F;
            for (int i = 1; i <= 160; i++) {
                var pose = RecallPose.layer(Map.of("thigh_r", seated), hero, true, i / 160F);
                assertSame(seated, pose.get("thigh_r"));
                assertEquals(pose.get("mount_body").ty() * mountScale,
                        pose.get("root").ty() * MultiJointHumanoidRig.costumeScale(hero), 1e-5F);
            }
        }
    }

    @Test public void creatureGesturesUseExistingBonesAndMaintainSlimeVolume() throws IOException {
        var meshes = read("costume_meshes");
        for (String hero : List.of("creeper", "charged_creeper", "ender_dragon", "ender_dragon_grounded",
                "wither", "elder_guardian", "bee", "blaze", "cave_spider", "ghast", "guardian", "killer_rabbit",
                "magma_cube", "panda", "phantom", "ravager", "silverfish", "slime", "spider", "breeze",
                "camel_husk", "endermite", "hoglin", "shulker", "zoglin", "zombie_horse", "zombie_nautilus")) {
            var mesh = meshes.has(hero) ? meshes.getAsJsonObject(hero) : read("costume_expansion/" + hero);
            var bones = mesh.getAsJsonObject("bones");
            for (float time : new float[]{.1F, .5F, .95F, 1F}) {
                var pose = RecallPose.layer(Map.of(), hero, false, time);
                for (String bone : pose.keySet()) assertTrue(hero + " " + bone, bones.has(bone));
                var body = pose.get("body");
                if (time >= .5F) assertTrue(hero, body.ty() < -2);
                assertEquals(hero, 1, body.sx() * body.sy() * body.sz(), 1e-5F);
            }
        }
    }

    private static JsonObject read(String path) throws IOException {
        try (var stream = RecallPoseTest.class.getResourceAsStream("/assets/mobarena/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
