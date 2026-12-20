package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

/** Check the submitted mesh independently of the aiming overlays. */
public final class PageBurstVisualsTest {
    private static final Vec3 AT = new Vec3(12, 4, -6);
    private static final Vec3 EYE = new Vec3(-4, 17, 5);
    private static final Vec3 FORWARD = new Vec3(.6, 0, -.8);
    private static final Vec3 RIGHT = new Vec3(-.8, 0, -.6);

    private static JsonObject area(String hero, String skill) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + hero + ".json";
        try (var stream = PageBurstVisualsTest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            var entry = json.getAsJsonObject().getAsJsonObject("skills").getAsJsonObject(skill);
            return entry.has("area") ? entry.getAsJsonObject("area") : new JsonObject();
        }
    }

    private static List<Vec3> draw(String hero, String id, JsonObject area, int phase, boolean warning, int limit) {
        var g = new GpuSkillFx.Geometry(EYE);
        g.limit = limit;
        if (Page1HeroVisuals.handles(hero, id)) {
            Page1HeroVisuals.draw(g, hero, id, area, phase, warning, AT, FORWARD, null, 2, .7, 1, null, 0, 0);
        } else {
            Page2HeroVisuals.draw(g, hero, id, area, phase, warning, AT, FORWARD, null, 2, .7, 1, null, 0, 0);
        }
        if (hero.equals("drowned")) TexturedVfxRenderer.clear();
        assertTrue(g.quads.size() <= limit);
        if (limit == 512) assertTrue(g.quads.size() < limit);
        List<Vec3> points = new ArrayList<>();
        for (var q : g.quads) {
            for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                assertTrue(Float.isFinite(v.x()) && Float.isFinite(v.y()) && Float.isFinite(v.z()));
                points.add(EYE.add(v.x(), v.y(), v.z()).subtract(AT));
            }
        }
        return points;
    }

    private static void reaches(List<Vec3> points, Vec3 target) {
        assertTrue(target.toString(), points.stream().anyMatch(p -> p.subtract(target).horizontalDistance() < .12));
    }

    @Test public void deathRayFansOutOnlyAtTheBeamTip() throws IOException {
        var area = area("elder_guardian", "ray");
        for (boolean warning : List.of(true, false)) {
            var points = draw("elder_guardian", "ray", area, Wire.CUE_FIELD_START, warning, 512);
            double length = area.get("length").getAsDouble(), fan = area.get("endLength").getAsDouble();
            double angle = Math.toRadians(area.get("endAngle").getAsDouble() * .5);
            reaches(points, FORWARD.scale(length + fan));
            for (int sign : List.of(-1, 1)) {
                reaches(points, FORWARD.scale(length + fan * Math.cos(angle)).add(RIGHT.scale(sign * fan * Math.sin(angle))));
                reaches(points, RIGHT.scale(sign * area.get("width").getAsDouble() * .5));
            }
            assertTrue(points.stream().allMatch(p -> p.dot(FORWARD) < length + fan + .12));
        }
    }

    @Test public void biteRotatesOnceAndHasFourSquareEnds() throws IOException {
        var area = area("killer_rabbit", "nap");
        double length = area.get("length").getAsDouble(), half = area.get("radius").getAsDouble();
        for (boolean warning : List.of(true, false)) {
            var points = draw("killer_rabbit", "nap", area, Wire.CUE_FIELD_START, warning, 512);
            for (int i : List.of(-1, 1)) for (int j : List.of(-1, 1)) {
                Vec3 arm = FORWARD.scale(i).add(RIGHT.scale(j)).normalize();
                Vec3 width = new Vec3(arm.z, 0, -arm.x).scale(half);
                reaches(points, arm.scale(length).add(width));
                reaches(points, arm.scale(length).subtract(width));
            }
        }
    }

    @Test public void wailAndStormBurstCoverTheirEntireFixedCircles() throws IOException {
        for (String hero : List.of("drowned", "ghast")) {
            String skill = hero.equals("drowned") ? "surge" : "updraft";
            JsonObject area = area(hero, skill);
            double radius = area.get("radius").getAsDouble();
            for (boolean warning : List.of(true, false)) {
                var points = draw(hero, skill, area, Wire.CUE_FIELD_START, warning, 512);
                for (int sign : List.of(-1, 1)) {
                    reaches(points, new Vec3(sign * radius, 0, 0));
                    reaches(points, new Vec3(0, 0, sign * radius));
                }
            }
        }
    }

    @Test public void castDoesNotReplayFixedBurstsOrInventAnAreaForOathAndPunch() throws IOException {
        for (String pair : List.of("elder_guardian/ray", "drowned/surge", "killer_rabbit/nap", "ghast/updraft",
                "iron_golem/poppy", "panda/sneeze")) {
            String hero = pair.split("/")[0], skill = pair.split("/")[1];
            var area = area(hero, skill);
            var cast = draw(hero, skill, area, Wire.CUE_CAST, false, 512);
            if (area.isEmpty()) {
                assertFalse(pair, cast.isEmpty());
                assertTrue(pair, cast.stream().allMatch(p -> p.horizontalDistance() < 2.3));
            } else {
                assertTrue(pair, cast.isEmpty());
            }
            int phase = area.isEmpty() ? Wire.CUE_CAST : Wire.CUE_FIELD_START;
            for (int budget : List.of(0, 1, 8, 31)) draw(hero, skill, area, phase, false, budget);
        }
    }
}
