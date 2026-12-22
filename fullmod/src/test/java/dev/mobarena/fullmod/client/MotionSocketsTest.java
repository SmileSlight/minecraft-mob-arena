package dev.mobarena.fullmod.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.client.rig.RigSocketRegistry.*;
import static org.junit.Assert.*;

public final class MotionSocketsTest {
    private static Map<String, SocketTransform> sample(String style, Function<String, ModelPart> parts) {
        var rig = MotionLibrary.get(style);
        var markers = new HashMap<String, SocketTransform>();
        MotionSockets.bind(style, rig).sample(new PoseStack(), parts, Vec3.ZERO, markers, 123);
        if (style.equals("pillager")) MotionSockets.selectBarrel(markers, parts);
        return markers;
    }

    @Test public void allFormsBindToRenderedPartsIncludingMountsAndTheNativeDragon() throws IOException {
        try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(in);
            var heroes = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions");
            var forms = new HashSet<>(heroes.keySet());
            forms.add("ender_dragon_grounded");
            assertEquals(53, forms.size());
            for (var style : forms) {
                Function<String, ModelPart> parts = ShyvanaDragonMesh.handles(style)
                        ? HumanoidCostumes.bake(style, "opaque").createPartLookup()
                        : MotionGeometry.bake(style).getFirst().parts()::get;
                var markers = sample(style, parts);
                for (String name : List.of(CENTER, CHEST, HEAD, MOUTH, BACK, LEFT_HAND, RIGHT_HAND, WEAPON_BASE, WEAPON_TIP)) {
                    var marker = markers.get(name);
                    assertNotNull(style + "/" + name, marker);
                    assertTrue(Double.isFinite(marker.position().length()));
                    assertEquals(1, marker.forward().length(), 1e-5);
                    assertEquals(0, marker.forward().dot(marker.up()), 1e-5);
                }
                Set<String> origins = new HashSet<>();
                origins.add("");
                collectOrigins(heroes.get(style.equals("ender_dragon_grounded") ? "ender_dragon" : style), origins);
                origins.remove("feet"); // Already resolved by the caller.
                for (String origin : origins)
                    for (boolean right : new boolean[]{true, false})
                        for (boolean tip : new boolean[]{false, true}) {
                            String key = MotionSockets.marker(style, right, tip, origin);
                            assertTrue(style + "/" + origin + "/" + key, markers.containsKey(key));
                        }
            }
        }
    }

    private static void collectOrigins(JsonElement node, Set<String> origins) {
        if (node.isJsonObject()) {
            var obj = node.getAsJsonObject();
            if (obj.has("origin")) origins.add(obj.get("origin").getAsString());
            obj.entrySet().forEach(entry -> collectOrigins(entry.getValue(), origins));
        }
        if (node.isJsonArray()) node.getAsJsonArray().forEach(child -> collectOrigins(child, origins));
    }

    @Test public void insertedHipsAndMountsCarryTheirChildMarkers() {
        for (var style : List.of("creeper", "charged_creeper", "skeleton_horse_rider", "spider_jockey")) {
            var parts = MotionGeometry.bake(style).getFirst().parts();
            var before = sample(style, parts::get);
            parts.get("root").z += 8;
            parts.get(style.endsWith("creeper") ? "hips" : "mount").x += 4;
            var after = sample(style, parts::get);
            for (String key : List.of(HEAD, WEAPON_TIP, RIGHT_HAND)) {
                Vec3 delta = after.get(key).position().subtract(before.get(key).position());
                assertEquals(style, .25, delta.x, 1e-5);
                assertEquals(style, .5, delta.z, 1e-5);
            }
        }
    }

    @Test public void onlyAnInstalledSleeveExtendsTheRepeater() {
        var parts = MotionGeometry.bake("pillager").getFirst().parts();
        var barrel = parts.get("sleeve_tip");
        barrel.y = 0;
        var shortGun = sample("pillager", parts::get).get(WEAPON_TIP);
        barrel.y = 3.4F;
        var longGun = sample("pillager", parts::get).get(WEAPON_TIP);
        Vec3 delta = longGun.position().subtract(shortGun.position());
        assertEquals((20.4 - 13.2)/16, delta.dot(shortGun.forward()), 1e-5);
        parts.get("sleeve").visible = false;
        assertEquals(shortGun, sample("pillager", parts::get).get(WEAPON_TIP));
    }
}
