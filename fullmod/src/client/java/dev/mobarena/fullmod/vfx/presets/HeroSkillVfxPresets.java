package dev.mobarena.fullmod.vfx.presets;

import dev.mobarena.fullmod.vfx.core.VfxBlendMode;
import dev.mobarena.fullmod.vfx.core.VfxInstance;
import dev.mobarena.fullmod.vfx.core.VfxLayer;
import dev.mobarena.fullmod.vfx.math.ColorGradient;
import dev.mobarena.fullmod.vfx.math.Easing;
import dev.mobarena.fullmod.vfx.math.FloatCurve;
import dev.mobarena.fullmod.vfx.mesh.VfxMesh;
import dev.mobarena.fullmod.vfx.mesh.VfxMeshLibrary;
import dev.mobarena.fullmod.vfx.render.VfxTextures;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

/**
 * Curated LoL-grade stylized 3D VFX preset factory & 52-hero elemental palette registry.
 * Every preset combines dark contrast underlays, UV-scrolling patterns, Perlin noise dissolve,
 * soft edge masking, hue shift, and brief HDR impact flashes.
 */
public final class HeroSkillVfxPresets {
    public record Palette(int brightCore, int midEnergy, int deepEdge, int darkUnderlay) {}

    private static final VfxMesh SLASH_120 = VfxMeshLibrary.buildSlashArc(0.32F, 1.0F, (float) Math.toRadians(125.0), 18);
    private static final VfxMesh SLASH_200 = VfxMeshLibrary.buildSlashArc(0.36F, 1.0F, (float) Math.toRadians(205.0), 24);

