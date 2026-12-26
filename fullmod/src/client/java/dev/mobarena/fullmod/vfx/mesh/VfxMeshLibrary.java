package dev.mobarena.fullmod.vfx.mesh;

import java.util.ArrayList;
import java.util.List;

/**
 * Procedural unit-scale 3D VFX mesh library with clean normalized {@code [0, 1]} UVs:
 * {@link #QUAD_XZ}, {@link #QUAD_XY}, {@link #CYLINDER_OPEN}, {@link #RING_XZ},
 * {@link #SPHERE}, {@link #HEMISPHERE}, and {@link #CONE_OPEN}.
 */
public final class VfxMeshLibrary {
    public static final VfxMesh QUAD_XZ = buildQuadXz();
    public static final VfxMesh QUAD_XY = buildQuadXy();
    public static final VfxMesh CYLINDER_OPEN = buildCylinderOpen(16);
    public static final VfxMesh RING_XZ = buildRingXz(0.30F, 0.50F, 24);
    public static final VfxMesh SPHERE = buildSphere(12, 16, false);
    public static final VfxMesh HEMISPHERE = buildSphere(8, 16, true);
    public static final VfxMesh CONE_OPEN = buildConeOpen(16);
    public static final VfxMesh SHARP_RING_XZ = buildRingXz(0.435F, 0.50F, 40);
    public static final VfxMesh RING_SCRATCH_XZ = buildRingXz(0.68F, 1.00F, 44);
    public static final VfxMesh GRADIENT_RING_XZ = buildRingXz(0.36F, 1.00F, 44);
    public static final VfxMesh SLASH_CRESCENT_360 = buildCrescentArc(0.28F, 1.00F, (float) Math.toRadians(335.0), 48);
    public static final VfxMesh SLASH_CRESCENT_RIM = buildCrescentArc(0.91F, 1.00F, (float) Math.toRadians(325.0), 44);
    public static final VfxMesh PARRY_ARC_WALL = buildParryArc(1.24F, 0.08F, 1.62F, (float) Math.toRadians(132.0), 28);
    public static final VfxMesh TAPERED_SWORD_QI = buildTaperedSwordQi(18);
    public static final VfxMesh HELICAL_RIBBON_Z = buildHelicalRibbonZ(44, 2.6F, 0.36F, 0.072F);
    public static final VfxMesh CYLINDER_WALL_Y = buildCylinderWallY(36);

    private VfxMeshLibrary() {}

    /** Flat horizontal decal centered at (0,0,0), X in [-0.5, 0.5], Z in [-0.5, 0.5], UV in [0, 1]. */
    private static VfxMesh buildQuadXz() {
        List<VfxMesh.Vertex> v = List.of(
                new VfxMesh.Vertex(-0.5F, 0.0F, -0.5F, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F),
                new VfxMesh.Vertex( 0.5F, 0.0F, -0.5F, 1.0F, 0.0F, 0.0F, 1.0F, 0.0F),
                new VfxMesh.Vertex( 0.5F, 0.0F,  0.5F, 1.0F, 1.0F, 0.0F, 1.0F, 0.0F),
                new VfxMesh.Vertex(-0.5F, 0.0F,  0.5F, 0.0F, 1.0F, 0.0F, 1.0F, 0.0F)
        );
        return new VfxMesh("QUAD_XZ", v, new int[]{0, 1, 2, 0, 2, 3});
    }

    /** Vertical / camera-facing billboard quad centered at (0,0,0), X/Y in [-0.5, 0.5], UV in [0, 1]. */
    private static VfxMesh buildQuadXy() {
        List<VfxMesh.Vertex> v = List.of(
                new VfxMesh.Vertex(-0.5F, -0.5F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F),
                new VfxMesh.Vertex( 0.5F, -0.5F, 0.0F, 1.0F, 0.0F, 0.0F, 0.0F, 1.0F),
                new VfxMesh.Vertex( 0.5F,  0.5F, 0.0F, 1.0F, 1.0F, 0.0F, 0.0F, 1.0F),
                new VfxMesh.Vertex(-0.5F,  0.5F, 0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 1.0F)
        );
        return new VfxMesh("QUAD_XY", v, new int[]{0, 1, 2, 0, 2, 3});
    }

