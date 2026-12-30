package dev.mobarena.fullmod.vfx.mesh;

import java.util.ArrayList;
import java.util.List;

import static dev.mobarena.fullmod.vfx.mesh.VfxMeshLibrary.*;

/** Texture coordinates and unit extents for authored masks. Radial surfaces stop at R=1,
 * projectile surfaces at Z=1. Rescaled UVs compensate for transparent atlas padding. */
public final class VfxSurface {
    private static final VfxMesh ROUND = round(1);
    private static final VfxMesh RIPOSTE_RIBBON = unitWidth(HELICAL_RIBBON_Z);
    private static final VfxMesh STRIP = new VfxMesh("STRIP", List.of(
            new VfxMesh.Vertex(-.5f, 0, 0, 0, 0, 0, 1, 0),
            new VfxMesh.Vertex( .5f, 0, 0, 0, 1, 0, 1, 0),
            new VfxMesh.Vertex( .5f, 0, 1, 1, 1, 0, 1, 0),
            new VfxMesh.Vertex(-.5f, 0, 1, 1, 0, 0, 1, 0)
    ), new int[]{0, 1, 2, 0, 2, 3});
    private static final VfxMesh CROSS_BEAM = buildCrossBeam();
    private static final VfxMesh UNIT_CYLINDER_Z = buildTubeZ(20, 1.0f, 1.0f);
    private static final VfxMesh UNIT_FUNNEL_Z = buildTubeZ(20, 0.14f, 1.0f);
    private static final VfxMesh UNIT_DOME_Y = buildUnitSphere(10, 24, true);
    private static final VfxMesh UNIT_SPHERE = buildUnitSphere(12, 20, false);
    private static final VfxMesh CURTAIN_Z = buildCurtainZ();

    private VfxSurface() {}

    /** True for meshes authored along local +Z whose continuous spin should roll around +Z (never helicopter-sweep around +Y). */
    public static boolean isAxialZ(VfxMesh mesh) {
        if (mesh == null) return false;
        return switch (mesh.name()) {
            case "HELICAL_RIBBON_Z", "CYLINDER_Z", "FUNNEL_Z", "CROSS_BEAM", "TAPERED_SWORD_QI" -> true;
            default -> false;
        };
    }

    public static VfxMesh of(String name, float[] uv, boolean transpose, float rimWidth) {
        return of(name, 360f, 0.55f, uv, transpose, rimWidth);
    }

    public static VfxMesh of(String name, float angleDeg, float innerRatio, float[] uv, boolean transpose, float rimWidth) {
        if ("cone".equals(name) || "sector".equals(name)) {
            return CombatSurface.shape("cone", angleDeg <= 0 ? 75f : angleDeg, Math.clamp(innerRatio, 0f, 0.95f),
                    rimWidth <= 0 ? 1f : rimWidth, uv, transpose);
        }
        if ("ring".equals(name)) {
            return CombatSurface.shape("ring", 360f, Math.clamp(innerRatio <= 0 ? 0.55f : innerRatio, 0.05f, 0.96f),
                    rimWidth <= 0 ? 1f : rimWidth, uv, transpose);
        }
        if ("line".equals(name) || "box".equals(name)) {
            return CombatSurface.shape(name, 360f, 0f, 1f, uv, transpose);
        }
        if (rimWidth != 1 && (!"round".equals(name) || !(rimWidth > 0 && rimWidth <= 2.5f)))
            throw new IllegalArgumentException("Invalid radial rim width for " + name);
        VfxMesh mesh = switch (name) {
            case "round" -> rimWidth == 1 ? ROUND : round(rimWidth);
            case "strip" -> STRIP;
            case "sprite" -> QUAD_XY;
            case "ground" -> QUAD_XZ;
            case "guard" -> PARRY_ARC_WALL;
            case "thrust" -> TAPERED_SWORD_QI;
            case "ribbon" -> RIPOSTE_RIBBON;
            case "wall" -> CYLINDER_WALL_Y;
            case "crescent" -> SLASH_CRESCENT_360;
            case "cross_beam" -> CROSS_BEAM;
            case "cylinder" -> UNIT_CYLINDER_Z;
            case "funnel" -> UNIT_FUNNEL_Z;
            case "dome" -> UNIT_DOME_Y;
            case "sphere" -> UNIT_SPHERE;
            case "curtain" -> CURTAIN_Z;
            default -> throw new IllegalArgumentException("Unknown VFX surface " + name);
        };
        if (uv == null && !transpose) return mesh;
        List<VfxMesh.Vertex> vertices = new ArrayList<>(mesh.vertexCount());
        for (int i = 0; i < mesh.vertexCount(); i++) {
            var v = mesh.vertex(i);
            float x = transpose ? v.v() : v.u(), y = transpose ? v.u() : v.v();
            if (uv != null) {
                x = uv[0] + (uv[2] - uv[0]) * x;
                y = uv[1] + (uv[3] - uv[1]) * y;
            }
            vertices.add(new VfxMesh.Vertex(v.x(), v.y(), v.z(), x, y, v.nx(), v.ny(), v.nz()));
        }
        int[] indices = new int[mesh.indexCount()];
        for (int i = 0; i < indices.length; i++) indices[i] = mesh.index(i);
        return new VfxMesh(mesh.name(), vertices, indices);
    }

