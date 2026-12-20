package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;

import static org.junit.Assert.*;

public class MirrorAndSignatureTest {
    private static final Vec3 EYE = new Vec3(4, 18, -7);
    private static final Vec3 PIVOT = new Vec3(5, 2, 3);

    @Test public void allFourRaysRetainIndependentClippedEndpointsAndShareTheActualHitWidth() {
        var keys = new HashSet<String>();
        for (int i = 0; i < 4; ++i) {
            Vec3 source = PIVOT.add((i - 1) * 1.8, 1.15, -3);
            Vec3 direction = PIVOT.add(0, 1.15, 0).subtract(source).normalize();
            Vec3 side = HeroVfxPrimitives.rightOf(direction);
            double length = new double[]{9.5, .17, 5.23, 8.55}[i];
            Vec3 leg = direction.scale(length);
            var packet = new Wire.Fx("visual:v19_mirror_ray", 8, source.x, source.y, source.z,
                    (float) leg.x, 0, (float) leg.z, 8);
            keys.add(SignatureVisuals.eventKey(packet));
            var g = new GpuSkillFx.Geometry(EYE);
            SignatureVisuals.draw(g, packet.kind(), source, leg, 2, .25);
            double reach = 0, width = 0;
            for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                Vec3 point = EYE.add(v.x(), v.y(), v.z()).subtract(source);
                double along = point.dot(direction);
                assertTrue(along >= -.001);
                width = Math.max(width, Math.abs(point.dot(side)));
                reach = Math.max(reach, along);
            }
            assertEquals(length, reach, .002);
            assertEquals(.65, width, .002);
        }
        assertEquals(4, keys.size());
    }

    @Test public void mirroredAutosAdvanceAndTheThreeArmyCornersAlignWithTheSummonRing() {
        double front = -1;
        for (double p : new double[]{.05,.25,.55,.8}) {
            var g = new GpuSkillFx.Geometry(EYE);
            SignatureVisuals.draw(g, "visual:v19_mirror_bolt", PIVOT, new Vec3(0,0,6), p * 6, p);
            double next = -1;
            for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d()))
                next = Math.max(next, EYE.z + v.z() - PIVOT.z);
            assertTrue(next > front);
            front = next;
        }
        assertEquals(6, front, .005);
        var army = new GpuSkillFx.Geometry(EYE);
        SignatureVisuals.draw(army, "visual:v19_mirror_army", PIVOT, new Vec3(3.8,0,0), 6, .375);
        for (int i = 0; i < 3; ++i) {
            double angle = i * Math.TAU / 3;
            Vec3 vertex = PIVOT.add(3.4 * Math.cos(angle), .065, 3.4 * Math.sin(angle));
            assertTrue(army.quads.stream().flatMap(q -> List.of(q.a(),q.b(),q.c(),q.d()).stream())
                    .anyMatch(v -> EYE.add(v.x(), v.y(), v.z()).distanceTo(vertex) < .01));
        }
    }

    @Test public void mobileFusesClearAfterMovementAndStationaryMushroomsKeepTheirOwnPositions() {
        for (String id : List.of("tnt_stuck", "pressure", "mega", "martyr", "ion", "storm", "tnt_ground", "spore")) {
            String kind = "visual:v19_" + id;
            var start = new Wire.Fx(kind, 31, 2, 64, 4, 3.1f, 0, 0, 20);
            var moved = new Wire.Fx(kind, 31, 4, 65, 6, 0, 0, 0, 0);
            boolean follows = !id.equals("tnt_ground") && !id.equals("spore");
            assertEquals(id, follows, SignatureVisuals.eventKey(start).equals(SignatureVisuals.eventKey(moved)));
        }
        for (boolean frost : List.of(true, false)) {
            var normal = new GpuSkillFx.Geometry(EYE);
            BiomeStatusVisuals.hunterMark(normal, PIVOT, 1.8, frost, 0, 1);
            assertTrue(normal.quads.isEmpty());
            BiomeStatusVisuals.hunterMark(normal, PIVOT, 1.8, frost, 3, 1);
            var full = new GpuSkillFx.Geometry(EYE);
            BiomeStatusVisuals.hunterMark(full, PIVOT, 1.8, frost, 4, 1);
            assertTrue(full.quads.size() > normal.quads.size());
        }
    }

    private static JsonObject asset(String key) throws IOException {
        try (var stream = MirrorAndSignatureTest.class.getResourceAsStream("/assets/mobarena/" + key + ".json")) {
            assertNotNull(key, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void groundedRoarHasItsOwnStageSelectorModelAndCastBinding() throws IOException {
        String id = "perch_cataclysm";
        var scene = asset("native_skill_scenes").getAsJsonObject("skills").getAsJsonObject("ender_dragon").getAsJsonObject(id);
        assertTrue(scene.getAsJsonObject("visual").get("layered").getAsBoolean());
        for (String stage : List.of("windup", "cast", "impact"))
            assertFalse(scene.getAsJsonObject("stages").getAsJsonArray(stage).isEmpty());
        var effect = asset("v6_skill_effects").getAsJsonObject("skills").getAsJsonObject("ender_dragon").getAsJsonObject(id);
        var selector = effect.get("selector").getAsString();
        assertEquals("fx/v6/ender_dragon/" + id, selector);
        for (var path : List.of(selector, "fx/cast/ender_dragon/" + id)) {
            String model = asset("items/" + path).getAsJsonObject("model").get("model").getAsString();
            assertTrue(model.startsWith("mobarena:item/"));
            assertFalse(asset("models/" + model.substring("mobarena:".length())).isEmpty());
        }
    }
}
