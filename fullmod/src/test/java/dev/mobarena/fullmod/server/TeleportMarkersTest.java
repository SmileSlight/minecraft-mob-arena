package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import java.util.Set;
import org.junit.Test;

import static org.junit.Assert.*;

public final class TeleportMarkersTest {
    private static JsonObject row(TeleportMarkers markers, int target) {
        var row = new JsonObject();
        markers.write(target, row);
        return row;
    }

    @Test public void onlyTheChosenVisibleRowReceivesTimingWithoutCasterOrPosition() {
        var markers = new TeleportMarkers(110);
        markers.add(17, 100, 340);
        assertTrue(row(markers, 18).isEmpty());
        var visible = row(markers, 17);
        assertEquals(Set.of("tpRemaining", "tpTotal"), visible.keySet());
        assertEquals(230, visible.get("tpRemaining").getAsInt());
        assertEquals(240, visible.get("tpTotal").getAsInt());
        assertTrue(row(new TeleportMarkers(111), 17).isEmpty());
    }

    @Test public void earliestActiveArrivalWinsRegardlessOfOrderAndExpiresAtItsDeadline() {
        for (boolean laterFirst : new boolean[]{true, false}) {
            var markers = new TeleportMarkers(140);
            if (laterFirst) markers.add(5, 130, 370);
            markers.add(5, 100, 340);
            if (!laterFirst) markers.add(5, 130, 370);
            assertEquals(200, row(markers, 5).get("tpRemaining").getAsInt());
        }
        var next = new TeleportMarkers(340);
        next.add(5, 100, 340);
        next.add(5, 130, 370);
        next.add(6, 100, 340);
        next.add(7, 341, 581);
        assertEquals(30, row(next, 5).get("tpRemaining").getAsInt());
        assertTrue(row(next, 6).isEmpty());
        assertTrue(row(next, 7).isEmpty());
    }

    @Test public void roomPauseFreezesTheWindowAndResumesInEngineTicks() {
        var clock = new MatchPauseClock();
        clock.setPaused(true, 160);
        var stopped = new TeleportMarkers(clock.localTime(910));
        stopped.add(5, 100, 340);
        assertEquals(180, row(stopped, 5).get("tpRemaining").getAsInt());
        clock.setPaused(false, 940);
        var running = new TeleportMarkers(clock.localTime(1000));
        running.add(5, 100, 340);
        assertEquals(120, row(running, 5).get("tpRemaining").getAsInt());
    }
}
