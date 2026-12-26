package dev.mobarena.fullmod.vfx;

import com.google.gson.JsonParser;
import dev.mobarena.fullmod.vfx.core.VfxBlendMode;
import dev.mobarena.fullmod.vfx.core.VfxInstance;
import dev.mobarena.fullmod.vfx.core.VfxLayer;
import dev.mobarena.fullmod.vfx.core.VfxManager;
import dev.mobarena.fullmod.vfx.math.ColorGradient;
import dev.mobarena.fullmod.vfx.math.Easing;
import dev.mobarena.fullmod.vfx.math.FloatCurve;
import dev.mobarena.fullmod.vfx.mesh.VfxMesh;
import dev.mobarena.fullmod.vfx.mesh.VfxMeshLibrary;
import dev.mobarena.fullmod.vfx.presets.CyanBeamSkillVfx;
import dev.mobarena.fullmod.vfx.presets.HeroSkillVfxPresets;
import dev.mobarena.fullmod.vfx.presets.WitherSkeletonVfx;
import dev.mobarena.fullmod.vfx.render.VfxTextures;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.*;

/** Headless verification for the MC 1.21.11 Stylized 3D Mesh + Core Shader VFX Engine. */
public class StylizedVfxEngineTest {

    @Test
    public void easingAndFloatCurvesEvaluateSmoothly() {
        for (Easing e : Easing.values()) {
            assertEquals(e.name() + " at 0", 0.0F, e.apply(0.0F), 1e-4F);
            assertEquals(e.name() + " at 1", 1.0F, e.apply(1.0F), 1e-4F);
        }
        assertTrue("EASE_OUT_BACK should overshoot above 1.0 mid-curve", Easing.EASE_OUT_BACK.apply(0.5F) > 1.0F);
        assertTrue("EASE_OUT_EXPO rises rapidly", Easing.EASE_OUT_EXPO.apply(0.2F) > 0.70F);

        FloatCurve curve = FloatCurve.of(
                FloatCurve.key(0.0F, 0.2F, Easing.EASE_OUT_CUBIC),
                FloatCurve.key(0.5F, 2.0F, Easing.LINEAR),
                FloatCurve.key(1.0F, 0.5F));
        assertEquals(0.2F, curve.evaluate(0.0F), 1e-4F);
        assertEquals(2.0F, curve.evaluate(0.5F), 1e-4F);
        assertEquals(0.5F, curve.evaluate(1.0F), 1e-4F);
        assertTrue(curve.evaluate(0.25F) > 1.1F);
        assertEquals(1.25F, curve.evaluate(0.75F), 1e-4F);
    }

    @Test
    public void colorGradientSupportsHueShiftAndAlphaCurves() {
        ColorGradient beam = ColorGradient.of(true,
                ColorGradient.stop(0.0F, 0xFFFBE6, 1.0F),
                ColorGradient.stop(0.5F, 0x00E5FF, 0.85F),
                ColorGradient.stop(1.0F, 0x1A45FF, 0.0F));
        float[] rgba = new float[4];
        beam.evaluate(0.0F, rgba);
        assertTrue(rgba[0] > 0.95F && rgba[1] > 0.95F && rgba[3] > 0.99F);
        beam.evaluate(0.5F, rgba);
        assertTrue("Cyan mid-stop should be blue/green bright", rgba[1] > 0.85F && rgba[2] > 0.95F);
        beam.evaluate(1.0F, rgba);
        assertEquals(0.0F, rgba[3], 1e-4F);
    }