    // Distinct stylized 4-stop palettes tailored for all 52 MobArena heroes.
    private static final Map<String, Palette> HERO_PALETTES = Map.ofEntries(
            // Ice / Aqua / Prism
            Map.entry("stray", new Palette(0xE8FDFF, 0x4BE3FF, 0x1762C4, 0x0B1E3D)),
            Map.entry("guardian", new Palette(0xD6FFF8, 0x2DF2E0, 0x0F6EA8, 0x0B223B)),
            Map.entry("elder_guardian", new Palette(0xE4FFF6, 0x5CE0C8, 0x1E6B7E, 0x102833)),
            Map.entry("drowned", new Palette(0xC9F9FF, 0x26B5D4, 0x0F4D73, 0x091F2E)),
            Map.entry("zombie_nautilus", new Palette(0xC8FFF1, 0x23C4A4, 0x105E6E, 0x0A2129)),
            // Fire / Magma / Solar
            Map.entry("blaze", new Palette(0xFFF6C2, 0xFF9626, 0xCC2B0E, 0x360E07)),
            Map.entry("magma_cube", new Palette(0xFFE89E, 0xFF6B1A, 0x9E1909, 0x2E0A06)),
            Map.entry("parched", new Palette(0xFFF3B0, 0xFFA724, 0xC95212, 0x361A08)),
            Map.entry("ghast", new Palette(0xFFF0D4, 0xFF6847, 0x9E1B3A, 0x290B1A)),
            // Void / End / Arcane
            Map.entry("ender_dragon", new Palette(0xFFE0FF, 0xCC42FF, 0x5B14A8, 0x1A0633)),
            Map.entry("enderman", new Palette(0xF5D4FF, 0xB03BFF, 0x49138A, 0x16072B)),
            Map.entry("endermite", new Palette(0xF0C9FF, 0x9C36E8, 0x48167A, 0x180929)),
            Map.entry("shulker", new Palette(0xFCE0FF, 0xD466F2, 0x6E279C, 0x210B33)),
            Map.entry("evoker", new Palette(0xFFEBA8, 0xC49B33, 0x4A2B75, 0x170E29)),
            Map.entry("illusioner", new Palette(0xD9EEFF, 0x529BFF, 0x293BA8, 0x0E153D)),
            Map.entry("vex", new Palette(0xE0F6FF, 0x6EC8FF, 0x3A4BA6, 0x121938)),
            // Soul / Wither / Shadow
            Map.entry("wither", new Palette(0xD9F7FF, 0x4FC3E8, 0x262938, 0x0B0C14)),
            Map.entry("wither_skeleton", new Palette(0xFFF3CC, 0xFF7B00, 0xFF4500, 0x1A0E0E)),
            Map.entry("phantom", new Palette(0xD4F0FF, 0x4485E8, 0x1A255E, 0x090D24)),
            Map.entry("warden", new Palette(0xB8FFF2, 0x1CC9B5, 0x0C3A4F, 0x06141F)),
            // Venom / Spores / Alchemy / Undead
            Map.entry("cave_spider", new Palette(0xD6FFC4, 0x48E048, 0x156E34, 0x092413)),
            Map.entry("bogged", new Palette(0xD8FFA8, 0x6CD42B, 0x2A6B1B, 0x10260A)),
            Map.entry("witch", new Palette(0xE8C7FF, 0xA83DE8, 0x278F38, 0x150B24)),
            Map.entry("creeper", new Palette(0xD4FFB8, 0x4BD43D, 0x145E27, 0x081F10)),
            Map.entry("slime", new Palette(0xE0FFC4, 0x6EE042, 0x248224, 0x0E2B10)),
            Map.entry("zombie", new Palette(0xD2FFCC, 0x4AB85C, 0x1A5934, 0x0B2115)),
            Map.entry("mutant_zombie", new Palette(0xDCFFC4, 0x5EC94B, 0x225729, 0x0E2411)),
            Map.entry("zombie_villager", new Palette(0xE4FFD6, 0x6BC47A, 0x28664E, 0x0F261D)),
            Map.entry("zombie_horse", new Palette(0xC9FFE6, 0x3AC995, 0x155E54, 0x0A2421)),
            // Storm / Lightning / Wind
            Map.entry("charged_creeper", new Palette(0xE5FAFF, 0x3BD6FF, 0x1C55D4, 0x0A1A42)),
            Map.entry("breeze", new Palette(0xECFDFF, 0x7CE0FF, 0x3D7AC9, 0x122645)),
            Map.entry("skeleton_horse_rider", new Palette(0xE8F7FF, 0x6CC7FF, 0x244B8A, 0x0D1A33)),
            // Crimson / Fury / Steel / Beast
            Map.entry("killer_rabbit", new Palette(0xFFD6DE, 0xF5314E, 0x800F24, 0x2B060D)),
            Map.entry("vindicator", new Palette(0xFFE0D6, 0xE83B3B, 0x73141E, 0x26080B)),
            Map.entry("zoglin", new Palette(0xFFD9CC, 0xD93F30, 0x691A22, 0x240A0E)),
            Map.entry("hoglin", new Palette(0xFFE6C7, 0xE67E2E, 0x7A3214, 0x291108)),
            Map.entry("piglin_brute", new Palette(0xFFF0BA, 0xF59F24, 0x993014, 0x2E1108)),
            Map.entry("zombified_piglin", new Palette(0xFFDFB8, 0xE86E2C, 0x7A2128, 0x290C10)),
            Map.entry("piglin", new Palette(0xFFF5BF, 0xF5BC2E, 0x995B14, 0x2E1B08)),
            Map.entry("pillager", new Palette(0xFFE8C4, 0xE86C28, 0x5C2424, 0x1F0D0E)),
            Map.entry("ravager", new Palette(0xFFE2C9, 0xC96736, 0x542E24, 0x1E120E)),
            // Earth / Sand / Honey / Nature / Bone / Web
            Map.entry("bee", new Palette(0xFFF7BF, 0xFFC42E, 0xB86A0F, 0x331E06)),
            Map.entry("husk", new Palette(0xFFF1C7, 0xE0AF4E, 0x855A1E, 0x2B1D0A)),
            Map.entry("camel_husk", new Palette(0xFFF0C4, 0xD4A148, 0x7D521B, 0x291B09)),
            Map.entry("giant", new Palette(0xE8D9FF, 0x8F52E0, 0x331B59, 0x120A21)),
            Map.entry("iron_golem", new Palette(0xFFF2D4, 0xD9C28E, 0x5E6C7A, 0x1A2129)),
            Map.entry("creaking", new Palette(0xFFE4B8, 0xE67C22, 0x4D2A18, 0x1C100A)),
            Map.entry("panda", new Palette(0xE8FFD6, 0x62CC52, 0x226630, 0x0C2412)),
            Map.entry("skeleton", new Palette(0xF0FBFF, 0x8CD4F0, 0x35648A, 0x112233)),
            Map.entry("spider", new Palette(0xFFE0EA, 0xD4385A, 0x4A1328, 0x1C0811)),
            Map.entry("spider_jockey", new Palette(0xFFE4E0, 0xD94552, 0x4E1B30, 0x1C0A14)),
            Map.entry("silverfish", new Palette(0xE4ECF5, 0x8FA6BF, 0x3A4A5E, 0x141B24))
    );

