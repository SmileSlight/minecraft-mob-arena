package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.match.RecallTiming;
import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.*;

public class RecallVisualsTest {
    @After public void reset() { RecallVisuals.clear(); }

    private static JsonObject snapshot() {
        return JsonParser.parseString("""
                {"self":"me","fog":{"mask":"visible"},"units":{"points":[
                    {"id":10,"side":1,"k":"hero","uuid":"other","recall":80},
                    {"id":20,"side":0,"k":"hero","uuid":"me","recall":160},
                    {"id":30,"side":0,"k":"hero","uuid":"arrived","arrival":2},
                    {"id":40,"side":1,"k":"minion","uuid":"other","recall":80},
                    {"id":50,"side":1,"k":"hero","uuid":"idle"},
                    {"id":60,"side":1,"k":"hero","uuid":"invalid","recall":0}
                ]}}
                """).getAsJsonObject();
    }

    @Test public void onlyCurrentAuthorizedHeroPointsDrivePoses() {
        var state = snapshot();
        RecallVisuals.update(state);
        assertEquals(3, RecallVisuals.visible().size());
        assertEquals(20, RecallVisuals.visible().getFirst().id());
        assertTrue(RecallVisuals.progress(10) >= .5f);
        assertEquals(-1, RecallVisuals.progress(30), 0);
        assertEquals(-1, RecallVisuals.progress(40), 0);
        assertEquals(-1, RecallVisuals.progress(50), 0);
        assertEquals(-1, RecallVisuals.progress(60), 0);

        var points = state.getAsJsonObject("units").getAsJsonArray("points");
        points.remove(0);
        points.get(0).getAsJsonObject().remove("recall");
        RecallVisuals.update(state);
        assertEquals(-1, RecallVisuals.progress(10), 0);
        assertEquals(-1, RecallVisuals.progress(20), 0);
        assertEquals(1, RecallVisuals.visible().size());
        state.remove("fog");
        RecallVisuals.update(state);
        assertTrue(RecallVisuals.visible().isEmpty());
    }

    @Test public void interpolationFreezesAtTheSnapshotLimitAndCannotInventArrival() {
        var sample = new RecallVisuals.Sample(10, "me", 0, 80, -1);
        assertEquals(.5f, sample.channelProgress(0), 0);
        assertEquals(.5125f, sample.channelProgress(2), 1e-6);
        assertEquals(sample.channelProgress(4), sample.channelProgress(13), 0);
        assertEquals(-1, sample.channelProgress(21), 0);
        assertEquals(-1, sample.arrivalProgress(1), 0);
        assertTrue(RecallTiming.remaining(1, 4) > 0);
        var arrived = new RecallVisuals.Sample(10, "me", 0, -1, 2);
        assertEquals(-1, arrived.channelProgress(0), 0);
        assertEquals(.5, arrived.arrivalProgress(5), 0);
        assertEquals(-1, arrived.arrivalProgress(12), 0);
    }
}
