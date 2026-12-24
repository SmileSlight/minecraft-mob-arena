package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRegions;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class PowderFuseTest {
    private static final Vec3 FROM = new Vec3(384, 71.05, -608);
    private static final Vec3 EYE = FROM.add(0, 16, -8);
    private static final Vec3 EAST = new Vec3(1, 0, 0);

    private static ClientRegions.Sample fuse(double length, Vec3 heading, boolean wall, double elapsed) throws IOException {
        try (var in = PowderFuseTest.class.getResourceAsStream("/data/mobarena/mobarena/professions/pillager.json")) {
            assertNotNull(in);
            var spec = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("skills").getAsJsonObject("powder_bolt");
            var area = spec.getAsJsonObject("area");
            int delay = spec.getAsJsonObject("powderTrail").get(wall ? "wallDelayTicks" : "delayTicks").getAsInt();
            spec.addProperty("_dragged", true);
            area.addProperty("anchor", "fixed");
            area.addProperty("shape", "line");
            area.addProperty("length", length);
            area.addProperty("width", 2 * area.get("radius").getAsDouble());
            area.addProperty("delay", delay);
            area.addProperty("duration", delay + 12);
            return new ClientRegions.Sample(4, 18, "pillager", "powder_bolt", -1, FROM, heading, elapsed,
                    (int)Math.ceil(delay + 12 - elapsed), spec);
        }
    }

    private static GpuSkillFx.Geometry draw(ClientRegions.Sample sample, int budget) {
        var g = new GpuSkillFx.Geometry(EYE);
        g.limit = budget;
        double delay = sample.area().get("delay").getAsDouble();
        boolean warning = sample.age() < delay;
        double age = warning ? sample.age() : sample.age() - delay;
        Page3HeroVisuals.draw(g, "pillager", "powder_bolt", sample.area(), Wire.CUE_FIELD_START, warning,
                FROM, sample.direction(), null, age, age / (warning ? delay : 12), 1, sample, 0, 0);
        return g;
    }

    private static Vec3 world(GpuSkillFx.Vertex v) { return EYE.add(v.x(), v.y(), v.z()); }

    @Test public void embersWarmInPlaceWithoutAnotherTracerOrAimingReticle() throws IOException {
        for (boolean wall : List.of(false, true)) {
            double length = wall ? 3.6 : 10;
            double delay = wall ? 3 : 12;
            List<Vec3> ash = null;
            int previousGlow = 0;
            for (double pct : new double[]{.25, .75}) {
                var sample = fuse(length, EAST, wall, pct * delay);
                var g = draw(sample, 256);
                assertTrue(g.quads.size() > 40 && g.quads.size() < 220);
                var positions = new java.util.ArrayList<Vec3>();
                int glow = 0;
                double far = 0;
                for (var q : g.quads) {
                    if ((q.a().color() & 0xffffff) == 0x302B29) positions.add(world(q.a()));
                    if ((q.a().color() & 0xffffff) == 0xFF6925) glow += q.a().color() >>> 24;
                    for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                        // Neither a full-length beam nor the old twenty-segment ring fits a powder patch.
                        assertTrue(world(v).distanceTo(world(q.a())) < .4);
                        assertTrue(world(v).y < FROM.y - .5);
                        far = Math.max(far, world(v).subtract(FROM).dot(EAST));
                    }
                }
                assertTrue(positions.size() > 10);
                if (ash != null) assertEquals(ash, positions);
                ash = positions;
                assertTrue(glow > previousGlow);
                previousGlow = glow;
                double radius = sample.definition().getAsJsonObject("powderTrail").get("blastRadius").getAsDouble();
                assertTrue(far > length + .6 * radius && far <= length + radius);
            }
        }
    }

    @Test public void entireClippedCorridorIgnitesOnceThenDissolvesWithoutReplayingEndpoint() throws IOException {
        var heading = new Vec3(-.6, 0, .8);
        for (double t : new double[]{3, 8, 14}) {
            var sample = fuse(3.4, heading, true, t);
            var g = draw(sample, 256);
            assertFalse(g.quads.isEmpty());
            var side = new Vec3(heading.z, 0, -heading.x);
            double far = 0, width = 0;
            for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                var pos = world(v).subtract(FROM);
                far = Math.max(far, pos.dot(heading));
                width = Math.max(width, Math.abs(pos.dot(side)));
            }
            assertTrue(far <= 3.401 && width <= sample.area().get("radius").getAsDouble() + .001);
            if (t == 3) {
                assertTrue(far > 3.05);
                assertTrue(width > sample.area().get("radius").getAsDouble() * .6);
                assertTrue(g.quads.stream().anyMatch(q -> (q.a().color() & 0xffffff) == 0xFF6925));
            } else {
                assertTrue(g.quads.stream().noneMatch(q -> (q.a().color() & 0xffffff) == 0xFF6925));
            }
        }
        assertTrue(draw(fuse(3.4, heading, true, 15), 256).quads.isEmpty());
        var sample = fuse(3.4, heading, true, 3);
        var terminal = new GpuSkillFx.Geometry(EYE);
        JsonObject area = sample.area().deepCopy();
        area.addProperty("radius", 1.8);
        Page3HeroVisuals.draw(terminal, "pillager", "powder_bolt", area, Wire.CUE_CAST, false,
                FROM.add(heading.scale(3.4)), heading, null, 4, .33, 1, sample, Wire.CUE_TERMINAL, 0);
        assertTrue(terminal.quads.size() > 90);
    }

    @Test public void pointBlankWallHitStillWarnsAndHonorsMeshBudget() throws IOException {
        for (double length : new double[]{0, .015}) {
            var sample = fuse(length, EAST, true, 2);
            assertTrue(draw(sample, 256).quads.size() >= 40);
            assertEquals(7, draw(sample, 7).quads.size());
        }
    }
}
