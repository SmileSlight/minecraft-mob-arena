package dev.mobarena.fullmod.server;

import java.util.concurrent.TimeUnit;

/** Empty-room lifetime is independent of playing time, including an empty dedicated server's sleep. */
final class MatchVacancy {
    static final int GRACE_SECONDS = 180;
    private int vacantTicks;
    private long since;

    void occupied() { vacantTicks = 0; }

    boolean tick(boolean occupied, long nanos) {
        if (occupied) {
            occupied();
            return false;
        }
        if (vacantTicks++ == 0) since = nanos;
        return expired(nanos);
    }

    boolean expired(long nanos) {
        return vacantTicks >= GRACE_SECONDS * MatchPhaseClock.SECOND
                || vacantTicks > 0 && nanos - since >= TimeUnit.SECONDS.toNanos(GRACE_SECONDS);
    }
}
