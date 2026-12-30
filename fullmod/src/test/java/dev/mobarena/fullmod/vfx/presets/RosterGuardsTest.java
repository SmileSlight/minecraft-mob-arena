package dev.mobarena.fullmod.vfx.presets;

import dev.mobarena.fullmod.client.ShieldFit;
import dev.mobarena.fullmod.vfx.core.VfxBlendMode;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class RosterGuardsTest {
    @Test public void bowUsesOnlyTheParryLeaseAndFacesForward() {
        assertTrue(RosterGuards.parry("shield_style:damage_block:skeleton"));
        assertFalse(RosterGuards.parry("shield_style:damage_block:wither_skeleton"));
        assertFalse(RosterGuards.parry("shield_style_end:damage_block:skeleton"));
        var look = RosterVfx.look("skeleton", "shove");
        var layers = RosterGuards.bowLayers(look);
        assertEquals(3, layers.size());
        float held = RosterVfx.phase(.45, .45, true);
        for (var layer : layers) {
            assertEquals(VfxBlendMode.ALPHA_BLEND, layer.blendMode());
            assertTrue(layer.opacity().evaluate(held) > .8);
            assertEquals(0, layer.scaleY().evaluate(1), 1e-5);
            assertEquals(1, layer.dissolveCurve().evaluate(1), 1e-5);
            for (int i = 0; i < layer.mesh().vertexCount(); i++) {
                var point = layer.mesh().vertex(i);
                assertTrue(point.z() > 0 && point.y() > 0);
            }
        }
    }

    @Test public void dedicatedShieldsDoNotDoubleUpWithTheSocketArc() {
        assertTrue(RosterVfx.dedicatedGuard("skeleton", "shove"));
        assertTrue(RosterVfx.dedicatedGuard("wither", "ward"));
        assertFalse(RosterVfx.dedicatedGuard("wither_skeleton", "ward"));
        assertFalse(RosterVfx.dedicatedGuard("spider_jockey", "shove"));
    }

    @Test public void bothWardLayersShareOneOpenBandAboveTheFloor() {
        assertTrue(RosterGuards.ward("shield_style:physical:wither"));
        assertTrue(RosterGuards.ward("shield_style:universal:wither"));
        assertFalse(RosterGuards.ward("shield:universal"));
        var body = new ShieldFit.Envelope(new Vec3(0, 64.1, 0), new Vec3(0,0,1.47),
                new Vec3(0,1,0), new Vec3(.79,0,0));
        var footprint = RosterGuards.mantleBand(body, 64);
        assertTrue(footprint.origin().y > 64);
        assertTrue(footprint.radius() * footprint.innerRatio() >= body.x().length());
        assertTrue(footprint.length() * footprint.innerRatio() >= body.z().length());
        assertEquals(1, RosterGuards.opacity(2.5, 1), 1e-5);
        assertEquals(.125, RosterGuards.opacity(3.34, RosterVfx.timing().collapse() / 2), 1e-5);
        assertEquals(0, RosterGuards.opacity(3.5, 0), 1e-5);
    }
}
