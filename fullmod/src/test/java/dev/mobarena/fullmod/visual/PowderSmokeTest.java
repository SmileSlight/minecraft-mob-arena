package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.Wire;
import java.io.IOException;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class PowderSmokeTest {
    private static final Vec3 EYE = new Vec3(-2, 7, 1);
    private static final Vec3 CENTER = new Vec3(2, 1, 5);

    @Test public void mobileCrowstormUsesOneFollowingLeaseAndTheResolvedRange() throws IOException {
        String kind = "visual:v20_crowstorm";
        assertTrue(SignatureVisuals.followsActor(kind));
        assertTrue(SignatureVisuals.persistent(kind));
        double radius = ArcherRedesignTest.skills("creeper").getAsJsonObject("creeper_crowstorm")
                .getAsJsonObject("area").get("radius").getAsDouble();
        for (Vec3 p : List.of(CENTER, CENTER.add(4, 0, -7))) {
            var g = new GpuSkillFx.Geometry(EYE);
            SignatureVisuals.draw(g, kind, p, new Vec3(radius, 0, 0), 11, .22);
            double extent = 0;
            for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                Vec3 local = EYE.add(v.x(), v.y(), v.z()).subtract(p);
                extent = Math.max(extent, local.horizontalDistance());
            }
            assertEquals(radius, extent, .16);
        }
        var a = new Wire.Fx(kind, 2, 3, 4, 5, 4, 0, 0, 12);
        var b = new Wire.Fx(kind, 2, 9, 8, 7, 0, 0, 0, 0);
        assertEquals(SignatureVisuals.eventKey(a), SignatureVisuals.eventKey(b));
    }

    @Test public void effigiesHaveSeparateRemovalKeysAndSkyWarningDoesNotTrackCaster() {
        String kind = "visual:v20_effigy";
        var a = new Wire.Fx(kind, 2, 3, 4, 5, 4, 0, 0, 120);
        var b = new Wire.Fx(kind, 2, 3, 4, 5, 0, 0, 0, 0);
        var c = new Wire.Fx(kind, 2, 4, 4, 5, 4, 0, 0, 120);
        assertEquals(SignatureVisuals.eventKey(a), SignatureVisuals.eventKey(b));
        assertNotEquals(SignatureVisuals.eventKey(a), SignatureVisuals.eventKey(c));
        assertTrue(SignatureVisuals.persistent("visual:v20_sky_warning"));
        assertFalse(SignatureVisuals.followsActor("visual:v20_sky_warning"));
        assertFalse(SignatureVisuals.persistent("visual:v20_sky_strike"));
    }

    @Test public void ellipseHasAWarningBeforeThePhysicalBladeAndNoDuplicateSkyBolt() throws IOException {
        var area = ArcherRedesignTest.skills("creeper").getAsJsonObject("phosphor_reap").getAsJsonObject("area");
        var g = new GpuSkillFx.Geometry(EYE);
        var dir = new Vec3(0, 0, 1);
        SixHeroVisuals.field(g, "phosphor_reap", area, CENTER, dir, .2, 1, false);
        int outline = g.quads.size();
        assertTrue(outline > 0);
        double x = 0, z = 0;
        for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
            Vec3 p = EYE.add(v.x(), v.y(), v.z()).subtract(CENTER);
            x = Math.max(x, Math.abs(p.x));
            z = Math.max(z, Math.abs(p.z));
        }
        assertEquals(area.get("width").getAsDouble() * .5, x, .05);
        assertEquals(area.get("length").getAsDouble() * .5, z, .05);
        g.quads.clear();
        SixHeroVisuals.field(g, "phosphor_reap", area, CENTER, dir, 5, 1, false);
        assertTrue(g.quads.size() > outline);
        var bolt = ArcherRedesignTest.skills("charged_creeper").getAsJsonObject("sky_splitter").getAsJsonObject("area");
        g.quads.clear();
        SixHeroVisuals.field(g, "sky_splitter", bolt, CENTER, dir, 29, 1, false);
        assertTrue(g.quads.isEmpty());
        SignatureVisuals.draw(g, "visual:v20_sky_strike", CENTER, new Vec3(3.4, 0, 0), 2, .15);
        assertTrue(g.quads.size() > 60);
    }
}
