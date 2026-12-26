package dev.mobarena.fullmod.vfx.core;

import dev.mobarena.fullmod.vfx.math.ColorGradient;
import dev.mobarena.fullmod.vfx.math.FloatCurve;
import dev.mobarena.fullmod.vfx.mesh.VfxMesh;
import dev.mobarena.fullmod.vfx.render.VfxTextures;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/**
 * Immutable definition of a single renderable layer inside a composite {@link VfxInstance}.
 * Combines a 3D {@link VfxMesh}, blend state, grayscale/color textures, UV scroll/tiling,
 * noise dissolve curve, soft edge fade, HDR multiplier, transform curves, and optional bone locator.
 */
public final class VfxLayer {
    private final VfxMesh mesh;
    private final VfxBlendMode blendMode;
    private final Identifier mainTexture;
    private final Identifier noiseTexture;
    private final float startDelay;
    private final float duration;
    private final Vec3 localOffset;
    private final Vec3 localRotationDeg;
    private final boolean billboard;
    private final boolean colorTextureMode;
    private final FloatCurve scaleX;
    private final FloatCurve scaleY;
    private final FloatCurve scaleZ;
    private final ColorGradient colorGradient;
    private final FloatCurve dissolveCurve;
    private final float dissolveSoftness;
    private final float uvTileU;
    private final float uvTileV;
    private final float mainScrollU;
    private final float mainScrollV;
    private final float noiseScrollU;
    private final float noiseScrollV;
    private final float edgeFadeU;
    private final float edgeFadeV;
    private final float radialSoftEdge;
    private final float erodeRimGlow;
    private final float hdrMultiplier;
    private final float spinDegPerSec;
    private final String boneLocator;

    private VfxLayer(Builder b) {
        this.mesh = b.mesh;
        this.blendMode = b.blendMode;
        this.mainTexture = b.mainTexture;
        this.noiseTexture = b.noiseTexture;
        this.startDelay = Math.max(0.0F, b.startDelay);
        this.duration = Math.max(0.01F, b.duration);
        this.localOffset = b.localOffset;
        this.localRotationDeg = b.localRotationDeg;
        this.billboard = b.billboard;
        this.colorTextureMode = b.colorTextureMode;
        this.scaleX = b.scaleX;
        this.scaleY = b.scaleY;
        this.scaleZ = b.scaleZ;
        this.colorGradient = b.colorGradient;
        this.dissolveCurve = b.dissolveCurve;
        this.dissolveSoftness = Math.max(0.005F, b.dissolveSoftness);
        this.uvTileU = b.uvTileU;
        this.uvTileV = b.uvTileV;
        this.mainScrollU = b.mainScrollU;
        this.mainScrollV = b.mainScrollV;
        this.noiseScrollU = b.noiseScrollU;
        this.noiseScrollV = b.noiseScrollV;
        this.edgeFadeU = b.edgeFadeU;
        this.edgeFadeV = b.edgeFadeV;
        this.radialSoftEdge = b.radialSoftEdge;
        this.erodeRimGlow = b.erodeRimGlow;
        this.hdrMultiplier = b.hdrMultiplier;
        this.spinDegPerSec = b.spinDegPerSec;
        this.boneLocator = b.boneLocator;
    }

    public static Builder builder(VfxMesh mesh) {
        return new Builder(mesh);
    }

    public VfxMesh mesh() { return mesh; }
    public VfxBlendMode blendMode() { return blendMode; }
    public Identifier mainTexture() { return mainTexture; }
    public Identifier noiseTexture() { return noiseTexture; }
    public float startDelay() { return startDelay; }
    public float duration() { return duration; }
    public float endTime() { return startDelay + duration; }
    public Vec3 localOffset() { return localOffset; }
    public Vec3 localRotationDeg() { return localRotationDeg; }
    public boolean billboard() { return billboard; }
    public boolean colorTextureMode() { return colorTextureMode; }
    public FloatCurve scaleX() { return scaleX; }
    public FloatCurve scaleY() { return scaleY; }
    public FloatCurve scaleZ() { return scaleZ; }
    public ColorGradient colorGradient() { return colorGradient; }
    public FloatCurve dissolveCurve() { return dissolveCurve; }
    public float dissolveSoftness() { return dissolveSoftness; }
    public float uvTileU() { return uvTileU; }
    public float uvTileV() { return uvTileV; }
    public float mainScrollU() { return mainScrollU; }
    public float mainScrollV() { return mainScrollV; }
    public float noiseScrollU() { return noiseScrollU; }
    public float noiseScrollV() { return noiseScrollV; }
    public float edgeFadeU() { return edgeFadeU; }
    public float edgeFadeV() { return edgeFadeV; }
    public float radialSoftEdge() { return radialSoftEdge; }
    public float erodeRimGlow() { return erodeRimGlow; }
    public float hdrMultiplier() { return hdrMultiplier; }
    public float spinDegPerSec() { return spinDegPerSec; }
    public String boneLocator() { return boneLocator; }

