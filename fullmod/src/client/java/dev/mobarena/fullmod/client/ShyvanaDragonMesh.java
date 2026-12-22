package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import org.joml.Vector3f;

/**
 * 1:1 articulated Ender Dragon mesh baked directly from shyvana.glb with Ender Dragon
 * obsidian-violet & luminous amethyst-magenta UV textures and exact Y=24.0 ground contact.
 */
final class ShyvanaDragonMesh {
    private static final String RESOURCE = "/assets/mobarena/ender_dragon_shyvana.bin";

    private record Tri(
            float x0, float y0, float z0, float u0, float v0,
            float x1, float y1, float z1, float u1, float v1,
            float x2, float y2, float z2, float u2, float v2,
            boolean emissive, int firstCorner) {}

    private record BoneData(String name, int parent, float ox, float oy, float oz, List<Tri> tris) {}
    private record Mesh(List<BoneData> bones, DragonSeams.Topology topology) {}

    private static volatile Mesh cached;
    // A root is reused by multiple deferred submissions. Keep only the child
    // parts and that pass's vertex arrays in the value so old roots can expire.
    private static final Map<ModelPart, DragonSeams> SKINS = Collections.synchronizedMap(new WeakHashMap<>());

    private ShyvanaDragonMesh() {}

    static boolean handles(String style) {
        return "ender_dragon".equals(style) || "ender_dragon_grounded".equals(style);
    }

    /** Called after setup of the current pose, never while submitting a future draw. */
    static void weld(ModelPart root) {
        DragonSeams skin = SKINS.get(root);
        if (skin != null) skin.apply();
    }

    static ModelPart bake(String style, String passId) {
        Mesh source = load();
        List<BoneData> bones = source.bones;
        boolean emissiveOnly = "emissive_opaque".equals(passId);
        boolean opaqueOnly = "opaque".equals(passId);

        var mesh = new MeshDefinition();
        var parts = new PartDefinition[bones.size()];
        Map<String, List<Tri>> selectedByBone = new HashMap<>();

        for (int i = 0; i < bones.size(); i++) {
            BoneData b = bones.get(i);
            List<Tri> filtered = new ArrayList<>();
            for (Tri t : b.tris) {
                if (emissiveOnly && !t.emissive) continue;
                if (opaqueOnly && t.emissive) continue;
                filtered.add(t);
            }
            if (!filtered.isEmpty()) selectedByBone.put(b.name, filtered);

            // Pack up to 6 real GLB triangles into each ModelPart.Cube (uses public Cube.polygons[] directly!)
            var cubes = CubeListBuilder.create();
            int boxCount = (filtered.size() + 5) / 6;
            for (int c = 0; c < boxCount; c++) {
                cubes.texOffs(0, 0).addBox(0f, 0f, 0f, 1f, 1f, 1f);
            }
            PartPose pose = PartPose.offset(b.ox, b.oy, b.oz);
            PartDefinition parent = b.parent < 0 ? mesh.getRoot() : parts[b.parent];
            parts[i] = parent.addOrReplaceChild(b.name, cubes, pose);
        }

        // Preserve anatomy sockets expected by DefaultCostumes / PlayerActions (mouth breath, etc.)
        for (int i = 0; i < bones.size(); i++) {
            if ("head".equals(bones.get(i).name)) {
                parts[i].addOrReplaceChild("breath_socket", CubeListBuilder.create(), PartPose.offset(0f, 0.5f, -7.5f));
                break;
            }
        }

        ModelPart root = LayerDefinition.create(mesh, 1024, 1024).bakeRoot();
        var seams = new DragonSeams.Baker(source.topology);
        var degenerate = new ModelPart.Polygon(
                new ModelPart.Vertex[]{
                        new ModelPart.Vertex(0, 0, 0, 0, 0),
                        new ModelPart.Vertex(0, 0, 0, 0, 0),
                        new ModelPart.Vertex(0, 0, 0, 0, 0),
                        new ModelPart.Vertex(0, 0, 0, 0, 0)
                },
                new Vector3f(0, 1, 0)
        );

        root.visit(new PoseStack(), (pose, path, cubeIndex, cube) -> {
            String boneName = path.substring(path.lastIndexOf('/') + 1);
            List<Tri> tris = selectedByBone.get(boneName);
            if (tris == null) return;
            int base = cubeIndex * 6;
            for (int f = 0; f < cube.polygons.length; f++) {
                int ti = base + f;
                if (ti < tris.size()) {
                    Tri t = tris.get(ti);
                    ModelPart.Vertex v0 = new ModelPart.Vertex(t.x0, t.y0, t.z0, t.u0, t.v0);
                    ModelPart.Vertex v1 = new ModelPart.Vertex(t.x1, t.y1, t.z1, t.u1, t.v1);
                    ModelPart.Vertex v2 = new ModelPart.Vertex(t.x2, t.y2, t.z2, t.u2, t.v2);
                    Vector3f e1 = new Vector3f(t.x1 - t.x0, t.y1 - t.y0, t.z1 - t.z0);
                    Vector3f e2 = new Vector3f(t.x2 - t.x0, t.y2 - t.y0, t.z2 - t.z0);
                    Vector3f normal = e1.cross(e2);
                    if (normal.lengthSquared() > 1e-8f) normal.normalize();
                    else normal.set(0, -1, 0);
                    var vertices = new ModelPart.Vertex[]{v0, v1, v2, v2};
                    cube.polygons[f] = new ModelPart.Polygon(vertices, normal);
                    seams.face(t.firstCorner, vertices, normal);
                } else {
                    cube.polygons[f] = degenerate;
                }
            }
        });

        SKINS.put(root, seams.bind(root));
        return root;
    }

