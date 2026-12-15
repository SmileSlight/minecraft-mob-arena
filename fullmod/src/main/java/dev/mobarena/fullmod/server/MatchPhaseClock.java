package dev.mobarena.fullmod.server;

/** Countdown for room transitions, advanced once per 20 Hz room tick, never per combat step. */
final class MatchPhaseClock {
    static final int SECOND = 20;
    private static final int UNLIMITED = -1;
    private int ticks;

    void start(String phase, boolean fillBots, int humans) {
        // Use the admitted human seats. A disconnect cancels the draft rather than changing its clock.
        boolean soloPractice = fillBots && humans == 1;
        ticks = switch (phase) {
            case "ban" -> soloPractice ? UNLIMITED : 25 * SECOND;
            case "pick" -> soloPractice ? UNLIMITED : 30 * SECOND;
            case "runes" -> soloPractice ? UNLIMITED : 60 * SECOND;
            case "result" -> 20 * SECOND;
            default -> 0;
        };
    }

    /** Fire once on the expiry tick. Manual actions advance the room independently of this timer. */
    boolean expiredOnTick() {
        return ticks > 0 && --ticks == 0;
    }

    int seconds() {
        return ticks == UNLIMITED ? UNLIMITED : (ticks + SECOND - 1) / SECOND;
    }
}
