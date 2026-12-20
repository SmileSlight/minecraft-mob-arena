package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

/** Server event payloads, expressed in local coordinates. No world or actor lookup. */
public final class PageOneSignatureVisualsTest {
    private static final Vec3 AT = new Vec3(6, 2, -3);
    private static final Vec3 EYE = new Vec3(0, 14, 9);
    private static final Vec3 DIR = new Vec3(.6, 0, -.8);
    private static final Vec3 TRAVEL = DIR.scale(7.8).add(0, -.7, 0);
    private static final List<String> IDS = List.of("tnt_throw", "tnt_stuck", "tnt_ground", "pressure",
            "mega", "martyr", "blast", "ion", "storm", "arc", "thunder", "dragon_orb", "dragon_pool",
            "dragon_beam", "dragon_crystal", "dragon_shatter", "dragon_shift");

    private static List<Vec3> points(GpuSkillFx.Geometry g) {
        List<Vec3> points = new ArrayList<>();
        for (var q : g.quads) {
            for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                assertTrue(Float.isFinite(v.x()) && Float.isFinite(v.y()) && Float.isFinite(v.z()));
                points.add(EYE.add(v.x(), v.y(), v.z()).subtract(AT));
            }
        }
        return points;
    }

    private static List<Vec3> sample(String id, Vec3 data, double age, double t, int limit) {
        var g = new GpuSkillFx.Geometry(EYE);
        g.limit = limit;
        SignatureVisuals.draw(g, "visual:v19_" + id, AT, data, age, t);
        assertTrue(id, g.quads.size() <= limit);
        if (limit == 320) assertTrue(id, g.quads.size() < limit);
        return points(g);
    }

    private static List<Vec3> area(String id, double radius, int variant) {
        return sample(id, new Vec3(radius, variant, 0), 8, .4, 320);
    }

    private static double extent(List<Vec3> points) {
        return points.stream().mapToDouble(Vec3::horizontalDistance).max().orElseThrow();
    }

    @Test public void allSignaturesAreBoundedAndRetireCleanly() {
        for (String id : IDS) {
            String kind = "visual:v19_" + id;
            assertTrue(id, SignatureVisuals.handles(kind));
            assertEquals(id, List.of("mega", "martyr", "tnt_stuck", "pressure", "ion", "storm").contains(id),
                    SignatureVisuals.followsActor(kind));
            assertEquals(id, List.of("dragon_orb", "tnt_throw").contains(id), SignatureVisuals.travels(kind));
            assertEquals(id, List.of("dragon_beam", "arc").contains(id), SignatureVisuals.beam(kind));
            Vec3 data = switch (id) {
                case "tnt_throw", "dragon_orb", "dragon_beam", "arc", "dragon_shift" -> TRAVEL;
                case "dragon_crystal" -> Vec3.ZERO;
                default -> new Vec3(3.1, 0, 0);
            };
            assertFalse(id, sample(id, data, 8, .42, 320).isEmpty());
            assertTrue(id, sample(id, data, 30, 1, 320).isEmpty());
            for (int budget : List.of(0, 1, 7, 23)) sample(id, data, 4, .21, budget);
        }
    }

    @Test public void flyingChargesDoNotDuplicateAtTheDestinationOrExtendPastIt() {
        for (String id : List.of("dragon_orb", "tnt_throw")) {
            var moving = sample(id, TRAVEL, 3, .5, 320);
            double far = moving.stream().mapToDouble(p -> p.dot(DIR)).max().orElseThrow();
            assertEquals(3.9, far, .36);
            assertTrue(moving.stream().allMatch(p -> p.dot(DIR) > 2));
        }
        for (String id : List.of("tnt_ground", "tnt_stuck")) {
            Vec3 data = new Vec3(3.1, 0, 0);
            assertTrue(sample(id, data, 3, .14, 320).stream().allMatch(p -> p.y < .1));
            assertTrue(sample(id, data, 7, .32, 320).stream().anyMatch(p -> p.y > .45));
        }
        var mine = area("tnt_ground", 3.55, 1);
        assertEquals(3.55, extent(mine), .05);
        assertTrue(mine.stream().anyMatch(p -> Math.abs(p.horizontalDistance() - 1.65) < .05));
        assertFalse(area("tnt_stuck", 3.55, 1).stream().anyMatch(p -> Math.abs(p.horizontalDistance() - 1.65) < .05));
        for (String id : List.of("arc", "dragon_beam")) {
            var path = sample(id, TRAVEL, 3, .42, 320);
            assertTrue(path.stream().anyMatch(p -> p.distanceTo(TRAVEL) < .06));
            assertTrue(path.stream().anyMatch(p -> p.length() < .06));
        }
    }

    @Test public void blastAndCloudUseTheActualRadiusAndDistinctChargeVariants() {
        for (double radius : List.of(4.2, 4.8, 5.3)) {
            var blast = area("blast", radius, radius == 4.2 ? 5 : 4);
            assertEquals(radius, extent(blast), .12);
            assertTrue(blast.stream().anyMatch(p -> p.y > 3.9));
            assertEquals(radius, extent(area(radius == 4.2 ? "martyr" : "mega", radius, 1)), .05);
        }
        for (int variant = 0; variant <= 3; ++variant) {
            var small = area("blast", 2.8, variant);
            assertEquals(2.8, extent(small), .12);
            assertTrue(small.stream().allMatch(p -> p.y < 3));
        }
        assertEquals(4.6, extent(area("storm", 4.6, 0)), .06);
        assertEquals(3.2, extent(area("pressure", 3.2, 0)), .06);
        assertEquals(4.4, extent(sample("ion", new Vec3(4.4, 0, 0), 2, .03, 320)), .06);
        assertTrue(extent(area("ion", 4.4, 0)) < 1.6);
        for (int variant = 0; variant <= 4; ++variant) assertFalse(area("thunder", .85, variant).isEmpty());
    }

    @Test public void perchedRoarIsWiderThanThePersistentPoolAndStompedCrystalsDoNotDetonate() {
        var g = new GpuSkillFx.Geometry(EYE);
        Page1HeroVisuals.draw(g, "ender_dragon", "perch_cataclysm", new JsonObject(), Wire.CUE_CAST,
                false, AT, DIR, null, 5, .4, 1, null, 0, 0);
        assertEquals(4.8, extent(points(g)), .13);
        assertEquals(4.2, extent(area("dragon_pool", 4.2, 1)), .07);
        assertEquals(3.2, extent(area("dragon_pool", 3.2, 0)), .07);
        assertEquals(3.5, extent(area("dragon_shatter", 3.5, 0)), .11);
        assertTrue(extent(area("dragon_shatter", 0, 0)) < 1.2);
        assertEquals(3.6, extent(area("dragon_shift", .6, 0)), .12);
        assertEquals(3.3, extent(area("dragon_shift", .6, 1)), .12);
    }
}