    private static Mesh load() {
        Mesh existing = cached;
        if (existing != null) return existing;
        synchronized (ShyvanaDragonMesh.class) {
            if (cached != null) return cached;
            var stream = ShyvanaDragonMesh.class.getResourceAsStream(RESOURCE);
            if (stream == null) throw new IllegalStateException("Missing " + RESOURCE);
            try (var in = new DataInputStream(new BufferedInputStream(stream, 65536))) {
                byte[] magic = in.readNBytes(4);
                if (magic.length != 4 || magic[0] != 'S' || magic[1] != 'H' || magic[2] != 'Y' || magic[3] != 'V')
                    throw new IllegalStateException("Invalid Shyvana mesh magic");
                int version = in.readUnsignedShort();
                if (version != 1) throw new IllegalStateException("Unsupported Shyvana mesh version: " + version);
                int boneCount = in.readUnsignedShort();
                List<BoneData> bones = new ArrayList<>(boneCount);
                var seams = new DragonSeams.Builder(boneCount);
                for (int i = 0; i < boneCount; i++) {
                    int nameLen = in.readUnsignedByte();
                    String name = new String(in.readNBytes(nameLen), StandardCharsets.UTF_8);
                    int parent = in.readShort();
                    float ox = in.readFloat(), oy = in.readFloat(), oz = in.readFloat();
                    seams.bone(i, name, parent, ox, oy, oz);
                    int triCount = in.readInt();
                    List<Tri> tris = new ArrayList<>(triCount);
                    for (int t = 0; t < triCount; t++) {
                        float x0 = in.readFloat(), y0 = in.readFloat(), z0 = in.readFloat(), u0 = in.readFloat(), v0 = in.readFloat();
                        float x1 = in.readFloat(), y1 = in.readFloat(), z1 = in.readFloat(), u1 = in.readFloat(), v1 = in.readFloat();
                        float x2 = in.readFloat(), y2 = in.readFloat(), z2 = in.readFloat(), u2 = in.readFloat(), v2 = in.readFloat();
                        boolean em = in.readUnsignedByte() != 0;
                        int first = seams.corner(i, x0, y0, z0);
                        seams.corner(i, x1, y1, z1);
                        seams.corner(i, x2, y2, z2);
                        tris.add(new Tri(x0, y0, z0, u0, v0, x1, y1, z1, u1, v1, x2, y2, z2, u2, v2, em, first));
                    }
                    bones.add(new BoneData(name, parent, ox, oy, oz, List.copyOf(tris)));
                }
                cached = new Mesh(List.copyOf(bones), seams.build());
                return cached;
            } catch (IOException e) {
                throw new IllegalStateException("Failed to load " + RESOURCE, e);
            }
        }
    }
}
