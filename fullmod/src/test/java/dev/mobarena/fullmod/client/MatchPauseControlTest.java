package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchPauseControlTest {
    private static JsonObject room(int voters, int needed) {
        var state = new JsonObject();
        state.addProperty("pauseAllowed", true);
        var ballot = new JsonObject();
        ballot.addProperty("voters", voters);
        ballot.addProperty("needed", needed);
        state.add("pauseVote", ballot);
        return state;
    }

    @Test public void requiresExplicitServerSupport() {
        var state = room(1, 1);
        state.remove("pauseAllowed");
        state.addProperty("bots", true);
        assertEquals(MatchPauseControl.OFF, MatchPauseControl.read(state));
        state.addProperty("pauseAllowed", false);
        assertFalse(MatchPauseControl.read(state).direct());
        assertFalse(MatchPauseControl.read(null).allowed());
    }

    @Test public void singleHumanCanPauseAndResumeDirectly() {
        var state = room(1, 1);
        var before = MatchPauseControl.read(state);
        assertTrue(before.direct());
        assertEquals("pause", before.action());
        assertEquals("", before.banner());
        state.addProperty("paused", true);
        var after = MatchPauseControl.read(state);
        assertTrue(after.direct());
        assertEquals("resume", after.action());
        assertTrue(after.banner().contains("继续"));
    }

    @Test public void pauseVoteIsIndependentOfTeamSurrender() {
        var state = room(4, 3);
        var surrender = new JsonObject();
        surrender.addProperty("seconds", 29);
        surrender.addProperty("mine", "yes");
        state.add("vote", surrender);
        assertFalse(MatchPauseControl.read(state).voting());
        assertFalse(MatchPauseControl.read(state).direct());
        var ballot = state.getAsJsonObject("pauseVote");
        ballot.addProperty("seconds", 14);
        ballot.addProperty("yes", 2);
        var vote = MatchPauseControl.read(state);
        assertTrue(vote.voting());
        assertTrue(vote.banner().contains("请投票"));
        assertTrue(vote.banner().contains("2/3"));
        assertTrue(vote.banner().contains("14 秒"));
        ballot.addProperty("mine", "no");
        ballot.addProperty("no", 1);
        assertTrue(MatchPauseControl.read(state).banner().contains("已拒绝"));
        assertTrue(MatchPauseControl.read(state).hint().contains("拒绝 1 票"));
        state.addProperty("paused", true);
        ballot.addProperty("mine", "absent");
        assertTrue(MatchPauseControl.read(state).banner().contains("恢复表决"));
        assertTrue(MatchPauseControl.read(state).banner().contains("旁观"));
    }

    @Test public void pauseAndSurrenderShareARowWithoutCoveringMapOrOtherButtons() {
        for (int width : new int[]{320, 480, 540, 960, 1920}) {
            for (int height : new int[]{240, 270, 330, 540, 1080}) {
                var layout = MatchHud.Layout.of(width, height);
                int left = layout.decisionX(), top = layout.decisionY();
                assertTrue(left >= 0 && left + layout.size() <= width);
                assertTrue(top >= 0 && top + MatchHud.Layout.DECISION_HEIGHT <= height);
                assertTrue(layout.pauseButton(left + 12, top + 10));
                assertFalse(layout.pauseButton(left + layout.pauseWidth(), top));
                assertTrue(layout.decision(left + layout.pauseWidth() + 2, top));
                assertTrue(layout.size() - layout.pauseWidth() - 2 >= 46);
                for (int x = left; x < left + layout.size(); x++) {
                    for (int y = top; y < top + MatchHud.Layout.DECISION_HEIGHT; y++) {
                        assertTrue(layout.contains(x, y));
                        assertFalse(layout.map(x, y));
                        assertEquals(-1, layout.button(x, y));
                    }
                }
            }
        }
    }
}
