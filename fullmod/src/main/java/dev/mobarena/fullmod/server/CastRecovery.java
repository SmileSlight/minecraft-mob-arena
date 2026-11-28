package dev.mobarena.fullmod.server;

/** Actor-local action lock. Persistent fields, missiles and channels have separate lifetimes. */
final class CastRecovery {
    private record Buffered(int slot, long readyAt, Runnable perform, Runnable reject) {}
    private String skill;
    private int serial, bufferTicks;
    private long started, activeEnd, freeAt, endAt;
    private boolean earlyDash;
    private Buffered buffered;

    void begin(String skill, long now, int serial, int activeTicks, int recoveryTicks,
               int cancelableTicks, int bufferTicks, boolean earlyDash) {
        end();
        this.skill = skill;
        this.serial = serial;
        started = now;
        activeEnd = now + activeTicks;
        freeAt = activeEnd + recoveryTicks;
        endAt = freeAt + cancelableTicks;
        this.bufferTicks = bufferTicks;
        this.earlyDash = earlyDash;
    }

    String skill() { return skill; }
    int serial() { return serial; }
    boolean movementLocked(long now) { return serial != 0 && now < freeAt; }
    boolean expired(long now) { return serial != 0 && now >= endAt; }
    boolean canFollow(long now, boolean dash) { return serial == 0 || now >= readyAt(dash); }
    private long readyAt(boolean dash) { return dash && earlyDash ? activeEnd : freeAt; }
    boolean acceptsBuffer(long now, boolean dash) {
        return serial != 0 && now >= started && now < readyAt(dash)
                && (now >= readyAt(dash)-bufferTicks || now < activeEnd && now >= activeEnd-bufferTicks);
    }

    boolean intercept(long now, int slot, boolean dash, Runnable perform, Runnable reject) {
        if (canFollow(now, dash)) return false;
        long ready = readyAt(dash);
        // Both the last active frames and the end of hard recovery accept a queued action.
        if (acceptsBuffer(now,dash)) {
            discard();
            buffered = new Buffered(slot, ready, perform, reject);
        } else reject.run();
        return true;
    }

    void cancelBuffered(int slot) { if (buffered != null && buffered.slot == slot) discard(); }
    void tick(long now) {
        if (buffered == null || now < buffered.readyAt) return;
        Runnable perform = buffered.perform;
        buffered = null;
        perform.run();
    }
    void end() {
        discard();
        skill = null;
        serial = 0;
    }
    private void discard() {
        Buffered old = buffered;
        buffered = null;
        if (old != null) old.reject.run();
    }
}
