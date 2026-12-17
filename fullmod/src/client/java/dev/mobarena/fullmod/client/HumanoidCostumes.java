package dev.mobarena.fullmod.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.List;
import java.util.ArrayList;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import java.util.ArrayDeque;
import java.util.function.Function;

/** Concept costumes and mount meshes baked at the normal player attachment points. */
final class HumanoidCostumes {
    // Keep individual meshes independent of the legacy, generated atlas. Humanoids have
    // a separate emission mask; creature meshes label their own per-cuboid material passes.
    private static final Set<String> ARTICULATED = Set.of("evoker", "illusioner", "witch", "bogged", "parched",
            "vindicator", "husk", "zombie_villager", "giant", "creaking", "vex");
    private static final Set<String> CREATURES = Set.of("hoglin", "zoglin", "camel_husk", "zombie_horse",
            "endermite", "breeze", "shulker", "zombie_nautilus");
    private static final JsonObject MESHES = load();
    private static final java.util.Map<String, AABB> VISUAL_BOUNDS = new HashMap<>();
    private static final java.util.Map<String, Double> VISUAL_RADII = new HashMap<>();
    record RenderPass(String id, boolean translucent, boolean emissive) {}
    private static final java.util.Map<String, List<RenderPass>> RENDER_PASSES = new HashMap<>();
    private record SocketBind(float x, float y, float middleZ, float tipZ, List<String> chain) {}
    private static final Map<String, SocketBind> SOCKETS = new HashMap<>();

    private HumanoidCostumes() {}

    static boolean has(String style) {
        return "skeleton".equals(style) || (!style.endsWith("_mount") && MESHES.has(style));
    }

    static boolean monster(String style) {
        JsonObject shape = MESHES.has(style) ? MESHES.getAsJsonObject(style) : null;
        return shape != null && shape.has("rig") && shape.get("rig").getAsString().equals("monster");
    }

    static boolean articulatedCostume(String style) {
        return style != null && ARTICULATED.contains(style);
    }

    static float previewScale(String style) {
        JsonObject shape = MESHES.has(style) ? MESHES.getAsJsonObject(style) : null;
        return shape != null && shape.has("previewScale") ? shape.get("previewScale").getAsFloat() : 1;
    }

    static AABB visualBounds(String style) {
        if (style == null || !MESHES.has(style) || !MESHES.get(style).isJsonObject()) return null;
        JsonObject shape = MESHES.getAsJsonObject(style);
        // Legacy humanoids have no metadata. Keep their vanilla culling instead of treating them as monsters.
        if (!shape.has("visualBounds") || !shape.get("visualBounds").isJsonArray()) return null;
        return VISUAL_BOUNDS.computeIfAbsent(style, key -> {
            var rows = shape.getAsJsonArray("visualBounds");
            if (rows.size() != 2 || !rows.get(0).isJsonArray() || !rows.get(1).isJsonArray()) return null;
            var low = rows.get(0).getAsJsonArray(); var high = rows.get(1).getAsJsonArray();
            if (low.size() != 3 || high.size() != 3) return null;
            double x0=low.get(0).getAsDouble(),y0=low.get(1).getAsDouble(),z0=low.get(2).getAsDouble();
            double x1=high.get(0).getAsDouble(),y1=high.get(1).getAsDouble(),z1=high.get(2).getAsDouble();
            if (!Double.isFinite(x0+y0+z0+x1+y1+z1) || x0>x1 || y0>y1 || z0>z1) return null;
            return new AABB(x0/16,(24-y1)/16,z0/16,x1/16,(24-y0)/16,z1/16);
        });
    }

    /** Rotation-safe radius about the author model origin; computed once, never traversed during frustum tests. */
    static double visualRadius(String style) {
        if (visualBounds(style) == null) return 0;
        return VISUAL_RADII.computeIfAbsent(style, key -> {
            JsonObject bones = MESHES.getAsJsonObject(key).getAsJsonObject("bones");
            var paths = new HashMap<String, Double>();
            double radius = 0;
            for (var entry : bones.entrySet()) {
                JsonObject bone = entry.getValue().getAsJsonObject();
                var parent = bone.get("parent"); var offset = bone.getAsJsonArray("offset");
                double x=offset.get(0).getAsDouble(),y=offset.get(1).getAsDouble(),z=offset.get(2).getAsDouble();
                double path = (parent.isJsonNull() ? 0 : paths.getOrDefault(parent.getAsString(),0.0)) + Math.sqrt(x*x+y*y+z*z);
                paths.put(entry.getKey(),path);
                if (bone.getAsJsonArray("boxes").isEmpty()) continue;
                double extent = dev.mobarena.fullmod.client.rig.RigSocketRegistry.boneBounds(bone).radius();
                // Current ornament swell is <=1.29. Rotations preserve each chain length.
                radius = Math.max(radius, path + 1.35 * extent);
            }
            return radius/16;
        });
    }

