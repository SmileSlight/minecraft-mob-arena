package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.rig.AnimationClip;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class SilverfishVisualTest {
    private static final Vec3 AT = new Vec3(-8, 66, 12), EYE = AT.add(-5, 13, 2);
    private static final Vec3 FWD = new Vec3(.6, 0, .8), SIDE = HeroVfxPrimitives.rightOf(FWD);

    private static JsonObject read(String path) throws IOException {
        try (var file = SilverfishVisualTest.class.getResourceAsStream("/assets/mobarena/" + path + ".json")) {
            assertNotNull(path, file);
            return JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static double radius(GpuSkillFx.Geometry g) {
        double max = 0;
        for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
            Vec3 delta = EYE.add(v.x(), v.y(), v.z()).subtract(AT);
            assertTrue(Double.isFinite(delta.lengthSqr()));
            max = Math.max(max, delta.horizontalDistance());
        }
        return max;
    }

    @Test public void cloakFoldsOnEntryAndHasNoResidualGeometryWhenBroken() {
        assertEquals(0, SilverfishVisuals.cloakWeight(50, 50), .001);
        assertEquals(1, SilverfishVisuals.cloakWeight(46, 50), .001);
        assertEquals(.5, SilverfishVisuals.cloakWeight(2, 50), .001);
        var hidden = new GpuSkillFx.Geometry(EYE);
        SilverfishVisuals.mantle(hidden, AT, FWD, 180, SilverfishVisuals.cloakWeight(0, 50));
        assertTrue(hidden.quads.isEmpty());
        var active = new GpuSkillFx.Geometry(EYE);
        SilverfishVisuals.mantle(active, AT, FWD, 170, 1);
        assertTrue(active.quads.size() >= 24 && active.quads.size() <= 88);
        assertTrue(radius(active) < 1.65);
    }

    @Test public void ambushRespectsChargeRadiusAndSurvivesTheSingleTickField() {
        for (double r : new double[]{2.8, 3.78}) {
            var g = new GpuSkillFx.Geometry(EYE);
            SilverfishVisuals.ambush(g, AT, FWD, SIDE, r, 4, 1);
            assertTrue(radius(g) >= .97 * r && radius(g) <= r);
            var area = new JsonObject();
            area.addProperty("radius", r);
            var plain = draw(area, Wire.CUE_FIELD_START, 0);
            var spent = draw(area, Wire.CUE_FIELD_START, Wire.CUE_CONSUMED);
            assertTrue(spent.quads.size() > plain.quads.size());
            area.addProperty("_consumedBuff", "camouflage");
            assertEquals(spent.quads, draw(area, Wire.CUE_FIELD_START, 0).quads);
        }
    }

    private static GpuSkillFx.Geometry draw(JsonObject area, int phase, int flags) {
        var g = new GpuSkillFx.Geometry(EYE);
        Page3HeroVisuals.draw(g, "silverfish", "gnaw", area, phase, false, AT, FWD, null,
                2, .3, 1, null, flags, 0);
        return g;
    }

    @Test public void extraJawsRequireConfirmedBonusDamageAndStayAtTheVictim() {
        var area = new JsonObject();
        var ordinary = draw(area, Wire.CUE_IMPACT, 0);
        assertEquals(ordinary.quads, draw(area, Wire.CUE_IMPACT, Wire.CUE_CONSUMED).quads);
        var hit = draw(area, Wire.CUE_IMPACT, Wire.CUE_EMPOWERED);
        assertTrue(hit.quads.size() > ordinary.quads.size());
        assertTrue(radius(hit) <= 1.05);
        var clipped = new GpuSkillFx.Geometry(EYE);
        clipped.limit = 3;
        SilverfishVisuals.rupture(clipped, AT, FWD, SIDE, 11, 1);
        assertTrue(clipped.quads.isEmpty());
        SilverfishVisuals.rupture(clipped, AT, FWD, SIDE, 1, 1);
        assertEquals(3, clipped.quads.size());
    }

    @Test public void jawTipsOpenOutwardsAndTheImpulseReachesTheTailAfterContact() throws IOException {
        var bones = read("costume_extensions/silverfish").getAsJsonObject("bones");
        var charge = AnimationClip.fromJson("silverfish/gnaw_charge", read("animations/silverfish/gnaw_charge"));
        var bite = AnimationClip.fromJson("silverfish/gnaw", read("animations/silverfish/gnaw"));
        for (var clip : List.of(charge, bite)) {
            for (String bone : clip.tracks().keySet()) {
                assertTrue(bone, bones.has(bone));
                assertTrue(bone, clip.sampleBone(bone, 0).isIdentity());
                if (clip == bite) assertTrue(bone, clip.sampleBone(bone, clip.durationMs()).isIdentity());
            }
            for (int t = 0; t <= clip.durationMs(); t += 5) {
                double yaw = clip.sampleBone("jaw_left", t).ry();
                assertEquals(-yaw, clip.sampleBone("jaw_right", t).ry(), .001);
                // Positive X hinge and a tooth extending toward -Z. Leave both halves of the jaw apart.
                assertTrue(3.12 - 1.57 * Math.cos(yaw) - 7.5 * Math.sin(yaw) > 0);
            }
        }
        assertTrue(charge.sampleBone("jaw_left", charge.durationMs()).ry() < -.54);
        assertTrue(bite.sampleBone("jaw_left", 44).ry() < -.54);
        assertTrue(bite.sampleBone("jaw_left", 116).ry() > .16);
        assertTrue(bite.sampleBone("body", 116).tz() < -2.8);
        assertTrue(bite.sampleBone("crest_0", 111).rx() > 0);
        assertTrue(bite.sampleBone("crest_6", 111).rx() < 0);
        assertTrue(bite.sampleBone("crest_6", 237).rx() > 0);
    }
}
