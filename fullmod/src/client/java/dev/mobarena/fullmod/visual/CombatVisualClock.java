package dev.mobarena.fullmod.visual;

import net.minecraft.client.Minecraft;

/** A visual-only clock. Hit stop never pauses input, packets, vanilla motion or server rules. */
final class CombatVisualClock {
    private static long lastReal = System.nanoTime();
    private static long visual = lastReal;
    private static long frozenUntil;
    private static long nextFreeze;

    private CombatVisualClock() {}

    static synchronized long now() {
        long real = System.nanoTime();
        if (!Minecraft.getInstance().isPaused()) {
            long movingFrom = Math.max(lastReal, Math.min(real, frozenUntil));
            visual += Math.max(0, real - movingFrom);
        }
        lastReal = real;
        return visual;
    }

    static synchronized void hitStop(int milliseconds) {
        now();
        // Repeated hits cannot keep the renderer frozen forever.
        long real = System.nanoTime();
        int duration = Math.clamp(milliseconds, 0, 65);
        if (duration > 0 && real >= nextFreeze) {
            frozenUntil = real + duration * 1_000_000L;
            nextFreeze = real + 180_000_000L;
        }
    }

    static synchronized long frozenUntil() { return frozenUntil; }

    static synchronized void clear() {
        now();
        frozenUntil = 0;
        nextFreeze = 0;
    }
}
