package dev.mobarena.fullmod.client.rig;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

/** Exercise the shipped clip parser and motion landmarks in model-space radians. */
public class WingedMobilityPoseTest {
    private static JsonObject read(String path) throws IOException {
        try (var in = WingedMobilityPoseTest.class.getResourceAsStream("/assets/mobarena/" + path + ".json")) {
            assertNotNull(path, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static AnimationClip clip(String id) throws IOException {
        JsonObject raw = read("animations/" + id);
        assertEquals(id, raw.get("id").getAsString());
        return AnimationClip.fromJson(id, raw);
    }

    @Test public void posesUseLiveBonesAndReturnAllJointsToRest() throws IOException {
        var meshes = read("costume_meshes");
        for (String id : List.of("bee/wingbeat", "phantom/climb", "ender_dragon/sweep")) {
            String style = id.split("/")[0];
            var mesh = meshes.getAsJsonObject(style).getAsJsonObject("bones");
            var extras = style.equals("ender_dragon") ? new JsonObject()
                    : read("costume_extensions/" + style).getAsJsonObject("bones");
            var action = clip(id);
            assertEquals(LayeredAnimator.L4_FULL_SKILL, action.layer());
            assertFalse(action.loop());
            for (var track : action.tracks().entrySet()) {
                String bone = track.getKey();
                assertTrue(id + " " + bone, mesh.has(bone) || extras.has(bone));
                assertTrue(bone, action.sampleBone(bone, 0).isIdentity());
                assertTrue(bone, action.sampleBone(bone, action.durationMs()).isIdentity());
                double previous = -1;
                for (var key : track.getValue()) {
                    assertTrue(bone, key.timeMs() > previous && key.timeMs() <= action.durationMs());
                    previous = key.timeMs();
                }
            }
        }
    }

    @Test public void phantomTucksThenFansThePrimariesBeforeTheTail() throws IOException {
        var q = clip("phantom/climb");
        assertTrue(q.sampleBone("wing_left", 85).rz() < -.54);
        assertTrue(q.sampleBone("wing_right", 200).ry() < -.22);
        assertTrue(q.sampleBone("wingtip_left", 222).ry() > .27);
        assertTrue(q.sampleBone("pinion_left", 286).ry() > .34);
        assertTrue(q.sampleBone("tail_0", 142).rx() < 0);
        assertTrue(q.sampleBone("tail_3", 142).rx() > 0);
    }

    @Test public void beeWrapsBothWingPairsAtTheShieldFrame() throws IOException {
        var w = clip("bee/wingbeat");
        assertTrue(w.sampleBone("wing_left", 166).rz() < -.4);
        assertTrue(w.sampleBone("wing_left", 300).ry() > .58);
        assertTrue(w.sampleBone("wing_rear_left", 316).ry() < -.65);
        assertTrue(w.sampleBone("wing_right", 306).rz() < -.7);
        assertTrue(w.sampleBone("leg_left_0", 114).rx() > .6);
        assertTrue(w.sampleBone("leg_left_0", 300).rx() < -.25);
    }

    @Test public void sweepLoadsTheShoulderThenTheWristAndBrakesAtTheDashEnd() throws IOException {
        var w = clip("ender_dragon/sweep");
        assertTrue(w.sampleBone("wing_left", 55).rz() < -.48);
        assertTrue(w.sampleBone("wing_left", 139).ry() > .25);
        assertTrue(w.sampleBone("wing_wrist_left", 125).ry() < 0);
        assertTrue(w.sampleBone("wing_wrist_left", 184).ry() > .08);
        assertTrue(w.sampleBone("wing_right", 310).ry() > .23);
        assertTrue(w.sampleBone("wing_elbow_right", 389).rz() > .45);
        assertTrue(w.sampleBone("left_front_leg", 122).rx() > .35);
        assertTrue(w.sampleBone("left_front_leg", 336).rx() < -.2);
    }

    @Test public void flightAndPerchHaveSeparateMouthAndWingContacts() throws IOException {
        var breath = AnimationClipLibrary.get("ender_dragon/breath");
        var roar = AnimationClipLibrary.get("ender_dragon/perch_cataclysm");
        var bite = AnimationClipLibrary.get("ender_dragon/landed_jaws");
        var body = read("costume_meshes").getAsJsonObject("ender_dragon_grounded").getAsJsonObject("bones");
        assertEquals(1, breath.notifies().size());
        assertEquals(170, breath.notifies().getFirst().timeMs(), 0);
        assertTrue(breath.sampleBone("jaw", 170).rx() > .7);
        assertTrue(breath.sampleBone("jaw", 355).rx() < .15);
        assertTrue(bite.sampleBone("jaw", 170).rx() > .92);
        assertTrue(bite.sampleBone("jaw", 210).rx() < .04);
        assertEquals(880, roar.durationMs(), 0);
        for (var bone : roar.tracks().keySet()) {
            assertTrue(bone, body.has(bone));
            assertTrue(bone, roar.sampleBone(bone, 0).isIdentity());
            assertTrue(bone, roar.sampleBone(bone, roar.durationMs()).isIdentity());
        }
        assertTrue(roar.sampleBone("jaw", 280).rx() > .9);
        assertTrue(roar.sampleBone("heart_core", 280).sx() > 1.6);
        assertTrue(roar.sampleBone("wing_left", 190).rz() < -.45);
        assertTrue(roar.sampleBone("wing_right", 280).rz() < -.32);
        assertTrue(roar.notifies().stream().anyMatch(n -> n.timeMs() == 280 && n.payload().equals("socket=MouthSocket")));
        assertEquals(380, clip("ender_dragon/landing").notifies().getFirst().timeMs(), 0);
        var player = read("player_actions").getAsJsonObject("skills").getAsJsonObject("ender_dragon");
        assertEquals("roar", player.getAsJsonObject("perch_cataclysm").get("profile").getAsString());
    }

    @Test public void flapReturnsGraduallyAfterCancellationAndLeavesOtherActionsAlone() throws IOException {
        var action = clip("bee/wingbeat");
        var animator = new LayeredAnimator(RigSkeleton.Archetype.WINGED);
        animator.playClip(action, null, 0, action.durationMs(), 1, 0, 0);
        animator.evaluate(0, null);
        assertEquals(0, animator.fullBodyWeight(action.id()), 0);
        animator.evaluate(80, null);
        assertEquals(1, animator.fullBodyWeight(action.id()), 0);
        assertEquals(0, animator.fullBodyWeight("bee/sting"), 0);
        animator.cancelSerial(1, 300);
        animator.evaluate(340, null);
        assertTrue(animator.fullBodyWeight(action.id()) > 0 && animator.fullBodyWeight(action.id()) < 1);
        animator.evaluate(450, null);
        assertEquals(0, animator.fullBodyWeight(action.id()), 0);
    }
}
