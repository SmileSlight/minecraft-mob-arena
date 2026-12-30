package dev.mobarena.fullmod.vfx.presets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.vfx.core.VfxBlendMode;
import dev.mobarena.fullmod.vfx.core.VfxLayer;
import dev.mobarena.fullmod.vfx.core.VfxRamp;
import dev.mobarena.fullmod.vfx.core.VfxRecipe;
import dev.mobarena.fullmod.vfx.core.VfxRecipe.Bindings;
import net.minecraft.resources.Identifier;
import org.junit.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

public class HeroRecipeVfxTest {
    private static final String ASSETS = "/assets/mobarena/";
    private static final float EPS = 1e-4f;
    private static final Bindings SAMPLE = new Bindings(3.85f, 9.4f, 0.42f, 85f, 0.55f);
    private static final Set<String> FOOTPRINT_MESHES = Set.of("ROUND", "CONE", "RING", "DOME", "CYLINDER_WALL_Y");

    private static VfxRecipe loadRecipe(String hero) throws IOException {
        String path = ASSETS + "vfx/recipes/" + hero + ".json";
        try (var in = HeroRecipeVfxTest.class.getResourceAsStream(path)) {
            assertNotNull("Missing recipe " + path, in);
            return VfxRecipe.load(in);
        }
    }

