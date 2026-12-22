package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class ArcherRedesignTest {
    private static final Vec3 AT = new Vec3(3, 1, 2);
    private static final Vec3 DIR = new Vec3(.6, 0, -.8);
    private static final Vec3 EYE = new Vec3(0, 11, 3);

    static JsonObject skills(String hero) throws IOException {
        var path = "/data/mobarena/mobarena/professions/" + hero + ".json";
        try (var stream = ArcherRedesignTest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("skills");
        }
    }

    static double extent(GpuSkillFx.Geometry g, Vec3 axis) {
        double extent = 0;
        for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
            var point = EYE.add(v.x(), v.y(), v.z()).subtract(AT);
            assertTrue(Double.isFinite(point.lengthSqr()));
            extent = Math.max(extent, axis == null ? point.horizontalDistance() : point.dot(axis));
        }
        return extent;
    }

    @Test public void allSixKitsHaveWindupReleaseAndLocalContact() throws IOException {
        int covered = 0;
        for (String hero : List.of("stray", "bogged", "parched", "illusioner", "creeper", "charged_creeper")) {
            for (String id : skills(hero).keySet()) {
                assertTrue(id, SixHeroVisuals.handles(hero, id));
                for (int phase : new int[]{Wire.CUE_WINDUP, Wire.CUE_CAST, Wire.CUE_IMPACT}) {
                    for (int budget : new int[]{0, 1, 6, 512}) {
                        var g = new GpuSkillFx.Geometry(EYE);
                        g.limit = budget;
                        SixHeroVisuals.action(g, hero, id, phase, AT, DIR, 3, .41, .96);
                        assertTrue(id, g.quads.size() <= budget);
                        if (budget == 512) {
                            assertFalse(id, g.quads.isEmpty());
                            assertTrue(id, extent(g, null) < (phase == Wire.CUE_IMPACT ? 1.5 : 2.4));
                        }
                    }
                }
                covered++;
            }
        }
        assertEquals(30, covered);
        assertFalse(SixHeroVisuals.handles("bogged", "pierce_lance"));
        assertFalse(SixHeroVisuals.handles("stray", "fletch"));
    }

    @Test public void resolvedLanceAndChainRespectClippedLengthInBothDirections() throws IOException {
        for (String pair : List.of("stray/pierce_lance", "stray/permafrost_chain")) {
            String[] ids = pair.split("/");
            var area = skills(ids[0]).getAsJsonObject(ids[1]).getAsJsonObject("area");
            double max = area.get("length").getAsDouble();
            for (double length : new double[]{max, max * .57, 1.8}) for (Vec3 dir : List.of(DIR, DIR.scale(-1))) {
                area.addProperty("length", length);
                var g = new GpuSkillFx.Geometry(EYE);
                SixHeroVisuals.field(g, ids[1], area, AT, dir, 5, 1, false);
                assertEquals(pair, length, extent(g, dir), .05);
            }
        }
    }

    @Test public void prismAndSlugFollowTheLiveServerHeadInsteadOfPaintingTheWholeLine() {
        for (String id : List.of("visual:v20_sun_cast", "visual:v20_prism_cast")) {
            assertTrue(SignatureVisuals.travels(id));
            assertFalse(SignatureVisuals.beam(id));
            for (double t : new double[] {.1, .42, .88}) {
                var g = new GpuSkillFx.Geometry(EYE);
                SignatureVisuals.draw(g, id, AT, DIR.scale(8), t * 6, t);
                assertEquals(8 * t, extent(g, DIR), .035);
            }
        }
    }

    @Test public void hailMudAndGlassRespectTheServerRadiusAndDissipate() throws IOException {
        for (String pair : List.of("stray/icicle_hail", "bogged/mire_flask", "parched/vitrified_rain")) {
            String[] ids = pair.split("/");
            var area = skills(ids[0]).getAsJsonObject(ids[1]).getAsJsonObject("area");
            double r = area.get("radius").getAsDouble(), delay = area.get("delay").getAsDouble();
            var warning = new GpuSkillFx.Geometry(EYE);
            SixHeroVisuals.field(warning, ids[1], area, AT, DIR, delay * .7, 1, false);
            assertEquals(pair, r, extent(warning, null), .06);
            var live = new GpuSkillFx.Geometry(EYE);
            SixHeroVisuals.field(live, ids[1], area, AT, DIR, delay + 2, 1, false);
            assertEquals(pair, r, extent(live, null), .09);
            var tail = new GpuSkillFx.Geometry(EYE);
            SixHeroVisuals.field(tail, ids[1], area, AT, DIR, area.get("duration").getAsDouble() + 1, .4f, true);
            assertFalse(tail.quads.isEmpty());
            assertTrue(pair, tail.quads.size() < live.quads.size());
        }
    }

    @Test public void confirmedSignaturesAreFiniteBoundedAndExpire() {
        for (String key : List.of("frost_chain", "frost_pop", "toxic_dart", "toxic_pop", "ricochet", "solar_wave",
                "prism_cast", "sun_cast", "prism_transfer", "box_throw", "phantom_rend", "box_burst", "mirror_hop", "mirror_sentinel", "effigy",
                "crowstorm", "siphon", "sky_warning", "sky_strike", "emp", "thunder_chain")) {
            String id = "visual:v20_" + key;
            assertTrue(key, SignatureVisuals.handles(id));
            Vec3 data = SignatureVisuals.beam(id) || SignatureVisuals.travels(id) ? DIR.scale(9) : new Vec3(3, 0, 0);
            for (double t : new double[]{.07, .48, .91, 1}) for (int budget : new int[]{0, 1, 22, 512}) {
                var g = new GpuSkillFx.Geometry(EYE);
                g.limit = budget;
                SignatureVisuals.draw(g, id, AT, data, 8 * t, t);
                assertTrue(key, g.quads.size() <= budget);
                if (t >= 1) assertTrue(g.quads.isEmpty());
                else if (budget == 512) {
                    assertFalse(key, g.quads.isEmpty());
                    assertTrue(key, extent(g, null) < 12.5);
                }
            }
        }
    }
}
