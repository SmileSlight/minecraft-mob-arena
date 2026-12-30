package dev.mobarena.fullmod.vfx.render;

import dev.mobarena.fullmod.vfx.core.VfxBlendMode;
import dev.mobarena.fullmod.vfx.core.VfxLayer;
import dev.mobarena.fullmod.vfx.math.FloatCurve;
import dev.mobarena.fullmod.vfx.mesh.VfxMeshLibrary;
import dev.mobarena.fullmod.vfx.render.VfxRenderer.LayerSnapshot;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class VfxFrameBudgetTest {
    private static final VfxLayer DARK = VfxLayer.builder(VfxMeshLibrary.QUAD_XZ)
            .blend(VfxBlendMode.ALPHA_BLEND).build();
    private static final VfxLayer CORE = VfxLayer.builder(VfxMeshLibrary.QUAD_XY)
            .blend(VfxBlendMode.ADDITIVE).build();

    private static LayerSnapshot frame(VfxLayer layer, Vec3 origin) {
        return new LayerSnapshot(layer, origin, 0, 0, .2f, .4f);
    }

    @Test public void affordableFrameRetainsOriginalSequence() {
        var layers = List.of(frame(CORE, new Vec3(8, 0, 0)), frame(DARK, Vec3.ZERO));
        assertSame(layers, VfxRenderer.selectLayers(layers, Vec3.ZERO, 1, 3, 18));
    }

    @Test public void lateNearbyTwoBlendGroupSurvivesDrawPressure() {
        var layers = new ArrayList<LayerSnapshot>();
        for (int i = 0; i < 512; i++) layers.add(frame(DARK, new Vec3(30 + .01 * i, 0, 0)));
        var at = new Vec3(2, 0, 0);
        var dark = frame(DARK, at);
        var core = frame(CORE, at);
        layers.add(dark);
        layers.add(core);
        var kept = VfxRenderer.selectLayers(layers, Vec3.ZERO, 0, 512, 65536);
        assertEquals(512, kept.size());
        assertTrue(kept.containsAll(List.of(dark, core)));
        assertFalse(kept.contains(layers.get(510)));
        assertFalse(kept.contains(layers.get(511)));
    }

    @Test public void vertexBudgetSkipsOversizedGroupInsteadOfKeepingASingleLayer() {
        var near = new Vec3(1, 0, 0);
        var middle = new Vec3(2, 0, 0);
        var a = frame(DARK, near);
        var b = frame(CORE, near);
        var far = frame(CORE, new Vec3(3, 0, 0));
        var list = List.of(far, frame(DARK, middle), frame(CORE, middle), a, b);
        var kept = VfxRenderer.selectLayers(list, Vec3.ZERO, 0, 10, 18);
        assertEquals(3, kept.size());
        assertTrue(kept.containsAll(List.of(a, b, far)));
    }

    @Test public void simultaneousInstancesKeepIndependentGroupsAcrossDifferentLayerDelays() {
        var a = new LayerSnapshot(DARK, Vec3.ZERO, 0, 0, .2f, .4f, 1);
        var b = new LayerSnapshot(CORE, Vec3.ZERO, 0, 0, .1f, .2f, 1);
        var c = new LayerSnapshot(CORE, Vec3.ZERO, 0, 0, .1f, .2f, 2);
        var layers = List.of(a, b, c);
        assertEquals(List.of(c), VfxRenderer.selectLayers(layers, Vec3.ZERO, 0, 1, 128));
        assertEquals(List.of(a, b), VfxRenderer.selectLayers(layers, Vec3.ZERO, 0, 2, 128));
    }

    @Test public void transparentLayersAndExternalQuadsCannotEvictAnActiveCore() {
        var faded = VfxLayer.builder(VfxMeshLibrary.SPHERE).opacity(FloatCurve.constant(0)).build();
        var a = frame(DARK, Vec3.ZERO);
        var b = frame(CORE, Vec3.ZERO);
        var layers = List.of(a, frame(faded, Vec3.ZERO), b);
        assertEquals(List.of(a, b), VfxRenderer.selectLayers(layers, Vec3.ZERO, 100, 2, 12));
    }
}