    @Test
    public void proceduralMeshLibraryHasCleanTopologyAndNormalizedUvs() {
        List<VfxMesh> meshes = List.of(
                VfxMeshLibrary.QUAD_XZ,
                VfxMeshLibrary.QUAD_XY,
                VfxMeshLibrary.CYLINDER_OPEN,
                VfxMeshLibrary.RING_XZ,
                VfxMeshLibrary.SPHERE,
                VfxMeshLibrary.HEMISPHERE,
                VfxMeshLibrary.CONE_OPEN,
                VfxMeshLibrary.SHARP_RING_XZ,
                VfxMeshLibrary.RING_SCRATCH_XZ,
                VfxMeshLibrary.GRADIENT_RING_XZ,
                VfxMeshLibrary.SLASH_CRESCENT_360,
                VfxMeshLibrary.SLASH_CRESCENT_RIM,
                VfxMeshLibrary.PARRY_ARC_WALL,
                VfxMeshLibrary.TAPERED_SWORD_QI,
                VfxMeshLibrary.HELICAL_RIBBON_Z,
                VfxMeshLibrary.CYLINDER_WALL_Y,
                VfxMeshLibrary.buildSlashArc(0.3F, 1.0F, (float) Math.toRadians(140.0), 16)
        );
        for (VfxMesh mesh : meshes) {
            assertTrue(mesh.name() + " has triangles", mesh.triangleCount() >= 2);
            assertEquals(mesh.name() + " indices multiple of 3", 0, mesh.indexCount() % 3);
            for (int i = 0; i < mesh.indexCount(); i++) {
                int idx = mesh.index(i);
                assertTrue(mesh.name() + " index in bounds", idx >= 0 && idx < mesh.vertexCount());
            }
            for (int v = 0; v < mesh.vertexCount(); v++) {
                VfxMesh.Vertex vert = mesh.vertex(v);
                assertTrue(Float.isFinite(vert.x()) && Float.isFinite(vert.y()) && Float.isFinite(vert.z()));
                assertTrue(mesh.name() + " U in [0,1]", vert.u() >= -1e-4F && vert.u() <= 1.0001F);
                assertTrue(mesh.name() + " V in [0,1]", vert.v() >= -1e-4F && vert.v() <= 1.0001F);
            }
        }
    }

    @Test
    public void proceduralGrayscaleTexturesHaveValidRangesAndSeamlessPerlin() {
        String[] names = {
                "vfx_noise_perlin", "vfx_beam_streak", "vfx_radial_glow",
                "vfx_impact_star", "vfx_chevron_arrow", "vfx_slash_arc",
                "vfx_shock_ring", "vfx_arcane_sigil", "vfx_crack_noise",
                "vfx_molten_crescent", "vfx_scorch_fissures", "vfx_fire_chain_curtain",
                "vfx_flow_streaks", "vfx_ring_scratch", "vfx_inward_shock_ring"
        };
        int sz = 64;
        for (String name : names) {
            float[] px = VfxTextures.generateGrayscale(name, sz);
            assertEquals(sz * sz, px.length);
            float min = 1.0F, max = 0.0F;
            for (float v : px) {
                assertTrue(name + " finite", Float.isFinite(v));
                assertTrue(name + " in [0,1]", v >= 0.0F && v <= 1.0F);
                if (v < min) min = v;
                if (v > max) max = v;
            }
            assertTrue(name + " must have visible contrast (" + min + ".." + max + ")", (max - min) > 0.35F);
        }

        // Verify Perlin noise wraps seamlessly across horizontal and vertical borders
        float[] perlin = VfxTextures.generateGrayscale("vfx_noise_perlin", sz);
        double borderDiff = 0.0;
        for (int i = 0; i < sz; i++) {
            borderDiff += Math.abs(perlin[i * sz] - perlin[i * sz + (sz - 1)]);
            borderDiff += Math.abs(perlin[i] - perlin[(sz - 1) * sz + i]);
        }
        assertTrue("Perlin noise must wrap seamlessly across tile edges", (borderDiff / (2.0 * sz)) < 0.08);

        // Verify radial glow peaks at center and falls off to 0 at corners
        float[] radial = VfxTextures.generateGrayscale("vfx_radial_glow", sz);
        assertTrue(radial[(sz / 2) * sz + (sz / 2)] > 0.90F);
        assertEquals(0.0F, radial[0], 1e-3F);
    }

