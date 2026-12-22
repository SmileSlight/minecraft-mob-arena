package dev.mobarena.fullmod.client;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MotionGeometryTest {
    @Test public void everyNonDragonRigHasCompleteLayersAndNoStageGeometry() throws IOException {
        try (var stream = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(stream);
            var roster = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions");
            assertNotNull(roster.remove("ender_dragon")); // DragonSeamsTest covers both dragon forms.
            assertEquals(51, roster.size());
            int[] cubes = new int[2];
            for (String hero : roster.keySet()) {
                var layers = MotionGeometry.bake(hero);
                assertTrue(hero, layers.stream().anyMatch(layer -> layer.style().equals(hero)));
                for (var layer : layers) {
                    assertNotNull(layer.style(), getClass().getResource("/assets/mobarena/" + layer.texture().getPath()));
                    assertEquals(hero, layers.getFirst().parts().keySet(), layer.parts().keySet());
                    assertSame(layer.root(), layer.parts().get("root"));
                    assertEquals(24F, layer.root().y, 0);
                    int bucket = layer.style().startsWith(MotionGeometry.PALETTE) ? 1 : 0;
                    int before = cubes[bucket];
                    layer.root().visit(new PoseStack(), (pose, path, index, cube) -> {
                        assertFalse(path, path.contains("/fx_"));
                        assertEquals(6, cube.polygons.length);
                        for (var face : cube.polygons) {
                            assertEquals(4, face.vertices().length);
                            assertEquals(1, face.normal().length(), 1e-4);
                            for (var vertex : face.vertices()) {
                                assertTrue(path, Float.isFinite(vertex.u()) && Float.isFinite(vertex.v()));
                                assertTrue(path, Float.isFinite(vertex.x()) && Float.isFinite(vertex.y())
                                        && Float.isFinite(vertex.z()));
                            }
                        }
                        cubes[bucket]++;
                    });
                    assertTrue(hero, cubes[bucket] > before);
                }
            }
            assertArrayEquals(new int[]{20470, 2751}, cubes);
        }
    }

    @Test public void heldPropsMountsAndSkinLayersHaveIndependentBones() {
        var pillager = MotionGeometry.bake("pillager");
        var weapon = pillager.stream().filter(p -> p.style().equals("motion/pillager")).findFirst().orElseThrow();
        assertTrue(weapon.parts().keySet().containsAll(List.of("weapon", "drum", "chamber_1", "chamber_2",
                "chamber_3", "chamber_4", "sleeve", "sleeve_bolt", "bolt_heavy", "bolt_left", "bolt_right")));
        assertNotSame(pillager.getFirst().parts().get("weapon"), weapon.parts().get("weapon"));
        assertNotSame(pillager.getFirst().root(), MotionGeometry.bake("pillager").getFirst().root());
        assertTrue(MotionGeometry.bake("skeleton_horse_rider").stream()
                .anyMatch(p -> p.style().equals("skeleton_horse_mount") && p.parts().containsKey("m_neck")));
        assertTrue(MotionGeometry.bake("spider_jockey").stream()
                .anyMatch(p -> p.style().equals("spider_mount") && p.parts().containsKey("m_spinneret")));
        assertTrue(MotionGeometry.bake("charged_creeper").stream().anyMatch(p -> p.translucent() && p.emissive()));
        assertTrue(MotionGeometry.bake("slime").stream().anyMatch(p -> p.translucent() && !p.emissive()));
    }
}
