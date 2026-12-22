package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.visual.ExpansionVisualsA.Shot;
import java.io.IOException;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class FrostStepTest {
    private static final Vec3 EYE = new Vec3(0, 11, 0);
    private static final Vec3 AIM = new Vec3(0, 0, 1);

    @Test public void frostMarkAndOverchargeReplaceRetiredGroundStride() throws IOException {
        var skills = ArcherRedesignTest.skills("stray");
        assertFalse(skills.has("rime"));
        assertFalse(skills.toString().contains("stray_frost_step"));
        assertEquals("stray_blight_v20", skills.getAsJsonObject("frost_blight")
                .getAsJsonArray("effects").get(0).getAsJsonObject().get("key").getAsString());
        for (String key : List.of("stray_blight_v20", "stray_tempo_v20", "stray_overcharge_v20")) {
            assertTrue(SixHeroVisuals.status(key));
            assertNotNull(getClass().getResource("/data/mobarena/mobarena/statuses/" + key + ".json"));
        }
    }

    @Test public void blightUsesThreeSpinesAndOnlyFullVenomRaisesAMushroomCrown() {
        var g = new GpuSkillFx.Geometry(EYE);
        var shot = new Shot(g, Vec3.ZERO, AIM, 5, 0, 1, .4);
        for (int i = 1; i <= 4; ++i) {
            g.quads.clear();
            SixHeroVisuals.crown(shot, 1.8, i, SixHeroVisuals.ICE);
            assertEquals(4 * Math.min(3, i), g.quads.size());
            g.quads.clear();
            SixHeroVisuals.crown(shot, 1.8, i, SixHeroVisuals.MIRE);
            assertEquals(i * 4, g.quads.size());
            for (var q : g.quads) assertTrue(q.a().y() + EYE.y < 1.8);
        }
        g.quads.clear();
        SixHeroVisuals.crown(shot, 1.8, 5, SixHeroVisuals.MIRE);
        assertTrue(g.quads.size() > 30);
        for (var q : g.quads) assertTrue(q.a().y() + EYE.y > 1.8);
    }

    @Test public void privatePrismStackCostIsBoundedEvenAtTwentyStacks() {
        var g = new GpuSkillFx.Geometry(EYE);
        var shot = new Shot(g, Vec3.ZERO, AIM, 5, 0, 1, .4);
        SixHeroVisuals.crown(shot, 1.8, 20, SixHeroVisuals.GLASS);
        assertEquals(32, g.quads.size());
        g.quads.clear();
        g.limit = 5;
        SixHeroVisuals.crown(shot, 1.8, 5, SixHeroVisuals.MIRE);
        assertEquals(5, g.quads.size());
    }
}
