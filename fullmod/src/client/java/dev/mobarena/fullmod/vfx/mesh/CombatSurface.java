package dev.mobarena.fullmod.vfx.mesh;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** Local +Z is the accepted forward vector. X and Z scales are supplied by the live
 * field, so aim direction, cast range and owner size never enter the mesh cache. */
public final class CombatSurface {
    private static final int MAX_SURFACES = 256;
    private static final LinkedHashMap<Key, VfxMesh> SHAPES = new LinkedHashMap<>(64, .75f, true);

    private CombatSurface() {}

    /** U follows the length of lines and strips. A line has half-width 1 and a strip
     * has full width 1. A box is centered with half-extents 1, suitable for cross arms.
     * Forward boxes use a line with half the configured width or a center shifted by L/2.
     * Radial masks retain their Cartesian UVs across clipped sectors and annuli. */
    public static synchronized VfxMesh shape(String shape, float angleDegrees, float innerRatio,
                                              float rimWidth, float[] uv, boolean transpose) {
        if (uv != null && uv.length != 4) throw new IllegalArgumentException("Expected four UV endpoints");
        String kind = switch (shape) {
            case "sphere", "ellipse" -> "round";
            case "sector" -> "cone";
            default -> shape;
        };
        float angle = kind.equals("cone") ? (angleDegrees == 0 ? 70 : angleDegrees) : 360;
        if (!(angle > 0 && angle <= 360)) throw new IllegalArgumentException("Invalid sector angle");
        float inner = kind.equals("ring") || kind.equals("cone") ? innerRatio : 0;
        if (!(inner >= 0 && inner < 1)) throw new IllegalArgumentException("Invalid inner radius");
        float rim = switch (kind) {
            case "round", "cone", "ring" -> rimWidth == 0 ? 1 : rimWidth;
            default -> 1;
        };
        if (!(rim > 0 && rim <= 2.5f)) throw new IllegalArgumentException("Invalid rim width");
        if (angle == 360 && inner == 0 && (kind.equals("ring") || kind.equals("cone"))) kind = "round";
        // Copy the UV values into the key, since authoring tools can reuse the same float[].
        var key = new Key(kind, angle, inner, rim, transpose, uv == null ? 0 : uv[0],
                uv == null ? 0 : uv[1], uv == null ? 1 : uv[2], uv == null ? 1 : uv[3]);
        VfxMesh mesh = SHAPES.get(key);
        if (mesh == null) {
            mesh = switch (kind) {
                case "line", "box" -> key.rectangle();
                case "ring", "cone" -> key.radial();
                default -> VfxSurface.of(kind, uv, transpose, rim);
            };
            if (SHAPES.size() >= MAX_SURFACES) SHAPES.pollFirstEntry();
            SHAPES.put(key, mesh);
        }
        return mesh;
    }

    public static VfxMesh strip(float[] uv, boolean transpose) {
        return shape("strip", 0, 0, 1, uv, transpose);
    }

    private record Key(String kind, float angle, float inner, float rim, boolean transpose,
                       float u0, float v0, float u1, float v1) {
        private VfxMesh.Vertex point(float x, float z, float u, float v) {
            return new VfxMesh.Vertex(x, 0, z,
                    u0 + (u1 - u0) * (transpose ? v : u),
                    v0 + (v1 - v0) * (transpose ? u : v), 0, 1, 0);
        }

        private VfxMesh rectangle() {
            boolean line = kind.equals("line");
            var vertices = line
                    ? List.of(point(-1, 0, 0, 0), point(-1, 1, 1, 0),
                              point(1, 1, 1, 1), point(1, 0, 0, 1))
                    : List.of(point(-1, -1, 0, 1), point(-1, 1, 0, 0),
                              point(1, 1, 1, 0), point(1, -1, 1, 1));
            return new VfxMesh(line ? "LINE" : "BOX", vertices, new int[]{0, 1, 2, 0, 2, 3});
        }

        private VfxMesh radial() {
            // Even subdivisions include both the precise forward endpoint and both sector edges.
            int segments = 2 * (int) Math.ceil(angle / 10.0);
            float seam = 1 - rim / 3;
            boolean stretched = rim != 1 && inner < seam;
            float[] radii = stretched ? new float[]{inner, seam, 1} : new float[]{inner, 1};
            int stride = segments + 1;
            var vertices = new ArrayList<VfxMesh.Vertex>(stride * radii.length);
            int[] indices = new int[segments * ((radii.length - 1) * 6 - (inner == 0 ? 3 : 0))];
            int k = 0;
            for (int band = 0; band < radii.length; band++) {
                float r = radii[band];
                // Preserve the same rim stretch as VfxSurface without moving either gameplay edge.
                float maskR = r < seam ? r * (2f / 3) / seam : 1 - (1 - r) / rim;
                for (int i = 0; i <= segments; i++) {
                    double radians = Math.toRadians(angle * ((double) i / segments - .5));
                    float x = (float) Math.sin(radians), z = (float) Math.cos(radians);
                    int a = vertices.size();
                    vertices.add(point(x * r, z * r, .5f + .5f * x * maskR, .5f - .5f * z * maskR));
                    if (band == 0 || i == 0) continue;
                    indices[k++] = a - stride - 1;
                    indices[k++] = a - 1;
                    indices[k++] = a;
                    if (radii[band - 1] != 0) {
                        indices[k++] = a - stride - 1;
                        indices[k++] = a;
                        indices[k++] = a - stride;
                    }
                }
            }
            return new VfxMesh(kind.equals("ring") ? "RING" : "CONE", vertices, indices);
        }
    }
}
