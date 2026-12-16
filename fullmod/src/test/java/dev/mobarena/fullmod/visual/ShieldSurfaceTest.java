package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.ShieldFit;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class ShieldSurfaceTest {
    private static final long MS = 1_000_000;
    private static final ShieldFit.Envelope FIT = new ShieldFit.Envelope(new Vec3(64, 3, -12),
            new Vec3(3, 0, 4), new Vec3(0, 1.3, 0), new Vec3(-1.6, 0, 1.2));

    @Test public void absorptionDoesNotStackOpacityOrReplaceParries() {
        var shield = new ShieldSurface();
        shield.add("shield_style:damage_block:skeleton", 0, 800*MS);
        assertNull(shield.appearance(100*MS, 0, 100));
        shield.add("shield:physical", 0, 400*MS);
        var first = shield.appearance(100*MS, 0, 100);
        shield.add("shield_style:physical:iron_golem", MS, 400*MS);
        assertEquals(first, shield.appearance(100*MS, 0, 100));
        shield.add("shield:magic", 80*MS, 900*MS);
        var both = shield.appearance(100*MS, 0, 100);
        assertEquals(1, both.opacity(), 0);
        assertNotEquals(both.color(), both.accent());
        assertEquals(first.color(), both.accent());
        assertNull(shield.appearance(900*MS, 0, 100));
    }

    @Test public void honeycombWaitsForThePulseButDoesNotHideAnOlderShield() {
        var shield = new ShieldSurface();
        shield.add("shield:universal", 0, 1000*MS);
        shield.add("shield_style:universal:bee_sting", 2*MS, 1000*MS);
        assertNull(shield.appearance(35*MS, 130*MS, 120));
        assertTrue(shield.appearance(250*MS, 130*MS, 120).honey());
        shield.add("shield:magic", -200*MS, 600*MS);
        assertFalse(shield.appearance(35*MS, 130*MS, 120).honey());
    }

    @Test public void allDetailLevelsKeepTheMeshOutsideTheRotatedPose() {
        var shield = new ShieldSurface();
        shield.add("shield:universal", 0, 500*MS);
        for (int budget : new int[]{36, 59, 80, 124, 160, 200}) {
            for (Vec3 v : new Vec3[]{new Vec3(4,7,2), new Vec3(0,12,0), new Vec3(-22,4,35)}) {
                var g = new GpuSkillFx.Geometry(FIT.center().add(v));
                var look = shield.appearance(150*MS, 0, budget);
                ShieldSurface.draw(g, FIT, look);
                assertTrue(g.quads.size() >= ShieldSurface.MIN_QUADS && g.quads.size() <= budget);
                for (var q : g.quads) {
                    var a = local(g, q.a());
                    var b = local(g, q.b());
                    var c = local(g, q.c());
                    var d = local(g, q.d());
                    assertTrue(a.add(b).add(c).scale(1.0/3).lengthSqr() >= .999);
                    assertTrue(a.add(c).add(d).scale(1.0/3).lengthSqr() >= .999);
                }
            }
        }
    }

    private static Vec3 local(GpuSkillFx.Geometry g, GpuSkillFx.Vertex v) {
        return ShieldSurface.local(FIT, g.eye.add(v.x(), v.y(), v.z()).subtract(FIT.center()));
    }

    @Test public void cameraInsideOrInsufficientSpaceNeverDrawsAPartialShell() {
        var shield = new ShieldSurface();
        shield.add("shield:universal", 0, 500*MS);
        var look = shield.appearance(150*MS, 0, 200);
        var inside = new GpuSkillFx.Geometry(FIT.center());
        ShieldSurface.draw(inside, FIT, look);
        assertTrue(inside.quads.isEmpty());
        var full = new GpuSkillFx.Geometry(Vec3.ZERO);
        full.limit = ShieldSurface.MIN_QUADS - 1;
        ShieldSurface.draw(full, FIT, look);
        assertTrue(full.quads.isEmpty());
    }
}
