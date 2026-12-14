package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.server.MatchBotRecovery.Threat;
import org.junit.Test;

import static dev.mobarena.fullmod.server.MatchBotRecovery.Action.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Pure decision tests, with time expressed in room ticks. */
public final class MatchBotRecoveryTest {
    private static final Threat HIT = new Threat(false, false, false, false, false);
    private static final Threat SAFE = new Threat(false, false, false, true, false);
    private static final Threat PRESSURE = new Threat(false, true, false, false, false);
    private static final Threat OWN_TOWER = new Threat(false, true, true, false, false);
    private static final Threat HOSTILE_TOWER = new Threat(true, false, false, false, true);
    private static final Threat LAST_HIT = new Threat(false, false, false, false, true);

    @Test public void healingInLaneBreaksRetreatWithoutRequiringFullHealth() {
        var bot = new MatchBotRecovery("normal");
        assertEquals(ADVANCE, bot.decide(0, .18, 80, HIT));
        assertEquals(STEP_BACK, bot.decide(1, .15, 80, HIT));
        assertEquals(STEP_BACK, bot.decide(2, .18, 80, HIT));
        assertEquals(STEP_BACK, bot.decide(3, .29, 80, HIT));
        assertEquals(ADVANCE, bot.decide(4, .30, 80, HIT));
        assertEquals(ADVANCE, bot.decide(5, .17, 80, HIT));
    }

    @Test public void difficultyChangesRetreatAndRecallWindows() {
        checkDifficulty("easy", .12, .24, 32, 100);
        checkDifficulty("normal", .16, .30, 24, 80);
        checkDifficulty("hard", .20, .36, 18, 60);
    }

    private static void checkDifficulty(String difficulty, double leave, double resume, int settle, int retry) {
        var bot = new MatchBotRecovery(difficulty);
        assertEquals(ADVANCE, bot.decide(0, leave + .01, 80, HIT));
        assertEquals(STEP_BACK, bot.decide(1, leave, 80, HIT));
        assertEquals(SETTLE, bot.decide(2, leave, 80, SAFE));
        assertEquals(SETTLE, bot.decide(2 + settle - 1, leave, 80, SAFE));
        assertEquals(RECALL, bot.decide(2 + settle, leave, 80, SAFE));
        bot.interrupted(100);
        assertFalse(bot.canRecall(100 + retry - 1));
        assertEquals(GO_HOME, bot.decide(100 + retry - 1, leave, 80, SAFE));
        assertTrue(bot.canRecall(100 + retry));
        assertEquals(SETTLE, bot.decide(100 + retry, leave, 80, SAFE));
        assertEquals(RECALL, bot.decide(100 + retry + settle, leave, 80, SAFE));
        bot.interrupted(300);
        assertEquals(STEP_BACK, bot.decide(301, resume - .01, 80, HIT));
        assertEquals(ADVANCE, bot.decide(302, resume, 80, HIT));
        bot.reset();
        assertTrue(bot.canRecall(303));
        assertEquals(ADVANCE, bot.decide(303, leave + .01, 80, HIT));
    }

    @Test public void dangerRestartsSafetyWindowAndNearbyFountainDoesNotRequireRecall() {
        var bot = new MatchBotRecovery("normal");
        assertEquals(SETTLE, bot.decide(0, .16, 80, SAFE));
        assertEquals(STEP_BACK, bot.decide(20, .16, 80, HIT));
        assertEquals(SETTLE, bot.decide(21, .16, 80, SAFE));
        assertEquals(SETTLE, bot.decide(44, .16, 80, SAFE));
        assertEquals(RECALL, bot.decide(45, .16, 80, SAFE));
        assertEquals(GO_HOME, bot.decide(80, .16, 32, SAFE));
        assertEquals(REFILL, bot.decide(81, .16, 7, SAFE));
        assertEquals(REFILL, bot.decide(82, .93, 7, SAFE));
        assertEquals(ADVANCE, bot.decide(83, .94, 7, SAFE));
    }

    @Test public void stayingOutnumberedCausesJustOneShortRetreat() {
        var bot = new MatchBotRecovery("normal");
        assertEquals(ADVANCE, bot.decide(0, .36, 80, PRESSURE));
        assertEquals(STEP_BACK, bot.decide(1, .34, 80, PRESSURE));
        assertEquals(STEP_BACK, bot.decide(18, .34, 80, PRESSURE));
        assertEquals(DEFEND, bot.decide(19, .34, 80, PRESSURE));
        assertEquals(DEFEND, bot.decide(58, .34, 80, PRESSURE));
        assertEquals(DEFEND, bot.decide(80, .34, 80, PRESSURE));
        assertEquals(ADVANCE, bot.decide(81, .34, 80, HIT));
        assertEquals(STEP_BACK, bot.decide(82, .34, 80, PRESSURE));
        assertEquals(DEFEND, bot.decide(83, .34, 80, OWN_TOWER));
        assertEquals(DEFEND, bot.decide(150, .34, 80, PRESSURE));
        assertEquals(STEP_BACK, bot.decide(151, .15, 80, PRESSURE));
    }

    @Test public void hostileTowerForcesExitAndAlliedTowerAllowsBriefDefense() {
        var bot = new MatchBotRecovery("normal");
        assertEquals(STEP_BACK, bot.decide(0, 1, 80, HOSTILE_TOWER));
        assertEquals(DEFEND, bot.decide(1, 1, 80, SAFE));
        assertEquals(ADVANCE, bot.decide(40, 1, 80, SAFE));
        assertEquals(STEP_BACK, bot.decide(41, .15, 80, HOSTILE_TOWER));
        assertEquals(DEFEND, bot.decide(42, .15, 80, OWN_TOWER));
        assertEquals(STEP_BACK, bot.decide(82, .15, 80, OWN_TOWER));
        assertEquals(SETTLE, bot.decide(83, .15, 80, SAFE));
    }

    @Test public void lowHealthFinishIsLimitedToOneSecondAndNeverOverridesCriticalHealth() {
        var bot = new MatchBotRecovery("normal");
        assertEquals(FINISH, bot.decide(0, .15, 80, LAST_HIT));
        assertEquals(FINISH, bot.decide(19, .15, 80, LAST_HIT));
        assertEquals(STEP_BACK, bot.decide(20, .15, 80, LAST_HIT));
        assertEquals(STEP_BACK, bot.decide(50, .15, 80, LAST_HIT));
        bot.reset();
        assertEquals(STEP_BACK, bot.decide(51, .08, 80, LAST_HIT));
        bot.reset();
        var surrounded = new Threat(false, true, false, false, true);
        assertEquals(STEP_BACK, bot.decide(52, .15, 80, surrounded));
    }
}
