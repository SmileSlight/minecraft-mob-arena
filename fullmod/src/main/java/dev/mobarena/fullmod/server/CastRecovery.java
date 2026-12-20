package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.engine.EngineClock;

/**
 * Actor-local dual-recovery action lock.
 *
 * <p>Separates {@code logicFreeAt} (when movement, basic attacks, and combo follow-ups unlock)
 * from {@code animEndAt} (when the full follow-through animation finishes if left uncancelled).
 * Persistent fields, missiles, and channels retain independent lifetimes.</p>
 */
final class CastRecovery {
    private record Buffered(int slot, long readyAt, long expiresAt, Runnable perform, Runnable reject) {}
    private String skill;
    private int serial, bufferTicks;
    private long started, activeEnd, logicFreeAt, animEndAt;
    private boolean earlyDash;
    private Buffered buffered;

    /** Commit the impact and required recovery for every weapon, leaving the visual tail walk-cancellable. */
    void beginBasic(int serial, long now, long nextAttack, boolean empowered, FrameProfile profile) {
        int available = (int)Math.max(0, nextAttack - now);
        if (profile == null || available == 0) return;
        if (profile.windupSource().equals("basic")) {
            int active = Math.min(available, profile.activeEngineTicks());
            beginDual(null, now, serial, active, Math.min(available - active, profile.logicRecoveryEngineTicks()),
                    Math.min(available - active, profile.animRecoveryEngineTicks()),
                    profile.bufferEngineTicks(), profile.earlyDash());
            return;
        }
        boolean heavy = empowered || profile.feedbackTier().equals("heavy");
        int active = Math.min(available, heavy ? Math.max(EngineClock.legacyTicksToEngine(2),
                profile.activeEngineTicks()) : profile.activeEngineTicks());
        int logic = Math.min(available - active, heavy ? Math.max(EngineClock.legacyTicksToEngine(3),
                profile.logicRecoveryEngineTicks()) : profile.logicRecoveryEngineTicks());
        beginDual(null, now, serial, active, logic, available - active, profile.bufferEngineTicks(), profile.earlyDash());
    }

    /** Legacy signature mapping {@code recoveryTicks} to logic lock and {@code recovery + cancelable} to full animation. */
    void begin(String skill, long now, int serial, int activeTicks, int recoveryTicks,
               int cancelableTicks, int bufferTicks, boolean earlyDash) {
        int logic = Math.max(0, recoveryTicks);
        int anim = logic + Math.max(0, cancelableTicks);
        beginDual(skill, now, serial, activeTicks, logic, anim, bufferTicks, earlyDash);
    }

    /** Millisecond-derived dual-recovery entry separating hard logic lock from visual follow-through. */
    void beginDual(String skill, long now, int serial, int activeTicks, int logicRecoveryTicks,
                   int animRecoveryTicks, int bufferTicks, boolean earlyDash) {
        end();
        this.skill = skill;
        this.serial = serial;
        int active = Math.max(0, activeTicks);
        int logic = Math.max(0, logicRecoveryTicks);
        int anim = Math.max(logic, Math.max(0, animRecoveryTicks));
        started = now;
        activeEnd = now + active;
        logicFreeAt = activeEnd + logic;
        animEndAt = activeEnd + anim;
        this.bufferTicks = Math.max(0, bufferTicks);
        this.earlyDash = earlyDash;
    }

    String skill() { return skill; }
    int serial() { return serial; }
    long logicFreeAt() { return logicFreeAt; }
    long animEndAt() { return animEndAt; }

    /** True while hard logic recovery locks movement/basic/skill follow-ups. */
    boolean logicLocked(long now) { return serial != 0 && now < logicFreeAt; }

    /** True while visual follow-through animation is still playing (even after logic unlocks). */
    boolean animActive(long now) { return serial != 0 && now < animEndAt; }

    /** Backward-compatible alias for {@link #logicLocked(long)}. */
    boolean movementLocked(long now) { return logicLocked(now); }

    /** True once the full animation recovery tail has completed. */
    boolean expired(long now) { return serial != 0 && now >= animEndAt; }

    boolean canFollow(long now, boolean dash) { return serial == 0 || now >= readyAt(dash); }
    private long readyAt(boolean dash) { return dash && earlyDash ? activeEnd : logicFreeAt; }

    boolean acceptsBuffer(long now, boolean dash) {
        long ready = readyAt(dash);
        return serial != 0 && now >= started && now < ready
                && ready - now <= bufferTicks;
    }

    boolean intercept(long now, int slot, boolean dash, Runnable perform, Runnable reject) {
        if (canFollow(now, dash)) return false;
        long ready = readyAt(dash);
        // A zero-length buffer rejects early input. Only the most recent accepted command survives.
        if (acceptsBuffer(now, dash)) {
            discard();
            buffered = new Buffered(slot, ready, now + bufferTicks, perform, reject);
        } else reject.run();
        return true;
    }

    void cancelBuffered(int slot) { if (buffered != null && buffered.slot == slot) discard(); }

    void tick(long now) {
        if (buffered == null) return;
        if (now > buffered.expiresAt) {
            discard();
            return;
        }
        if (now < buffered.readyAt) return;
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
