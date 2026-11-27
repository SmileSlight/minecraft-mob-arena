package dev.mobarena.fullmod.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;

/** Concept costumes and mount meshes baked at the normal player attachment points. */
final class HumanoidCostumes {
    private static final JsonObject MESHES = load();

    private HumanoidCostumes() {}

    static boolean has(String style) {
        return "skeleton".equals(style) || (!style.endsWith("_mount") && MESHES.has(style));
    }

    static Identifier texture(String style) {
        return Identifier.fromNamespaceAndPath("mobarena", "textures/entity/costume/" + style + ".png");
    }

    static ModelPart bake(String style) {
        if (style.equals("skeleton")) return SkeletonArcherCostume.bake();
        JsonObject shape = MESHES.getAsJsonObject(style);
        if (shape == null) throw new IllegalArgumentException("Unknown costume: " + style);

        var mesh = new MeshDefinition();
        var parts = new HashMap<String, PartDefinition>();
        for (var entry : shape.getAsJsonObject("bones").entrySet()) {
            String name = entry.getKey();
            var bone = entry.getValue().getAsJsonObject();
            var parentName = bone.get("parent");
            PartDefinition parent = parentName.isJsonNull() ? mesh.getRoot() : parts.get(parentName.getAsString());
            if (parent == null) throw new IllegalStateException("Missing parent of " + style + "/" + name);

            var cubes = CubeListBuilder.create();
            for (var value : bone.getAsJsonArray("boxes")) {
                var row = value.getAsJsonArray();
                cubes.texOffs(row.get(0).getAsInt(), row.get(1).getAsInt())
                        .addBox(row.get(2).getAsFloat(), row.get(3).getAsFloat(), row.get(4).getAsFloat(),
                                row.get(5).getAsFloat(), row.get(6).getAsFloat(), row.get(7).getAsFloat());
            }
            var offset = bone.getAsJsonArray("offset");
            var rotation = bone.getAsJsonArray("rotation");
            var pose = PartPose.offsetAndRotation(offset.get(0).getAsFloat(), offset.get(1).getAsFloat(),
                    offset.get(2).getAsFloat(), radians(rotation.get(0).getAsFloat()),
                    radians(rotation.get(1).getAsFloat()), radians(rotation.get(2).getAsFloat()));
            parts.put(name, parent.addOrReplaceChild(name, cubes, pose));
        }
        return LayerDefinition.create(mesh, shape.get("width").getAsInt(), shape.get("height").getAsInt()).bakeRoot();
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
            return new Gson().fromJson(reader, JsonObject.class);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot load costume meshes", exception);
        }
    }
}
