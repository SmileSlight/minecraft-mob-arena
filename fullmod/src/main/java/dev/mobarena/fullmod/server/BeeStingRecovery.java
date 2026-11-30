package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;

/** The three post-release windows of bee R, measured from its authoritative impact tick. */
final class BeeStingRecovery {
    private record Buffered(long readyAt, int slot, Runnable perform, Runnable reject) {}
    private long activeAt;
    private int serial;
    private Buffered buffered;

    void begin(long now, int cue) {
        end();
        activeAt = now;
        serial = cue;
    }

    int serial() { return serial; }
    boolean movementLocked(long now) { return serial != 0 && now < activeAt + EngineClock.legacyTicksToEngine(6); }
    boolean expired(long now) { return serial != 0 && now >= activeAt + EngineClock.legacyTicksToEngine(13); }
    boolean canFollow(long now, int slot) {
        return serial == 0 || now >= activeAt + EngineClock.legacyTicksToEngine(slot == 1 ? 3 : 6);
    }

    /** Keep the most recent input in the three-tick active window. Only W can act on the first recovery tick. */
    boolean intercept(long now, int slot, Runnable perform, Runnable reject) {
        if (canFollow(now, slot)) return false;
        if (now < activeAt + EngineClock.legacyTicksToEngine(3)) {
            discard();
            buffered = new Buffered(activeAt + EngineClock.legacyTicksToEngine(slot == 1 ? 3 : 6), slot, perform, reject);
        } else reject.run();
        return true;
    }

    void cancelBuffered(int slot) {
        if (buffered != null && buffered.slot == slot) discard();
    }

    void tick(long now) {
        if (buffered == null || now < buffered.readyAt) return;
        Runnable action = buffered.perform;
        buffered = null;
        action.run();
    }

    void end() {
        discard();
        serial = 0;
    }

    private void discard() {
        Buffered old = buffered;
        buffered = null;
        if (old != null) old.reject.run();
    }
}
