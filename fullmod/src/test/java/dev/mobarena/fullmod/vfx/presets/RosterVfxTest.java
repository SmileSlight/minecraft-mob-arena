package dev.mobarena.fullmod.vfx.presets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.vfx.core.VfxBlendMode;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.Test;

import static org.junit.Assert.*;

public class RosterVfxTest {
    private static final String ASSETS = "/assets/mobarena/";
    private static final Set<String> GROUND = Set.of("ROUND", "CONE", "LINE", "BOX", "RING");

    private static JsonObject json(String path) throws IOException {
        try (var in = RosterVfxTest.class.getResourceAsStream(path)) {
            assertNotNull(path, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void enabledHeroesCoverEveryProfessionActionAndRoute() throws IOException {
        var library = new RosterLibrary(false);
        assertFalse(library.heroes.isEmpty());
        assertFalse(library.heroes.containsKey("wither_skeleton"));
        assertEquals(json(ASSETS + "vfx/roster.json").getAsJsonArray("heroes").size(), library.heroes.size());
        var events = new HashSet<String>();
        for (var hero : library.heroes.keySet()) {
            var profession = json("/data/mobarena/mobarena/professions/" + hero + ".json");
            var expected = new HashSet<>(profession.getAsJsonObject("skills").keySet());
            expected.add("basic");
            assertEquals(hero, expected, library.heroes.get(hero).keySet());
            var recipe = json(ASSETS + "vfx/heroes/" + hero + ".json");
            for (var entry : recipe.getAsJsonObject("events").entrySet()) {
                String event = entry.getKey();
                var route = entry.getValue().getAsJsonArray();
                assertTrue(event, events.add(event));
                assertTrue(event, expected.contains(route.get(0).getAsString()));
                assertEquals(event, new RosterVfx.Route(hero, route.get(0).getAsString(),
                        route.get(1).getAsString(), route.get(2).getAsFloat()), library.routes.get(event));
            }
        }
        assertEquals(events, library.routes.keySet());
    }

    @Test public void allAuthoredMasksAreIndexedAndDecodable() throws IOException {
        var library = new RosterLibrary(false);
        var index = Path.of("../docs/vfx_assets_index.md");
        String catalog = Files.isRegularFile(index) ? Files.readString(index) : null;
        var checked = new HashSet<String>();
        for (var actions : library.heroes.values()) {
            for (var look : actions.values()) {
                for (var mask : List.of(look.mark(), look.slash(), look.ring(), look.noise(),
                        look.beam(), look.spark(), look.ground(), look.glint())) {
                    assertEquals("mobarena", mask.id().getNamespace());
                    String path = mask.id().getPath();
                    if (!checked.add(path)) continue;
                    assertTrue(path, path.startsWith("textures/vfx/") && path.endsWith(".png"));
                    String key = path.substring("textures/".length(), path.length() - 4);
                    if (catalog != null) assertTrue(key, catalog.contains("[`" + key + "`]("));
                    try (var in = getClass().getResourceAsStream(ASSETS + path)) {
                        assertNotNull(path, in);
                        assertNotNull(path, ImageIO.read(in));
                    }
                }
            }
        }
        assertFalse(checked.isEmpty());
    }

    @Test public void everyLookRespectsLiveFootprintDimensions() throws IOException {
        var library = new RosterLibrary(false);
        for (var hero : library.heroes.entrySet()) {
            for (var action : hero.getValue().entrySet()) {
                String id = hero.getKey() + "/" + action.getKey();
                for (String shape : List.of("round", "cone", "line", "box", "ring", "ellipse")) {
                    check(id, action.getValue(), shape, .63f, 7.17f, false, false);
                    check(id, action.getValue(), shape, 2.93f, 4.72f, true, true);
                }
            }
        }
    }

    @Test public void attackAndHitEnvelopesFollowTheManifest() throws IOException {
        var library = new RosterLibrary(false);
        for (var hero : library.heroes.entrySet()) {
            var attack = RosterPainter.attack(hero.getValue().get("basic"), 3.17f);
            assertFalse(hero.getKey(), attack.isEmpty());
            for (var layer : attack) assertEquals(hero.getKey(), library.time.sweep(), layer.duration(), 1e-5);
            for (var action : hero.getValue().entrySet()) {
                String id = hero.getKey() + "/" + action.getKey();
                for (boolean critical : new boolean[]{false, true}) {
                    var hit = RosterPainter.hit(action.getValue(), critical);
                    assertFalse(id, hit.isEmpty());
                    for (var layer : hit) {
                        assertEquals(id, library.time.hit(), layer.duration(), 1e-5);
                        assertEquals(id, VfxBlendMode.ALPHA_BLEND, layer.blendMode());
                        assertEquals(id, 0, layer.opacity().evaluate(1), 1e-5);
                    }
                }
            }
        }
    }

    private static void check(String id, RosterLibrary.Look look, String shape, float radius,
                              float reach, boolean persistent, boolean moving) {
        // CombatFootprint supplies equal axes for radial shapes, half-extents for boxes and ellipses.
        float length = switch (shape) {
            case "line", "box", "ellipse" -> reach;
            default -> radius;
        };
        var layers = RosterPainter.surface(look, shape, radius, length, shape.equals("cone") ? 83 : 360,
                shape.equals("ring") ? .52f : 0, persistent, moving);
        String label = id + " " + shape + " " + radius + " x " + length;
        assertFalse(label, layers.isEmpty());
        boolean reachedBoundary = false;
        for (var layer : layers) {
            if (!GROUND.contains(layer.mesh().name())) continue;
            assertEquals(label, VfxBlendMode.ALPHA_BLEND, layer.blendMode());
            assertEquals(label, 0, layer.opacity().evaluate(1), 1e-5);
            assertEquals(label, 1, layer.dissolveCurve().evaluate(1), 1e-5);
            for (int sample = 0; sample <= 20; sample++) {
                float t = sample / 20f;
                float x = layer.scaleX().evaluate(t), z = layer.scaleZ().evaluate(t);
                if (!(x >= 0 && z >= 0 && x <= radius + 1e-5f && z <= length + 1e-5f))
                    fail(label + " at " + t + " scaled to " + x + " x " + z);
                reachedBoundary |= Math.abs(x - radius) < 1e-5f && Math.abs(z - length) < 1e-5f
                        && layer.opacity().evaluate(t) > 0 && look.palette().equals(layer.ramp());
            }
        }
        assertTrue(label, reachedBoundary);
    }
}
