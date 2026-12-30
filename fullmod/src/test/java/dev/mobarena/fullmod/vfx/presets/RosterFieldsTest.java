package dev.mobarena.fullmod.vfx.presets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.SurgeCue;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;
import static org.junit.Assert.*;

public class RosterFieldsTest {
    @Test public void impactFlagsAreOutsideEncodedLightningLength() {
        int field = Wire.CUE_FIELD_CONTACT, passive = Wire.CUE_PASSIVE_FX;
        assertEquals(0, field & passive);
        assertEquals(0, (field | passive) & SurgeCue.lengthFlags(65535.0));
        assertEquals(0, (field | passive) & (Wire.CUE_CONSUMED | Wire.CUE_TERMINAL | Wire.CUE_EMPOWERED));
    }

    @Test public void warningThatNeverReleasedHasNoTailEvenWhenACueArrivesLate() {
        var lease = new RosterFields.Lease();
        lease.until = 18;
        lease.stop(12, false);
        lease.confirm(12, 0, 3, false);
        assertFalse(lease.started());
        assertEquals(12, lease.until, 1e-9);
    }

    @Test public void wholeContactBetweenTwoFramesStillHasExactlyOneVisibleSweep() {
        var lease = new RosterFields.Lease();
        lease.confirm(5, 0, .05, false);
        lease.stop(5.05, false);
        lease.confirm(5.09, 0, .05, false);
        assertFalse(lease.persistent);
        assertEquals(5, lease.born, 1e-9);
        assertEquals(5.42, lease.until, 1e-9);
    }

    @Test public void earlyStopCollapsesOnceAndNeverExtendsTheNaturalEnd() {
        var field = new RosterFields.Lease();
        field.confirm(2, 0, 5, false);
        field.stop(4.2, false);
        field.stop(4.4, false);
        assertTrue(field.persistent);
        assertEquals(4.52, field.until, 1e-9);
        var replay = new RosterFields.Lease();
        replay.confirm(6.9, 4.9, 5, false);
        replay.confirm(6.97, 0, 5, false);
        replay.stop(6.99, false);
        assertEquals(2, replay.born, 1e-9);
        assertEquals(7, replay.until, 1e-9);
    }

    @Test public void movementNeverRestartsAtTheLaunchPointAfterRetirement() {
        var flight = new RosterFields.Lease();
        flight.confirm(1, 0, 1.5, true);
        flight.stop(1.1, true);
        flight.confirm(1.3, 0, 1.5, true);
        assertEquals(1.1, flight.until, 1e-9);
    }

    @Test public void mountedTerminalUsesLandingInsteadOfTheRemainingPredictedLine() {
        var shape = JsonParser.parseString("""
                {"shape":"line_fan","length":14,"endSweepRadius":0.85,"endAngle":140}
                """).getAsJsonObject();
        var travel = JsonParser.parseString("""
                {"finishRadius":3.9,"finishLength":3.9,"finishAngle":135}
                """).getAsJsonObject();
        Vec3 actual = new Vec3(1, 2, 3);
        var surfaces = CombatFootprint.resolve(RosterFields.finishArea(shape, travel), actual, new Vec3(0,0,1));
        assertEquals(2, surfaces.size());
        assertEquals("cone", surfaces.getFirst().shape());
        assertEquals(3.9, surfaces.getFirst().length(), 1e-5);
        assertEquals(135, surfaces.getFirst().angle(), 1e-5);
        for (var surface : surfaces) assertEquals(actual, surface.origin());
        assertEquals("line_fan", shape.get("shape").getAsString());
    }

    @Test public void powderReplayUsesClippedLengthAndActualBlastRadius() {
        JsonObject def = JsonParser.parseString("""
                {"area":{"originHeight":1.05,"length":4.5},"powderTrail":{"blastRadius":1.8}}
                """).getAsJsonObject();
        Vec3 start = new Vec3(3, 1.05, 2), dir = new Vec3(1,0,0);
        var replay = RosterFields.powderEnd(def, start, dir, null);
        assertEquals(1.8, replay.radius(), 1e-6);
        assertEquals(new Vec3(7.5,0,2), replay.origin());
        var exact = RosterFields.powderEnd(def, start, dir, start.add(4.47, 0, 0));
        assertEquals(7.47, exact.origin().x, 1e-9);
    }
}
