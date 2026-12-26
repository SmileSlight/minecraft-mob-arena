package dev.mobarena.fullmod.vfx.math;

import java.util.Arrays;
import java.util.Comparator;

/** Keyframe float curve evaluated over normalized layer lifetime {@code age in [0, 1]}. */
public final class FloatCurve {
    public record Key(float time, float value, Easing easing) {
        public Key(float time, float value) {
            this(time, value, Easing.LINEAR);
        }
    }

    private final Key[] keys;

    private FloatCurve(Key[] keys) {
        this.keys = keys;
    }

    public static FloatCurve constant(float value) {
        return new FloatCurve(new Key[]{new Key(0.0F, value, Easing.LINEAR)});
    }

    public static FloatCurve linear(float start, float end) {
        return ramp(start, end, Easing.LINEAR);
    }

    public static FloatCurve ramp(float start, float end, Easing easing) {
        return new FloatCurve(new Key[]{
                new Key(0.0F, start, easing),
                new Key(1.0F, end, Easing.LINEAR)
        });
    }

    public static FloatCurve of(Key... keys) {
        if (keys == null || keys.length == 0) return constant(0.0F);
        Key[] sorted = Arrays.copyOf(keys, keys.length);
        Arrays.sort(sorted, Comparator.comparingDouble(Key::time));
        return new FloatCurve(sorted);
    }

    public static Key key(float time, float value) {
        return new Key(time, value, Easing.LINEAR);
    }

    public static Key key(float time, float value, Easing easing) {
        return new Key(time, value, easing == null ? Easing.LINEAR : easing);
    }

    public float evaluate(float age) {
        if (keys.length == 1) return keys[0].value();
        float t = Easing.clamp01(age);
        if (t <= keys[0].time()) return keys[0].value();
        Key last = keys[keys.length - 1];
        if (t >= last.time()) return last.value();
        for (int i = 0; i < keys.length - 1; i++) {
            Key a = keys[i];
            Key b = keys[i + 1];
            if (t <= b.time()) {
                float span = b.time() - a.time();
                if (span <= 1.0e-6F) return b.value();
                float u = a.easing().apply((t - a.time()) / span);
                return a.value() + (b.value() - a.value()) * u;
            }
        }
        return last.value();
    }
}