    /**
     * Open-ended cylinder along +Z (z from 0.0 to 1.0), radius 0.5, {@code segments} radial divisions.
     * {@code u} wraps circumference [0, 1]; {@code v} runs along length [0, 1].
     */
    private static VfxMesh buildCylinderOpen(int segments) {
        List<VfxMesh.Vertex> verts = new ArrayList<>((segments + 1) * 2);
        int[] indices = new int[segments * 6];
        for (int i = 0; i <= segments; i++) {
            float u = (float) i / segments;
            double angle = u * Math.PI * 2.0;
            float nx = (float) Math.cos(angle);
            float ny = (float) Math.sin(angle);
            float x = nx * 0.5F;
            float y = ny * 0.5F;
            verts.add(new VfxMesh.Vertex(x, y, 0.0F, u, 0.0F, nx, ny, 0.0F));
            verts.add(new VfxMesh.Vertex(x, y, 1.0F, u, 1.0F, nx, ny, 0.0F));
        }
        int p = 0;
        for (int i = 0; i < segments; i++) {
            int i0 = i * 2;
            int i1 = i0 + 1;
            int i2 = i0 + 2;
            int i3 = i0 + 3;
            indices[p++] = i0; indices[p++] = i2; indices[p++] = i3;
            indices[p++] = i0; indices[p++] = i3; indices[p++] = i1;
        }
        return new VfxMesh("CYLINDER_OPEN", verts, indices);
    }

    /** Flat annulus on XZ plane: innerRadius -> outerRadius, {@code u} around [0, 1], {@code v} inner->outer [0, 1]. */
    private static VfxMesh buildRingXz(float innerRadius, float outerRadius, int segments) {
        List<VfxMesh.Vertex> verts = new ArrayList<>((segments + 1) * 2);
        int[] indices = new int[segments * 6];
        for (int i = 0; i <= segments; i++) {
            float u = (float) i / segments;
            double angle = u * Math.PI * 2.0;
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            verts.add(new VfxMesh.Vertex(cos * innerRadius, 0.0F, sin * innerRadius, u, 0.0F, 0.0F, 1.0F, 0.0F));
            verts.add(new VfxMesh.Vertex(cos * outerRadius, 0.0F, sin * outerRadius, u, 1.0F, 0.0F, 1.0F, 0.0F));
        }
        int p = 0;
        for (int i = 0; i < segments; i++) {
            int i0 = i * 2;
            int i1 = i0 + 1;
            int i2 = i0 + 2;
            int i3 = i0 + 3;
            indices[p++] = i0; indices[p++] = i1; indices[p++] = i3;
            indices[p++] = i0; indices[p++] = i3; indices[p++] = i2;
        }
        return new VfxMesh("RING_XZ", verts, indices);
    }

    /** UV Sphere or upper Hemisphere, radius 0.5. */
    private static VfxMesh buildSphere(int stacks, int slices, boolean hemisphere) {
        List<VfxMesh.Vertex> verts = new ArrayList<>((stacks + 1) * (slices + 1));
        int[] indices = new int[stacks * slices * 6];
        double maxPhi = hemisphere ? Math.PI * 0.5 : Math.PI;
        for (int s = 0; s <= stacks; s++) {
            float v = (float) s / stacks;
            double phi = v * maxPhi;
            float y = (float) Math.cos(phi);
            float r = (float) Math.sin(phi);
            for (int i = 0; i <= slices; i++) {
                float u = (float) i / slices;
                double theta = u * Math.PI * 2.0;
                float nx = r * (float) Math.cos(theta);
                float nz = r * (float) Math.sin(theta);
                verts.add(new VfxMesh.Vertex(nx * 0.5F, y * 0.5F, nz * 0.5F, u, v, nx, y, nz));
            }
        }
        int stride = slices + 1;
        int p = 0;
        for (int s = 0; s < stacks; s++) {
            for (int i = 0; i < slices; i++) {
                int a = s * stride + i;
                int b = a + 1;
                int c = a + stride;
                int d = c + 1;
                indices[p++] = a; indices[p++] = c; indices[p++] = d;
                indices[p++] = a; indices[p++] = d; indices[p++] = b;
            }
        }
        return new VfxMesh(hemisphere ? "HEMISPHERE" : "SPHERE", verts, indices);
    }

