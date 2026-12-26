package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.anim.clip.AnimationClip;
import org.joml.Quaternionf;
import org.junit.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

/** Verifies MotionAnimBridge unification across all 53 playable MobArena hero forms. */
public final class MotionAnimBridgeTest {

    @Test
    public void all53FormsHaveDataDrivenMasksSnapshotCrossFadeAndIrConversion() throws Exception {
        JsonObject heroes;
        try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(in);
            heroes = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions");
        }
        List<String> styles = new ArrayList<>(heroes.keySet());
        styles.add("ender_dragon_grounded");
        assertEquals(53, styles.size());

        int convertedCount = 0;
        for (String style : styles) {
            MotionLibrary.Rig rig = MotionLibrary.get(style);
            assertNotNull("Rig missing: " + style, rig);
            float[] mask = MotionAnimBridge.actionMaskWeights(style, rig);
            assertEquals(rig.bones().size(), mask.length);
            for (float w : mask) {
                assertTrue(w >= 0.0F && w <= 1.0F);
            }
            MotionLibrary.Clip attack = rig.clips().get("attack");
            assertNotNull(style + " missing attack clip", attack);
            AnimationClip converted = MotionAnimBridge.toAnimationClip(style, rig, attack);
            assertNotNull(converted);
            assertTrue(converted.length() > 0.0F);
            assertFalse(style + " converted attack must have bone channels", converted.boneChannels().isEmpty());
            if (attack.contact() > 0) {
                assertTrue(style + " must synthesize vfx:contact event",
                        converted.events().stream().anyMatch(e -> "vfx:contact".equals(e.eventId())));
            }
            convertedCount++;
        }
        assertEquals(53, convertedCount);

        // Verify humanoid & arachnid data-driven subtree masking
        MotionLibrary.Rig skel = MotionLibrary.get("skeleton");
        float[] skelMask = MotionAnimBridge.actionMaskWeights("skeleton", skel);
        int leftLegIdx = findBone(skel, "left_leg");
        int rightArmIdx = findBone(skel, "right_arm");
        assertEquals("Humanoid left_leg belongs to locomotion layer (0.0)", 0.0F, skelMask[leftLegIdx], 1e-4F);
        assertEquals("Humanoid right_arm belongs to upper action layer (1.0)", 1.0F, skelMask[rightArmIdx], 1e-4F);

        MotionLibrary.Rig spider = MotionLibrary.get("spider");
        float[] spiderMask = MotionAnimBridge.actionMaskWeights("spider", spider);
        int spiderLegIdx = findBone(spider, "leg_left_0");
        int spiderHeadIdx = findBone(spider, "head");
        if (spiderLegIdx >= 0 && spiderHeadIdx >= 0) {
            assertEquals("Arachnid walking leg belongs to locomotion layer", 0.0F, spiderMask[spiderLegIdx], 1e-4F);
            assertEquals("Arachnid head/fangs belong to action layer", 1.0F, spiderMask[spiderHeadIdx], 1e-4F);
        }

        // Verify pose-snapshot cross-fade smooths sudden clip transitions without snapping
        MotionAnimBridge.clear();
        int n = skel.bones().size();
        float[] poseA = new float[n * 10];
        float[] poseB = new float[n * 10];
        for (int i = 0; i < n; i++) {
            poseA[i * 10 + 6] = 1.0F; poseA[i * 10 + 7] = 1.0F; poseA[i * 10 + 8] = 1.0F; poseA[i * 10 + 9] = 1.0F;
            poseB[i * 10 + 6] = 1.0F; poseB[i * 10 + 7] = 1.0F; poseB[i * 10 + 8] = 1.0F; poseB[i * 10 + 9] = 1.0F;
        }
        poseA[rightArmIdx * 10] = 0.0F;
        poseB[rightArmIdx * 10] = 10.0F;
        Quaternionf qa = new Quaternionf();
        Quaternionf qb = new Quaternionf();
        MotionAnimBridge.applySnapshotCrossFadeAndEvents(77, "skeleton", skel, "idle", null, 1000.0, poseA, qa, qb);
        // Switch suddenly to sprint at t=1050ms -> should start near 0.0 (cross-fading smoothly) instead of jumping to 10.0!
        MotionAnimBridge.applySnapshotCrossFadeAndEvents(77, "skeleton", skel, "sprint", null, 1050.0, poseB, qa, qb);
        assertTrue("First frame of transition should start blended from frozen snapshot, got " + poseB[rightArmIdx * 10],
                poseB[rightArmIdx * 10] < 1.0F);
        // Advance halfway through 140ms fade -> should be midway near 5.0!
        float[] poseMid = new float[n * 10];
        for (int i = 0; i < n; i++) {
            poseMid[i * 10 + 6] = 1.0F; poseMid[i * 10 + 7] = 1.0F; poseMid[i * 10 + 8] = 1.0F; poseMid[i * 10 + 9] = 1.0F;
        }
        poseMid[rightArmIdx * 10] = 10.0F;
        MotionAnimBridge.applySnapshotCrossFadeAndEvents(77, "skeleton", skel, "sprint", null, 1120.0, poseMid, qa, qb);
        assertTrue("Mid-fade pose should smoothly interpolate, got " + poseMid[rightArmIdx * 10],
                poseMid[rightArmIdx * 10] > 3.0F && poseMid[rightArmIdx * 10] < 7.0F);
        MotionAnimBridge.clear();
    }

    private static int findBone(MotionLibrary.Rig rig, String name) {
        for (int i = 0; i < rig.bones().size(); i++) {
            if (rig.bones().get(i).name().equals(name)) return i;
        }
        return -1;
    }
}
