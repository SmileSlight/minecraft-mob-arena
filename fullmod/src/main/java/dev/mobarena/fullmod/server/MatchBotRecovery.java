package dev.mobarena.fullmod.server;

/** One seat's disengage decisions, expressed in room ticks (20 Hz) and fractions of maximum life. */
final class MatchBotRecovery {
    enum Action { ADVANCE, FINISH, STEP_BACK, DEFEND, GO_HOME, SETTLE, RECALL, REFILL }

    record Threat(boolean inTowerRange, boolean outnumbered, boolean sheltered,
                  boolean safe, boolean canFinish) {}

    private record Policy(double critical, double leave, double resume, double outnumbered,
                          int stepTicks, int defendTicks, int settleTicks, int retryTicks) {}

    private final Policy policy;
    private boolean recovering, pressureSeen;
    private int finishUntil = -1, stepUntil, defendUntil, safeSince = -1, shelterSince = -1, retryAt;

    MatchBotRecovery(String difficulty) {
        policy = switch (difficulty) {
            case "easy" -> new Policy(.06, .12, .24, .25, 14, 30, 32, 100);
            case "hard" -> new Policy(.10, .20, .36, .45, 22, 50, 18, 60);
            default -> new Policy(.08, .16, .30, .35, 18, 40, 24, 80);
        };
    }

    void reset() {
        recovering = pressureSeen = false;
        stepUntil = defendUntil = retryAt = 0;
        safeSince = shelterSince = finishUntil = -1;
    }

    void interrupted(int now) {
        retryAt = now + policy.retryTicks;
        safeSince = -1;
    }

    boolean canRecall(int now) { return now >= retryAt; }

    boolean considerFinish(double health) {
        return !recovering && health > policy.critical && health <= policy.leave;
    }

    Action decide(int now, double health, double fromHome, Threat threats) {
        if (fromHome <= 7) {
            reset();
            return health < .94 ? Action.REFILL : Action.ADVANCE;
        }
        if (recovering && health >= policy.resume) {
            // Healing in the field is enough to return to the lane. Shopping is evaluated separately.
            recovering = false;
            safeSince = shelterSince = -1;
        }
        if (health > policy.leave) finishUntil = -1;
        boolean danger = threats.outnumbered && !threats.sheltered && health <= policy.outnumbered;
        if (!threats.outnumbered) pressureSeen = false;
        if (!recovering && health <= policy.leave) {
            // One second to finish a target already in reach, never to chase one into danger.
            if (considerFinish(health) && threats.canFinish && !danger && !threats.inTowerRange) {
                if (finishUntil < 0) finishUntil = now + 20;
                if (now < finishUntil) return Action.FINISH;
            }
            recovering = true;
            stepUntil = defendUntil = 0;
        }
        if (threats.inTowerRange) {
            // Exit a live tower first. Once clear, hold outside its range instead of running home.
            stepUntil = 0;
            defendUntil = now + policy.defendTicks;
            safeSince = -1;
            return Action.STEP_BACK;
        }
        if (recovering) {
            if (fromHome <= 32) {
                safeSince = shelterSince = -1;
                return Action.GO_HOME;
            }
            if (threats.safe) {
                shelterSince = -1;
                if (!canRecall(now)) return Action.GO_HOME;
                if (safeSince < 0) safeSince = now;
                return now - safeSince >= policy.settleTicks ? Action.RECALL : Action.SETTLE;
            }
            safeSince = -1;
            if (!threats.sheltered) shelterSince = -1;
            else if (health > policy.critical) {
                if (shelterSince < 0) shelterSince = now;
                if (now - shelterSince < policy.defendTicks) return Action.DEFEND;
            }
            return Action.STEP_BACK;
        }

        // A numerical disadvantage gets a single short step back, followed by a defensive pause.
        // Holding the same lane against two opponents must not trigger a series of retreats.
        if (danger && !pressureSeen) {
            pressureSeen = true;
            if (now >= defendUntil) {
                stepUntil = now + policy.stepTicks;
                defendUntil = stepUntil + policy.defendTicks;
            }
        }
        if (threats.sheltered) stepUntil = 0;
        if (now < stepUntil) return Action.STEP_BACK;
        if (danger || now < defendUntil) return Action.DEFEND;
        return Action.ADVANCE;
    }
}