    /** Tapered funnel cone along +Z (z=0 narrow tip r=0.06 -> z=1 mouth r=0.5) for cones, wind gusts, blasts. */
    private static VfxMesh buildConeOpen(int segments) {
        List<VfxMesh.Vertex> verts = new ArrayList<>((segments + 1) * 2);
        int[] indices = new int[segments * 6];
        for (int i = 0; i <= segments; i++) {
            float u = (float) i / segments;
            double angle = u * Math.PI * 2.0;
            float nx = (float) Math.cos(angle);
            float ny = (float) Math.sin(angle);
            verts.add(new VfxMesh.Vertex(nx * 0.06F, ny * 0.06F, 0.0F, u, 0.0F, nx, ny, 0.0F));
            verts.add(new VfxMesh.Vertex(nx * 0.50F, ny * 0.50F, 1.0F, u, 1.0F, nx, ny, 0.0F));
        }
        int p = 0;
        for (int i = 0; i < segments; i++) {
            int i0 = i * 2;
            int i1 = i0 + 1;
            int i2 = i0 + 2;
            int i3 = i0 + 3;
            indices[p++] = i0; indices[p++] = i2; indices[p++] = i3;
            indices[p++] = i0; indices[p++] = i3; indices[p++] = i1;
        }
        return new VfxMesh("CONE_OPEN", verts, indices);
    }

    /** Builds a custom horizontal ground sector/arc mesh for melee slash sweeps (angle in radians around +Z). */
    public static VfxMesh buildSlashArc(float innerRadius, float outerRadius, float arcRadians, int segments) {
        List<VfxMesh.Vertex> verts = new ArrayList<>((segments + 1) * 2);
        int[] indices = new int[segments * 6];
        float start = -arcRadians * 0.5F;
        for (int i = 0; i <= segments; i++) {
            float u = (float) i / segments;
            double a = start + u * arcRadians;
            float sin = (float) Math.sin(a);
            float cos = (float) Math.cos(a);
            verts.add(new VfxMesh.Vertex(sin * innerRadius, 0.0F, cos * innerRadius, u, 0.0F, 0.0F, 1.0F, 0.0F));
            verts.add(new VfxMesh.Vertex(sin * outerRadius, 0.0F, cos * outerRadius, u, 1.0F, 0.0F, 1.0F, 0.0F));
        }
        int p = 0;
        for (int i = 0; i < segments; i++) {
            int i0 = i * 2;
            int i1 = i0 + 1;
            int i2 = i0 + 2;
            int i3 = i0 + 3;
            indices[p++] = i0; indices[p++] = i1; indices[p++] = i3;
            indices[p++] = i0; indices[p++] = i3; indices[p++] = i2;
        }
        return new VfxMesh("SLASH_ARC", verts, indices);
    }

