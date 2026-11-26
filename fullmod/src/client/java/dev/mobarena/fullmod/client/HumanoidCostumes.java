package dev.mobarena.fullmod.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.client.BonePose.Joint;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;

/** Player-sized armor, modeled at the normal arm and leg pivots. */
final class HumanoidCostumes {
    // The author tool paints these tiles in the same order. Each tile holds a complete box UV net.
    private enum Material { CLOTH, PLATE, TRIM, ACCENT, MASK, EYE, DARK, SECONDARY }

    private record Design(String helmet, String chest, String back, String weight) {}

    private static final Map<String, Design> DESIGNS = load();

    private HumanoidCostumes() {}

    static boolean has(String style) { return DESIGNS.containsKey(style); }

    static Identifier texture(String style) {
        return Identifier.fromNamespaceAndPath("mobarena", "textures/entity/costume/" + style + ".png");
    }

    static ModelPart bake(String style) {
        Design design = DESIGNS.get(style);
        var mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", head(design.helmet), PartPose.ZERO)
                .addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition body = root.addOrReplaceChild("body", chest(design.chest, design.weight), PartPose.ZERO);
        back(body, design.back);
        for (int side : new int[] {-1, 1}) {
            String name = side < 0 ? "right" : "left";
            root.addOrReplaceChild(name + "_arm", arm(side, design.weight), PartPose.offset(side * 5, 2, 0));
            root.addOrReplaceChild(name + "_leg", leg(design.weight), PartPose.offset(side * 1.9F, 12, 0));
        }
        return LayerDefinition.create(mesh, 192, 48).bakeRoot();
    }

    private static CubeListBuilder head(String shape) {
        var cubes = CubeListBuilder.create();
        box(cubes, Material.DARK, -4.25F, -8.25F, -4.25F, 8.5F, 8.5F, 8.5F);
        box(cubes, Material.PLATE, -4.5F, -8.5F, -4.5F, 9, 2, 9);
        box(cubes, Material.MASK, -3, -6.3F, -4.51F, 6, 5, .75F);
        box(cubes, Material.TRIM, -4.5F, -1.5F, -4.5F, 9, 1.4F, 9);
        if (shape.equals("cyclops")) {
            box(cubes, Material.DARK, -2.1F, -5.9F, -5.4F, 4.2F, 3.5F, 1.2F);
            box(cubes, Material.EYE, -1.35F, -5.4F, -5.6F, 2.7F, 2.25F, 1.1F);
        } else {
            for (int side : new int[] {-1, 1})
                box(cubes, Material.EYE, side * 1.75F - .85F, -5.55F, -5, 1.7F, .85F, .55F);
        }
        switch (shape) {
            case "skull" -> {
                box(cubes, Material.DARK, -.5F, -4.4F, -5, 1, .9F, .6F);
                for (int i = -1; i < 2; i++)
                    box(cubes, Material.TRIM, i * 1.15F - .38F, -2.55F, -5, .76F, 1.15F, .65F);
            }
            case "creeper" -> {
                box(cubes, Material.DARK, -1, -4.5F, -5.05F, 2, 2.65F, .7F);
                box(cubes, Material.DARK, -2, -3.4F, -5.05F, 4, 1.55F, .7F);
            }
            case "antenna", "ear", "horn" -> {
                float height = shape.equals("ear") ? 5 : 3;
                float width = shape.equals("antenna") ? 1 : 1.65F;
                for (int side : new int[] {-1, 1}) {
                    float x = side * 3.25F;
                    box(cubes, Material.TRIM, x - width / 2, -8.4F - height, -.9F, width, height, 2);
                    box(cubes, Material.ACCENT, x + side * .7F - width / 2, -9.2F - height, -.9F, width, 1, 2);
                }
            }
            case "tusk" -> {
                box(cubes, Material.SECONDARY, -2, -4.5F, -5.9F, 4, 2.4F, 1.5F);
                for (int side : new int[] {-1, 1}) {
                    box(cubes, Material.PLATE, side * 5 - 1, -6.5F, -1.5F, 2, 3.6F, 3);
                    box(cubes, Material.TRIM, side * 2.7F - .5F, -3.2F, -6, 1, 2.2F, 1.15F);
                }
            }
            case "hat" -> {
                box(cubes, Material.TRIM, -5.6F, -8.9F, -5.6F, 11.2F, .9F, 11.2F);
                box(cubes, Material.SECONDARY, -3.3F, -10.1F, -3.3F, 6.6F, 1.5F, 6.6F);
            }
            case "crest" -> box(cubes, Material.ACCENT, -1, -11, -3.4F, 2, 3, 5.2F);
            case "spider" -> {
                for (int side : new int[] {-1, 1})
                    box(cubes, Material.EYE, side * 2.5F - .7F, -4.35F, -5, 1.4F, .8F, .55F);
            }
            default -> box(cubes, Material.ACCENT, -.65F, -7.4F, -4.83F, 1.3F, 1.15F, .5F);
        }
        return cubes;
    }

