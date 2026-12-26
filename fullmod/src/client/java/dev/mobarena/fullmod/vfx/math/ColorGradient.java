package dev.mobarena.fullmod.vfx.math;

import java.util.Arrays;
import java.util.Comparator;

/**
 * Multi-stop RGBA color gradient over normalized age {@code [0, 1]} supporting optional
 * shortest-arc HSV hue shift so bright hot cores transition cleanly into cool stylized edges.
 */
public final class ColorGradient {
    public record Stop(float time, float r, float g, float b, float a) {}

    private final Stop[] stops;
    private final boolean hueShift;

    private ColorGradient(Stop[] stops, boolean hueShift) {
        this.stops = stops;
        this.hueShift = hueShift;
    }

    public static ColorGradient solid(int rgb, float alpha) {
        return new ColorGradient(new Stop[]{stop(0.0F, rgb, alpha)}, false);
    }

    public static ColorGradient twoStop(int startRgb, float startAlpha, int endRgb, float endAlpha, boolean hueShift) {
        return new ColorGradient(new Stop[]{
                stop(0.0F, startRgb, startAlpha),
                stop(1.0F, endRgb, endAlpha)
        }, hueShift);
    }

    public static ColorGradient of(boolean hueShift, Stop... stops) {
        if (stops == null || stops.length == 0) return solid(0xFFFFFF, 1.0F);
        Stop[] sorted = Arrays.copyOf(stops, stops.length);
        Arrays.sort(sorted, Comparator.comparingDouble(Stop::time));
        return new ColorGradient(sorted, hueShift);
    }

    public static Stop stop(float time, int rgb, float alpha) {
        return new Stop(
                Easing.clamp01(time),
                ((rgb >>> 16) & 0xFF) / 255.0F,
                ((rgb >>> 8) & 0xFF) / 255.0F,
                (rgb & 0xFF) / 255.0F,
                Easing.clamp01(alpha)
        );
    }

    /** Evaluates the gradient into {@code outRgba[0..3]} as linear [0, 1] floats. */
    public void evaluate(float age, float[] outRgba) {
        if (stops.length == 1) {
            Stop s = stops[0];
            outRgba[0] = s.r(); outRgba[1] = s.g(); outRgba[2] = s.b(); outRgba[3] = s.a();
            return;
        }
        float t = Easing.clamp01(age);
        if (t <= stops[0].time()) {
            Stop s = stops[0];
            outRgba[0] = s.r(); outRgba[1] = s.g(); outRgba[2] = s.b(); outRgba[3] = s.a();
            return;
        }
        Stop last = stops[stops.length - 1];
        if (t >= last.time()) {
            outRgba[0] = last.r(); outRgba[1] = last.g(); outRgba[2] = last.b(); outRgba[3] = last.a();
            return;
        }
        for (int i = 0; i < stops.length - 1; i++) {
            Stop a = stops[i];
            Stop b = stops[i + 1];
            if (t <= b.time()) {
                float span = b.time() - a.time();
                float u = span <= 1.0e-6F ? 1.0F : (t - a.time()) / span;
                interpolate(a, b, u, outRgba);
                return;
            }
        }
        outRgba[0] = last.r(); outRgba[1] = last.g(); outRgba[2] = last.b(); outRgba[3] = last.a();
    }

    public int evaluateArgb(float age) {
        float[] rgba = new float[4];
        evaluate(age, rgba);
        int a = Math.clamp(Math.round(rgba[3] * 255.0F), 0, 255);
        int r = Math.clamp(Math.round(rgba[0] * 255.0F), 0, 255);
        int g = Math.clamp(Math.round(rgba[1] * 255.0F), 0, 255);
        int b = Math.clamp(Math.round(rgba[2] * 255.0F), 0, 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private void interpolate(Stop a, Stop b, float u, float[] out) {
        out[3] = a.a() + (b.a() - a.a()) * u;
        if (!hueShift) {
            out[0] = a.r() + (b.r() - a.r()) * u;
            out[1] = a.g() + (b.g() - a.g()) * u;
            out[2] = a.b() + (b.b() - a.b()) * u;
            return;
        }
        float[] hsvA = rgbToHsv(a.r(), a.g(), a.b());
        float[] hsvB = rgbToHsv(b.r(), b.g(), b.b());
        float h;
        if (hsvA[1] < 0.04F) {
            h = hsvB[0];
        } else if (hsvB[1] < 0.04F) {
            h = hsvA[0];
        } else {
            float dh = hsvB[0] - hsvA[0];
            if (dh > 0.5F) dh -= 1.0F;
            else if (dh < -0.5F) dh += 1.0F;
            h = (hsvA[0] + dh * u + 1.0F) % 1.0F;
        }
        float s = hsvA[1] + (hsvB[1] - hsvA[1]) * u;
        float v = hsvA[2] + (hsvB[2] - hsvA[2]) * u;
        hsvToRgb(h, s, v, out);
    }

    private static float[] rgbToHsv(float r, float g, float b) {
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        float h = 0.0F;
        if (delta > 1.0e-5F) {
            if (max == r) h = ((g - b) / delta) % 6.0F;
            else if (max == g) h = ((b - r) / delta) + 2.0F;
            else h = ((r - g) / delta) + 4.0F;
            h /= 6.0F;
            if (h < 0.0F) h += 1.0F;
        }
        float s = max <= 1.0e-5F ? 0.0F : delta / max;
        return new float[]{h, s, max};
    }

    private static void hsvToRgb(float h, float s, float v, float[] out) {
        float c = v * s;
        float x = c * (1.0F - Math.abs(((h * 6.0F) % 2.0F) - 1.0F));
        float m = v - c;
        float r, g, b;
        float h6 = h * 6.0F;
        if (h6 < 1.0F) { r = c; g = x; b = 0; }
        else if (h6 < 2.0F) { r = x; g = c; b = 0; }
        else if (h6 < 3.0F) { r = 0; g = c; b = x; }
        else if (h6 < 4.0F) { r = 0; g = x; b = c; }
        else if (h6 < 5.0F) { r = x; g = 0; b = c; }
        else { r = c; g = 0; b = x; }
        out[0] = r + m;
        out[1] = g + m;
        out[2] = b + m;
    }
}
