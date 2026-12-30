package dev.mobarena.fullmod.vfx;

import dev.mobarena.fullmod.vfx.core.VfxBlendMode;
import dev.mobarena.fullmod.vfx.core.VfxLayer;
import dev.mobarena.fullmod.vfx.core.VfxRecipe;
import net.minecraft.resources.Identifier;
import org.junit.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

public class WitherRecipeTest {
    private static final String ROOT = "/assets/mobarena/";
    private static final float EPS = 1e-4f;
    // Deliberately not the current balance values. Fixed geometry would fail these checks.
    private static final VfxRecipe.Bindings SAMPLE = new VfxRecipe.Bindings(5.71f, 6.3f, .55f);

    private static VfxRecipe load() throws IOException {
        var in = WitherRecipeTest.class.getResourceAsStream(ROOT + "vfx/wither_skeleton.json");
        assertNotNull(in);
        return VfxRecipe.load(in);
    }

    @Test public void allMasksAreIndexedDecodableAndUseWarmAlphaRamps() throws IOException {
        var recipe = load();
        var index = Path.of("../docs/vfx_assets_index.md");
        String catalog = Files.isRegularFile(index) ? Files.readString(index) : null;
        Set<Identifier> checked = new HashSet<>();
        Set<Integer> colors = Set.of(0x1A0E0E, 0x5C1108, 0xFF4500, 0xFF4E00, 0xFF5500, 0xFF7B00, 0xFF8800);
        for (String phase : List.of("basic","basicHit","soot","edge","guard","riposte","riposteHit",
                "trail","landing","sentence","duel")) {
            for (var layer : recipe.layers(phase, SAMPLE)) {
                assertEquals(VfxBlendMode.ALPHA_BLEND, layer.blendMode());
                assertTrue(colors.contains(layer.ramp().shadow()));
                assertTrue(colors.contains(layer.ramp().body()));
                assertEquals(0xFFF3CC, layer.ramp().highlight());
                assertTrue(layer.ramp().threshold() > .93f);
                assertEquals(0, layer.spinDegPerSec(), EPS);
                for (Identifier texture : List.of(layer.mainTexture(), layer.noiseTexture())) {
                    if (!checked.add(texture)) continue;
                    assertEquals("mobarena", texture.getNamespace());
                    String path = texture.getPath();
                    String key = path.substring("textures/".length(), path.length() - 4);
                    if (catalog != null) assertTrue(key, catalog.contains("[`" + key + "`]("));
                    try (var in = getClass().getResourceAsStream(ROOT + path)) {
                        assertNotNull(path, in);
                        assertNotNull(path, ImageIO.read(in));
                    }
                }
            }
        }
    }

    private static void radius(VfxLayer layer, float time) {
        assertEquals(SAMPLE.radius(), layer.scaleX().evaluate(time), EPS);
        assertEquals(SAMPLE.radius(), layer.scaleZ().evaluate(time), EPS);
    }

    @Test public void attackAndFullTurnFinishOnTime() throws IOException {
        var recipe = load();
        for (var layer : recipe.layers("basic", SAMPLE)) {
            assertEquals(1.30f * SAMPLE.radius(), layer.scaleX().evaluate(.5f), EPS);
            assertEquals(1.30f * SAMPLE.radius(), layer.scaleZ().evaluate(.5f), EPS);
        }
        var hit = recipe.layers("basicHit", SAMPLE);
        assertEquals(2 + 3, hit.size());
        for (var layer : hit) assertEquals(.12f, layer.duration(), EPS);
        for (var cross : hit.subList(0, 2)) {
            assertTrue(cross.billboard());
            assertEquals(41, cross.localRotationDeg().z, EPS);
            assertEquals(.78f, cross.cameraPull(), EPS);
            assertTrue(cross.scaleX().evaluate(.25f) > 1.9f);
        }
        for (var cross : recipe.layers("riposteHit", SAMPLE)) assertEquals(0, cross.cameraPull(), EPS);
        var edge = recipe.layers("edge", SAMPLE);
        assertEquals(4, edge.size());
        assertTrue(edge.get(2).mainTexture().getPath().endsWith("/ring_rim_falloff.png"));
        assertTrue(edge.get(2).opacity().evaluate(.5f) > .7f);
        for (var layer : edge) radius(layer, .5f);
        for (var blade : edge.subList(0, 2)) {
            assertEquals(.24f, blade.duration(), EPS);
            // Only the outer mask band stretches. Its world-space edge remains exactly R.
            var mesh = blade.mesh();
            double inner = 1, outer = 0;
            for (int i = 0; i < mesh.vertexCount(); i++) {
                var point = mesh.vertex(i);
                double r = Math.hypot(point.x(), point.z());
                if (r > 0) inner = Math.min(inner, r);
                outer = Math.max(outer, r);
            }
            assertEquals(1, outer, EPS);
            assertEquals(1.9, (outer - inner) * 3, EPS);
            assertTrue(blade.opacity().evaluate(.8f) > .95f);
            assertTrue(blade.turn().evaluate(.5f) > 180);
            assertEquals(360, blade.turn().evaluate(1), EPS);
        }
        assertEquals(.35f, edge.getLast().duration(), EPS);
        assertEquals(0, edge.getLast().opacity().evaluate(1), EPS);
        assertEquals(1, edge.getLast().dissolveCurve().evaluate(1), EPS);
    }