    private static CubeListBuilder chest(String shape, String weight) {
        var cubes = CubeListBuilder.create();
        boolean heavy = weight.equals("heavy");
        float width = heavy ? 9 : weight.equals("light") ? 7.6F : 8;
        box(cubes, Material.CLOTH, -width / 2, 0, -2, width, 12, 4);
        box(cubes, Material.PLATE, -width / 2 - .2F, .3F, -2.4F, width + .4F, 7, 4.8F);
        box(cubes, Material.TRIM, -width / 2 - .2F, 9.3F, -2.35F, width + .4F, 1.45F, 4.7F);
        box(cubes, Material.ACCENT, -.9F, 9.15F, -2.8F, 1.8F, 1.75F, .75F);
        switch (shape) {
            case "ribs", "stripes" -> {
                boolean ribs = shape.equals("ribs");
                for (int i = 0; i < 3; i++) {
                    float stripe = width - (ribs ? i * .58F : 0);
                    box(cubes, ribs ? Material.TRIM : Material.DARK,
                            -stripe / 2, 2 + i * 1.85F, -2.88F, stripe, .85F, .64F);
                }
                if (ribs) box(cubes, Material.ACCENT, -.53F, 2.4F, -3,
                        1.06F, 4.45F, .83F);
            }
            case "furnace" -> {
                box(cubes, Material.DARK, -3, 1.5F, -3, 6, 6, 1);
                box(cubes, Material.ACCENT, -2.1F, 2.15F, -3.27F, 4.2F, 4.4F, .73F);
                for (int i = -1; i < 2; i++) box(cubes, Material.TRIM, i * 1.6F - .3F, 2, -3.38F, .6F, 4.7F, .75F);
            }
            case "harness" -> {
                for (int i = 0; i < 4; i++)
                    box(cubes, Material.TRIM, -3.2F + i * 1.45F, 1.2F + i * 1.55F, -2.9F, 1.6F, 1.65F, .72F);
            }
            case "scales" -> {
                for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++)
                    box(cubes, (row + col) % 2 == 0 ? Material.TRIM : Material.SECONDARY,
                            -3.1F + col * 2.1F, 1.9F + row * 1.7F, -2.88F, 1.6F, 1.45F, .65F);
            }
            default -> {
                box(cubes, Material.TRIM, -2, 2, -2.96F, 4, 4, .75F);
                box(cubes, Material.ACCENT, -1.15F, 2.85F, -3.15F, 2.3F, 2.3F, .7F);
            }
        }
        return cubes;
    }

    private static CubeListBuilder arm(int side, String weight) {
        var cubes = CubeListBuilder.create();
        float width = weight.equals("heavy") ? 4.5F : weight.equals("light") ? 3.4F : 4;
        float x = side < 0 ? 1 - width : -1;
        box(cubes, Material.CLOTH, x, -2, -2, width, 12, 4);
        box(cubes, Material.PLATE, x - .25F, -2.4F, -2.32F, width + .5F, 3.4F, 4.64F);
        box(cubes, Material.TRIM, x - .2F, .5F, -2.3F, width + .4F, .9F, 4.6F);
        box(cubes, Material.PLATE, x - .18F, 4.8F, -2.2F, width + .36F, 3.4F, 4.4F);
        box(cubes, Material.SECONDARY, x - .08F, 8, -2.06F, width + .16F, 2.1F, 4.12F);
        box(cubes, Material.ACCENT, x + width / 2 - .5F, 5.2F, -2.55F, 1, 2.85F, .6F);
        return cubes;
    }

    private static CubeListBuilder leg(String weight) {
        var cubes = CubeListBuilder.create();
        float width = weight.equals("heavy") ? 4 : 3.7F;
        box(cubes, Material.CLOTH, -width / 2, 0, -2, width, 12, 4);
        box(cubes, Material.PLATE, -1.75F, 4.9F, -2.3F, 3.5F, 3.25F, 4.5F);
        box(cubes, Material.TRIM, -1.85F, 7.7F, -2.4F, 3.7F, 1.1F, 4.65F);
        box(cubes, Material.SECONDARY, -1.88F, 8.65F, -2.68F, 3.76F, 3.45F, 4.75F);
        return cubes;
    }

    private static void back(PartDefinition body, String shape) {
        for (int side : new int[] {-1, 1}) {
            var cubes = CubeListBuilder.create();
            switch (shape) {
                case "wings" -> {
                    float x = side < 0 ? -7.25F : 0;
                    box(cubes, Material.DARK, x, 0, 0, 7.25F, 1.45F, 1);
                    box(cubes, Material.SECONDARY, x, 1.15F, 0, 7.25F, 2.55F, .74F);
                    box(cubes, Material.PLATE, side < 0 ? -5.25F : 0, 3.3F, 0, 5.25F, 2.1F, .7F);
                    box(cubes, Material.TRIM, side < 0 ? -3.65F : 0, 5, 0, 3.65F, 1.3F, .68F);
                }
                case "rods", "tanks", "quiver" -> {
                    if (side < 0 && shape.equals("quiver")) continue;
                    float width = shape.equals("rods") ? 1.35F : 2.65F;
                    box(cubes, Material.SECONDARY, -width / 2, 0, 0, width, 7, width);
                    box(cubes, Material.TRIM, -width / 2 - .13F, 1.1F, -.2F, width + .26F, 1, width + .4F);
                    box(cubes, Material.ACCENT, -width / 2 - .13F, 5.3F, -.2F, width + .26F, 1, width + .4F);
                }
                case "spines" -> {
                    for (int i = 0; i < 3; i++) {
                        float reach = 3.9F - i * .5F;
                        box(cubes, Material.DARK, side < 0 ? -reach : 0, i * 2, 0, reach, 1.2F, 1.1F);
                        box(cubes, Material.TRIM, side * (reach - .5F) - .55F, i * 2 - .6F, .12F, 1.1F, 1, .8F);
                    }
                }
                case "skulls" -> {
                    box(cubes, Material.PLATE, -2, -2.4F, -1.7F, 4, 4.2F, 4);
                    box(cubes, Material.EYE, -1.4F, -1.55F, -2.05F, 2.8F, .8F, .6F);
                }
                case "cape" -> {
                    box(cubes, Material.SECONDARY, side < 0 ? -4 : 0, -.1F, 0, 4, side < 0 ? 11 : 10, .7F);
                    box(cubes, Material.TRIM, side < 0 ? -3.8F : 3.1F, 0, -.1F, .7F, 8.5F, .45F);
                }
                default -> { continue; }
            }
            boolean cape = shape.equals("cape");
            body.addOrReplaceChild(side < 0 ? "ornament_right" : "ornament_left", cubes,
                    PartPose.offsetAndRotation(cape ? 0 : side * 3.3F, 1.5F,
                            shape.equals("skulls") ? .7F : 2.55F, cape ? .10F : 0, 0, shape.equals("wings") ? side * -.21F : 0));
        }
    }

    static void animate(ModelPart root, float age, BonePose action) {
        ModelPart body = root.getChild("body");
        Joint turn = action.body();
        float flex = Math.clamp(Math.abs(turn.pitch()) + action.weight() * .35F, 0, .7F);
        animateOrnament(body, "ornament_left", 1, age, flex);
        animateOrnament(body, "ornament_right", -1, age, flex);
    }

    private static void animateOrnament(ModelPart body, String name, int side, float age, float flex) {
        if (!body.hasChild(name)) return;
        ModelPart part = body.getChild(name);
        part.yRot += side * (flex * .32F + (float) Math.sin(age * .17F) * .045F);
        part.xRot += flex * -.25F;
    }

    private static void box(CubeListBuilder cubes, Material material,
                            float x, float y, float z, float width, float height, float depth) {
        int tile = material.ordinal();
        cubes.texOffs(tile % 4 * 48, tile / 4 * 24).addBox(x, y, z, width, height, depth);
    }

    private static Map<String, Design> load() {
        var stream = HumanoidCostumes.class.getResourceAsStream("/assets/mobarena/humanoid_costumes.json");
        if (stream == null) throw new IllegalStateException("Missing humanoid costume manifest");
        var design = new HashMap<String, Design>();
        var gson = new Gson();
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var styles = gson.fromJson(reader, JsonObject.class);
            styles.entrySet().forEach(entry -> design.put(entry.getKey(), gson.fromJson(entry.getValue(), Design.class)));
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("Cannot load humanoid costumes", exception);
        }
        return Map.copyOf(design);
    }
}