    /**
     * Tapered sweeping crescent arc mesh on XZ plane: sharp crescent tip at head ({@code u = 1}),
     * broad mid-belly, and wispy narrowing tail ({@code u = 0}).
     */
    public static VfxMesh buildCrescentArc(float minInnerRadius, float outerRadius, float arcRadians, int segments) {
        List<VfxMesh.Vertex> verts = new ArrayList<>((segments + 1) * 2);
        int[] indices = new int[segments * 6];
        float start = -arcRadians * 0.5F;
        float maxBand = Math.max(0.02F, outerRadius - minInnerRadius);
        for (int i = 0; i <= segments; i++) {
            float u = (float) i / segments;
            double a = start + u * arcRadians;
            float sin = (float) Math.sin(a);
            float cos = (float) Math.cos(a);
            // Asymmetric crescent belly: full outer radius=1.00 for exact hitbox alignment, tapering cleanly to sharp tip & wispy tail
            float leadTaper = (float) Math.pow(Math.max(0.0F, 1.0F - u), 0.42);
            float tailTaper = (float) Math.pow(Math.max(0.0F, u), 0.58);
            float belly = Math.clamp(leadTaper * tailTaper * 2.45F, 0.05F, 1.0F);
            float rOut = outerRadius;
            float rIn = Math.max(0.08F, rOut - maxBand * belly);
            verts.add(new VfxMesh.Vertex(sin * rIn, 0.0F, cos * rIn, u, 0.0F, 0.0F, 1.0F, 0.0F));
            verts.add(new VfxMesh.Vertex(sin * rOut, 0.0F, cos * rOut, u, 1.0F, 0.0F, 1.0F, 0.0F));
        }
        int p = 0;
        for (int i = 0; i < segments; i++) {
            int i0 = i * 2;
            int i1 = i0 + 1;
            int i2 = i0 + 2;
            int i3 = i0 + 3;
            indices[p++] = i0; indices[p++] = i1; indices[p++] = i3;
            indices[p++] = i0; indices[p++] = i3; indices[p++] = i2;
        }
        return new VfxMesh("SLASH_CRESCENT", verts, indices);
    }

    /** Curved vertical parry barrier arc facing +Z: {@code u} sweeps across width, {@code v} runs bottom -> top. */
    public static VfxMesh buildParryArc(float radius, float yBottom, float yTop, float arcRadians, int segments) {
        List<VfxMesh.Vertex> verts = new ArrayList<>((segments + 1) * 2);
        int[] indices = new int[segments * 6];
        float start = -arcRadians * 0.5F;
        for (int i = 0; i <= segments; i++) {
            float u = (float) i / segments;
            double a = start + u * arcRadians;
            float sin = (float) Math.sin(a);
            float cos = (float) Math.cos(a);
            // Subtle curved crest: taller in center of parry shield, sleek taper toward outer wings
            float crest = 0.72F + 0.28F * (float) Math.sin(u * Math.PI);
            float y0 = yBottom + (1.0F - crest) * 0.14F;
            float y1 = yBottom + (yTop - yBottom) * crest;
            float rMid = radius * (0.94F + 0.06F * crest);
            verts.add(new VfxMesh.Vertex(sin * rMid, y0, cos * rMid, u, 0.0F, sin, 0.0F, cos));
            verts.add(new VfxMesh.Vertex(sin * rMid, y1, cos * rMid, u, 1.0F, sin, 0.0F, cos));
        }
        int p = 0;
        for (int i = 0; i < segments; i++) {
            int i0 = i * 2;
            int i1 = i0 + 1;
            int i2 = i0 + 2;
            int i3 = i0 + 3;
            indices[p++] = i0; indices[p++] = i2; indices[p++] = i3;
            indices[p++] = i0; indices[p++] = i3; indices[p++] = i1;
        }
        return new VfxMesh("PARRY_ARC_WALL", verts, indices);
    }

    /**
     * Single sleek conical sword-qi spindle along +Z ({@code z in [0, 1]}):
     * tapered narrow tail at z=0, widest sleek shoulder at z=0.68, razor spear tip at z=1.0.
     */
    public static VfxMesh buildTaperedSwordQi(int segments) {
        float[] zStops = {0.0F, 0.22F, 0.52F, 0.72F, 0.90F, 1.0F};
        float[] rStops = {0.025F, 0.22F, 0.42F, 0.46F, 0.18F, 0.004F};
        int rings = zStops.length;
        List<VfxMesh.Vertex> verts = new ArrayList<>(rings * (segments + 1));
        int[] indices = new int[(rings - 1) * segments * 6];
        for (int r = 0; r < rings; r++) {
            float z = zStops[r];
            float rad = rStops[r];
            for (int i = 0; i <= segments; i++) {
                float u = (float) i / segments;
                double ang = u * Math.PI * 2.0;
                float nx = (float) Math.cos(ang);
                float ny = (float) Math.sin(ang);
                verts.add(new VfxMesh.Vertex(nx * rad, ny * rad, z, u, z, nx, ny, 0.0F));
            }
        }
        int stride = segments + 1;
        int p = 0;
        for (int r = 0; r < rings - 1; r++) {
            for (int i = 0; i < segments; i++) {
                int a = r * stride + i;
                int b = a + 1;
                int c = a + stride;
                int d = c + 1;
                indices[p++] = a; indices[p++] = b; indices[p++] = d;
                indices[p++] = a; indices[p++] = d; indices[p++] = c;
            }
        }
        return new VfxMesh("TAPERED_SWORD_QI", verts, indices);
    }