    @Test
    public void cyanBeamPilotMatchesFourLayerSpecAndManagerLifecycle() {
        VfxInstance beam = CyanBeamSkillVfx.create(new Vec3(10, 64, 10), 0.5F, 0.0F);
        assertEquals(1.2F, beam.totalDuration(), 0.02F);
        assertTrue("Pilot beam must have at least 7 stylized layers", beam.layers().size() >= 7);

        boolean hasAlphaUnderlay = beam.layers().stream().anyMatch(l -> l.blendMode() == VfxBlendMode.ALPHA_BLEND);
        boolean hasAdditiveBeam = beam.layers().stream().anyMatch(l -> l.blendMode() == VfxBlendMode.ADDITIVE
                && l.mesh() == VfxMeshLibrary.CYLINDER_OPEN);
        boolean hasImpactBillboard = beam.layers().stream().anyMatch(l -> l.billboard()
                && l.mesh() == VfxMeshLibrary.QUAD_XY && l.startDelay() >= 0.14F && l.duration() <= 0.12F);
        assertTrue("Must include dark ALPHA_BLEND underlay", hasAlphaUnderlay);
        assertTrue("Must include dual-layer ADDITIVE cylinder beam", hasAdditiveBeam);
        assertTrue("Must include 2-3 frame billboard impact star", hasImpactBillboard);

        VfxManager mgr = VfxManager.getInstance();
        mgr.clear();
        mgr.spawn(beam.withOwner(42));
        assertEquals(1, mgr.activeCount());
        mgr.tick(0.20F);
        assertTrue(beam.isAlive());
        mgr.tick(1.10F);
        assertEquals("Expired VFX instances must be cleaned up automatically", 0, mgr.activeCount());
    }

