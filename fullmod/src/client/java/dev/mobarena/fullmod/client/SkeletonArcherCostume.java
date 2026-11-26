package dev.mobarena.fullmod.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Archer-specific mesh baked onto the six existing player joints. */
final class SkeletonArcherCostume {
    private static final JsonObject MESH = load();

    private SkeletonArcherCostume() {}

    static ModelPart bake() {
        var mesh = new MeshDefinition();
        Map<String, PartDefinition> parts = new HashMap<>();
        for (var entry : MESH.getAsJsonObject("bones").entrySet()) {
            JsonObject bone = entry.getValue().getAsJsonObject();
            var cubes = CubeListBuilder.create();
            for (var value : bone.getAsJsonArray("boxes")) {
                var box = value.getAsJsonArray();
                cubes.texOffs(box.get(0).getAsInt(), box.get(1).getAsInt())
                        .addBox(box.get(2).getAsFloat(), box.get(3).getAsFloat(), box.get(4).getAsFloat(),
                                box.get(5).getAsFloat(), box.get(6).getAsFloat(), box.get(7).getAsFloat());
            }
            var pivot = bone.getAsJsonArray("pivot");
            var rotation = bone.getAsJsonArray("rotation");
            PartPose pose = PartPose.offsetAndRotation(pivot.get(0).getAsFloat(), pivot.get(1).getAsFloat(),
                    pivot.get(2).getAsFloat(), radians(rotation.get(0).getAsFloat()),
                    radians(rotation.get(1).getAsFloat()), radians(rotation.get(2).getAsFloat()));
            var parentName = bone.get("parent");
            PartDefinition parent = parentName.isJsonNull() ? mesh.getRoot() : parts.get(parentName.getAsString());
            parts.put(entry.getKey(), parent.addOrReplaceChild(entry.getKey(), cubes, pose));
        }
        return LayerDefinition.create(mesh, MESH.get("width").getAsInt(), MESH.get("height").getAsInt()).bakeRoot();
    }

    private static float radians(float degrees) {
        return (float)Math.toRadians(degrees);
    }

    private static JsonObject load() {
        var stream = SkeletonArcherCostume.class.getResourceAsStream("/assets/mobarena/skeleton_archer.json");
        if (stream == null) throw new IllegalStateException("Missing skeleton archer geometry");
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, JsonObject.class);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot load skeleton archer geometry", exception);
        }
    }
}
