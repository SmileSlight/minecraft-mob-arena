package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.rig.AnimationClip;
import dev.mobarena.fullmod.client.rig.BoneMask;
import dev.mobarena.fullmod.client.rig.LayeredAnimator;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class ZombieRushVisualTest {
    private static final Vec3 FWD = new Vec3(0, 0, 1);
    private static final Vec3 EYE = new Vec3(0, 12, 0);

    @Test public void braceFoldsTheElbowsThenReachesForwardWithoutLockingLegs() throws IOException {
        try (var input = ZombieRushVisualTest.class.getResourceAsStream("/assets/mobarena/animations/zombie/ironhide.json")) {
            assertNotNull(input);
            var json = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            var clip = AnimationClip.fromJson("zombie/ironhide", json);
            assertEquals(LayeredAnimator.L3_UPPER_SKILL, clip.layer());
            assertSame(BoneMask.UPPER_BODY, clip.mask());
            assertEquals(660, clip.durationMs(), 0);
            assertTrue(clip.sampleBone("forearm_r", 150).rx() < -1);
            assertTrue(clip.sampleBone("forearm_r", 222).rx() > -.5);
            assertTrue(clip.sampleBone("chest", 150).ry() > 0);
            assertTrue(clip.sampleBone("chest", 222).ry() < 0);
            for (var bone : clip.tracks().keySet()) {
                assertTrue(clip.sampleBone(bone, 0).isIdentity());
                assertTrue(clip.sampleBone(bone, clip.durationMs()).isIdentity());
            }
        }
    }

    @Test public void footWakeFollowsActualMotionAndStopsAtRest() {
        var g = new GpuSkillFx.Geometry(EYE);
        ZombieRushVisuals.wake(g, Vec3.ZERO, Vec3.ZERO, 3, 1);
        assertTrue(g.quads.isEmpty());
        ZombieRushVisuals.wake(g, Vec3.ZERO, FWD.scale(.2), 3, 1);
        assertFalse(g.quads.isEmpty());
        for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d()))
            assertTrue(v.z() < 0);
        var hand = new GpuSkillFx.Geometry(EYE);
        ZombieRushVisuals.talons(hand, Vec3.ZERO, FWD, 7, 1);
        assertFalse(hand.quads.isEmpty());
        assertTrue(hand.quads.size() < 32);
    }

    @Test public void confirmedClawClearsAfterNineTicksAndRespectsTheFrameBudget() {
        for (int age : new int[]{0, 3, 7, 9}) {
            var g = new GpuSkillFx.Geometry(EYE);
            Page4HeroVisuals.draw(g, "zombie", "ironhide", new JsonObject(), Wire.CUE_IMPACT,
                    false, Vec3.ZERO, FWD, null, age, age / 9., 1, null, Wire.CUE_TERMINAL, -1, 2, 0);
            assertEquals(age >= 9, g.quads.isEmpty());
        }
        var g = new GpuSkillFx.Geometry(EYE);
        g.limit = 3;
        ZombieRushVisuals.contact(g, Vec3.ZERO, FWD, 3, 1);
        assertEquals(3, g.quads.size());
    }
}