    static Vector3f anatomyPoint(String style, Function<String, ModelPart> parts, boolean tip, String... candidates) {
        var bones = MESHES.getAsJsonObject(style).getAsJsonObject("bones");
        String selected = null;
        for (String candidate : candidates) if (bones.has(candidate)
                && !bones.getAsJsonObject(candidate).getAsJsonArray("boxes").isEmpty()) { selected = candidate; break; }
        if (selected == null) return null;
        String name = selected;
        SocketBind bind = SOCKETS.computeIfAbsent(style + "/" + name, unused -> socketBind(bones, name));
        var point = new Vector3f(bind.x, bind.y, tip ? bind.tipZ : bind.middleZ);
        var stack = new PoseStack();
        for (String bone : bind.chain) {
            ModelPart part = parts.apply(bone);
            if (part != null) part.translateAndRotate(stack);
        }
        return stack.last().pose().transformPosition(point);
    }

    private static SocketBind socketBind(JsonObject bones, String selected) {
        var bounds = dev.mobarena.fullmod.client.rig.RigSocketRegistry.boneBounds(bones.getAsJsonObject(selected));
        // The bee carries its sting to the rear (+Z), opposite to a forward-facing mouth or blade.
        boolean rear = selected.equals("stinger") || selected.startsWith("tail_") || selected.startsWith("spinneret");
        var chain = new ArrayDeque<String>();
        String node = selected;
        while (node != null) {
            chain.addFirst(node);
            var parent = bones.getAsJsonObject(node).get("parent");
            node = parent.isJsonNull() ? null : parent.getAsString();
        }
        return new SocketBind((bounds.minX() + bounds.maxX()) / 32, (bounds.minY() + bounds.maxY()) / 32,
                (bounds.minZ() + bounds.maxZ()) / 32, (rear ? bounds.maxZ() : bounds.minZ()) / 16,
                List.copyOf(chain));
    }

    static Identifier texture(String style) {
        return Identifier.fromNamespaceAndPath("mobarena", "textures/entity/costume/" + style + ".png");
    }

    static List<RenderPass> renderPasses(String style) {
        return RENDER_PASSES.computeIfAbsent(style, key -> {
            JsonObject shape = MESHES.getAsJsonObject(key);
            if (shape == null || !shape.has("renderPasses")) return List.of(new RenderPass("", false, false));
            var result = new ArrayList<RenderPass>();
            for (var value : shape.getAsJsonArray("renderPasses")) {
                var pass = value.getAsJsonObject();
                result.add(new RenderPass(pass.get("id").getAsString(), pass.get("blend").getAsString().equals("translucent"),
                        pass.has("emissive") && pass.get("emissive").getAsBoolean()));
            }
            if (result.isEmpty() || result.size() > 4) throw new IllegalStateException("Invalid costume passes: " + key);
            return List.copyOf(result);
        });
    }

    static ModelPart bake(String style) {
        return bake(style, "");
    }