    /**
     * Volumetric 3D vertical flame/rain corridor along +Z (x in [-1, 1], y in [0, 1], z in [0, 1]).
     * Combines left/right outer vertical walls, an inner center ridge wall, and diagonal cross-planes
     * with u along +Z and v from base (0) to top (1) so rising fire walls and falling arrow curtains
     * have genuine 3D height from any MOBA camera angle.
     */
    private static VfxMesh buildCurtainZ() {
        List<VfxMesh.Vertex> verts = new ArrayList<>(20);
        int[] indices = new int[30];
        float[][] planes = {
                {-0.92f, 0f, -0.92f, 1f},  // Left vertical wall
                { 0.92f, 0f,  0.92f, 1f},  // Right vertical wall
                { 0.00f, 0f,  0.00f, 1f},  // Center vertical spine wall
                {-0.78f, 0f,  0.52f, 1f},  // Inward-tilted left flame tongue
                { 0.78f, 0f, -0.52f, 1f},  // Inward-tilted right flame tongue
        };
        int p = 0;
        for (int i = 0; i < planes.length; i++) {
            float x0 = planes[i][0], y0 = planes[i][1], x1 = planes[i][2], y1 = planes[i][3];
            int base = verts.size();
            verts.add(new VfxMesh.Vertex(x0, y0, 0f, 0f, 0f, 1f, 0f, 0f));
            verts.add(new VfxMesh.Vertex(x0, y0, 1f, 1f, 0f, 1f, 0f, 0f));
            verts.add(new VfxMesh.Vertex(x1, y1, 1f, 1f, 1f, 1f, 0f, 0f));
            verts.add(new VfxMesh.Vertex(x1, y1, 0f, 0f, 1f, 1f, 0f, 0f));
            indices[p++] = base; indices[p++] = base + 1; indices[p++] = base + 2;
            indices[p++] = base; indices[p++] = base + 2; indices[p++] = base + 3;
        }
        return new VfxMesh("CURTAIN_Z", verts, indices);
    }

    /** Orthogonal XZ + YZ intersecting planes along +Z (x,y in [-1, 1], z in [0, 1]; u along +Z, v across width). */
    private static VfxMesh buildCrossBeam() {
        List<VfxMesh.Vertex> v = List.of(
                new VfxMesh.Vertex(-1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f),
                new VfxMesh.Vertex( 1f, 0f, 0f, 0f, 1f, 0f, 1f, 0f),
                new VfxMesh.Vertex( 1f, 0f, 1f, 1f, 1f, 0f, 1f, 0f),
                new VfxMesh.Vertex(-1f, 0f, 1f, 1f, 0f, 0f, 1f, 0f),
                new VfxMesh.Vertex(0f, -1f, 0f, 0f, 0f, 1f, 0f, 0f),
                new VfxMesh.Vertex(0f,  1f, 0f, 0f, 1f, 1f, 0f, 0f),
                new VfxMesh.Vertex(0f,  1f, 1f, 1f, 1f, 1f, 0f, 0f),
                new VfxMesh.Vertex(0f, -1f, 1f, 1f, 0f, 1f, 0f, 0f)
        );
        return new VfxMesh("CROSS_BEAM", v, new int[]{0, 1, 2, 0, 2, 3, 4, 5, 6, 4, 6, 7});
    }

