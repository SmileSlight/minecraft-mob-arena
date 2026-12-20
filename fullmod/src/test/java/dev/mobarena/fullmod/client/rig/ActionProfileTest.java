package dev.mobarena.fullmod.client.rig;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.client.PlayerActions;
import dev.mobarena.fullmod.data.FrameProfile;
import org.junit.BeforeClass;
import org.junit.Test;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import static org.junit.Assert.*;

public class ActionProfileTest {
    private static final Map<String, AnimationClip> clips = new HashMap<>(), base = new HashMap<>();

    private static JsonObject read(String path) throws IOException {
        try (var stream = ActionProfileTest.class.getResourceAsStream("/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @BeforeClass public static void load() throws IOException {
        var heroes = read("data/mobarena/mobarena/catalog/default").getAsJsonObject("professions");
        for (String hero : heroes.keySet()) {
            var actions = read("assets/mobarena/action_profiles/" + hero);
            for (var action : actions.entrySet()) {
                var row = action.getValue().getAsJsonObject();
                String source = hero + "/" + (row.has("base") ? row.get("base").getAsString() : action.getKey());
                var clip = AnimationClip.fromJson(source, read("assets/mobarena/animations/" + source));
                for (String joint : row.getAsJsonObject("bones").keySet())
                    assertTrue(source + "/" + joint, clip.mask().affects(joint));
                base.put(hero + "/" + action.getKey(), clip);
                clips.put(source, clip);
            }
            ActionProfile.install(hero, actions, clips);
        }
    }

    @Test public void completeRosterKeepsNativeDetailsAndNotifies() {
        int basics = 0;
        for (var entry : base.entrySet()) {
            String id = entry.getKey();
            var nativeClip = entry.getValue();
            var clip = clips.get(id);
            assertNotNull(id, clip);
            assertNotNull(id, clip.profile());
            assertEquals(id, clip.id());
            if (id.contains("/attack")) basics++;
            assertEquals(id, nativeClip.loop(), clip.loop());
            assertEquals(id, nativeClip.mask(), clip.mask());
            assertTrue(id, clip.tracks().keySet().containsAll(nativeClip.tracks().keySet()));
            assertTrue(id, clip.notifies().size() >= nativeClip.notifies().size());
            assertTrue(id, clip.profile().logicFreeAtMs() <= clip.durationMs());
            assertTrue(id, clip.loop() || clip.notifies().stream()
                    .anyMatch(n -> Math.abs(n.timeMs() - clip.profile().contactMs()) <= 65));
            for (var bone : clip.tracks().entrySet()) {
                double prev = -1;
                for (var frame : bone.getValue()) {
                    assertTrue(id + "/" + bone.getKey(), frame.timeMs() > prev && frame.timeMs() <= clip.durationMs() + .001);
                    prev = frame.timeMs();
                    var trs = frame.transform();
                    assertTrue(id, trs.sx() > 0 && trs.sy() > 0 && trs.sz() > 0);
                }
            }
        }
        assertEquals(302, base.size());
        assertEquals(84, basics);
    }

    @Test public void actionContactsFollowTheEffectiveCastTable() throws IOException {
        var heroes = read("data/mobarena/mobarena/catalog/default").getAsJsonObject("professions");
        for (String hero : heroes.keySet()) {
            var data = read("data/mobarena/mobarena/professions/" + hero);
            for (String action : read("assets/mobarena/action_profiles/" + hero).keySet()) {
                String id = hero + "/" + action;
                var profile = clips.get(id).profile();
                if (profile.eventDriven()) continue;
                var definition = action.startsWith("attack") ? data.getAsJsonObject("weapon")
                        : data.getAsJsonObject("skills").getAsJsonObject(action);
                var timings = FrameProfile.of(definition);
                int contact = timings.windupMs();
                if (id.equals("drowned/riptide")) contact += timings.activeMs();
                if (contact == 0) {
                    // No command windup. The release pose peaks within one visual frame.
                    assertTrue(id, profile.contactMs() <= 20);
                } else assertEquals(id, contact, profile.contactMs(), .001);
            }
        }
    }

    @Test public void alternateBitesAndStingsRetainTheirRig() {
        var left = clips.get("cave_spider/attack_1");
        var right = clips.get("cave_spider/attack_2");
        assertNotEquals(left.sampleBone("body", 100), right.sampleBone("body", 100));
        var bee = clips.get("bee/sting");
        assertEquals(920, bee.durationMs(), 0);
        assertEquals(250, bee.profile().contactMs(), 0);
        assertTrue(bee.tracks().containsKey("barb_guard_left"));
        assertTrue(bee.tracks().containsKey("wing_right"));
        assertEquals(300, clips.get("bee/wingbeat").profile().contactMs(), 0);
        assertEquals(450, clips.get("magma_cube/spring").profile().contactMs(), 0);
    }

    @Test public void channelPulsesMatchActualShots() {
        var ghast = clips.get("ghast/salvo");
        for (int t : new int[]{350, 1100, 1850}) {
            assertTrue(ghast.sampleBone("mouth", t).sy() > 1.4);
            assertTrue(ghast.notifies().stream().anyMatch(n -> n.timeMs() == t));
        }
        assertEquals(500, clips.get("blaze/furnace").profile().contactMs(), 0);
        assertEquals(500, clips.get("guardian/thread").profile().contactMs(), 0);
        assertEquals(170, clips.get("ender_dragon/breath").profile().contactMs(), 0);
        assertFalse(clips.get("ender_dragon/breath").profile().eventDriven());
    }

    @Test public void singleShotAreasDoNotReplayThePreviousChannel() {
        for (String id : List.of("drowned/surge", "elder_guardian/ray")) {
            var action = clips.get(id);
            assertFalse(id, action.loop());
            assertEquals(id, 450, action.profile().contactMs(), 0);
            assertEquals(id, 1, action.notifies().size());
            assertEquals(id, 450, action.notifies().getFirst().timeMs(), 0);
            for (String bone : action.tracks().keySet())
                assertTrue(id + "/" + bone, action.sampleBone(bone, action.durationMs()).isIdentity());
        }
    }

    @Test public void backstepAndPotionMixHaveDistinctBodyMechanics() {
        var step = clips.get("skeleton/draw");
        assertEquals(60, step.profile().contactMs(), 0);
        assertTrue(step.sampleBone("thigh_l", 150).rx() < -.8);
        assertTrue(step.sampleBone("thigh_r", 150).rx() > .3);
        assertTrue(step.sampleBone("shin_l", 150).rx() > 1);
        var mix = clips.get("witch/e");
        assertEquals(40, mix.profile().contactMs(), 0);
        assertTrue(mix.sampleBone("hand_r", 40).rz() > .25);
        assertTrue(mix.sampleBone("hand_r", 96).rz() < -.3);
    }

    @Test public void chargedDashesUseTravelOnlyAndScaleInOppositeDirections() throws IOException {
        for (String hero : List.of("panda", "skeleton_horse_rider")) {
            boolean roll = hero.equals("panda");
            int tap = roll ? 12 : 4, held = roll ? 7 : 18;
            var skill = read("data/mobarena/mobarena/professions/" + hero)
                    .getAsJsonObject("skills").getAsJsonObject(roll ? "roll" : "sentence");
            var frames = FrameProfile.of(skill);
            var released = skill.deepCopy();
            released.addProperty("_castScale", skill.getAsJsonObject("charge").get("maxMultiplier").getAsDouble());
            assertEquals(held, PlayerActions.chargedTravelTicks(skill, released, frames, 0));
            assertEquals(held, PlayerActions.chargedTravelTicks(skill, null, frames, held * 50 + frames.animRecoveryMs()));
            assertEquals(tap, PlayerActions.chargedTravelTicks(skill, null, frames, tap * 50 + frames.animRecoveryMs()));
        }
    }

    @Test public void chargedShotHoldsTheLastDrawWhileStrafingReleasesTheKnee() {
        var charge = AnimationClipLibrary.get("parched/q_charge");
        var shot = clips.get("parched/q");
        assertEquals(1300, charge.durationMs(), 0);
        assertTrue(charge.notifies().isEmpty());
        assertEquals(20, shot.profile().contactMs(), 0);
        for (String bone : List.of("hand_l", "hand_r", "upper_arm_l", "upper_arm_r", "thigh_l", "shin_r"))
            assertEquals(bone, charge.sampleBone(bone, 1300), shot.sampleBone(bone, 20));
        var anim = new LayeredAnimator(RigSkeleton.Archetype.HUMANOID);
        anim.setHero("parched");
        anim.playClip(charge, null, 0, 1300, Double.POSITIVE_INFINITY, 7, 0, 0);
        var still = anim.evaluate(1470, LayeredAnimator.LocomotionInput.REST);
        assertTrue(still.get("pelvis").ty() > 3);
        var wrist = still.get("hand_l");
        var step = new LayeredAnimator.LocomotionInput(1550, .3F, .8F, 0, 0, false, false, false);
        anim.cancelForMovement(1550);
        var moving = anim.evaluate(1550, step);
        assertTrue(anim.isPlayingSerial(7));
        assertTrue(moving.get("pelvis").ty() < 1.5);
        var trackedWrist = moving.get("hand_l");
        assertEquals(wrist.rx(), trackedWrist.rx(), 1e-6);
        assertEquals(wrist.ry(), trackedWrist.ry(), 1e-6);
        assertEquals(wrist.rz(), trackedWrist.rz(), 1e-6);
    }

    @Test public void spellsKeepTheBowInTheLeftHandAndUseTheFreeHand() {
        for (String key : List.of("bogged/w", "bogged/e", "bogged/r", "parched/w", "illusioner/e", "illusioner/r")) {
            var clip = clips.get(key);
            assertEquals(key, "RightHandSocket", clip.notifies().getFirst().param("socket", ""));
            assertFalse(key, clip.sampleBone("hand_r", clip.profile().contactMs()).isIdentity());
        }
        var slide = clips.get("stray/snowshoe");
        assertTrue(slide.sampleBone("shin_r", 163).rx() > 1);
        assertEquals(List.of(80d, 340d), slide.notifies().stream().map(AnimationNotify::timeMs).toList());
    }

    @Test public void fastAttackKeepsContactAndDoesNotReplayParticles() {
        var clip = clips.get("bee/attack");
        var animator = new LayeredAnimator(RigSkeleton.Archetype.WINGED);
        List<Double> releases = new ArrayList<>();
        animator.setNotifyListener((animation,notify,ms) -> releases.add(ms));
        animator.playBasic(clip, null, 1000, 90, 185, 1160, 77, 0, 0);
        assertEquals(clip.profile().contactMs(), animator.activeClipMs(1090), .001);
        animator.evaluate(1080, null);
        assertTrue(releases.isEmpty());
        animator.evaluate(1090, null);
        animator.resyncBasicStrike(77, 1140);
        animator.evaluate(1150, null);
        assertEquals(List.of(1090d), releases);
        animator.cancelForMovement(1155);
        assertTrue(animator.isPlayingSerial(77));
        animator.cancelForMovement(1160);
        assertFalse(animator.isPlayingSerial(77));
    }

    @Test public void movementOnlyCutsTheVisualTail() {
        var clip = clips.get("bee/sting");
        var animator = new LayeredAnimator(RigSkeleton.Archetype.WINGED);
        animator.playClip(clip, null, 0, clip.durationMs(), clip.profile().logicFreeAtMs(), 19, 0, 0);
        animator.cancelForMovement(579);
        assertTrue(animator.isPlayingSerial(19));
        animator.cancelForMovement(580);
        assertFalse(animator.isPlayingSerial(19));
        animator.evaluate(750, null);
        assertNull(animator.activeClip());
    }
}