    @Test public void parryTipTrailAndImpactFollowSuppliedGeometry() throws IOException {
        var recipe = load();
        assertEquals(.55f, recipe.seconds("guard"), EPS);
        for (var layer : recipe.layers("guard", SAMPLE)) assertEquals(.55f, layer.duration(), EPS);
        var lance = recipe.layers("riposte", SAMPLE);
        for (var layer : lance.subList(0, lance.size()-1)) {
            assertTrue(layer.scaleZ().evaluate(.15f) > SAMPLE.length() * .5f);
            assertEquals(SAMPLE.length(), layer.scaleZ().evaluate(.33f), EPS);
        }
        for (var ribbon : lance.subList(2,4)) {
            float extent = 0;
            for (int i = 0; i < ribbon.mesh().vertexCount(); i++)
                extent = Math.max(extent, Math.abs(ribbon.mesh().vertex(i).x()));
            assertEquals(SAMPLE.radius(), extent * ribbon.scaleX().evaluate(.4f), EPS);
        }
        assertEquals(SAMPLE.length(), lance.getLast().positionAt(.33f).z, EPS);
        for (var layer : recipe.layers("trail", SAMPLE)) {
            assertEquals(SAMPLE.length(), layer.scaleZ().evaluate(.5f), EPS);
            // Beam U must flow along forward Z, never sideways between successive strips.
            var mesh = layer.mesh();
            for (int i = 0; i < mesh.vertexCount(); i++)
                assertEquals(mesh.vertex(i).z(), mesh.vertex(i).u(), EPS);
        }
        var landing = recipe.layers("landing", SAMPLE);
        assertEquals(2 + 8, landing.size());
        for (var wave : landing.subList(0,2)) {
            radius(wave, .66f);
            assertEquals(.25f, wave.duration(), EPS);
            assertEquals(0, wave.opacity().evaluate(1), EPS);
        }
    }

    @Test public void swordWaveUsesOnlyTheImpactRadiusAndFadesBeforeOneSecond() throws IOException {
        var recipe = load();
        var impact = recipe.layers("sentence", new VfxRecipe.Bindings(1,1,1));
        assertEquals(6, impact.size());
        for (var layer : impact.subList(2, 4)) {
            assertTrue(layer.mainTexture().getPath().startsWith("textures/vfx/rings/"));
            assertTrue(layer.scaleX().evaluate(0) < .2f);
            assertTrue(layer.scaleX().evaluate(.25f) > .7f);
            assertEquals(1, layer.scaleX().evaluate(.63f), EPS);
            assertEquals(.42f, layer.duration(), EPS);
            assertEquals(0, layer.opacity().evaluate(1), EPS);
        }
        assertEquals(4, recipe.layers("duel", SAMPLE).size());
    }

    @Test public void arenaWallFallsInPlaceAndDissolvesWithItsMist() throws IOException {
        var recipe = load();
        assertEquals(.35f, recipe.seconds("duelCollapse"), EPS);
        for (String phase : List.of("sentence", "soot")) {
            var rising = recipe.layers(phase, SAMPLE).getLast();
            var quad = rising.mesh();
            assertTrue(quad.vertex(2).y() > quad.vertex(0).y());
            assertTrue(quad.vertex(2).v() < quad.vertex(0).v());
            assertTrue(rising.noiseScrollV() > 0);
        }
        var wall = recipe.layers("duel", SAMPLE);
        for (var layer : wall) {
            radius(layer, .5f);
            radius(layer, .85f);
            assertTrue(layer.opacity().evaluate(.85f) > 0);
            assertEquals(0, layer.opacity().evaluate(1), EPS);
            assertEquals(1, layer.dissolveCurve().evaluate(1), EPS);
            if (layer != wall.getLast()) {
                float full = layer.scaleY().evaluate(.5f);
                assertTrue(layer.scaleY().evaluate(.85f) < full);
                assertTrue(layer.scaleY().evaluate(1) < full * .01f);
            }
        }
    }
}
