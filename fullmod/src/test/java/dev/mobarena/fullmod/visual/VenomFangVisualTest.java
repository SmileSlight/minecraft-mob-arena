package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.rig.AnimationClip;
import dev.mobarena.fullmod.client.rig.LayeredAnimator;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.*;

public class VenomFangVisualTest {
    private static JsonObject resource(String id) throws IOException {
        try (var in = VenomFangVisualTest.class.getResourceAsStream("/assets/mobarena/" + id + ".json")) {
            assertNotNull(id, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void strideOpensBothJawsAndTimesTheBeadsToTheFangs() throws IOException {
        var clip = AnimationClip.fromJson("cave_spider/burrow", resource("animations/cave_spider/burrow"));
        var mesh = resource("costume_extensions/cave_spider").getAsJsonObject("bones");
        assertEquals(LayeredAnimator.L3_UPPER_SKILL, clip.layer());
        assertFalse(clip.loop());
        for (var joint : clip.tracks().keySet()) {
            assertTrue(joint, mesh.has(joint));
            assertTrue(joint, clip.sampleBone(joint, clip.durationMs()).isIdentity());
        }
        assertTrue(clip.sampleBone("jaw_left", 135).ry() > .35);
        assertTrue(clip.sampleBone("jaw_right", 135).ry() < -.35);
        assertTrue(clip.sampleBone("body", 74).ty() > 0);
        assertTrue(clip.sampleBone("body", 147).ty() < 0);
        assertEquals(List.of(RigSocketRegistry.LEFT_FANG, RigSocketRegistry.RIGHT_FANG),
                clip.notifies().stream().map(n -> n.param("socket", "")).toList());
    }

    private static int quads(int flags, double t, int limit) {
        var g = new GpuSkillFx.Geometry(new Vec3(3, 9, 2));
        g.limit = limit;
        Page1HeroVisuals.draw(g, "cave_spider", "burrow", new JsonObject(), Wire.CUE_IMPACT,
                false, Vec3.ZERO, new Vec3(0, 0, 1), null, t * 11, t, 1, null, flags, 0);
        return g.quads.size();
    }

    @Test public void ankleSilkOnlyAppearsOnConfirmedRootAndRespectsBudgetAndFade() {
        int hit = Wire.CUE_TERMINAL;
        int snare = hit | Wire.CUE_EMPOWERED;
        assertEquals(0, quads(0, .2, 300));
        assertTrue(quads(hit, .2, 300) > 0);
        assertTrue(quads(snare, .2, 300) > quads(hit, .2, 300));
        assertEquals(4, quads(snare, .25, 4));
        assertEquals(0, quads(snare, 1, 300));
        var cast = new GpuSkillFx.Geometry(new Vec3(3, 9, 2));
        VenomFangVisuals.drawSilk(cast, Vec3.ZERO, new Vec3(0, 0, 1), new Vec3(1, 0, 0), 2, .35, 1);
        assertFalse(cast.quads.isEmpty());
    }
}
