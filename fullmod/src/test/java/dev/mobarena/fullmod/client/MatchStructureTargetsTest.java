package dev.mobarena.fullmod.client;

import com.google.gson.JsonParser;
import dev.mobarena.fullmod.match.StructureProfile;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.match.StructureProfile.*;
import static org.junit.Assert.*;

public final class MatchStructureTargetsTest {
    private static final Vec3 FOOT = new Vec3(8192.5, 256, 8192.5);

    @Test public void onlyLiveBuildingsHaveSelectableSilhouettes() {
        var snapshot = JsonParser.parseString("""
            {"units":{"points":[{"id":1,"k":"tower"},{"id":2,"k":"nexus"},{"id":3,"k":"inhibitor"},
                {"id":4,"k":"hero"},{"id":5,"k":"minion"}],"landmarks":[{"id":6,"k":"tower"}]}}
            """).getAsJsonObject();
        assertSame(TOWER, MatchStructureTargets.profile(snapshot, 1));
        assertSame(NEXUS, MatchStructureTargets.profile(snapshot, 2));
        assertSame(INHIBITOR, MatchStructureTargets.profile(snapshot, 3));
        for (int id = 4; id <= 6; id++) assertNull(MatchStructureTargets.profile(snapshot, id));
        var hidden = snapshot.deepCopy();
        hidden.getAsJsonObject("units").getAsJsonArray("points").remove(0);
        assertNull(MatchStructureTargets.profile(hidden, 1));
    }

    @Test public void cursorOnTheStemOrFloatingLensStillSelectsTheTowerFromEitherSide() {
        for (int side : new int[]{-1, 1}) {
            for (double height : new double[]{.14, 2.12, 3.85, 4.60, 5.24, 6, 6.73}) {
                var center = FOOT.add(0, height, 0);
                var ray = new Vec3(side, -Math.tan(Math.toRadians(56)), 0);
                var start = center.subtract(ray.scale(14));
                var end = center.add(ray.scale(height / -ray.y));
                double contact = TOWER.contact(start, end, FOOT);
                assertTrue(contact >= 0 && contact <= 1);
                assertFalse(Double.isFinite(TOWER.contact(start, center.subtract(ray.scale(2)), FOOT)));
            }
        }
    }

    @Test public void aSlimShaftDoesNotStealClicksFromAdjacentTerrain() {
        assertTrue(hit(TOWER, .2, 1.36));
        assertFalse(hit(TOWER, .2, 1.38));
        assertTrue(hit(TOWER, 2, .7));
        assertFalse(hit(TOWER, 2, 1.03));
        assertTrue(hit(TOWER, 4.22, 1.03));
        assertFalse(hit(TOWER, 6, .68));
        assertTrue(hit(NEXUS, 4.23, 0));
        assertTrue(hit(INHIBITOR, 2.71, 0));
        for (var kind : values()) assertFalse(hit(kind, kind.barY(), 0));
        assertEquals(6, TOWER_LENS, 0);
        assertEquals(7.1, TOWER.barY(), 0);
        assertEquals(4.68, NEXUS.barY(), 0);
        assertEquals(3.12, INHIBITOR.barY(), 0);
        assertTrue(TOWER_BOUNTY > TOWER.barY());
    }

    private static boolean hit(StructureProfile shape, double y, double offset) {
        return Double.isFinite(shape.contact(FOOT.add(-9, y, offset), FOOT.add(9, y, offset), FOOT));
    }
}
