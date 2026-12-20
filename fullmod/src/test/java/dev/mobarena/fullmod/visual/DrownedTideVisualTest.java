package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ShieldFit;
import dev.mobarena.fullmod.client.rig.AnimationClip;
import dev.mobarena.fullmod.client.rig.AnimationClipLibrary;
import dev.mobarena.fullmod.client.rig.AnimationNotify;
import dev.mobarena.fullmod.client.rig.LayeredAnimator;
import dev.mobarena.fullmod.client.rig.RigSkeleton;
import dev.mobarena.fullmod.data.FrameProfile;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class DrownedTideVisualTest {
    private static final Vec3 BASE = new Vec3(11, 70, 5);
    private static final Vec3 EYE = BASE.add(8, 10, 0);
    private static final Vec3 FWD = new Vec3(.6, 0, .8);
    private static final Vec3 SIDE = HeroVfxPrimitives.rightOf(FWD);

    private static JsonObject resource(String file) throws IOException {
        try (var stream = DrownedTideVisualTest.class.getResourceAsStream("/" + file + ".json")) {
            assertNotNull(file, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static AnimationClip clip(String id) {
        var resolved = AnimationClipLibrary.get("drowned/" + id);
        assertNotNull(id, resolved);
        return resolved;
    }

    private static Vec3 relative(GpuSkillFx.Vertex v) {
        return EYE.add(v.x(), v.y(), v.z()).subtract(BASE);
    }

    @Test public void combatTideAddsRisingPearlsToThePoolFins() {
        var pool = new GpuSkillFx.Geometry(EYE);
        var hit = new GpuSkillFx.Geometry(EYE);
        var held = new GpuSkillFx.Geometry(EYE);
        DrownedTideVisuals.fins(pool, BASE, FWD, 1, 0);
        DrownedTideVisuals.fins(hit, BASE, FWD, 1, 59);
        DrownedTideVisuals.fins(held, BASE, FWD, 12, 48);
        assertFalse(pool.quads.isEmpty());
        assertTrue(held.quads.size() > pool.quads.size());
        assertTrue(hit.quads.size() > held.quads.size());
        assertTrue(hit.quads.size() <= 40);
        assertTrue(held.quads.stream().anyMatch(q -> relative(q.a()).y > 1));
        var idle = new LayeredAnimator(RigSkeleton.Archetype.HUMANOID);
        idle.setHero("drowned");
        float base = idle.evaluate(0, LayeredAnimator.LocomotionInput.REST).get("forearm_l").rx();
        var ready = new LayeredAnimator.LocomotionInput(1, 0, 0, 1, 0, 0, 0,
                false, false, false, false, true, false, 0);
        assertTrue(idle.evaluate(1, ready).get("forearm_l").rx() < base - .4F);
    }

    @Test public void chargeIsLatchedByTheFieldAndLeavesOneStationaryBreak() throws IOException {
        var w = resource("data/mobarena/mobarena/professions/drowned").getAsJsonObject("skills").getAsJsonObject("riptide");
        var area = w.getAsJsonObject("area");
        var normal = new GpuSkillFx.Geometry(EYE);
        var combat = new GpuSkillFx.Geometry(EYE);
        var replay = new GpuSkillFx.Geometry(EYE);
        var ended = new GpuSkillFx.Geometry(EYE);
        for (var g : List.of(normal, combat, replay, ended)) {
            var state = area.deepCopy();
            if (g == replay) state.addProperty("_empowered", true);
            Page1HeroVisuals.draw(g, "drowned", "riptide", state,
                    g == ended ? Wire.CUE_CAST : Wire.CUE_FIELD_START, false, BASE, FWD, null, 3.5, .3, 1,
                    null, g == combat ? Wire.CUE_EMPOWERED : g == ended ? Wire.CUE_TERMINAL : 0, 0);
        }
        assertFalse(normal.quads.isEmpty());
        assertTrue(combat.quads.size() > normal.quads.size());
        assertEquals(combat.quads.size(), replay.quads.size());
        assertTrue(ended.quads.isEmpty());
        double radius = area.get("radius").getAsDouble();
        var crest = new GpuSkillFx.Geometry(EYE);
        var foam = new GpuSkillFx.Geometry(EYE);
        DrownedTideVisuals.wake(crest, BASE, FWD, SIDE, radius, 2, 1);
        DrownedTideVisuals.breakWave(foam, BASE, FWD, radius, .51, .8);
        assertFalse(crest.quads.isEmpty());
        assertFalse(foam.quads.isEmpty());
        for (var g : List.of(crest, foam)) for (var q : g.quads)
            for (var v : List.of(q.a(), q.b(), q.c(), q.d()))
                assertTrue(Math.abs(relative(v).dot(SIDE)) <= radius + .001);
        DrownedTideVisuals.breakWave(ended, BASE, FWD, radius, 1, 1);
        assertTrue(ended.quads.isEmpty());
        var clipped = new GpuSkillFx.Geometry(EYE);
        clipped.limit = 3;
        DrownedTideVisuals.wake(clipped, BASE, FWD, SIDE, radius, 4, 1);
        assertEquals(3, clipped.quads.size());
    }

    @Test public void scalesFollowASingleRecipientWithoutObscuringFirstPerson() {
        var fit = new ShieldFit.Envelope(BASE, new Vec3(.83, 0, 0), new Vec3(0, .8, .6), new Vec3(0, -1.8, 2.4));
        for (double p : new double[]{0, .30, .72, .97}) {
            var ally = new GpuSkillFx.Geometry(EYE);
            var self = new GpuSkillFx.Geometry(BASE);
            DrownedTideVisuals.ward(ally, fit, p, 1);
            DrownedTideVisuals.ward(self, fit, p, 1);
            assertTrue(self.quads.isEmpty());
            assertEquals(24, ally.quads.size());
            for (var q : ally.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d()))
                assertEquals(1.07, ShieldSurface.local(fit, relative(v)).length(), .04);
        }
    }

    @Test public void tridentTracksTheLaunchAndRecoveryNeverRewindsABarrelRoll() throws IOException {
        var w = resource("data/mobarena/mobarena/professions/drowned").getAsJsonObject("skills").getAsJsonObject("riptide");
        var dash = clip("riptide");
        int landing = FrameProfile.of(w).windupMs() + 50 * w.getAsJsonObject("travel").get("ticks").getAsInt();
        assertTrue(dash.durationMs() > landing + LayeredAnimator.DEFAULT_L4_FADE_OUT_MS);
        assertTrue(dash.notifies().stream().anyMatch(n -> n.type().equals(AnimationNotify.DUST_PUFF)
                && n.timeMs() == landing));
        assertTrue(dash.sampleBone("pelvis", 295).rx() > .7);
        assertTrue(dash.sampleBone("shin_r", 506).rx() > .9);
        assertTrue(dash.sampleBone("shin_l", 281).rx() > .6);
        for (int t = 0; t < dash.durationMs(); t += 10) assertTrue(Math.abs(dash.sampleBone("pelvis", t).rz()) < .3);
        var ward = clip("shore");
        assertTrue(ward.sampleBone("hand_l", 178).rx() > .4);
        assertTrue(ward.sampleBone("upper_arm_l", 264).rz() < -1);
        for (var action : List.of(dash, ward)) {
            assertEquals(16, action.tracks().size());
            for (String bone : action.tracks().keySet()) {
                assertTrue(action.sampleBone(bone, 0).isIdentity());
                assertTrue(action.sampleBone(bone, action.durationMs()).isIdentity());
            }
        }
    }
}
