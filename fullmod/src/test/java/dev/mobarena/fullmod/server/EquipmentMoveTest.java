package dev.mobarena.fullmod.server;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class EquipmentMoveTest {
    @Test public void exchangingOrMovingGearPreservesEveryItemAndCannotReplay() {
        var items = new ArrayList<>(List.of("zhonya", "luden", "spark", "", "spark", "", "boots"));
        assertTrue(EquipmentMove.apply(items, "0:1:zhonya:luden"));
        assertFalse(EquipmentMove.apply(items, "0:1:zhonya:luden"));
        assertTrue(EquipmentMove.apply(items, "1:5:zhonya:"));
        assertFalse(EquipmentMove.apply(items, "1:5:zhonya:"));
        assertEquals(List.of("luden", "", "spark", "", "spark", "zhonya", "boots"), items);
    }

    @Test public void staleQuestUpdatesAndInvalidOrReservedSlotsLeaveTheBagIntact() {
        var snapshot = List.of("compass", "luden", "", "", "", "", "boots");
        var items = new ArrayList<>(snapshot);
        for (var request : List.of(
                "0:1:atlas:luden", "1:0:luden:atlas", "1:0:luden:", "1:5:luden:ward",
                "1:6:luden:boots", "6:0:boots:compass", "1:7:luden:", "2:1::luden",
                "1:1:luden:luden", "1:2:infinity:", "1:2:luden", "1:2:luden::",
                "1:a:luden:", "01:2:luden:", "-1:2:luden:", "", ":", "1:2:" + "x".repeat(96))) {
            assertFalse(request, EquipmentMove.apply(items, request));
            assertEquals(snapshot, items);
        }
        assertFalse(EquipmentMove.apply(items, null));
        assertFalse(EquipmentMove.apply(new ArrayList<>(List.of("luden")), "0:1:luden:"));
    }

    @Test public void normalShoesCanStillMoveBeforeTheRoleQuestUnlocksTheSeventhSlot() {
        var slots = new ArrayList<>(List.of("", "", "", "", "", "boots"));
        assertTrue(EquipmentMove.apply(slots, "5:0:boots:"));
        assertEquals(List.of("boots", "", "", "", "", ""), slots);
    }
}
