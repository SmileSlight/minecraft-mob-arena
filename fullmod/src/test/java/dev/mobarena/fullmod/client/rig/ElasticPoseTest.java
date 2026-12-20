package dev.mobarena.fullmod.client.rig;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public final class ElasticPoseTest {
    private static JsonObject read(String path) throws IOException {
        try (var in = ElasticPoseTest.class.getResourceAsStream("/assets/mobarena/" + path + ".json")) {
            assertNotNull(path, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
    private static AnimationClip clip(String id) throws IOException {
        return AnimationClip.fromJson(id, read("animations/" + id));
    }

    @Test public void everyPoseUsesTheLiveRigAndReturnsToRest() throws IOException {
        for (var id : List.of("creeper/spark", "charged_creeper/spark", "slime/bank_shot",
                "magma_cube/splash", "panda/sneeze", "killer_rabbit/sneeze")) {
            var a = clip(id);
            assertFalse(a.loop());
            var bones = read("costume_extensions/" + id.split("/")[0]).getAsJsonObject("bones");
            for (var bone : a.tracks().keySet()) {
                assertTrue(id + "/" + bone, bones.has(bone));
                assertTrue(id + "/" + bone, a.sampleBone(bone, 0).isIdentity());
                assertTrue(id + "/" + bone, a.sampleBone(bone, a.durationMs()).isIdentity());
                for (double t = 0; t <= a.durationMs(); t += 5) {
                    var sample = a.sampleBone(bone, t);
                    assertTrue(sample.sx() > 0 && sample.sy() > 0 && sample.sz() > 0);
                    assertTrue(Float.isFinite(sample.rx() + sample.ry() + sample.rz()));
                }
            }
        }
    }

    @Test public void powderFlashesAtTheWarningBoundaryAndElectricArcsOpenAtOnce() throws IOException {
        var dust = clip("creeper/spark");
        assertTrue(dust.sampleBone("powder_tank", 122).sx() > 1.1f);
        assertTrue(dust.sampleBone("fuse_flame", 150).sy() > 1.5f);
        assertTrue(dust.sampleBone("powder_tank", 156).sx() < 1);
        var arc = clip("charged_creeper/spark");
        assertTrue(arc.sampleBone("capacitor_crystal", 22).sy() > 1.25f);
        assertTrue(arc.sampleBone("storm_arc_middle", 41).ry()
                * arc.sampleBone("storm_arc_upper", 28).ry() < -1);
    }

    @Test public void rocketLeapAndDelayedDetonationKeepTheirSeparateLandings() {
        var leap = AnimationClipLibrary.get("creeper/leap");
        assertEquals(List.of(80d, 430d), leap.notifies().stream().map(AnimationNotify::timeMs).toList());
        var detonate = AnimationClipLibrary.get("creeper/overload");
        assertEquals(List.of(120d, 770d, 1070d), detonate.notifies().stream().map(AnimationNotify::timeMs).toList());
        assertTrue(detonate.sampleBone("fuse_flame", 770).sy() > 1.75);
        assertTrue(detonate.sampleBone("body", 931).rx() < -.8);
        assertTrue(detonate.profile().logicFreeAtMs() >= 1070);
        var bolt = AnimationClipLibrary.get("charged_creeper/spark");
        assertEquals(180, bolt.notifies().getFirst().timeMs(), 0);
        assertTrue(bolt.sampleBone("capacitor_crystal", 180).sy() > 1.5);
        var thunder = AnimationClipLibrary.get("charged_creeper/overload");
        assertTrue(thunder.sampleBone("capacitor_crystal", 150).sy() > 1.6);
        assertTrue(thunder.sampleBone("storm_arc_middle", 150).ry()
                * thunder.sampleBone("storm_arc_upper", 150).ry() < -2);
    }

    @Test public void jellyPreservesVolumeAndMagmaReversesTheSecondTwist() throws IOException {
        var jelly = clip("slime/bank_shot");
        for (int t = 0; t < jelly.durationMs(); ++t) {
            var body = jelly.sampleBone("body", t);
            assertEquals(1, body.sx() * body.sy() * body.sz(), .025);
        }
        assertTrue(jelly.sampleBone("body", 54).sy() < .9);
        assertTrue(jelly.sampleBone("body", 139).sy() > 1.09);
        var lava = clip("magma_cube/splash");
        assertTrue(lava.sampleBone("layer_4", 50).ry() * lava.sampleBone("layer_4", 750).ry() < 0);
        assertTrue(lava.sampleBone("seam_2", 750).sy() > lava.sampleBone("seam_2", 50).sy());
    }

    @Test public void pandaPunchesAtContactAndRabbitKicksAtTakeoff() throws IOException {
        var panda = AnimationClipLibrary.get("panda/sneeze");
        assertNotNull(panda);
        assertEquals(320, panda.profile().contactMs(), 0);
        assertTrue(panda.sampleBone("front_right_leg", 320).rx() < -1.2);
        assertTrue(panda.sampleBone("front_left_elbow", 320).rx() < -1);
        assertTrue(panda.sampleBone("front_left_leg", 320).rz() * panda.sampleBone("front_right_leg", 320).rz() < 0);
        assertTrue(panda.sampleBone("taiji_medallion", 320).sx() > 1.1);
        assertTrue(panda.notifies().stream().anyMatch(n -> n.timeMs() == 320 && n.payload().equals("socket=RightHandSocket")));
        var jump = clip("killer_rabbit/sneeze");
        assertTrue(jump.sampleBone("hind_leg_left", 35).rx() > 1);
        assertTrue(jump.sampleBone("hind_leg_left", 290).rx() < 0);
        assertTrue(jump.sampleBone("front_paw_left", 388).rx() < -.42);
        assertTrue(jump.sampleBone("body", 450).sy() < .9);
    }
}
