package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.client.rig.AnimationClip;
import dev.mobarena.fullmod.client.rig.AnimationClipLibrary;
import dev.mobarena.fullmod.client.rig.AnimationNotify;
import dev.mobarena.fullmod.client.rig.LayeredAnimator;
import dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig;
import dev.mobarena.fullmod.client.rig.RigSkeleton;
import dev.mobarena.fullmod.data.FrameProfile;
import org.joml.Matrix3f;
import org.joml.Vector3f;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

/** Exercise the actual animation parser and layers without a running game or graphics device. */
public final class ExpansionPoseTest {
    private static final List<String> HEROES = List.of("bogged", "breeze", "camel_husk", "creaking",
            "endermite", "evoker", "giant", "hoglin", "husk", "illusioner", "parched", "shulker",
            "vex", "vindicator", "witch", "zoglin", "zombie_horse", "zombie_nautilus", "zombie_villager");

    private static JsonObject read(String path) throws IOException {
        try (var input = ExpansionPoseTest.class.getResourceAsStream("/" + path + ".json")) {
            assertNotNull(path, input);
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static AnimationClip clip(String id) throws IOException {
        var clip = AnimationClipLibrary.get(id);
        assertNotNull(id, clip);
        return clip;
    }

    @Test public void allTracksAddressAnimatedJointsAndGaitCyclesJoinCleanly() throws IOException {
        for (String hero : HEROES) {
            var type = RigSkeleton.archetypeFor(hero);
            assertNotNull(hero, type);
            var mesh = read("assets/mobarena/costume_expansion/" + hero).getAsJsonObject("bones");
            var names = new ArrayList<>(List.of("q", "w", "e", "r", "idle", "ready", "move"));
            String weapon = read("data/mobarena/mobarena/professions/" + hero)
                    .getAsJsonObject("weapon").get("mode").getAsString();
            names.addAll(weapon.equals("melee") ? List.of("attack_1", "attack_2") : List.of("attack"));
            for (String name : names) {
                var clip = clip(hero + "/" + name);
                assertFalse(clip.id(), clip.tracks().isEmpty());
                for (var track : clip.tracks().entrySet()) {
                    String bone = track.getKey();
                    boolean articulated = type == RigSkeleton.Archetype.HUMANOID
                            && RigSkeleton.HUMANOID_BONES.contains(bone);
                    String address = clip.id() + " " + bone;
                    assertTrue(address, mesh.has(bone) || articulated);
                    assertTrue(address, clip.mask().affects(bone));
                    var keys = track.getValue();
                    assertEquals(address, 0, keys.getFirst().timeMs(), 0);
                    assertEquals(address, clip.durationMs(), keys.getLast().timeMs(), 0);
                    if (clip.loop()) assertEquals(address, keys.getFirst().transform(), keys.getLast().transform());
                    double last = -1;
                    for (var key : keys) {
                        assertTrue(address, key.timeMs() > last);
                        last = key.timeMs();
                    }
                }
            }
        }
    }

    @Test public void contactIsOnReleaseOrLandingAndTheTailSettles() throws IOException {
        for (String hero : HEROES) {
            var skills = read("data/mobarena/mobarena/professions/" + hero).getAsJsonObject("skills");
            for (var cycle : List.of("idle", "ready", "move")) {
                assertNotNull(hero + "/" + cycle, AnimationClipLibrary.get(hero + "/" + cycle));
            }
            for (String key : List.of("q", "w", "e", "r")) {
                var skill = skills.getAsJsonObject(key);
                var clip = clip(hero + "/" + key);
                var contact = clip.notifies().stream()
                        .filter(n -> n.type().equals(AnimationNotify.SOCKET_VFX)
                                || n.type().equals(AnimationNotify.DUST_PUFF))
                        .findFirst().orElseThrow();
                var travel = skill.getAsJsonObject("travel");
                var frame = FrameProfile.of(skill);
                // The draw lives in a separate held clip. Its release peaks within one frame.
                int windup = skill.has("charge") ? 20 : frame.windupMs();
                if (travel != null && "landing".equals(travel.get("impact").getAsString())) {
                    int flight = travel.get("ticks").getAsInt() * 50;
                    // An area warning runs during the leap, not before it.
                    windup = frame.windupSource().equals("area") ? Math.max(windup, flight) : windup + flight;
                }
                assertEquals(clip.id(), windup, contact.timeMs(), 0);
                assertTrue(clip.id(), clip.durationMs() >= contact.timeMs() + 200);
                var anim = new LayeredAnimator(RigSkeleton.archetypeFor(hero));
                anim.setHero(hero);
                var emitted = new ArrayList<AnimationNotify>();
                anim.setNotifyListener((c, n, time) -> emitted.add(n));
                anim.playClip(clip, 0, clip.durationMs(), 9, 0, 0);
                for (double ms = 0; ms <= clip.durationMs() + 16; ms += 10) {
                    var in = new LayeredAnimator.LocomotionInput(ms, (float)ms / 70, ms > 250 ? 1 : 0,
                            0, .1F, false, false, false);
                    var pose = anim.evaluate(ms, in);
                    for (var t : pose.values()) {
                        assertTrue(clip.id(), Float.isFinite(t.rx()+t.ry()+t.rz()+t.tx()+t.ty()+t.tz()));
                    }
                }
                assertEquals(clip.id(), clip.notifies(), emitted);
                assertFalse(clip.id(), anim.weaponTrail().active);
                assertFalse(clip.id(), anim.hasActiveSkillClip());
            }
        }
    }

    private static Matrix3f rotation(AnimationClip c, String joint, double time) {
        var t = c.sampleBone(joint, time);
        return new Matrix3f().rotationZYX(t.rz(), t.ry(), t.rx());
    }

    /** Follow the actual model pivots to the ends of the articulated arms. */
    private static Vector3f wrist(AnimationClip c, String side, double time, Matrix3f axes) {
        float sign = side.equals("l") ? 1 : -1;
        axes.set(rotation(c, "upper_arm_" + side, time));
        var pivot = new Vector3f(sign*MultiJointHumanoidRig.SHOULDER_X, MultiJointHumanoidRig.SHOULDER_Y, 0);
        pivot.add(axes.transform(new Vector3f(0, MultiJointHumanoidRig.ELBOW_Y, 0)));
        axes.mul(rotation(c, "forearm_" + side, time));
        pivot.add(axes.transform(new Vector3f(0, MultiJointHumanoidRig.WRIST_Y, 0)));
        axes.mul(rotation(c, "hand_" + side, time));
        return pivot;
    }

    @Test public void arrowsTrackTheStringAndReleaseForwardEvenWhenTheBowIsCanted() throws IOException {
        float quarterTurn = (float)(Math.PI * .5);
        float[] draw = {-3.95F, -5.66F, -7.67F, -7.67F};
        for (String archer : List.of("bogged", "parched", "illusioner")) {
            assertTrue(MultiJointHumanoidRig.leftHandBow(archer));
            for (String slot : List.of("attack", "q", "w", "e", "r")) {
                var c = clip(archer + "/" + slot);
                boolean shot = slot.equals("attack") || slot.equals("q")
                        || archer.equals("parched") && slot.equals("r");
                var notify = c.notifies().getFirst();
                assertEquals(c.id(), shot, "LeftHandSocket".equals(notify.param("socket", "")));
                if (!shot) continue;
                assertEquals(c.id(), notify.timeMs(), c.tracks().get("hand_l").get(4).timeMs(), 0);
                for (int i=0; i<draw.length; i++) {
                    var time = c.tracks().get("hand_l").get(1+i).timeMs();
                    var bow = new Matrix3f();
                    var left = wrist(c, "l", time, bow);
                    var right = wrist(c, "r", time, new Matrix3f());
                    // Hand-to-item basis, item origin, then the model's display transform.
                    bow.rotateX(-quarterTurn).rotateY(2*quarterTurn);
                    var grip = left.add(bow.transform(new Vector3f(-1, 2, 0)));
                    bow.rotateY(quarterTurn);
                    var nock = grip.add(bow.transform(new Vector3f(.88F * draw[i], 0, 0)));
                    assertTrue(c.id() + " hand at " + time, nock.distance(right) < .6F);
                    if (i < 2) continue;
                    var torso = rotation(c, "spine", time).mul(rotation(c, "chest", time));
                    var arrow = torso.mul(bow).transform(new Vector3f(1,0,0));
                    assertTrue(c.id() + " " + arrow, Math.abs(arrow.x) < .025F && arrow.z < -.8F);
                }
            }
        }
    }

    @Test public void shellAndCarapaceArticulateInLocalSpace() throws IOException {
        assertTrue(clip("shulker/e").sampleBone("lid", 100).ty() > 3);
        assertTrue(clip("shulker/w").sampleBone("lid", 450).ty() < -3);
        assertTrue(clip("endermite/q").sampleBone("segment_0", 150).rx() > -.12);
    }
}
