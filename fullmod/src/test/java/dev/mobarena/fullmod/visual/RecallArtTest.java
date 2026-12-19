package dev.mobarena.fullmod.visual;

import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static org.junit.Assert.*;

public class RecallArtTest {
    @Test public void channelAndLandingRespectBudgetAtBothDetailLevels() {
        for (boolean detail : new boolean[]{false, true}) {
            int budget = detail ? 176 : 46;
            double height = 0;
            for (int tick = 0; tick < 174; tick++) {
                var g = new GpuSkillFx.Geometry(new Vec3(0, 9, 0));
                float channel = tick < 160 ? tick / 160f : -1;
                float arrival = tick < 160 ? -1 : (tick - 160) / 14f;
                RecallArt.draw(g, Vec3.ZERO, channel, arrival, detail, false);
                assertTrue(g.quads.size() <= budget && !g.quads.isEmpty());
                double top = 0;
                for (var q : g.quads) for (var v : new GpuSkillFx.Vertex[]{q.a(), q.b(), q.c(), q.d()}) {
                    assertTrue(Float.isFinite(v.x() + v.y() + v.z()));
                    top = Math.max(top, v.y() + 9);
                }
                if (tick == 80) height = top;
                if (tick == 159) assertTrue(top > height + 2);
                if (tick == 173) assertTrue(top < height);
            }
        }
    }
}