    private static JsonObject loadJson(String path) throws IOException {
        try (var in = HeroRecipeVfxTest.class.getResourceAsStream(path)) {
            assertNotNull("Missing JSON " + path, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    public void allHandcraftedRecipesUseIndexedTexturesAlphaBlendAndCoverAllSkills() throws IOException {
        Path index = Path.of("../docs/vfx_assets_index.md");
        String catalog = Files.isRegularFile(index) ? Files.readString(index) : null;
        Set<Identifier> decoded = new HashSet<>();

        Set<String> heroes = HeroRecipeVfx.discoveredHeroes();
        assertTrue("Expected at least 6 handcrafted hero recipes", heroes.size() >= HeroRecipeVfx.AUTHORED_HEROES.size());
        assertTrue(heroes.containsAll(HeroRecipeVfx.AUTHORED_HEROES));

        for (String hero : heroes) {
            VfxRecipe rec = loadRecipe(hero);
            assertTrue(hero + " basic", rec.hasEffect("basic"));
            assertTrue(hero + " basicHit", rec.hasEffect("basicHit"));

            JsonObject prof = loadJson("/data/mobarena/mobarena/professions/" + hero + ".json");
            for (String skillId : prof.getAsJsonObject("skills").keySet()) {
                boolean covered = rec.hasEffect(skillId) || rec.hasEffect(skillId + "_field") || rec.cast(skillId) != null;
                assertTrue(hero + " missing skill VFX coverage for " + skillId, covered);
            }

            for (String effectId : rec.effectIds()) {
                List<VfxLayer> layers = rec.layers(effectId, SAMPLE);
                assertFalse(hero + "/" + effectId, layers.isEmpty());
                for (VfxLayer layer : layers) {
                    assertEquals(hero + "/" + effectId, VfxBlendMode.ALPHA_BLEND, layer.blendMode());
                    assertNotNull(hero + "/" + effectId, layer.ramp());
                    assertTrue(hero + "/" + effectId + " highlight threshold too low", layer.ramp().threshold() >= 0.92f);
                    for (Identifier tex : List.of(layer.mainTexture(), layer.noiseTexture())) {
                        if (!decoded.add(tex)) continue;
                        assertEquals("mobarena", tex.getNamespace());
                        String p = tex.getPath();
                        String key = p.substring("textures/".length(), p.length() - 4);
                        if (catalog != null) assertTrue(key, catalog.contains("[`" + key + "`]("));
                        try (var in = getClass().getResourceAsStream(ASSETS + p)) {
                            assertNotNull(p, in);
                            assertNotNull(p, ImageIO.read(in));
                        }
                    }
                }
            }
        }
    }

    @Test
    public void witchAlchemyPuddlesAndReactionsHaveDistinctElementPalettes() throws IOException {
        VfxRecipe witch = loadRecipe("witch");
        Set<Integer> bodyColors = new HashSet<>();
        for (String puddle : List.of("puddle_toxic", "puddle_frost", "puddle_nectar", "cauldron")) {
            List<VfxLayer> layers = witch.layers(puddle, SAMPLE);
            assertTrue(puddle, layers.size() >= 3);
            VfxRamp mainRamp = layers.get(1).ramp();
            assertTrue(puddle + " shares body color with another element!", bodyColors.add(mainRamp.body()));
            for (VfxLayer l : layers) {
                if (FOOTPRINT_MESHES.contains(l.mesh().name())) {
                    assertTrue(puddle, l.scaleX().evaluate(0.5f) <= SAMPLE.radius() + EPS);
                    assertEquals(puddle, 0f, l.opacity().evaluate(1f), EPS);
                    assertEquals(puddle, 1f, l.dissolveCurve().evaluate(1f), EPS);
                }
            }
        }
    }

    @Test
    public void flagshipArchetypeFixesAreEnforcedInLayers() throws IOException {
        // 1. Iron Golem W uses 3D DOME + circular rims, never ring_square_ward
        VfxRecipe golem = loadRecipe("iron_golem");
        List<VfxLayer> domeLayers = golem.layers("anti_dash_dome", SAMPLE);
        assertTrue(domeLayers.stream().anyMatch(l -> "DOME".equals(l.mesh().name())));
        assertTrue(domeLayers.stream().noneMatch(l -> l.mainTexture().getPath().contains("ring_square_ward")));

        // 2. Guardian R uses volumetric 3D CYLINDER_Z + CROSS_BEAM + HELICAL_RIBBON_Z
        VfxRecipe guardian = loadRecipe("guardian");
        List<VfxLayer> fusion = guardian.layers("fusion_beam", SAMPLE);
        assertTrue(fusion.stream().anyMatch(l -> "CYLINDER_Z".equals(l.mesh().name())));
        assertTrue(fusion.stream().anyMatch(l -> "CROSS_BEAM".equals(l.mesh().name())));
        assertTrue(fusion.stream().anyMatch(l -> "HELICAL_RIBBON_Z".equals(l.mesh().name())));

        // 3. Zombified Piglin R has continuous real-time spin (never freezes at 0.12s)
        VfxRecipe piglin = loadRecipe("zombified_piglin");
        List<VfxLayer> storm = piglin.layers("warrant", SAMPLE);
        assertTrue(storm.stream().anyMatch(l -> Math.abs(l.spinDegPerSec()) >= 300f));

        // 4. Stray R spread warning zone is routed and persistent
        VfxRecipe stray = loadRecipe("stray");
        assertTrue(stray.routes().containsKey("v20_frost_chain_zone"));
        assertTrue(stray.hasEffect("frost_chain_zone"));

        // 5. Enderman covers all 5 previously unrouted non-area cast skills
        VfxRecipe enderman = loadRecipe("enderman");
        for (String sk : List.of("ambush", "frenzy_step", "borrow", "afterimage", "return_image")) {
            assertNotNull("Enderman missing cast spec for " + sk, enderman.cast(sk));
        }

        // 6. Witch cauldron leaves center hollow (RING) for the 3D Cauldron prop & Blaze R uses true 3D CURTAIN_Z fire walls
        VfxRecipe witch = loadRecipe("witch");
        assertTrue(witch.layers("cauldron", SAMPLE).stream().noneMatch(l -> "ROUND".equals(l.mesh().name())));
        assertTrue(witch.layers("cauldron", SAMPLE).stream().anyMatch(l -> "RING".equals(l.mesh().name())));

        VfxRecipe blaze = loadRecipe("blaze");
        assertTrue(blaze.layers("inferno_sea", SAMPLE).stream().anyMatch(l -> l.mesh().name().contains("WALL")));
        assertTrue(blaze.layers("inferno_sea", SAMPLE).stream().noneMatch(l -> "CURTAIN_Z".equals(l.mesh().name())));

        // 7. Skeleton R & wide boxes never use parallel "dried seaweed" CURTAIN_Z sheets,
        //    and projectile/salvo _bolt effects never carry horizontal ROUND/RING/CONE discs!
        VfxRecipe skeleton = loadRecipe("skeleton");
        assertTrue(skeleton.layers("palisade", SAMPLE).stream().noneMatch(l -> "CURTAIN_Z".equals(l.mesh().name())));
        for (String[] pair : new String[][]{
                {"pillager", "powder_bolt_bolt"}, {"pillager", "curtain_salvo_bolt"},
                {"piglin", "bolt_bolt"}, {"piglin", "bargain_bolt_bolt"},
                {"spider", "spool_bolt"}, {"skeleton", "shaft_bolt"},
                {"wither", "skull_bolt"}, {"wither", "chorus_skull_bolt"},
                {"zombie_nautilus", "q_bolt"}
        }) {
            VfxRecipe r = loadRecipe(pair[0]);
            assertTrue("Missing " + pair[0] + "/" + pair[1], r.hasEffect(pair[1]));
            assertTrue("Horizontal disc found on projectile " + pair[0] + "/" + pair[1],
                    r.layers(pair[1], SAMPLE).stream().noneMatch(l ->
                            List.of("ROUND", "RING", "CONE").contains(l.mesh().name())));
        }

        assertTrue(dev.mobarena.fullmod.vfx.mesh.VfxSurface.isAxialZ(
                dev.mobarena.fullmod.vfx.mesh.VfxSurface.of("ribbon", null, false, 1f)));
        assertFalse(dev.mobarena.fullmod.vfx.mesh.VfxSurface.isAxialZ(
                dev.mobarena.fullmod.vfx.mesh.VfxSurface.of("round", null, false, 1f)));
    }
}
