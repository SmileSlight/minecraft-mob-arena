package dev.mobarena.fullmod.client;

import com.google.gson.JsonParser;
import dev.mobarena.fullmod.client.rig.RigSkeleton;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import org.junit.Test;

import static org.junit.Assert.*;

/** Exercise the wardrobe and remote poses without creating an avatar or a world. */
public final class HeroSkinPreviewTest {
    @Test public void everyHeroHasMeasurableIdleBoundsAndAnimatedDistantGeometry() throws IOException {
        var styles = new LinkedHashSet<String>();
        try (var stream = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(stream);
            styles.addAll(JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions").keySet());
        }
        styles.add("ender_dragon_grounded");
        assertEquals(53, styles.size());
        for (String style : styles) {
            assertTrue(style, HumanoidCostumes.has(style));
            assertNotNull(style, RigSkeleton.archetypeFor(style));
            // The measured constructor samples the whole idle cycle and rejects empty or non-finite meshes.
            var preview = new HeroSkinPreview.Figure(style);
            preview.pose(200, 0, 0, -1);
            var idle = poses(preview);
            preview.pose(463, 2.3F, .82F, -1);
            assertNotEquals(style, idle, poses(preview));
            preview.pose(644, 0, 0, .68F);
            preview.pose(200, 0, 0, -1);
            assertEquals(style, idle, poses(preview));
        }
    }

    @Test public void viewingAnotherColorwayDoesNotMoveARemotePlayersBowOrDragon() {
        for (String style : List.of("skeleton", "ender_dragon", "spider_jockey")) {
            var remote = MotionPose.samplePreview(style, 260, 1.2F, .6F, -1);
            assertNotNull(style, remote);
            assertEquals(-1, remote.actor);
            var menu = new HeroSkinPreview.Figure(style);
            // A queued remote pose can be drawn after another actor has used the same mesh.
            for (var part : menu.parts) remote.apply(part.lookup());
            var initial = poses(menu);
            menu.pose(617, 0, 0, -1);
            assertNotEquals(initial, poses(menu));
            for (var part : menu.parts) remote.apply(part.lookup());
            assertEquals(initial, poses(menu));
        }
    }

    private static List<PartPose> poses(HeroSkinPreview.Figure figure) {
        return figure.parts.stream().flatMap(p -> p.root().getAllParts().stream()).map(ModelPart::storePose).toList();
    }
}
