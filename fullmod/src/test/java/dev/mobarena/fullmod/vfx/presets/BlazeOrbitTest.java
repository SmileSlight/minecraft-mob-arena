package dev.mobarena.fullmod.vfx.presets;

import dev.mobarena.fullmod.data.BlazeOrbitRange;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.data.BlazeOrbitRange.*;
import static org.junit.Assert.*;

public class BlazeOrbitTest {
    private static void check(BlazeOrbitRange mode, double inner, double outer) {
        var surface = BlazeOrbit.footprint(mode, Vec3.ZERO, mode.track);
        assertEquals(inner > 0 ? "ring" : "round", surface.shape());
        assertEquals(inner, surface.innerRatio() * surface.radius(), 1.0e-6);
        assertEquals(outer, surface.radius(), 1.0e-6);
        assertEquals(outer, surface.length(), 1.0e-6);
    }

    @Test public void rodCentreIsNotTheDamageEdge() {
        check(active(false, false), .95, 2.3);
        check(active(false, true), 2.35, 3.7);
        check(active(true, false), 0, 4.7);
        check(active(true, true), 0, 4.7);
        assertEquals(2, EXPANDED.seconds(), 0);
        assertEquals(3.5, OVERHEATED.seconds(), 0);
    }

    @Test public void receivedRadiusScalesBothEdges() {
        var part = BlazeOrbit.footprint(EXPANDED, Vec3.ZERO, 3.8);
        assertEquals(4.3, part.radius(), 1.0e-6);
        assertEquals(2.95, part.radius() * part.innerRatio(), 1.0e-6);
    }
}