    static ModelPart bake(String style, String passId) {
        if (style.equals("skeleton")) {
            if (passId.isEmpty() && dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig.enabled("skeleton")) {
                return dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig.bakeSkeletonArcher(SkeletonArcherCostume.mesh());
            }
            return SkeletonArcherCostume.bake();
        }
        if (ShyvanaDragonMesh.handles(style)) return ShyvanaDragonMesh.bake(style, passId);
        JsonObject shape = MESHES.getAsJsonObject(style);
        if (shape == null) throw new IllegalArgumentException("Unknown costume: " + style);
        if (passId.isEmpty() && !monster(style)
                && dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig.enabled(style)) {
            return dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig.bake(shape, style);
        }

        JsonObject selected = null;
        if (!passId.isEmpty()) {
            for (var value : shape.getAsJsonArray("renderPasses")) {
                var pass = value.getAsJsonObject();
                if (pass.get("id").getAsString().equals(passId)) { selected = pass.getAsJsonObject("boxes"); break; }
            }
            if (selected == null) throw new IllegalArgumentException("Unknown costume pass: " + style + "/" + passId);
        }
        var bones = shape.getAsJsonObject("bones");
        Set<String> retained = new HashSet<>();
        if (selected != null) for (String name : selected.keySet()) {
            String node = name;
            while (node != null && retained.add(node)) {
                var parent = bones.getAsJsonObject(node).get("parent");
                node = parent.isJsonNull() ? null : parent.getAsString();
            }
        }

        var mesh = new MeshDefinition();
        var parts = new HashMap<String, PartDefinition>();
        var shaped = new HashMap<String, Map<Integer, JsonArray>>();
        for (var entry : bones.entrySet()) {
            String name = entry.getKey();
            if (selected != null && !retained.contains(name)) continue;
            var bone = entry.getValue().getAsJsonObject();
            var parentName = bone.get("parent");
            PartDefinition parent = parentName.isJsonNull() ? mesh.getRoot() : parts.get(parentName.getAsString());
            if (parent == null) throw new IllegalStateException("Missing parent of " + style + "/" + name);

            var cubes = CubeListBuilder.create();
            Set<Integer> indices = null;
            if (selected != null) {
                indices = new HashSet<>();
                if (selected.has(name)) for (var index : selected.getAsJsonArray(name)) indices.add(index.getAsInt());
            }
            var boxes = bone.getAsJsonArray("boxes");
            var corners = bone.getAsJsonObject("corners");
            int bakedIndex = 0;
            for (int index = 0; index < boxes.size(); index++) {
                if (indices != null && !indices.contains(index)) continue;
                var row = boxes.get(index).getAsJsonArray();
                cubes.texOffs(row.get(0).getAsInt(), row.get(1).getAsInt())
                        .addBox(row.get(2).getAsFloat(), row.get(3).getAsFloat(), row.get(4).getAsFloat(),
                                row.get(5).getAsFloat(), row.get(6).getAsFloat(), row.get(7).getAsFloat());
                if (corners != null && corners.has(Integer.toString(index)))
                    shaped.computeIfAbsent(name, ignored -> new HashMap<>())
                            .put(bakedIndex, corners.getAsJsonArray(Integer.toString(index)));
                bakedIndex++;
            }
            var offset = bone.getAsJsonArray("offset");
            var rotation = bone.getAsJsonArray("rotation");
            var pose = PartPose.offsetAndRotation(offset.get(0).getAsFloat(), offset.get(1).getAsFloat(),
                    offset.get(2).getAsFloat(), radians(rotation.get(0).getAsFloat()),
                    radians(rotation.get(1).getAsFloat()), radians(rotation.get(2).getAsFloat()));
            parts.put(name, parent.addOrReplaceChild(name, cubes, pose));
        }
        var root = LayerDefinition.create(mesh, shape.get("width").getAsInt(), shape.get("height").getAsInt()).bakeRoot();
        if (!shaped.isEmpty()) root.visit(new PoseStack(), (pose, path, index, cube) -> {
            var bone = shaped.get(path.substring(path.lastIndexOf('/') + 1));
            if (bone != null && bone.containsKey(index)) shapeFaces(cube, bone.get(index));
        });
        return root;
    }

    /** Keep the baked face winding and atlas UVs while fitting the six native quads to their authored corners. */
    private static void shapeFaces(ModelPart.Cube cube, JsonArray corners) {
        if (corners.size() != 8) throw new IllegalArgumentException("Expected eight costume mesh corners");
        var points = new Vector3f[8];
        for (int i = 0; i < points.length; i++) {
            var p = corners.get(i).getAsJsonArray();
            if (p.size() != 3) throw new IllegalArgumentException("Expected three costume corner coordinates");
            points[i] = new Vector3f(p.get(0).getAsFloat(), p.get(1).getAsFloat(), p.get(2).getAsFloat());
            if (!points[i].isFinite()) throw new IllegalArgumentException("Non-finite costume corner");
        }
        for (int faceIndex = 0; faceIndex < cube.polygons.length; faceIndex++) {
            var face = cube.polygons[faceIndex];
            var vertices = face.vertices();
            for (int j = 0; j < vertices.length; j++) {
                var v = vertices[j];
                int corner = (v.x() == cube.maxX ? 4 : 0) | (v.y() == cube.maxY ? 2 : 0)
                        | (v.z() == cube.maxZ ? 1 : 0);
                var p = points[corner];
                vertices[j] = new ModelPart.Vertex(p.x, p.y, p.z, v.u(), v.v());
            }
            // Crossed diagonals sum both triangle areas, including faces tapered to a single triangle.
            var normal = diagonal(vertices[0], vertices[2]).cross(diagonal(vertices[1], vertices[3]));
            if (normal.lengthSquared() > 0) normal.normalize();
            else normal.set(face.normal()); // A fully collapsed end cap produces no fragments.
            cube.polygons[faceIndex] = new ModelPart.Polygon(vertices, normal);
        }
    }

