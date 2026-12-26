package dev.mobarena.fullmod.vfx.mesh;

import java.util.List;

/**
 * Immutable triangle-indexed 3D mesh container storing vertex positions, UVs, and normals.
 * Unit-scale procedural meshes are created once in {@link VfxMeshLibrary} and reused across all VFX layers.
 */
public final class VfxMesh {
    public record Vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz) {}

    private final String name;
    private final Vertex[] vertices;
    private final int[] triangleIndices;

    public VfxMesh(String name, List<Vertex> vertices, int[] triangleIndices) {
        if (triangleIndices.length % 3 != 0) {
            throw new IllegalArgumentException("Triangle index count must be divisible by 3: " + name);
        }
        this.name = name;
        this.vertices = vertices.toArray(Vertex[]::new);
        this.triangleIndices = triangleIndices.clone();
    }

    public String name() { return name; }
    public int vertexCount() { return vertices.length; }
    public int triangleCount() { return triangleIndices.length / 3; }
    public int indexCount() { return triangleIndices.length; }
    public Vertex vertex(int index) { return vertices[index]; }
    public int index(int i) { return triangleIndices[i]; }
}
