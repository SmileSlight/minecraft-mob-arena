package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig;
import dev.mobarena.fullmod.client.rig.RigSkeleton;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.junit.Test;

import static org.junit.Assert.*;

/** Bake the actual shipped model trees, with no world, GPU, or connected player. */
public final class ExpansionCostumeTest {
    private static final List<String> HEROES = List.of(
            "shulker", "endermite", "evoker", "vex", "vindicator", "witch", "bogged", "parched",
            "husk", "zombie_villager", "camel_husk", "zombie_horse", "zombie_nautilus", "hoglin",
            "zoglin", "breeze", "creaking", "illusioner", "giant");

    @Test public void allModelsBakeWithTheirMaterialsAndAttachments() {
        for (String hero : HEROES) {
            assertTrue(hero, HumanoidCostumes.has(hero));
            assertNotNull(hero, RigSkeleton.archetypeFor(hero));
            assertNotNull(hero, HumanoidCostumes.visualBounds(hero));
            assertTrue(hero, HumanoidCostumes.previewScale(hero) > 0);
            assertNotNull(hero, getClass().getResource("/assets/mobarena/textures/entity/costume/" + hero + ".png"));
            boolean creature = HumanoidCostumes.monster(hero);
            assertEquals(hero, !creature, MultiJointHumanoidRig.enabled(hero));
            if (!creature) {
                assertNotNull(hero, getClass().getResource(
                        "/assets/mobarena/textures/entity/costume/" + hero + "_emissive.png"));
            }
            int cubes = 0;
            for (var pass : HumanoidCostumes.renderPasses(hero)) {
                ModelPart model = HumanoidCostumes.bake(hero, pass.id());
                var lookup = model.createPartLookup();
                assertNotNull(hero, lookup.apply(creature ? "body" : RigSkeleton.HAND_R));
                if (!creature) assertNotNull(hero, lookup.apply(RigSkeleton.HAND_L));
                int count = countCubes(model);
                assertTrue(hero + "/" + pass.id(), count > 0);
                cubes += count;
            }
            assertEquals(hero, countCubes(HumanoidCostumes.bake(hero)), cubes);
        }
    }

    private static int countCubes(ModelPart model) {
        int[] count = {0};
        model.visit(new PoseStack(), (pose, path, index, cube) -> count[0]++);
        return count[0];
    }

    @Test public void horseTrotsDiagonallyButCamelPacesOnOneSide() {
        for (String hero : List.of("hoglin", "zoglin", "camel_husk", "zombie_horse")) {
            var parts = HumanoidCostumes.bake(hero).createPartLookup();
            assertTrue(CreatureGaits.animate(parts, hero, 6, 2, 1, 0, 0));
            float front = parts.apply("left_front_leg").xRot;
            float hind = parts.apply("left_hind_leg").xRot;
            assertTrue(front * parts.apply("right_front_leg").xRot < 0);
            assertEquals(hero, hero.equals("camel_husk"), front * hind > 0);
        }
    }

    @Test public void airRingsCounterRotateAtTheSameClockAcrossMaterialPasses() {
        var all = HumanoidCostumes.bake("breeze").createPartLookup();
        CreatureGaits.animate(all, "breeze", 7, 1, 1, 0, 0);
        assertTrue(all.apply("vortex_0").yRot * all.apply("vortex_1").yRot < 0);
        assertTrue(all.apply("vortex_1").yRot * all.apply("vortex_2").yRot < 0);
        for (var pass : HumanoidCostumes.renderPasses("breeze")) {
            var parts = HumanoidCostumes.bake("breeze", pass.id()).createPartLookup();
            CreatureGaits.animate(parts, "breeze", 7, 1, 1, 0, 0);
            for (int i = 0; i < 3; i++) {
                var ring = parts.apply("vortex_" + i);
                if (ring != null) assertEquals(all.apply("vortex_" + i).yRot, ring.yRot, 0);
            }
        }
    }
}
