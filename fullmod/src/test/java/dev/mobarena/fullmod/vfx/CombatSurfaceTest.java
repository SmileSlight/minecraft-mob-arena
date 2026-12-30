package dev.mobarena.fullmod.vfx;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.vfx.mesh.CombatSurface;
import dev.mobarena.fullmod.vfx.mesh.VfxMesh;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class CombatSurfaceTest {
    private static final double EPS = 1e-5;
    private static final Vec3 AIM = new Vec3(0, 0, 1);

    @Test public void sectorAndRingClipPaintToTheServerFootprint() {
        for (String shape : new String[]{"cone", "ring"}) {
            float inner = shape.equals("ring") ? .42f : 0;
            var area = new JsonObject();
            area.addProperty("shape", shape);
            area.addProperty("angle", 93);
            area.addProperty("length", 7);
            area.addProperty("radius", 7);
            area.addProperty("innerRadius", inner * 7);
            for (float width : new float[]{.8f, 1, 1.9f}) {
                VfxMesh mesh = CombatSurface.shape(shape, 93, inner, width, null, false);
                double near = 1, far = 0, left = 0, right = 0, tip = 0;
                for (int i = 0; i < mesh.vertexCount(); i++) {
                    var v = mesh.vertex(i);
                    double r = Math.hypot(v.x(), v.z());
                    near = Math.min(near, r);
                    far = Math.max(far, r);
                    tip = Math.max(tip, v.z());
                    if (r > 0) {
                        double a = Math.toDegrees(Math.atan2(v.x(), v.z()));
                        left = Math.min(left, a);
                        right = Math.max(right, a);
                    }
                }
                assertEquals(inner, near, EPS);
                assertEquals(1, far, EPS);
                assertEquals(1, tip, EPS);
                if (shape.equals("cone")) {
                    assertEquals(-46.5, left, EPS);
                    assertEquals(46.5, right, EPS);
                }
                for (int i = 0; i < mesh.indexCount(); i += 3) {
                    var a = mesh.vertex(mesh.index(i));
                    var b = mesh.vertex(mesh.index(i + 1));
                    var c = mesh.vertex(mesh.index(i + 2));
                    double normal = (b.z()-a.z()) * (c.x()-a.x()) - (b.x()-a.x()) * (c.z()-a.z());
                    assertTrue("All triangles must face up", normal > 0);
                    var target = new Vec3(a.x()+b.x()+c.x(), 0, a.z()+b.z()+c.z()).scale(7.0 / 3);
                    assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, AIM, target, 0));
                }
            }
        }
    }

    @Test public void stripAndLineUseLongitudinalUWithDifferentWidthConventions() {
        var line = CombatSurface.shape("line", 0, 0, 1, null, false);
        var strip = CombatSurface.strip(null, false);
        var box = CombatSurface.shape("box", 0, 0, 1, null, false);
        for (int i = 0; i < 4; i++) {
            assertEquals(1, Math.abs(line.vertex(i).x()), EPS);
            assertEquals(line.vertex(i).z(), line.vertex(i).u(), EPS);
            assertEquals(.5, Math.abs(strip.vertex(i).x()), EPS);
            assertEquals(strip.vertex(i).z(), strip.vertex(i).u(), EPS);
            assertEquals(1, Math.abs(box.vertex(i).x()), EPS);
            assertEquals(1, Math.abs(box.vertex(i).z()), EPS);
        }
    }

    @Test public void cacheUsesCroppedCoordinatesAndNeverChangesTheAcceptedRim() {
        float[] crop = {.2f, .9f, .7f, .1f};
        var v = CombatSurface.shape("line", 0, 0, 1, crop, true);
        assertEquals(.2, v.vertex(1).u(), EPS);
        assertEquals(.1, v.vertex(1).v(), EPS);
        assertSame(v, CombatSurface.shape("line", 0, 0, 1, crop.clone(), true));
        crop[0] = .4f;
        assertNotSame(v, CombatSurface.shape("line", 0, 0, 1, crop, true));
        assertEquals(.2, v.vertex(1).u(), EPS);
        var round = CombatSurface.shape("round", 0, 0, 1.9f, null, false);
        assertSame(round, CombatSurface.shape("ellipse", 0, 0, 1.9f, null, false));
        assertEquals(1.9, (1 - round.vertex(1).z()) * 3, EPS);
        assertEquals(1, round.vertex(73).z(), EPS);
    }
}
