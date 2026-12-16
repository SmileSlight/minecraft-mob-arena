package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.client.rig.AnimationClip;
import dev.mobarena.fullmod.client.rig.AnimationNotify;
import dev.mobarena.fullmod.client.rig.LayeredAnimator;
import dev.mobarena.fullmod.client.rig.RigSkeleton;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class MobilityPoseTest {
    private static JsonObject resource(String file) throws IOException {
        try (var input = MobilityPoseTest.class.getResourceAsStream("/" + file + ".json")) {
            assertNotNull(file, input);
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static AnimationClip clip(String id) throws IOException {
        AnimationClip clip = AnimationClip.fromJson(id, resource("assets/mobarena/animations/" + id));
        assertEquals(LayeredAnimator.L4_FULL_SKILL, clip.layer());
        assertFalse(clip.loop());
        return clip;
    }

    @Test public void freeHandFlicksThePearlWhileTheCrossbowStaysTucked() throws IOException {
        AnimationClip clip = clip("piglin/bargain_pearl");
        var toss = clip.notifies().stream().filter(n -> n.type().equals(AnimationNotify.SOCKET_VFX))
                .findFirst().orElseThrow();
        assertEquals("LeftHandSocket", toss.param("socket", ""));
        assertTrue(toss.timeMs() < 110);
        assertTrue(clip.sampleBone("upper_arm_l", toss.timeMs()).rx() < -Math.PI / 2);
        assertTrue(clip.sampleBone("forearm_r", toss.timeMs()).rx() < -.6);
        assertTrue(clip.sampleBone("hand_l", toss.timeMs()).rz() > 0);
        assertTrue(clip.sampleBone("chest", 175).ry() > 0);
        assertTrue(clip.sampleBone("chest", 330).ry() < 0);
        assertTrue(clip.sampleBone("pelvis", 270).ty() > 1);
        assertTrue(clip.sampleBone("pelvis", clip.durationMs()).isIdentity());
    }

    @Test public void axeTrailFollowsTheCutAndStopsOnRecoveryOrInterruption() throws IOException {
        var clip = clip("piglin_brute/stride");
        var rig = new LayeredAnimator(RigSkeleton.Archetype.HUMANOID);
        int landing = MotionCurve.DASH_TICKS * 50;
        var rest = LayeredAnimator.LocomotionInput.REST;
        rig.playClip(clip, null, 0, clip.durationMs(), 1, 0, 0);
        assertTrue(rig.evaluate(landing / 2., rest).get("chest").ry() > 0);
        assertFalse(rig.weaponTrail().active);
        assertTrue(rig.evaluate(landing, rest).get("chest").ry() < 0);
        assertTrue(rig.weaponTrail().active);
        rig.evaluate(landing + 80, rest);
        assertFalse(rig.weaponTrail().active);
        rig.playClip(clip, null, 1000, clip.durationMs(), 2, 0, 0);
        rig.evaluate(1000 + landing, rest);
        assertTrue(rig.weaponTrail().active);
        rig.cancelSerial(2, 1000 + landing);
        assertFalse(rig.weaponTrail().active);
    }

    @Test public void leapCarriesTheRiderOnTheSaddleAndFoldsAllEightLegs() throws IOException {
        var clip = clip("spider_jockey/draw");
        var mount = resource("assets/mobarena/costume_extensions/spider_mount").getAsJsonObject("bones");
        var skill = resource("data/mobarena/mobarena/professions/spider_jockey")
                .getAsJsonObject("skills").getAsJsonObject("draw");
        int start = FrameProfile.of(skill).windupMs();
        int landing = start + skill.getAsJsonObject("travel").get("ticks").getAsInt() * 50;
        assertTrue(clip.durationMs() - LayeredAnimator.DEFAULT_L4_FADE_OUT_MS >= landing);
        assertTrue(clip.sampleBone("mount_spinneret", start - 25).rx() > 0);
        assertTrue(clip.sampleBone("mount_spinneret", start + 65).rx() < 0);
        for (var name : clip.tracks().keySet()) {
            if (name.startsWith("mount_")) assertTrue(name, mount.has(name.substring(6)));
        }
        var rig = new LayeredAnimator(RigSkeleton.Archetype.HUMANOID);
        var dust = new ArrayList<Integer>();
        rig.setNotifyListener((animation, event, now) -> {
            if (AnimationNotify.DUST_PUFF.equals(event.type())) dust.add((int)event.timeMs());
        });
        rig.playClip(clip, null, 0, clip.durationMs(),
                clip.durationMs() - LayeredAnimator.DEFAULT_L4_FADE_OUT_MS, 7, 0, 0);
        for (int t = 0; t <= landing; t += 10) {
            rig.cancelForMovement(t);
            var pose = rig.evaluate(t, LayeredAnimator.LocomotionInput.REST);
            assertEquals(pose.get("mount_body"), pose.get("root"));
            assertTrue(rig.isPlayingSerial(7));
        }
        assertEquals(List.of(start, landing), dust);
        for (int i = 0; i < 4; i++) {
            String l = "mount_spider_knee_left_" + i, r = "mount_spider_knee_right_" + i;
            double apex = (start + landing) / 2.;
            assertTrue(clip.sampleBone(l, apex).rz() > .55);
            assertEquals(clip.sampleBone(l, apex).rz(), -clip.sampleBone(r, apex).rz(), .001);
            assertTrue(Math.abs(clip.sampleBone(l, landing).rz()) < .12);
        }
    }
}
