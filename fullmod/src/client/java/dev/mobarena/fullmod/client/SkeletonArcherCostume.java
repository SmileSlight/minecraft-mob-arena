package dev.mobarena.fullmod.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Archer-specific mesh with articulated elbows attached to the player rig. */
public final class SkeletonArcherCostume {
    private static final JsonObject MESH = load();
    public static final float ELBOW_Y = MESH.getAsJsonObject("bones").getAsJsonObject("left_forearm")
            .getAsJsonArray("pivot").get(1).getAsFloat();

    private SkeletonArcherCostume() {}

    public static JsonObject mesh() {
        return MESH;
    }

    public static float forearmPitch(float shoulderPitch) {
        return Math.clamp(-(float)Math.PI / 2 - shoulderPitch, -1.43F, 0);
    }

    public static Quaternionf bowRotation(Quaternionf forearmRotation, float restingYaw) {
        var back = forearmRotation.transform(new Vector3f(0, -1, 0)).normalize();
        // A double cross projects vertical onto the normal plane without cancellation.
        var cross = new Vector3f(0, 1, 0).cross(back);
        if (cross.lengthSquared() < 1.0e-6F) cross.set(0, 0, 1).cross(back);
        cross.normalize();
        var stave = new Vector3f(back).cross(cross).normalize();
        return new Matrix3f().setColumn(0, cross).setColumn(1, stave).setColumn(2, back)
                .getNormalizedRotation(new Quaternionf()).rotateY(restingYaw);
    }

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
