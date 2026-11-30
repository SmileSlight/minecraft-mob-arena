package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.data.FrameProfile;

/** Authored motion landmarks mapped onto actual server WINDUP and release windows. */
final class CastFrames {
    private CastFrames() {}

    static float phase(FrameProfile frames, boolean windup, double elapsed, int duration) {
        float unit = (float)Math.clamp(elapsed / Math.max(1, duration), 0, 1);
        if (windup) {
            // Long telegraphs hold their coiled silhouette. Only the last three ticks start the swing.
            float snap = Math.min(1F / 3F, 3F / Math.max(1, duration));
            if (unit < 1 - snap) return .30F * unit / (1 - snap);
            return .30F + .10F * (unit - 1 + snap) / snap;
        }
        float active = Math.clamp((float)(frames.activeMs() / 50.0 / Math.max(1, duration)), .01F, .95F);
        return unit < active ? .45F + .12F * unit / active : .57F + .43F * (unit - active) / (1 - active);
    }

    /** Signed pose displacement: gather opposite the strike, snap through contact, overshoot and settle. */
    static float stroke(float phase) {
        if (phase < .30F) return -.63F * ease(phase / .30F);
        if (phase < .45F) return -.63F + 1.63F * ease((phase - .30F) / .15F);
        if (phase < .57F) return 1 + .12F * ease((phase - .45F) / .12F);
        return 1.12F * (1 - ease((phase - .57F) / .43F));
    }

    static float weight(float phase) {
        return ease(phase / .14F) * (1 - ease((phase - .55F) / .45F));
    }

    private static float ease(float value) {
        float t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