    private static Vector3f diagonal(ModelPart.Vertex from, ModelPart.Vertex to) {
        return new Vector3f(to.x() - from.x(), to.y() - from.y(), to.z() - from.z());
    }

    static void animate(ModelPart root, float age, BonePose action) {
        ModelPart body = root.getChild("body");
        float flex = Math.clamp(Math.abs(action.body().pitch()) + action.weight() * .35F, 0, .7F);
        animateOrnament(body, "ornament_left", 1, age, flex);
        animateOrnament(body, "ornament_right", -1, age, flex);
        if (body.hasChild("tail_base")) {
            ModelPart tail = body.getChild("tail_base");
            tail.yRot += (float) Math.sin(age * .15F) * .13F + action.body().yaw() * flex * .22F;
            tail.xRot -= flex * .22F;
        }
    }

    private static void animateOrnament(ModelPart body, String name, int side, float age, float flex) {
        if (!body.hasChild(name)) return;
        ModelPart part = body.getChild(name);
        part.yRot += side * (flex * .32F + (float) Math.sin(age * .17F) * .045F);
        part.xRot -= flex * .25F;
    }

    private static float radians(float degrees) {
        return (float) Math.toRadians(degrees);
    }

    private static JsonObject load() {
        var stream = HumanoidCostumes.class.getResourceAsStream("/assets/mobarena/costume_meshes.json");
        if (stream == null) throw new IllegalStateException("Missing costume meshes");
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            Gson gson = new Gson();
            JsonObject meshes = gson.fromJson(reader, JsonObject.class);
            for (var group : List.of(ARTICULATED, CREATURES)) for (String style : group) {
                String path = "/assets/mobarena/costume_expansion/" + style + ".json";
                var resource = HumanoidCostumes.class.getResourceAsStream(path);
                if (resource == null) throw new IllegalStateException("Missing costume " + path);
                try (var input = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
                    JsonObject mesh = gson.fromJson(input, JsonObject.class);
                    boolean monster = mesh.has("rig") && mesh.get("rig").getAsString().equals("monster");
                    if (monster != CREATURES.contains(style) || meshes.has(style))
                        throw new IllegalStateException("Invalid or duplicate costume " + path);
                    meshes.add(style, mesh);
                }
            }
            for (var entry : meshes.entrySet()) {
                String style = entry.getKey();
                JsonObject shape = entry.getValue().getAsJsonObject();
                var extension = HumanoidCostumes.class.getResourceAsStream(
                        "/assets/mobarena/costume_extensions/" + style + ".json");
                if (extension != null) {
                    try (var extra = new InputStreamReader(extension, StandardCharsets.UTF_8)) {
                        JsonObject patch = gson.fromJson(extra, JsonObject.class);
                        if (patch.has("width")) {
                            shape = patch;
                            entry.setValue(shape);
                        } else {
                            var bones = shape.getAsJsonObject("bones");
                            patch.getAsJsonObject("bones").entrySet().forEach(bone -> bones.add(bone.getKey(), bone.getValue()));
                            if (patch.has("renderPasses")) shape.add("renderPasses", patch.get("renderPasses"));
                        }
                    }
                }
                if (shape.has("rig") && "monster".equals(shape.get("rig").getAsString())) {
                    dev.mobarena.fullmod.client.rig.RigSocketRegistry.bindMonsterSockets(style, shape.getAsJsonObject("bones"));
                }
            }
            return meshes;
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot load costume meshes", exception);
        }
    }
}
