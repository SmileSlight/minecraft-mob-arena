package dev.mobarena.fullmod.vfx.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.HashSet;
import java.util.Set;

/**
 * Bootstrap procedural grayscale texture library (256x256 {@link NativeImage} / {@link DynamicTexture}).
 * Any texture can be seamlessly overridden by placing a PNG at {@code assets/mobarena/textures/vfx/<name>.png}.
 */
public final class VfxTextures {
    public static final int SIZE = 256;

    // 5 core specification textures
    public static final Identifier NOISE_PERLIN = id("vfx_noise_perlin");
    public static final Identifier BEAM_STREAK = id("vfx_beam_streak");
    public static final Identifier RADIAL_GLOW = id("vfx_radial_glow");
    public static final Identifier IMPACT_STAR = id("vfx_impact_star");
    public static final Identifier CHEVRON_ARROW = id("vfx_chevron_arrow");

    // 4 extended stylized MOBA pattern textures for refactoring all 52 heroes
    public static final Identifier SLASH_ARC = id("vfx_slash_arc");
    public static final Identifier SHOCK_RING = id("vfx_shock_ring");
    public static final Identifier ARCANE_SIGIL = id("vfx_arcane_sigil");
    public static final Identifier CRACK_NOISE = id("vfx_crack_noise");

    // 6 bespoke charred-lava textures (crescent slash, fissures, curtain, flow streaks, ring scratch, inward shockwave)
    public static final Identifier MOLTEN_CRESCENT = id("vfx_molten_crescent");
    public static final Identifier SCORCH_FISSURES = id("vfx_scorch_fissures");
    public static final Identifier FIRE_CHAIN_CURTAIN = id("vfx_fire_chain_curtain");
    public static final Identifier FLOW_STREAKS = id("vfx_flow_streaks");
    public static final Identifier RING_SCRATCH = id("vfx_ring_scratch");
    public static final Identifier INWARD_SHOCK_RING = id("vfx_inward_shock_ring");

    private static final Identifier[] ALL = {
            NOISE_PERLIN, BEAM_STREAK, RADIAL_GLOW, IMPACT_STAR, CHEVRON_ARROW,
            SLASH_ARC, SHOCK_RING, ARCANE_SIGIL, CRACK_NOISE,
            MOLTEN_CRESCENT, SCORCH_FISSURES, FIRE_CHAIN_CURTAIN,
            FLOW_STREAKS, RING_SCRATCH, INWARD_SHOCK_RING
    };

    private static final Set<Identifier> REGISTERED = new HashSet<>();
    private static volatile boolean needsReupload = true;
    private static volatile boolean pngsWarmedUp = false;

