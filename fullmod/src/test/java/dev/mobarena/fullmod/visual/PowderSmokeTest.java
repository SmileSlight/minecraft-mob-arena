package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.rig.AnimationClip;
import dev.mobarena.fullmod.client.rig.LayeredAnimator;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class PowderSmokeTest {
    private static final Vec3 EYE = new Vec3(-2, 7, 1);
    private static final Vec3 CENTER = new Vec3(2, 1, 5);

    private static JsonObject resource(String path) throws IOException {
        try (var stream = PowderSmokeTest.class.getResourceAsStream("/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject area() throws IOException {
        return resource("data/mobarena/mobarena/professions/creeper").getAsJsonObject("skills")
                .getAsJsonObject("leap").getAsJsonArray("effects").get(0).getAsJsonObject();
    }

    @Test public void emberSeamsRespectTheMovingRadiusAndVanishDuringTheTail() throws IOException {
        JsonObject area = area();
        double radius = area.get("radius").getAsDouble();
        for (boolean warning : new boolean[]{true, false}) {
            for (double age : new double[]{0, 1.65, 3.9, 23.5}) {
                var field = new GpuSkillFx.Geometry(EYE);
                PowderCastVisuals.smokeScreen(field, CENTER, area, age, .33, warning, false, 1);
                assertFalse(field.quads.isEmpty());
                assertTrue(field.quads.size() < 110);
                double extent = 0;
                for (var quad : field.quads) for (var v : List.of(quad.a(), quad.b(), quad.c(), quad.d())) {
                    Vec3 local = EYE.add(v.x(), v.y(), v.z()).subtract(CENTER);
                    extent = Math.max(extent, local.horizontalDistance());
                }
                assertEquals(radius, extent, .001);
            }
        }
        var tail = new GpuSkillFx.Geometry(EYE);
        PowderCastVisuals.smokeScreen(tail, CENTER, area, 48, 1, false, true, .4);
        assertFalse(tail.quads.isEmpty());
        // Only the smoke material (V 14..15) remains, with no edge or burning dust.
        for (var quad : tail.quads) assertEquals(14, quad.a().v(), .001);
        var busy = new GpuSkillFx.Geometry(EYE);
        busy.limit = 4;
        PowderCastVisuals.smokeScreen(busy, CENTER, area, 4, .25, false, false, 1);
        assertEquals(4, busy.quads.size());
    }

    @Test public void contactNeedsServerConfirmationAndNeverCoversTheFirstPersonLens() {
        for (int flags : new int[]{0, Wire.CUE_TERMINAL}) {
            var puff = new GpuSkillFx.Geometry(EYE);
            Page1HeroVisuals.draw(puff, "creeper", "leap", new JsonObject(), Wire.CUE_IMPACT,
                    false, CENTER, Vec3.ZERO, null, 2, .2, 1, null, flags, 0);
            assertEquals(flags == 0, puff.quads.isEmpty());
        }
        var hidden = new GpuSkillFx.Geometry(CENTER);
        PowderCastVisuals.blindPuff(hidden, CENTER, 3, 1);
        assertTrue(hidden.quads.isEmpty());
        var gone = new GpuSkillFx.Geometry(EYE);
        PowderCastVisuals.blindPuff(gone, CENTER, 9, 1);
        assertTrue(gone.quads.isEmpty());
    }

    @Test public void tankVentsAtTheFirstContactAndTheFuseTrailsBehind() throws IOException {
        var bones = resource("assets/mobarena/costume_extensions/creeper").getAsJsonObject("bones");
        var file = resource("assets/mobarena/animations/creeper/leap");
        var clip = AnimationClip.fromJson("creeper/leap", file);
        assertEquals(LayeredAnimator.L4_FULL_SKILL, clip.layer());
        assertFalse(clip.loop());
        var notifies = file.getAsJsonArray("notifies");
        assertEquals(80, notifies.get(0).getAsJsonObject().get("timeMs").getAsInt());
        assertEquals(430, notifies.get(1).getAsJsonObject().get("timeMs").getAsInt());
        double strike = 169;
        assertTrue(clip.sampleBone("body", 86).ty() > .5);
        assertTrue(clip.sampleBone("body", strike).tz() < -1.9);
        assertTrue(clip.sampleBone("powder_tank", strike).sx() > 1.1);
        assertTrue(clip.sampleBone("fuse", 270).rx() < -.4);
        assertTrue(clip.sampleBone("leg_front_left", strike).rx()
                * clip.sampleBone("leg_front_right", strike).rx() < 0);
        for (var bone : clip.tracks().keySet()) {
            assertTrue(bone, bones.has(bone));
            assertTrue(bone, clip.sampleBone(bone, 0).isIdentity());
            assertTrue(bone, clip.sampleBone(bone, clip.durationMs()).isIdentity());
        }
    }
}
