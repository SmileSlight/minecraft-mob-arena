package dev.mobarena.fullmod.client.rig;

/**
 * Time-stamped client presentation event on an {@link AnimationClip}.
 *
 * <p><b>Architecture invariant:</b> Animation notifies drive <i>client presentation only</i>
 * (weapon trails, socket sparks, muzzle flashes, dust puffs, local sound accents). They never
 * decide server hitboxes, damage, or gameplay state.</p>
 */
public record AnimationNotify(double timeMs, String type, String payload) implements Comparable<AnimationNotify> {
    public static final String TRAIL_ON = "TRAIL_ON";
    public static final String TRAIL_OFF = "TRAIL_OFF";
    public static final String SOCKET_VFX = "SOCKET_VFX";
    public static final String SOUND_CUE = "SOUND_CUE";
    public static final String MUZZLE_FLASH = "MUZZLE_FLASH";
    public static final String DUST_PUFF = "DUST_PUFF";

    public AnimationNotify {
        timeMs = Double.isFinite(timeMs) ? Math.max(0.0, timeMs) : 0.0;
        type = type == null ? "" : type.trim().toUpperCase(java.util.Locale.ROOT);
        payload = payload == null ? "" : payload;
    }

    @Override
    public int compareTo(AnimationNotify other) {
        return Double.compare(this.timeMs, other.timeMs);
    }

    /**
     * Reads a {@code key=value} parameter from a semicolon-delimited payload string
     * (e.g. {@code "core=#FFF3C4;rim=#FF5500;width=1.15"}).
     */
    public String param(String key, String fallback) {
        if (payload.isEmpty() || key == null || key.isEmpty()) return fallback;
        String[] parts = payload.split(";");
        for (String part : parts) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            if (part.substring(0, eq).trim().equalsIgnoreCase(key)) {
                String value = part.substring(eq + 1).trim();
                return value.isEmpty() ? fallback : value;
            }
        }
        return fallback;
    }

    /** Parses an RGB hex color parameter such as {@code #FF6A00}, falling back to {@code fallbackRgb}. */
    public int colorParam(String key, int fallbackRgb) {
        String raw = param(key, "");
        if (raw.length() == 7 && raw.charAt(0) == '#') {
            try {
                return Integer.parseInt(raw.substring(1), 16) & 0x00FFFFFF;
            } catch (NumberFormatException ignored) {
                return fallbackRgb & 0x00FFFFFF;
            }
        }
        return fallbackRgb & 0x00FFFFFF;
    }

    /** Parses a floating-point parameter, clamped to {@code [min, max]}. */
    public float floatParam(String key, float fallback, float min, float max) {
        String raw = param(key, "");
        if (raw.isEmpty()) return fallback;
        try {
            float parsed = Float.parseFloat(raw);
            return Float.isFinite(parsed) ? Math.clamp(parsed, min, max) : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