    /** 3D helical wind-pressure ribbon spiralling around +Z ({@code z in [0.04, 0.96]}) tapering into front tip. */
    public static VfxMesh buildHelicalRibbonZ(int segments, float turns, float baseRadius, float ribbonHalfWidth) {
        List<VfxMesh.Vertex> verts = new ArrayList<>((segments + 1) * 2);
        int[] indices = new int[segments * 6];
        for (int i = 0; i <= segments; i++) {
            float t = (float) i / segments;
            float z = 0.04F + t * 0.92F;
            double ang = t * turns * Math.PI * 2.0;
            float env = (float) Math.sin(t * Math.PI);
            float rad = baseRadius * (0.22F + 0.78F * env) * (1.0F - 0.35F * t);
            float w = ribbonHalfWidth * (0.35F + 0.65F * env);
            float cos = (float) Math.cos(ang);
            float sin = (float) Math.sin(ang);
            float cx = cos * rad;
            float cy = sin * rad;
            // Ribbon tilted tangentially along helix for crisp readability from both overhead & side angles
            float dx = -sin * w * 0.65F;
            float dy = cos * w * 0.65F;
            float dz = w * 0.75F;
            verts.add(new VfxMesh.Vertex(cx - dx, cy - dy, z - dz, t, 0.0F, cos, sin, 0.0F));
            verts.add(new VfxMesh.Vertex(cx + dx, cy + dy, z + dz, t, 1.0F, cos, sin, 0.0F));
        }
        int p = 0;
        for (int i = 0; i < segments; i++) {
            int i0 = i * 2;
            int i1 = i0 + 1;
            int i2 = i0 + 2;
            int i3 = i0 + 3;
            indices[p++] = i0; indices[p++] = i2; indices[p++] = i3;
            indices[p++] = i0; indices[p++] = i3; indices[p++] = i1;
        }
        return new VfxMesh("HELICAL_RIBBON_Z", verts, indices);
    }

    /** Unit-radius open vertical cylinder wall along +Y ({@code y in [0, 1]}, radius 1.0) for duel curtains & mist. */
    public static VfxMesh buildCylinderWallY(int segments) {
        List<VfxMesh.Vertex> verts = new ArrayList<>((segments + 1) * 2);
        int[] indices = new int[segments * 6];
        for (int i = 0; i <= segments; i++) {
            float u = (float) i / segments;
            double ang = u * Math.PI * 2.0;
            float cos = (float) Math.cos(ang);
            float sin = (float) Math.sin(ang);
            verts.add(new VfxMesh.Vertex(cos, 0.0F, sin, u, 0.0F, cos, 0.0F, sin));
            verts.add(new VfxMesh.Vertex(cos, 1.0F, sin, u, 1.0F, cos, 0.0F, sin));
        }
        int p = 0;
        for (int i = 0; i < segments; i++) {
            int i0 = i * 2;
            int i1 = i0 + 1;
            int i2 = i0 + 2;
            int i3 = i0 + 3;
            indices[p++] = i0; indices[p++] = i2; indices[p++] = i3;
            indices[p++] = i0; indices[p++] = i3; indices[p++] = i1;
        }
        return new VfxMesh("CYLINDER_WALL_Y", verts, indices);
    }
}