    @Test
    public void all52HeroesHaveDedicatedPalettesAndValidPresets() throws Exception {
        com.google.gson.JsonObject heroes;
        try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(in);
            heroes = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions");
        }
        assertEquals(52, heroes.keySet().size());
        assertEquals(52, HeroSkillVfxPresets.knownHeroPaletteCount());
        for (String heroId : heroes.keySet()) {
            var palette = HeroSkillVfxPresets.paletteFor(heroId);
            assertNotNull(heroId, palette);
            assertNotEquals("Underlay must differ from bright core for " + heroId,
                    palette.brightCore(), palette.darkUnderlay());
        }
        var samplePalette = HeroSkillVfxPresets.paletteFor("guardian");
        List<VfxInstance> presets = List.of(
                HeroSkillVfxPresets.groundImpact(Vec3.ZERO, 3.0F, samplePalette.brightCore(), samplePalette.midEnergy(), samplePalette.darkUnderlay(), 0.8F),
                HeroSkillVfxPresets.meleeSlash(Vec3.ZERO, 0.0F, 2.5F, samplePalette.brightCore(), samplePalette.darkUnderlay(), 0.35F),
                HeroSkillVfxPresets.arcaneSigilZone(Vec3.ZERO, 3.2F, samplePalette.brightCore(), samplePalette.midEnergy(), samplePalette.darkUnderlay(), 1.2F),
                HeroSkillVfxPresets.coneGust(Vec3.ZERO, 0.0F, 0.0F, 6.0F, 2.4F, samplePalette, 0.55F),
                HeroSkillVfxPresets.impactFlash(Vec3.ZERO, samplePalette, 1.0F),
                HeroSkillVfxPresets.chargeAnticipation(Vec3.ZERO, 0.0F, samplePalette, 0.45F),
                HeroSkillVfxPresets.heroBeam(Vec3.ZERO, 0.0F, 0.0F, 8.0F, samplePalette)
        );
        for (VfxInstance inst : presets) {
            assertFalse(inst.id() + " must contain layers", inst.layers().isEmpty());
            for (VfxLayer l : inst.layers()) {
                assertNotNull(l.mesh());
                assertNotNull(l.mainTexture());
                assertTrue(l.duration() > 0.0F);
            }
        }
    }

    @Test
    public void stylizedShaderFilesExistAndDeclareRequiredUniforms() throws Exception {
        try (var vsh = StylizedVfxEngineTest.class.getResourceAsStream("/assets/mobarena/shaders/core/vfx_stylized.vsh");
             var fsh = StylizedVfxEngineTest.class.getResourceAsStream("/assets/mobarena/shaders/core/vfx_stylized.fsh");
             var surf = StylizedVfxEngineTest.class.getResourceAsStream("/assets/mobarena/shaders/core/skill_surface.fsh")) {
            assertNotNull("vfx_stylized.vsh missing", vsh);
            assertNotNull("vfx_stylized.fsh missing", fsh);
            assertNotNull("skill_surface.fsh missing", surf);
            String vshSrc = new String(vsh.readAllBytes(), StandardCharsets.UTF_8);
            String fshSrc = new String(fsh.readAllBytes(), StandardCharsets.UTF_8);
            String surfSrc = new String(surf.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(vshSrc.contains("ProjMat * ModelViewMat"));
            assertTrue(fshSrc.contains("uniform VfxParams"));
            assertTrue(fshSrc.contains("uniform sampler2D Sampler0"));
            assertTrue(fshSrc.contains("uniform sampler2D Sampler1"));
            assertTrue(fshSrc.contains("VFX_ADDITIVE_PASS"));
            assertTrue(fshSrc.contains("smoothstep(uDissolve"));
            assertTrue("Upgraded skill_surface.fsh must bind NoiseSampler", surfSrc.contains("uniform sampler2D NoiseSampler"));
        }
    }

    @Test
    public void witherSkeletonCharredLavaVfxObeysPaletteTimingAndNoVoronoiRule() {
        var pal = HeroSkillVfxPresets.paletteFor("wither_skeleton");
        assertEquals(0xFFF3CC, pal.brightCore());
        assertEquals(0xFF7B00, pal.midEnergy());
        assertEquals(0xFF4500, pal.deepEdge());
        assertEquals(0x1A0E0E, pal.darkUnderlay());

        VfxManager mgr = VfxManager.getInstance();
        mgr.clear();
        WitherSkeletonVfx.clear();

        // Skill 1 (残月炭斩): 0.20s spinning 360° crescent slash + 0.35s ground ring scratch decal, zero Voronoi disk
        WitherSkeletonVfx.spawnCleaveCrescent(101, 1, Vec3.ZERO, 0.0F, 3.4F);
        assertEquals(1, mgr.activeCount());
        mgr.tick(0.22F);
        assertEquals("0.35s ground scratch decal stays alive briefly after 0.20s crescent finishes", 1, mgr.activeCount());
        mgr.tick(0.18F);
        assertEquals("Skill 1 crescent + 0.35s ground scratch must finish cleanly by 0.38s", 0, mgr.activeCount());

        // Skill 3 Landing Ring (烬锋突刺): <= 0.25s sharp ring, zero CRACK_NOISE
        WitherSkeletonVfx.spawnDashLandingRing(101, 2, Vec3.ZERO, 2.25F);
        assertEquals(1, mgr.activeCount());
        mgr.tick(0.27F);
        assertEquals("Skill 3 landing ring must finish within 0.25s", 0, mgr.activeCount());

        // Basic attack hit spark: <= 0.12s (2-3 crisp frames)
        WitherSkeletonVfx.spawnBasicSlashSpark(101, Vec3.ZERO, 3, false);
        assertEquals(1, mgr.activeCount());
        mgr.tick(0.13F);
        assertEquals("Basic attack slash spark must finish in 2-3 frames", 0, mgr.activeCount());

        // Skill 2 Riposte lance + cross spark
        WitherSkeletonVfx.spawnRiposteLance("test_rip", 101, Vec3.ZERO, new Vec3(0, 0, 1), 4.2F);
        WitherSkeletonVfx.spawnRiposteCrossSpark("test_hit", 101, new Vec3(0, 1, 2));
        assertEquals(2, mgr.activeCount());
        mgr.tick(0.32F);
        assertEquals(0, mgr.activeCount());
    }
}
