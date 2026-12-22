package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MotionLibraryTest {
    @Test public void everyPlayableFormHasItsOwnCompleteTracksAndLiveSkillIds() throws IOException {
        JsonObject heroes;
        try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(in);
            heroes = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions");
        }
        var forms = new HashSet<>(heroes.keySet());
        assertEquals(52, forms.size());
        forms.add("ender_dragon_grounded");
        int clips = 0, frames = 0;
        for (String style : forms) {
            var rig = MotionLibrary.get(style);
            assertNotNull(style, rig);
            var seen = new HashSet<String>();
            for (var bone : rig.bones()) {
                if (seen.isEmpty()) {
                    assertEquals("root", bone.name());
                    assertNull(bone.parent());
                    assertArrayEquals(new float[]{0, 24, 0}, bone.offset(), .0001f);
                } else {
                    assertTrue(style + "/" + bone.name(), seen.contains(bone.parent()));
                }
                assertTrue(seen.add(bone.name()));
                assertEquals(3, bone.offset().length);
                assertEquals(3, bone.rotation().length);
            }
            var skills = heroes.getAsJsonObject(style.replaceFirst("_grounded$", "")).getAsJsonObject("skills");
            for (String id : List.of("idle", "move", "attack", "q", "w", "e", "r")) {
                var clip = rig.clips().get(id);
                assertNotNull(style + "/" + id, clip);
                if (id.equals("idle") || id.equals("move")) assertTrue(clip.loop());
                else assertTrue(clip.contact() >= 0);
                int slot = "qwer".indexOf(id);
                if (slot < 0) continue;
                var skill = skills.getAsJsonObject(clip.skillId());
                assertNotNull(style + "/" + id + " maps to " + clip.skillId(), skill);
                assertEquals(style + "/" + id, slot + 1, skill.get("slot").getAsInt());
            }
            for (var entry : rig.clips().entrySet()) {
                var clip = entry.getValue();
                assertEquals(entry.getKey(), clip.id());
                assertEquals(40, clip.fps());
                assertTrue(clip.frames() > 1);
                assertTrue(clip.contact() >= -1 && clip.contact() < clip.frames());
                checkSamples(style + "/" + clip.id(), clip, rig.bones().size());
                clips++;
                frames += clip.frames();
            }
        }
        assertEquals(1269, clips);
        assertEquals(82409, frames);
        assertNull(MotionLibrary.get("unknown_costume"));
    }

    private static void checkSamples(String label, MotionLibrary.Clip clip, int bones) {
        float[] start = new float[10], sample = new float[10];
        float at = clip.contact() < 0 ? .337f : (float) clip.contact() / (clip.frames() - 1);
        for (int bone = 0; bone < bones; bone++) {
            clip.sample(bone, at, sample);
            for (float v : sample) assertTrue(label, Float.isFinite(v));
            assertTrue(label, sample[7] > 0 && sample[8] > 0 && sample[9] > 0);
            assertEquals(label, 1f, dot(sample, sample), .0001f);
            if (!clip.loop()) continue;
            clip.sample(bone, 0, start);
            clip.sample(bone, 1, sample);
            for (int i = 0; i < 3; i++) {
                assertEquals(label, start[i], sample[i], .001f);
                assertEquals(label, start[i + 7], sample[i + 7], .001f);
            }
            // Opposite quaternion signs represent the same orientation.
            assertEquals(label, 1f, Math.abs(dot(start, sample)), .0001f);
        }
    }

    private static float dot(float[] a, float[] b) {
        return a[3]*b[3] + a[4]*b[4] + a[5]*b[5] + a[6]*b[6];
    }

    private static float[] contact(String style, String id, String bone) {
        var rig = MotionLibrary.get(style);
        var clip = rig.clips().get(id);
        var names = rig.bones().stream().map(MotionLibrary.Bone::name).toList();
        assertTrue(bone, names.contains(bone));
        float[] sample = new float[10];
        clip.sample(names.indexOf(bone), (float) clip.contact() / (clip.frames() - 1), sample);
        return sample;
    }

    @Test public void contactSamplesRetainDistinctWeaponsAndBothDragonForms() {
        assertEquals(-.0958f, contact("skeleton", "attack", "bow_upper")[3], .002f);
        assertEquals(.0958f, contact("skeleton", "attack", "bow_lower")[3], .002f);
        assertEquals(.001f, contact("pillager", "attack", "bolt_heavy")[7], .0005f);
        assertEquals(1f, contact("pillager", "last", "bolt_heavy")[7], .001f);
        assertEquals(1f, contact("pillager", "fire", "sleeve")[7], .001f);
        assertEquals("breath", MotionLibrary.get("ender_dragon").clips().get("q").skillId());
        assertEquals("landed_jaws", MotionLibrary.get("ender_dragon_grounded").clips().get("q").skillId());
        assertEquals(-6.995f, contact("ender_dragon_grounded", "e", "root")[1], .025f);
        // A 360° turn has equivalent endpoints but must still reach 180°.
        assertEquals(1f, Math.abs(contact("slime", "recall", "body")[4]), .001f);
    }
}