    public boolean activeAt(float instanceAge) {
        return instanceAge >= startDelay && instanceAge <= startDelay + duration;
    }

    public float normalizedAge(float instanceAge) {
        return Math.clamp((instanceAge - startDelay) / duration, 0.0F, 1.0F);
    }

    public static final class Builder {
        private final VfxMesh mesh;
        private VfxBlendMode blendMode = VfxBlendMode.ADDITIVE;
        private Identifier mainTexture = VfxTextures.RADIAL_GLOW;
        private Identifier noiseTexture = VfxTextures.NOISE_PERLIN;
        private float startDelay = 0.0F;
        private float duration = 0.5F;
        private Vec3 localOffset = Vec3.ZERO;
        private Vec3 localRotationDeg = Vec3.ZERO;
        private boolean billboard = false;
        private boolean colorTextureMode = false;
        private FloatCurve scaleX = FloatCurve.constant(1.0F);
        private FloatCurve scaleY = FloatCurve.constant(1.0F);
        private FloatCurve scaleZ = FloatCurve.constant(1.0F);
        private ColorGradient colorGradient = ColorGradient.solid(0xFFFFFF, 1.0F);
        private FloatCurve dissolveCurve = FloatCurve.constant(0.0F);
        private float dissolveSoftness = 0.12F;
        private float uvTileU = 1.0F;
        private float uvTileV = 1.0F;
        private float mainScrollU = 0.0F;
        private float mainScrollV = 0.0F;
        private float noiseScrollU = 0.0F;
        private float noiseScrollV = 0.0F;
        private float edgeFadeU = 0.0F;
        private float edgeFadeV = 0.0F;
        private float radialSoftEdge = 0.0F;
        private float erodeRimGlow = 0.45F;
        private float hdrMultiplier = 1.0F;
        private float spinDegPerSec = 0.0F;
        private String boneLocator = null;

        private Builder(VfxMesh mesh) {
            if (mesh == null) throw new IllegalArgumentException("mesh must not be null");
            this.mesh = mesh;
        }

        public Builder blend(VfxBlendMode mode) { this.blendMode = mode; return this; }
        public Builder mainTexture(Identifier tex) { this.mainTexture = tex; return this; }
        public Builder noiseTexture(Identifier tex) { this.noiseTexture = tex; return this; }
        public Builder timing(float startDelay, float duration) { this.startDelay = startDelay; this.duration = duration; return this; }
        public Builder offset(double x, double y, double z) { this.localOffset = new Vec3(x, y, z); return this; }
        public Builder rotationDeg(double pitch, double yaw, double roll) { this.localRotationDeg = new Vec3(pitch, yaw, roll); return this; }
        public Builder billboard(boolean billboard) { this.billboard = billboard; return this; }
        public Builder colorTextureMode(boolean colorMode) { this.colorTextureMode = colorMode; return this; }
        public Builder uniformScale(FloatCurve curve) { this.scaleX = curve; this.scaleY = curve; this.scaleZ = curve; return this; }
        public Builder uniformScale(float s) { return uniformScale(FloatCurve.constant(s)); }
        public Builder scale(float x, float y, float z) {
            this.scaleX = FloatCurve.constant(x);
            this.scaleY = FloatCurve.constant(y);
            this.scaleZ = FloatCurve.constant(z);
            return this;
        }
        public Builder scaleCurves(FloatCurve x, FloatCurve y, FloatCurve z) {
            this.scaleX = x; this.scaleY = y; this.scaleZ = z; return this;
        }
        public Builder color(ColorGradient gradient) { this.colorGradient = gradient; return this; }
        public Builder dissolve(FloatCurve curve) { this.dissolveCurve = curve; return this; }
        public Builder dissolveSoftness(float softness) { this.dissolveSoftness = softness; return this; }
        public Builder uvTiling(float u, float v) { this.uvTileU = u; this.uvTileV = v; return this; }
        public Builder uvScroll(float mainU, float mainV, float noiseU, float noiseV) {
            this.mainScrollU = mainU; this.mainScrollV = mainV;
            this.noiseScrollU = noiseU; this.noiseScrollV = noiseV;
            return this;
        }
        public Builder edgeFade(float u, float v) { this.edgeFadeU = u; this.edgeFadeV = v; return this; }
        public Builder radialSoftEdge(float width) { this.radialSoftEdge = width; return this; }
        public Builder erodeRimGlow(float glow) { this.erodeRimGlow = glow; return this; }
        public Builder hdr(float multiplier) { this.hdrMultiplier = multiplier; return this; }
        public Builder spinDegPerSec(float degPerSec) { this.spinDegPerSec = degPerSec; return this; }
        public Builder boneLocator(String boneName) { this.boneLocator = boneName; return this; }

        public VfxLayer build() {
            return new VfxLayer(this);
        }
    }
}
