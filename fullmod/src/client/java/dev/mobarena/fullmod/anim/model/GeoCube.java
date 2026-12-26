package dev.mobarena.fullmod.anim.model;

import net.minecraft.world.phys.Vec3;

import java.util.Map;

/**
 * Single cuboid geometry primitive in Blockbench Bedrock pixel units ({@code 16px = 1 block},
 * right-handed Bedrock space where {@code +Y} is up from feet {@code y=0}).
 * Supports box UV, per-face UV, per-cube pivot/rotation, inflate, and UV mirror.
 */
public final class GeoCube {
    public record FaceUv(float u, float v, float uSize, float vSize) {}

    private final Vec3 origin;
    private final Vec3 size;
    private final float inflate;
    private final Vec3 pivot;
    private final Vec3 rotationDeg;
    private final float boxU;
    private final float boxV;
    private final Map<String, FaceUv> faceUvs;
    private final boolean mirror;

    public GeoCube(Vec3 origin, Vec3 size, float inflate, Vec3 pivot, Vec3 rotationDeg,
                   float boxU, float boxV, Map<String, FaceUv> faceUvs, boolean mirror) {
        this.origin = origin == null ? Vec3.ZERO : origin;
        this.size = size == null ? Vec3.ZERO : size;
        this.inflate = inflate;
        this.pivot = pivot == null ? Vec3.ZERO : pivot;
        this.rotationDeg = rotationDeg == null ? Vec3.ZERO : rotationDeg;
        this.boxU = boxU;
        this.boxV = boxV;
        this.faceUvs = faceUvs == null || faceUvs.isEmpty() ? Map.of() : Map.copyOf(faceUvs);
        this.mirror = mirror;
    }

    public static GeoCube box(double ox, double oy, double oz, double sx, double sy, double sz,
                              float u, float v) {
        return new GeoCube(new Vec3(ox, oy, oz), new Vec3(sx, sy, sz), 0.0F,
                Vec3.ZERO, Vec3.ZERO, u, v, Map.of(), false);
    }

    public static GeoCube box(double ox, double oy, double oz, double sx, double sy, double sz,
                              float inflate, float u, float v, boolean mirror) {
        return new GeoCube(new Vec3(ox, oy, oz), new Vec3(sx, sy, sz), inflate,
                Vec3.ZERO, Vec3.ZERO, u, v, Map.of(), mirror);
    }

    public Vec3 origin() { return origin; }
    public Vec3 size() { return size; }
    public float inflate() { return inflate; }
    public Vec3 pivot() { return pivot; }
    public Vec3 rotationDeg() { return rotationDeg; }
    public float boxU() { return boxU; }
    public float boxV() { return boxV; }
    public Map<String, FaceUv> faceUvs() { return faceUvs; }
    public boolean hasPerFaceUv() { return !faceUvs.isEmpty(); }
    public boolean mirror() { return mirror; }
}