    /** Open 3D tube/funnel along +Z (z in [0, 1]), with u running along +Z so beam textures flow naturally. */
    private static VfxMesh buildTubeZ(int segments, float r0, float r1) {
        List<VfxMesh.Vertex> verts = new ArrayList<>((segments + 1) * 2);
        int[] indices = new int[segments * 6];
        for (int i = 0; i <= segments; i++) {
            float v = (float) i / segments;
            double ang = v * Math.TAU;
            float nx = (float) Math.cos(ang), ny = (float) Math.sin(ang);
            verts.add(new VfxMesh.Vertex(nx * r0, ny * r0, 0f, 0f, v, nx, ny, 0f));
            verts.add(new VfxMesh.Vertex(nx * r1, ny * r1, 1f, 1f, v, nx, ny, 0f));
        }
        int p = 0;
        for (int i = 0; i < segments; i++) {
            int i0 = i * 2, i1 = i0 + 1, i2 = i0 + 2, i3 = i0 + 3;
            indices[p++] = i0; indices[p++] = i2; indices[p++] = i3;
            indices[p++] = i0; indices[p++] = i3; indices[p++] = i1;
        }
        return new VfxMesh(r0 == r1 ? "CYLINDER_Z" : "FUNNEL_Z", verts, indices);
    }

    /** Unit-radius (R=1.0) sphere or upper hemisphere so XZ scale binds 1:1 to gameplay $radius. */
    private static VfxMesh buildUnitSphere(int stacks, int slices, boolean hemisphere) {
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
                double theta = u * Math.TAU;
                float nx = r * (float) Math.cos(theta), nz = r * (float) Math.sin(theta);
                verts.add(new VfxMesh.Vertex(nx, y, nz, u, v, nx, y, nz));
            }
        }
        int stride = slices + 1, p = 0;
        for (int s = 0; s < stacks; s++) {
            for (int i = 0; i < slices; i++) {
                int a = s * stride + i, b = a + 1, c = a + stride, d = c + 1;
                indices[p++] = a; indices[p++] = c; indices[p++] = d;
                indices[p++] = a; indices[p++] = d; indices[p++] = b;
            }
        }
        return new VfxMesh(hemisphere ? "DOME" : "SPHERE", verts, indices);
    }

    // Author the outer wind ribbons against the hit capsule's half-width. The blade stays thin.
    private static VfxMesh unitWidth(VfxMesh source) {
        float extent = 0;
        for (int i = 0; i < source.vertexCount(); i++) extent = Math.max(extent, Math.abs(source.vertex(i).x()));
        var vertices = new ArrayList<VfxMesh.Vertex>(source.vertexCount());
        for (int i = 0; i < source.vertexCount(); i++) {
            var p = source.vertex(i);
            vertices.add(new VfxMesh.Vertex(p.x() / extent, p.y(), p.z(), p.u(), p.v(), p.nx(), p.ny(), p.nz()));
        }
        int[] indices = new int[source.indexCount()];
        for (int i = 0; i < indices.length; i++) indices[i] = source.index(i);
        return new VfxMesh(source.name(), vertices, indices);
    }

    // Cartesian projection, not polar UVs. A painted crescent remains a crescent.
    private static VfxMesh round(float rimWidth) {
        int sides = 72;
        boolean stretch = rimWidth != 1;
        List<VfxMesh.Vertex> vertices = new ArrayList<>((stretch ? 2 : 1) * sides + 1);
        vertices.add(new VfxMesh.Vertex(0, 0, 0, .5f, .5f, 0, 1, 0));
        // Stretch only the outer third of the painted mask inward. The actual boundary
        // remains at radius 1 and the center is continuous, even on a partial crescent.
        if (stretch) addContour(vertices, sides, 1 - rimWidth / 3, 2f / 3);
        addContour(vertices, sides, 1, 1);
        int[] indices = new int[(stretch ? 9 : 3) * sides];
        int k = 0;
        for (int i = 0; i < sides; i++) {
            int a = 1 + i, b = 1 + (i + 1) % sides;
            indices[k++] = 0; indices[k++] = a; indices[k++] = b;
            if (stretch) {
                indices[k++] = a; indices[k++] = a + sides; indices[k++] = b + sides;
                indices[k++] = a; indices[k++] = b + sides; indices[k++] = b;
            }
        }
        return new VfxMesh("ROUND", vertices, indices);
    }

    private static void addContour(List<VfxMesh.Vertex> vertices, int sides, float radius, float maskRadius) {
        for (int i = 0; i < sides; i++) {
            double angle = Math.TAU * i / sides;
            float x = (float) Math.sin(angle), z = (float) Math.cos(angle);
            vertices.add(new VfxMesh.Vertex(x * radius, 0, z * radius,
                    .5f + x * maskRadius * .5f, .5f - z * maskRadius * .5f, 0, 1, 0));
        }
    }
}