    private static final Palette DEFAULT_PALETTE = new Palette(0xFFFBE6, 0x38F2FF, 0x1A45FF, 0x12204A);

    private HeroSkillVfxPresets() {}

    public static Palette paletteFor(String heroId) {
        if (heroId == null) return DEFAULT_PALETTE;
        return HERO_PALETTES.getOrDefault(heroId, DEFAULT_PALETTE);
    }

    public static int knownHeroPaletteCount() {
        return HERO_PALETTES.size();
    }

    /** Multi-layer stylized ground AoE impact: dark underlay + crack decal + shock ring + dome + flash. */
    public static VfxInstance groundImpact(Vec3 groundPos, float radius, int brightRgb, int midRgb, int underlayRgb, float duration) {
        float r = Math.max(1.0F, radius);
        float dur = Math.max(0.35F, duration);

        VfxLayer darkUnderlay = VfxLayer.builder(VfxMeshLibrary.QUAD_XZ)
                .blend(VfxBlendMode.ALPHA_BLEND)
                .mainTexture(VfxTextures.RADIAL_GLOW)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .offset(0.0, 0.035, 0.0)
                .scale(r * 2.15F, 1.0F, r * 2.15F)
                .radialSoftEdge(0.28F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, underlayRgb, 0.72F),
                        ColorGradient.stop(0.60F, underlayRgb, 0.55F),
                        ColorGradient.stop(1.0F, underlayRgb, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.0F),
                        FloatCurve.key(0.55F, 0.05F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 1.0F)))
                .hdr(1.0F)
                .build();

        VfxLayer crackDecal = VfxLayer.builder(VfxMeshLibrary.QUAD_XZ)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.CRACK_NOISE)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur * 0.92F)
                .offset(0.0, 0.05, 0.0)
                .scaleCurves(
                        FloatCurve.ramp(r * 0.65F, r * 1.95F, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F),
                        FloatCurve.ramp(r * 0.65F, r * 1.95F, Easing.EASE_OUT_EXPO))
                .radialSoftEdge(0.32F)
                .color(ColorGradient.of(true,
                        ColorGradient.stop(0.0F, 0xFFFDE8, 0.95F),
                        ColorGradient.stop(0.30F, brightRgb, 0.85F),
                        ColorGradient.stop(1.0F, midRgb, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.0F),
                        FloatCurve.key(0.45F, 0.12F, Easing.EASE_IN_CUBIC),
                        FloatCurve.key(1.0F, 1.0F)))
                .hdr(1.75F)
                .build();

        VfxLayer shockRing = VfxLayer.builder(VfxMeshLibrary.RING_XZ)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.SHOCK_RING)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur * 0.72F)
                .offset(0.0, 0.07, 0.0)
                .scaleCurves(
                        FloatCurve.ramp(r * 0.35F, r * 2.15F, Easing.EASE_OUT_CUBIC),
                        FloatCurve.constant(1.0F),
                        FloatCurve.ramp(r * 0.35F, r * 2.15F, Easing.EASE_OUT_CUBIC))
                .uvTiling(3.0F, 1.0F)
                .uvScroll(0.45F, 0.0F, 0.6F, -0.5F)
                .color(ColorGradient.of(true,
                        ColorGradient.stop(0.0F, 0xFFFCE8, 0.98F),
                        ColorGradient.stop(0.38F, brightRgb, 0.88F),
                        ColorGradient.stop(1.0F, midRgb, 0.0F)))
                .dissolve(FloatCurve.ramp(0.05F, 1.0F, Easing.EASE_IN_QUAD))
                .hdr(1.9F)
                .build();

        VfxLayer energyDome = VfxLayer.builder(VfxMeshLibrary.HEMISPHERE)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.NOISE_PERLIN)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur * 0.50F)
                .offset(0.0, 0.05, 0.0)
                .scaleCurves(
                        FloatCurve.ramp(r * 0.30F, r * 1.85F, Easing.EASE_OUT_CUBIC),
                        FloatCurve.ramp(r * 0.25F, r * 1.15F, Easing.EASE_OUT_CUBIC),
                        FloatCurve.ramp(r * 0.30F, r * 1.85F, Easing.EASE_OUT_CUBIC))
                .uvTiling(2.0F, 1.5F)
                .uvScroll(0.5F, -1.8F, -0.4F, -1.2F)
                .edgeFade(0.0F, 0.20F)
                .color(ColorGradient.twoStop(brightRgb, 0.65F, midRgb, 0.0F, true))
                .dissolve(FloatCurve.ramp(0.15F, 1.0F, Easing.EASE_IN_QUAD))
                .hdr(1.55F)
                .build();

        VfxLayer flash = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.IMPACT_STAR)
                .timing(0.0F, 0.11F)
                .offset(0.0, 0.55, 0.0)
                .billboard(true)
                .uniformScale(FloatCurve.of(
                        FloatCurve.key(0.0F, r * 0.22F, Easing.EASE_OUT_EXPO),
                        FloatCurve.key(0.55F, r * 1.05F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, r * 0.25F)))
                .color(ColorGradient.twoStop(0xFFFDF2, 1.0F, brightRgb, 0.0F, false))
                .hdr(2.4F)
                .build();

        return new VfxInstance("ground_impact", groundPos, 0.0F, 0.0F,
                List.of(darkUnderlay, crackDecal, shockRing, energyDome, flash));
    }

    /** Stylized melee cleave/slash arc with dark contrast trail, HDR blade edge, and 2-frame spark. */
    public static VfxInstance meleeSlash(Vec3 origin, float yawRad, float reach, int brightRgb, int underlayRgb, float duration) {
        float r = Math.max(1.2F, reach);
        float dur = Math.max(0.24F, duration);
        VfxMesh arcMesh = r >= 3.2F ? SLASH_200 : SLASH_120;

        VfxLayer darkSwipe = VfxLayer.builder(arcMesh)
                .blend(VfxBlendMode.ALPHA_BLEND)
                .mainTexture(VfxTextures.SLASH_ARC)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .scale(r * 1.04F, 1.0F, r * 1.04F)
                .uvScroll(-1.8F, 0.0F, -1.2F, 0.3F)
                .edgeFade(0.08F, 0.08F)
                .color(ColorGradient.twoStop(underlayRgb, 0.62F, underlayRgb, 0.0F, false))
                .dissolve(FloatCurve.ramp(0.10F, 1.0F, Easing.EASE_IN_QUAD))
                .spinDegPerSec(115.0F)
                .hdr(1.0F)
                .build();

        VfxLayer brightBlade = VfxLayer.builder(arcMesh)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.SLASH_ARC)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur * 0.88F)
                .offset(0.0, 0.04, 0.0)
                .scaleCurves(
                        FloatCurve.ramp(r * 0.85F, r * 1.12F, Easing.EASE_OUT_EXPO),
                        FloatCurve.constant(1.0F),
                        FloatCurve.ramp(r * 0.85F, r * 1.12F, Easing.EASE_OUT_EXPO))
                .uvScroll(-2.4F, 0.0F, -1.6F, 0.4F)
                .edgeFade(0.06F, 0.06F)
                .color(ColorGradient.of(true,
                        ColorGradient.stop(0.0F, 0xFFFDF0, 1.0F),
                        ColorGradient.stop(0.45F, brightRgb, 0.90F),
                        ColorGradient.stop(1.0F, underlayRgb, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.0F),
                        FloatCurve.key(0.35F, 0.08F, Easing.EASE_IN_CUBIC),
                        FloatCurve.key(1.0F, 1.0F)))
                .spinDegPerSec(135.0F)
                .hdr(2.1F)
                .build();

        VfxLayer apexFlash = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.IMPACT_STAR)
                .timing(0.03F, 0.09F)
                .offset(0.0, 0.05, r * 0.78)
                .billboard(true)
                .uniformScale(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.25F, Easing.EASE_OUT_EXPO),
                        FloatCurve.key(0.55F, r * 0.62F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 0.15F)))
                .color(ColorGradient.twoStop(0xFFFDF0, 1.0F, brightRgb, 0.0F, false))
                .hdr(2.4F)
                .build();

        return new VfxInstance("melee_slash", origin, yawRad, 0.0F, List.of(darkSwipe, brightBlade, apexFlash));
    }

    /** Stylized arcane/magic ground zone: dark underlay + rotating sigil + soft rising energy canopy. */
    public static VfxInstance arcaneSigilZone(Vec3 groundPos, float radius, int brightRgb, int midRgb, int underlayRgb, float duration) {
        float r = Math.max(1.2F, radius);
        float dur = Math.max(0.5F, duration);

        VfxLayer underlay = VfxLayer.builder(VfxMeshLibrary.QUAD_XZ)
                .blend(VfxBlendMode.ALPHA_BLEND)
                .mainTexture(VfxTextures.RADIAL_GLOW)
                .timing(0.0F, dur)
                .offset(0.0, 0.03, 0.0)
                .scale(r * 2.1F, 1.0F, r * 2.1F)
                .radialSoftEdge(0.25F)
                .color(ColorGradient.of(false,
                        ColorGradient.stop(0.0F, underlayRgb, 0.0F),
                        ColorGradient.stop(0.12F, underlayRgb, 0.62F),
                        ColorGradient.stop(0.80F, underlayRgb, 0.55F),
                        ColorGradient.stop(1.0F, underlayRgb, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.0F),
                        FloatCurve.key(0.75F, 0.0F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 1.0F)))
                .build();

        VfxLayer sigil = VfxLayer.builder(VfxMeshLibrary.QUAD_XZ)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.ARCANE_SIGIL)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .offset(0.0, 0.055, 0.0)
                .scaleCurves(
                        FloatCurve.of(
                                FloatCurve.key(0.0F, r * 0.45F, Easing.EASE_OUT_BACK),
                                FloatCurve.key(0.18F, r * 2.0F, Easing.LINEAR),
                                FloatCurve.key(1.0F, r * 2.05F)),
                        FloatCurve.constant(1.0F),
                        FloatCurve.of(
                                FloatCurve.key(0.0F, r * 0.45F, Easing.EASE_OUT_BACK),
                                FloatCurve.key(0.18F, r * 2.0F, Easing.LINEAR),
                                FloatCurve.key(1.0F, r * 2.05F)))
                .spinDegPerSec(32.0F)
                .radialSoftEdge(0.12F)
                .color(ColorGradient.of(true,
                        ColorGradient.stop(0.0F, 0xFFFBE6, 0.95F),
                        ColorGradient.stop(0.30F, brightRgb, 0.90F),
                        ColorGradient.stop(0.82F, midRgb, 0.78F),
                        ColorGradient.stop(1.0F, midRgb, 0.0F)))
                .dissolve(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.0F),
                        FloatCurve.key(0.72F, 0.0F, Easing.EASE_IN_CUBIC),
                        FloatCurve.key(1.0F, 1.0F)))
                .hdr(1.75F)
                .build();

        VfxLayer ringPulse = VfxLayer.builder(VfxMeshLibrary.RING_XZ)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.SHOCK_RING)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.05F, dur * 0.65F)
                .offset(0.0, 0.075, 0.0)
                .scaleCurves(
                        FloatCurve.ramp(r * 0.6F, r * 2.1F, Easing.EASE_OUT_CUBIC),
                        FloatCurve.constant(1.0F),
                        FloatCurve.ramp(r * 0.6F, r * 2.1F, Easing.EASE_OUT_CUBIC))
                .color(ColorGradient.twoStop(brightRgb, 0.78F, midRgb, 0.0F, true))
                .dissolve(FloatCurve.ramp(0.15F, 1.0F, Easing.EASE_IN_QUAD))
                .hdr(1.6F)
                .build();

        return new VfxInstance("arcane_sigil", groundPos, 0.0F, 0.0F, List.of(underlay, sigil, ringPulse));
    }

    /** Stylized directional cone gust / flame breath / shock cone (soft V-tapered open cone + ground underlay). */
    public static VfxInstance coneGust(Vec3 origin, float yawRad, float pitchRad, float length, float spreadWidth,
                                       Palette palette, float duration) {
        float len = Math.max(2.0F, length);
        float w = Math.max(1.2F, spreadWidth);
        float dur = Math.max(0.30F, duration);

        VfxLayer innerCone = VfxLayer.builder(VfxMeshLibrary.CONE_OPEN)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.BEAM_STREAK)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .scaleCurves(
                        FloatCurve.ramp(w * 0.55F, w * 1.10F, Easing.EASE_OUT_CUBIC),
                        FloatCurve.ramp(w * 0.40F, w * 0.75F, Easing.EASE_OUT_CUBIC),
                        FloatCurve.ramp(len * 0.35F, len, Easing.EASE_OUT_EXPO))
                .uvTiling(2.0F, 2.0F)
                .uvScroll(0.0F, -3.6F, 0.4F, -2.5F)
                .edgeFade(0.0F, 0.18F)
                .color(ColorGradient.of(true,
                        ColorGradient.stop(0.0F, palette.brightCore(), 0.95F),
                        ColorGradient.stop(0.55F, palette.midEnergy(), 0.80F),
                        ColorGradient.stop(1.0F, palette.deepEdge(), 0.0F)))
                .dissolve(FloatCurve.ramp(0.10F, 1.0F, Easing.EASE_IN_QUAD))
                .hdr(1.85F)
                .build();

        VfxLayer outerMist = VfxLayer.builder(VfxMeshLibrary.CONE_OPEN)
                .blend(VfxBlendMode.ALPHA_BLEND)
                .mainTexture(VfxTextures.NOISE_PERLIN)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur * 1.1F)
                .scaleCurves(
                        FloatCurve.ramp(w * 0.70F, w * 1.35F, Easing.EASE_OUT_CUBIC),
                        FloatCurve.ramp(w * 0.45F, w * 0.90F, Easing.EASE_OUT_CUBIC),
                        FloatCurve.ramp(len * 0.30F, len * 1.05F, Easing.EASE_OUT_CUBIC))
                .uvTiling(2.0F, 2.0F)
                .uvScroll(0.5F, -2.2F, -0.4F, -1.8F)
                .edgeFade(0.0F, 0.22F)
                .color(ColorGradient.twoStop(palette.darkUnderlay(), 0.52F, palette.deepEdge(), 0.0F, false))
                .dissolve(FloatCurve.ramp(0.20F, 1.0F, Easing.LINEAR))
                .hdr(1.0F)
                .build();

        VfxLayer flash = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.IMPACT_STAR)
                .timing(0.0F, 0.10F)
                .billboard(true)
                .uniformScale(FloatCurve.ramp(0.25F, w * 0.85F, Easing.EASE_OUT_EXPO))
                .color(ColorGradient.twoStop(0xFFFDF0, 1.0F, palette.brightCore(), 0.0F, false))
                .hdr(2.2F)
                .build();

        return new VfxInstance("cone_gust", origin, yawRad, pitchRad, List.of(outerMist, innerCone, flash));
    }

    /** Crisp 2-3 frame HDR impact confirmation star + mini expanding dissolve ring. */
    public static VfxInstance impactFlash(Vec3 hitPos, Palette palette, float scale) {
        float s = Math.max(0.55F, scale);
        VfxLayer star = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.IMPACT_STAR)
                .timing(0.0F, 0.12F)
                .billboard(true)
                .uniformScale(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.18F * s, Easing.EASE_OUT_EXPO),
                        FloatCurve.key(0.55F, 1.85F * s, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 0.30F * s)))
                .color(ColorGradient.of(true,
                        ColorGradient.stop(0.0F, 0xFFFDF0, 1.0F),
                        ColorGradient.stop(0.50F, palette.brightCore(), 0.95F),
                        ColorGradient.stop(1.0F, palette.midEnergy(), 0.0F)))
                .hdr(2.4F)
                .build();

        VfxLayer ring = VfxLayer.builder(VfxMeshLibrary.RING_XZ)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.SHOCK_RING)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, 0.28F)
                .scaleCurves(
                        FloatCurve.ramp(0.35F * s, 1.65F * s, Easing.EASE_OUT_CUBIC),
                        FloatCurve.constant(1.0F),
                        FloatCurve.ramp(0.35F * s, 1.65F * s, Easing.EASE_OUT_CUBIC))
                .color(ColorGradient.twoStop(palette.brightCore(), 0.85F, palette.deepEdge(), 0.0F, true))
                .dissolve(FloatCurve.ramp(0.0F, 1.0F, Easing.EASE_IN_QUAD))
                .hdr(1.75F)
                .build();

        return new VfxInstance("impact_flash", hitPos, 0.0F, 0.0F, List.of(star, ring));
    }

    /** Stylized charge / windup anticipation glow anchored at casting hand / muzzle. */
    public static VfxInstance chargeAnticipation(Vec3 origin, float yawRad, Palette palette, float duration) {
        float dur = Math.max(0.20F, duration);
        VfxLayer orb = VfxLayer.builder(VfxMeshLibrary.SPHERE)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.RADIAL_GLOW)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .uniformScale(FloatCurve.of(
                        FloatCurve.key(0.0F, 0.15F, Easing.EASE_OUT_BACK),
                        FloatCurve.key(0.75F, 0.72F, Easing.EASE_IN_QUAD),
                        FloatCurve.key(1.0F, 0.12F)))
                .uvScroll(0.7F, 0.5F, -0.9F, 0.7F)
                .color(ColorGradient.of(true,
                        ColorGradient.stop(0.0F, palette.midEnergy(), 0.65F),
                        ColorGradient.stop(0.80F, palette.brightCore(), 0.95F),
                        ColorGradient.stop(1.0F, 0xFFFDF0, 0.0F)))
                .hdr(1.9F)
                .build();

        VfxLayer convergeRing = VfxLayer.builder(VfxMeshLibrary.RING_XZ)
                .blend(VfxBlendMode.ADDITIVE)
                .mainTexture(VfxTextures.SHOCK_RING)
                .noiseTexture(VfxTextures.NOISE_PERLIN)
                .timing(0.0F, dur)
                .offset(0.0, -0.75, 0.0)
                .scaleCurves(
                        FloatCurve.ramp(2.0F, 0.45F, Easing.EASE_IN_CUBIC),
                        FloatCurve.constant(1.0F),
                        FloatCurve.ramp(2.0F, 0.45F, Easing.EASE_IN_CUBIC))
                .color(ColorGradient.twoStop(palette.deepEdge(), 0.70F, palette.brightCore(), 0.95F, true))
                .dissolve(FloatCurve.ramp(0.25F, 0.0F, Easing.LINEAR))
                .hdr(1.5F)
                .build();

        return new VfxInstance("charge_anticipation", origin, yawRad, 0.0F, List.of(orb, convergeRing));
    }

    /** Stylized hero beam built on the exact 4-layer CyanBeamSkillVfx architecture using any hero's palette. */
    public static VfxInstance heroBeam(Vec3 groundOrigin, float yawRad, float pitchRad, float length, Palette palette) {
        return CyanBeamSkillVfx.create(
                groundOrigin, yawRad, pitchRad, length,
                palette.brightCore(), palette.midEnergy(), palette.deepEdge(), palette.darkUnderlay());
    }
}