    private VfxTextures() {}

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath("mobarena", "textures/vfx/" + name + ".png");
    }

    public static void invalidate() {
        needsReupload = true;
        pngsWarmedUp = false;
    }

    /** Pre-decodes and uploads all {@code assets/mobarena/textures/vfx/**\/*.png} textures to GPU VRAM at world join. */
    public static void warmupAllPngs() {
        ensureUploaded();
        if (pngsWarmedUp || !RenderSystem.isOnRenderThread()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getTextureManager() == null || mc.getResourceManager() == null) return;
        var found = mc.getResourceManager().listResources("textures/vfx",
                loc -> "mobarena".equals(loc.getNamespace()) && loc.getPath().endsWith(".png"));
        for (Identifier texId : found.keySet()) {
            try {
                mc.getTextureManager().getTexture(texId).getTextureView();
            } catch (RuntimeException ignored) {
                // Individual malformed override textures fall back cleanly during live resolution
            }
        }
        pngsWarmedUp = true;
    }

    /** Ensures all procedural textures exist (respecting PNG resource-pack overrides) on the render thread. */
    public static void ensureUploaded() {
        if (!needsReupload && !REGISTERED.isEmpty()) return;
        if (!RenderSystem.isOnRenderThread()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getTextureManager() == null || mc.getResourceManager() == null) return;
        for (Identifier texId : ALL) {
            if (mc.getResourceManager().getResource(texId).isPresent()) {
                REGISTERED.add(texId);
                continue;
            }
            String key = keyFromId(texId);
            float[] pixels = generateGrayscale(key, SIZE);
            NativeImage img = new NativeImage(SIZE, SIZE, true);
            for (int y = 0; y < SIZE; y++) {
                int row = y * SIZE;
                for (int x = 0; x < SIZE; x++) {
                    int v = Math.clamp(Math.round(pixels[row + x] * 255.0F), 0, 255);
                    // ARGB: grayscale in RGB, full alpha=v so both .r and .a masks work cleanly
                    int argb = (0xFF << 24) | (v << 16) | (v << 8) | v;
                    img.setPixel(x, y, argb);
                }
            }
            DynamicTexture dynamic = new DynamicTexture(texId::toString, img);
            dynamic.setPixels(null);
            mc.getTextureManager().register(texId, dynamic);
            REGISTERED.add(texId);
        }
        needsReupload = false;
    }

    public static GpuTextureView resolveView(Identifier id) {
        ensureUploaded();
        Minecraft mc = Minecraft.getInstance();
        Identifier target = id != null ? id : RADIAL_GLOW;
        return mc.getTextureManager().getTexture(target).getTextureView();
    }

    private static String keyFromId(Identifier id) {
        String path = id.getPath();
        int slash = path.lastIndexOf('/');
        String file = slash >= 0 ? path.substring(slash + 1) : path;
        return file.endsWith(".png") ? file.substring(0, file.length() - 4) : file;
    }

    /**
     * Pure CPU procedural grayscale generator (values in [0, 1]) used both for {@link DynamicTexture}
     * bootstrapping and headless JUnit verification.
     */
    public static float[] generateGrayscale(String name, int size) {
        float[] out = new float[size * size];
        switch (name) {
            case "vfx_noise_perlin" -> fillPerlinNoise(out, size);
            case "vfx_beam_streak" -> fillBeamStreak(out, size);
            case "vfx_radial_glow" -> fillRadialGlow(out, size);
            case "vfx_impact_star" -> fillImpactStar(out, size);
            case "vfx_chevron_arrow" -> fillChevronArrow(out, size);
            case "vfx_slash_arc" -> fillSlashArc(out, size);
            case "vfx_shock_ring" -> fillShockRing(out, size);
            case "vfx_arcane_sigil" -> fillArcaneSigil(out, size);
            case "vfx_crack_noise" -> fillCrackNoise(out, size);
            case "vfx_molten_crescent" -> fillMoltenCrescent(out, size);
            case "vfx_scorch_fissures" -> fillScorchFissures(out, size);
            case "vfx_fire_chain_curtain" -> fillFireChainCurtain(out, size);
            case "vfx_flow_streaks" -> fillFlowStreaks(out, size);
            case "vfx_ring_scratch" -> fillRingScratch(out, size);
            case "vfx_inward_shock_ring" -> fillInwardShockRing(out, size);
            default -> fillRadialGlow(out, size);
        }
        return out;
    }

    private static void fillPerlinNoise(float[] out, int size) {
        for (int y = 0; y < size; y++) {
            double v = (double) y / size;
            for (int x = 0; x < size; x++) {
                double u = (double) x / size;
                double val = tileableFbm(u, v, 4, 4, 17);
                // Stretch contrast slightly for crisp LoL dissolve erosion
                val = Math.clamp((val - 0.14) / 0.72, 0.0, 1.0);
                out[y * size + x] = (float) val;
            }
        }
    }

    private static void fillBeamStreak(float[] out, int size) {
        for (int y = 0; y < size; y++) {
            double v = (double) y / size;
            for (int x = 0; x < size; x++) {
                double u = (double) x / size;
                double distCenter = Math.abs(u - 0.5) * 2.0; // 0 at center, 1 at edges
                double core = Math.pow(Math.max(0.0, 1.0 - distCenter), 1.65);
                double fine = tileableValueNoise(u * 12.0, v * 3.0, 12, 3, 53);
                double filaments = 0.55 + 0.45 * Math.pow(fine, 1.2);
                double highLines = Math.pow(Math.max(0.0, Math.sin(u * Math.PI * 10.0 + fine * 2.5)), 4.0) * 0.35;
                double val = Math.clamp((core * filaments + highLines * (1.0 - distCenter)), 0.0, 1.0);
                out[y * size + x] = (float) val;
            }
        }
    }

    private static void fillRadialGlow(float[] out, int size) {
        for (int y = 0; y < size; y++) {
            double dy = ((y + 0.5) / size) * 2.0 - 1.0;
            for (int x = 0; x < size; x++) {
                double dx = ((x + 0.5) / size) * 2.0 - 1.0;
                double r = Math.min(1.0, Math.sqrt(dx * dx + dy * dy));
                double falloff = (1.0 - r) * (1.0 - r);
                out[y * size + x] = (float) Math.clamp(falloff, 0.0, 1.0);
            }
        }
    }

    private static void fillImpactStar(float[] out, int size) {
        for (int y = 0; y < size; y++) {
            double py = ((y + 0.5) / size) * 2.0 - 1.0;
            for (int x = 0; x < size; x++) {
                double px = ((x + 0.5) / size) * 2.0 - 1.0;
                double r = Math.sqrt(px * px + py * py);
                // Crisp 4-point primary cross + subtle 45-deg secondary glints + soft center bloom
                double hRay = Math.exp(-Math.abs(py) * 18.0) * Math.max(0.0, 1.0 - Math.abs(px));
                double vRay = Math.exp(-Math.abs(px) * 18.0) * Math.max(0.0, 1.0 - Math.abs(py));
                double d1 = Math.abs(px + py) * 0.7071;
                double d2 = Math.abs(px - py) * 0.7071;
                double diag = (Math.exp(-d1 * 24.0) + Math.exp(-d2 * 24.0)) * Math.max(0.0, 1.0 - r * 1.45) * 0.45;
                double core = Math.pow(Math.max(0.0, 1.0 - r * 1.35), 2.4);
                double radialMask = Math.max(0.0, 1.0 - smoothstep(0.78, 1.0, r));
                double val = Math.clamp((Math.max(hRay, vRay) * 0.95 + diag + core) * radialMask, 0.0, 1.0);
                out[y * size + x] = (float) val;
            }
        }
    }

    private static void fillChevronArrow(float[] out, int size) {
        for (int y = 0; y < size; y++) {
            double v = (y + 0.5) / size; // 0 -> 1 along forward length
            for (int x = 0; x < size; x++) {
                double u = (x + 0.5) / size;
                double side = Math.abs(u - 0.5) * 2.0; // 0 at center, 1 at border
                // Forward-pointing chevron V-shape: apex near v=0.80, wings sweep back to v=0.28
                double apexV = 0.80 - side * 0.52;
                double behind = apexV - v; // >0 behind leading edge
                double val = 0.0;
                if (behind >= -0.04 && behind <= 0.36) {
                    double leadEdge = smoothstep(-0.04, 0.015, behind);
                    double tailFade = 1.0 - smoothstep(0.06, 0.36, behind);
                    double brightTip = 0.55 + 0.45 * (1.0 - smoothstep(0.0, 0.08, Math.abs(behind - 0.025)));
                    double wingTrim = 1.0 - smoothstep(0.76, 0.96, side);
                    val = leadEdge * tailFade * brightTip * wingTrim;
                }
                // Subtle center guide rail glow behind chevron
                double rail = Math.exp(-side * 10.0) * smoothstep(0.05, 0.35, v) * (1.0 - smoothstep(0.75, 0.95, v)) * 0.24;
                out[y * size + x] = (float) Math.clamp(val + rail, 0.0, 1.0);
            }
        }
    }

    private static void fillSlashArc(float[] out, int size) {
        for (int y = 0; y < size; y++) {
            double v = (y + 0.5) / size; // 0 inner edge -> 1 outer sharp blade edge
            for (int x = 0; x < size; x++) {
                double u = (x + 0.5) / size; // 0 tail -> 1 head of slash
                double lead = smoothstep(0.68, 0.96, v) * (1.0 - smoothstep(0.96, 1.0, v));
                double body = smoothstep(0.18, 0.88, v) * (1.0 - smoothstep(0.94, 1.0, v));
                double sweep = smoothstep(0.04, 0.32, u) * (1.0 - smoothstep(0.84, 1.0, u));
                double noise = tileableValueNoise(u * 6.0, v * 4.0, 6, 4, 89);
                double wisps = body * (0.45 + 0.55 * noise);
                double val = Math.clamp((lead * 0.95 + wisps * 0.72) * sweep, 0.0, 1.0);
                out[y * size + x] = (float) val;
            }
        }
    }

    private static void fillShockRing(float[] out, int size) {
        for (int y = 0; y < size; y++) {
            double v = (y + 0.5) / size; // 0 inner -> 1 outer
            for (int x = 0; x < size; x++) {
                double u = (x + 0.5) / size;
                double crest = Math.exp(-Math.pow((v - 0.78) * 7.5, 2.0));
                double trail = smoothstep(0.08, 0.75, v) * (1.0 - smoothstep(0.78, 0.98, v)) * 0.55;
                double noise = tileableValueNoise(u * 10.0, v * 4.0, 10, 4, 131);
                double val = Math.clamp((crest * 0.92 + trail * (0.55 + 0.45 * noise)), 0.0, 1.0);
                out[y * size + x] = (float) val;
            }
        }
    }

    private static void fillArcaneSigil(float[] out, int size) {
        for (int y = 0; y < size; y++) {
            double py = ((y + 0.5) / size) * 2.0 - 1.0;
            for (int x = 0; x < size; x++) {
                double px = ((x + 0.5) / size) * 2.0 - 1.0;
                double r = Math.sqrt(px * px + py * py);
                double ang = Math.atan2(py, px);
                double outerRing = Math.exp(-Math.pow((r - 0.86) * 26.0, 2.0));
                double innerRing = Math.exp(-Math.pow((r - 0.58) * 30.0, 2.0)) * 0.85;
                double petals = Math.exp(-Math.pow((r - (0.72 + 0.11 * Math.cos(ang * 6.0))) * 22.0, 2.0)) * 0.72;
                double ticks = Math.exp(-Math.pow((r - 0.86) * 14.0, 2.0)) * Math.pow(Math.max(0.0, Math.cos(ang * 12.0)), 8.0) * 0.6;
                double center = Math.pow(Math.max(0.0, 1.0 - r * 2.2), 2.5) * 0.45;
                double clip = 1.0 - smoothstep(0.92, 1.0, r);
                out[y * size + x] = (float) Math.clamp((outerRing + innerRing + petals + ticks + center) * clip, 0.0, 1.0);
            }
        }
    }

    private static void fillCrackNoise(float[] out, int size) {
        int cells = 6;
        for (int y = 0; y < size; y++) {
            double py = ((double) y / size) * cells;
            int cy = (int) Math.floor(py);
            double fy = py - cy;
            for (int x = 0; x < size; x++) {
                double px = ((double) x / size) * cells;
                int cx = (int) Math.floor(px);
                double fx = px - cx;
                double d1 = 9.0, d2 = 9.0;
                for (int oy = -1; oy <= 1; oy++) {
                    for (int ox = -1; ox <= 1; ox++) {
                        int gx = Math.floorMod(cx + ox, cells);
                        int gy = Math.floorMod(cy + oy, cells);
                        double jx = ox + hash01(gx, gy, 19) - fx;
                        double jy = oy + hash01(gx, gy, 47) - fy;
                        double d = Math.sqrt(jx * jx + jy * jy);
                        if (d < d1) { d2 = d1; d1 = d; }
                        else if (d < d2) { d2 = d; }
                    }
                }
                double edge = d2 - d1;
                double crack = 1.0 - smoothstep(0.02, 0.16, edge);
                out[y * size + x] = (float) Math.clamp(crack, 0.0, 1.0);
            }
        }
    }

    /**
     * Sweeping crescent slash texture ({@code u}: tail 0 -> razor tip 1, {@code v}: inner smoke 0 -> outer edge 1).
     * Razor-sharp outer rim, streaky molten mid-blade, and ragged smoky dissipation at inner/tail edges.
     */
    private static void fillMoltenCrescent(float[] out, int size) {
        for (int y = 0; y < size; y++) {
            double v = (y + 0.5) / size; // 0 inner smoke -> 1 outer razor edge
            for (int x = 0; x < size; x++) {
                double u = (x + 0.5) / size; // 0 tail -> 1 head tip
                double streakNoise = tileableFbm(u * 3.0, v * 5.0, 4, 3, 211);
                double fine = tileableValueNoise(u * 14.0, v * 6.0, 14, 6, 307);
                // Crisp outer razor blade edge (v in [0.80, 0.98])
                double razor = smoothstep(0.78, 0.93, v) * (1.0 - smoothstep(0.96, 1.0, v));
                // Sweeping molten flame body (v in [0.22, 0.90]) with wispy longitudinal grain
                double body = smoothstep(0.14, 0.72, v) * (1.0 - smoothstep(0.92, 1.0, v))
                        * (0.38 + 0.62 * streakNoise) * (0.65 + 0.35 * fine);
                // Smooth tapered tail & sharp cutting head
                double tailMask = smoothstep(0.02, 0.34, u + (streakNoise - 0.5) * 0.22);
                double headMask = 1.0 - smoothstep(0.88, 1.0, u);
                double val = Math.clamp((razor * 0.98 + body * 0.78) * tailMask * headMask, 0.0, 1.0);
                out[y * size + x] = (float) val;
            }
        }
    }

    /**
     * Jagged radial scorched-earth magma cracks (NOT a Voronoi honeycomb grid).
     * Irregular lightning-like ground fissures radiating from center with circular soft falloff.
     */
    private static void fillScorchFissures(float[] out, int size) {
        int rays = 9;
        for (int y = 0; y < size; y++) {
            double py = ((y + 0.5) / size) * 2.0 - 1.0;
            for (int x = 0; x < size; x++) {
                double px = ((x + 0.5) / size) * 2.0 - 1.0;
                double r = Math.sqrt(px * px + py * py);
                if (r >= 0.98) {
                    out[y * size + x] = 0.0F;
                    continue;
                }
                double ang = Math.atan2(py, px);
                double fbm = tileableFbm((px * 0.5 + 0.5) * 2.0, (py * 0.5 + 0.5) * 2.0, 4, 3, 409);
                double warp = (fbm - 0.5) * 0.42;
                double bestCrack = 0.0;
                for (int i = 0; i < rays; i++) {
                    double baseAng = -Math.PI + (i + 0.5) * (Math.PI * 2.0 / rays) + (hash01(i, 7, 91) - 0.5) * 0.32;
                    double dAng = Math.abs(Math.atan2(Math.sin(ang - baseAng + warp), Math.cos(ang - baseAng + warp)));
                    double arcDist = dAng * Math.max(0.14, r);
                    double thickness = 0.022 + 0.018 * (1.0 - r);
                    double mainLine = 1.0 - smoothstep(thickness * 0.35, thickness, arcDist);
                    double branchAng = baseAng + ((i & 1) == 0 ? 0.34 : -0.34) * smoothstep(0.28, 0.85, r);
                    double bDist = Math.abs(Math.atan2(Math.sin(ang - branchAng + warp * 1.2), Math.cos(ang - branchAng + warp * 1.2)))
                            * Math.max(0.20, r);
                    double branch = (1.0 - smoothstep(0.008, 0.024, bDist)) * smoothstep(0.30, 0.46, r) * 0.72;
                    bestCrack = Math.max(bestCrack, Math.max(mainLine, branch));
                }
                // Cracked inner scorch ring + charred rim fractures (no uniform cells)
                double fractureRing = Math.exp(-Math.pow((r - (0.58 + warp * 0.25)) * 18.0, 2.0))
                        * (0.35 + 0.65 * fbm) * 0.55;
                double centerPit = Math.pow(Math.max(0.0, 1.0 - r * 3.4), 2.2) * 0.45;
                double edgeClip = 1.0 - smoothstep(0.76, 0.96, r);
                double val = Math.clamp((bestCrack * 0.95 + fractureRing + centerPit) * edgeClip, 0.0, 1.0);
                out[y * size + x] = (float) val;
            }
        }
    }

    /**
     * Tileable vertical dark-fire & interlocking chain-link wave curtain for the Duel Arena fence.
     * {@code u} tiles horizontally along circumference; {@code v} runs bottom (0) -> top (1).
     */
    private static void fillFireChainCurtain(float[] out, int size) {
        for (int y = 0; y < size; y++) {
            double v = (y + 0.5) / size; // 0 ground -> 1 fence top
            for (int x = 0; x < size; x++) {
                double u = (x + 0.5) / size;
                double fireNoise = tileableFbm(u * 2.0, v * 2.0, 4, 3, 521);
                // Undulating horizontal dark-fire bands & licking tongues rising from ground
                double wave1 = Math.sin(u * Math.PI * 6.0 + fireNoise * 4.2) * 0.08;
                double chainBandUpper = Math.exp(-Math.pow((v - (0.76 + wave1 * 0.4)) * 16.0, 2.0));
                double chainBandMid = Math.exp(-Math.pow((v - (0.44 - wave1 * 0.5)) * 14.0, 2.0)) * 0.78;
                // Chain-link oval cutouts modulated along u so the horizontal bands read as glowing links
                double linkPattern = 0.55 + 0.45 * Math.pow(Math.abs(Math.sin(u * Math.PI * 8.0)), 0.7);
                double chains = Math.max(chainBandUpper, chainBandMid) * linkPattern;
                // Rising dark-fire veil stronger near the ground, breaking into licking wisps near top
                double flameVeil = (1.0 - smoothstep(0.18, 0.92, v + (fireNoise - 0.5) * 0.38)) * (0.35 + 0.65 * fireNoise);
                double bottomFade = smoothstep(0.0, 0.10, v);
                double topFade = 1.0 - smoothstep(0.84, 1.0, v);
                double val = Math.clamp((chains * 0.95 + flameVeil * 0.58) * bottomFade * topFade, 0.0, 1.0);
                out[y * size + x] = (float) val;
            }
        }
    }

    /**
     * Seamlessly tileable (in both U and V) high-contrast longitudinal plasma/wind streaks for conical sword-qi
     * and parry energy walls — creates crisp racing filaments with dark gaps so cones never read as solid triangles.
     */
    private static void fillFlowStreaks(float[] out, int size) {
        for (int y = 0; y < size; y++) {
            double v = (double) y / size;
            for (int x = 0; x < size; x++) {
                double u = (double) x / size;
                double coarse = tileableValueNoise(u * 10.0, v * 2.0, 10, 2, 613);
                double medium = tileableValueNoise(u * 20.0, v * 4.0, 20, 4, 727);
                double warp = (tileableFbm(u * 2.0, v * 2.0, 4, 2, 811) - 0.5) * 0.25;
                double ribs = Math.pow(Math.max(0.0, Math.sin((u + warp) * Math.PI * 12.0)), 2.2);
                double streak = Math.pow(coarse * 0.65 + medium * 0.35, 1.45);
                double val = Math.clamp(streak * 0.85 + ribs * coarse * 0.65, 0.0, 1.0);
                // Carve clean dark channels between filaments
                val = smoothstep(0.20, 0.88, val);
                out[y * size + x] = (float) val;
            }
        }
    }

    /**
     * Subtle concentric ground-scrape ring grooves ({@code u}: circumference, {@code v}: inner 0 -> outer 1)
     * for Skill 1's 0.35s charred ground scratch decal.
     */
    private static void fillRingScratch(float[] out, int size) {
        for (int y = 0; y < size; y++) {
            double v = (y + 0.5) / size; // 0 inner edge -> 1 outer 3.4m rim
            for (int x = 0; x < size; x++) {
                double u = (x + 0.5) / size;
                double grain = tileableValueNoise(u * 16.0, v * 6.0, 16, 6, 919);
                double fbm = tileableFbm(u * 4.0, v * 2.0, 4, 3, 977);
                // Three fine blade-carved scrape grooves concentrated toward the outer rim
                double g1 = Math.exp(-Math.pow((v - 0.88) * 14.0, 2.0));
                double g2 = Math.exp(-Math.pow((v - 0.62) * 12.0, 2.0)) * 0.72;
                double g3 = Math.exp(-Math.pow((v - 0.36) * 10.0, 2.0)) * 0.45;
                double grooves = Math.max(g1, Math.max(g2, g3));
                double radialEnv = smoothstep(0.06, 0.28, v) * (1.0 - smoothstep(0.92, 1.0, v));
                double val = Math.clamp(grooves * (0.45 + 0.55 * grain) * (0.55 + 0.45 * fbm) * radialEnv, 0.0, 1.0);
                out[y * size + x] = (float) val;
            }
        }
    }

    /**
     * Thick inward-gradient impact shockwave ring ({@code u}: circumference, {@code v}: inner 0 -> outer 1):
     * razor-bright outer leading crest smoothly graduating inward into textured scorched earth.
     */
    private static void fillInwardShockRing(float[] out, int size) {
        for (int y = 0; y < size; y++) {
            double v = (y + 0.5) / size; // 0 inner fade -> 1 sharp outer edge
            for (int x = 0; x < size; x++) {
                double u = (x + 0.5) / size;
                double turb = tileableFbm(u * 4.0, v * 2.0, 4, 3, 1033);
                double outerCrest = smoothstep(0.76, 0.93, v) * (1.0 - smoothstep(0.96, 1.0, v));
                double inwardGradient = Math.pow(smoothstep(0.04, 0.90, v), 1.35) * (1.0 - smoothstep(0.95, 1.0, v));
                double waveBand = inwardGradient * (0.48 + 0.52 * turb);
                double val = Math.clamp(outerCrest * 0.98 + waveBand * 0.82, 0.0, 1.0);
                out[y * size + x] = (float) val;
            }
        }
    }

    private static double tileableFbm(double u, double v, int basePeriod, int octaves, int seed) {
        double sum = 0.0;
        double amp = 0.5;
        double norm = 0.0;
        int period = basePeriod;
        for (int o = 0; o < octaves; o++) {
            sum += amp * tileableValueNoise(u * period, v * period, period, period, seed + o * 31);
            norm += amp;
            amp *= 0.5;
            period *= 2;
        }
        return sum / norm;
    }

    private static double tileableValueNoise(double x, double y, int px, int py, int seed) {
        int x0 = Math.floorMod((int) Math.floor(x), px);
        int y0 = Math.floorMod((int) Math.floor(y), py);
        int x1 = (x0 + 1) % px;
        int y1 = (y0 + 1) % py;
        double fx = x - Math.floor(x);
        double fy = y - Math.floor(y);
        double sx = fx * fx * (3.0 - 2.0 * fx);
        double sy = fy * fy * (3.0 - 2.0 * fy);
        double n00 = hash01(x0, y0, seed);
        double n10 = hash01(x1, y0, seed);
        double n01 = hash01(x0, y1, seed);
        double n11 = hash01(x1, y1, seed);
        double nx0 = n00 + (n10 - n00) * sx;
        double nx1 = n01 + (n11 - n01) * sx;
        return nx0 + (nx1 - nx0) * sy;
    }

    private static double hash01(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1442695041;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= (h >>> 16);
        return (h & 0x00FFFFFF) / (double) 0x01000000;
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double t = Math.clamp((x - edge0) / Math.max(1.0e-6, edge1 - edge0), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }
}
