package dev.mobarena.fullmod.client.rig;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Blockbench-compatible, millisecond-authored skeletal animation clip with keyframe tracks and notifies.
 *
 * <p>Supports two JSON authoring conventions transparently:</p>
 * <ol>
 *   <li><b>Native MobArena / Engine schema</b>: {@code durationMs}, {@code layer}, {@code mask},
 *       {@code loop}, {@code bones.{boneName}: [{timeMs, rot:[deg], pos:[px], scale:[s], easing}]},
 *       and {@code notifies: [{timeMs, type, payload}]}.</li>
 *   <li><b>Blockbench {@code .animation.json} export</b>: {@code animation_length} (seconds),
 *       {@code bones.{boneName}.{rotation|position|scale}.{timeSec}} maps.</li>
 * </ol>
 */
public final class AnimationClip {
    public record Keyframe(double timeMs, BoneTransform transform, RigEasing easing) {
        public Keyframe {
            timeMs = Double.isFinite(timeMs) ? Math.max(0.0, timeMs) : 0.0;
            transform = transform != null ? transform : BoneTransform.IDENTITY;
            easing = easing != null ? easing : RigEasing.EASE_IN_OUT;
        }
    }

    private final String id;
    private final double durationMs;
    private final boolean loop;
    private final int layer;
    private final BoneMask mask;
    private final Map<String, List<Keyframe>> tracks;
    private final List<AnimationNotify> notifies;
    private final ActionProfile profile;

    ActionProfile profile() { return profile; }

    public AnimationClip(String id, double durationMs, boolean loop, int layer, BoneMask mask,
                         Map<String, List<Keyframe>> tracks, List<AnimationNotify> notifies) {
        this(id, durationMs, loop, layer, mask, tracks, notifies, null);
    }

    AnimationClip(String id, double durationMs, boolean loop, int layer, BoneMask mask,
                  Map<String, List<Keyframe>> tracks, List<AnimationNotify> notifies, ActionProfile profile) {
        this.profile = profile;
        this.id = id == null ? "" : id;
        this.durationMs = Double.isFinite(durationMs) ? Math.max(1.0, durationMs) : 500.0;
        this.loop = loop;
        this.layer = Math.clamp(layer, 1, 5);
        this.mask = mask != null ? mask : BoneMask.FULL_BODY;
        Map<String, List<Keyframe>> copy = new LinkedHashMap<>();
        if (tracks != null) {
            for (var entry : tracks.entrySet()) {
                List<Keyframe> sorted = new ArrayList<>(entry.getValue());
                sorted.sort(Comparator.comparingDouble(Keyframe::timeMs));
                if (!sorted.isEmpty()) copy.put(entry.getKey(), List.copyOf(sorted));
            }
        }
        this.tracks = Collections.unmodifiableMap(copy);
        List<AnimationNotify> sortedNotifies = notifies != null ? new ArrayList<>(notifies) : new ArrayList<>();
        Collections.sort(sortedNotifies);
        this.notifies = List.copyOf(sortedNotifies);
    }

    public String id() { return id; }
    public double durationMs() { return durationMs; }
    public boolean loop() { return loop; }
    public int layer() { return layer; }
    public BoneMask mask() { return mask; }
    public Map<String, List<Keyframe>> tracks() { return tracks; }
    public List<AnimationNotify> notifies() { return notifies; }

    /**
     * Evaluates every bone track at {@code timeMs} and writes the resulting local transforms into {@code out}.
     */
    public void sample(double timeMs, Map<String, BoneTransform> out) {
        if (out == null || tracks.isEmpty()) return;
        double t = normalizeTime(timeMs);
        for (var entry : tracks.entrySet()) {
            out.put(entry.getKey(), sampleTrack(entry.getValue(), t));
        }
    }

    /** Evaluates a single bone track at {@code timeMs}, returning {@link BoneTransform#IDENTITY} if absent. */
    public BoneTransform sampleBone(String boneName, double timeMs) {
        List<Keyframe> frames = tracks.get(boneName);
        if (frames == null || frames.isEmpty()) return BoneTransform.IDENTITY;
        return sampleTrack(frames, normalizeTime(timeMs));
    }

    public double normalizeTime(double timeMs) {
        if (!Double.isFinite(timeMs) || timeMs <= 0.0) return 0.0;
        if (loop) return timeMs % durationMs;
        return Math.min(timeMs, durationMs);
    }

    private static BoneTransform sampleTrack(List<Keyframe> frames, double t) {
        int n = frames.size();
        if (n == 1) return frames.getFirst().transform();
        Keyframe first = frames.getFirst();
        if (t <= first.timeMs()) return first.transform();
        Keyframe last = frames.get(n - 1);
        if (t >= last.timeMs()) return last.transform();

        // Binary search for the right-hand keyframe
        int lo = 0, hi = n - 1;
        while (lo + 1 < hi) {
            int mid = (lo + hi) >>> 1;
            if (frames.get(mid).timeMs() <= t) lo = mid;
            else hi = mid;
        }
        Keyframe a = frames.get(lo);
        Keyframe b = frames.get(hi);
        double span = Math.max(1.0e-4, b.timeMs() - a.timeMs());
        float alpha = (float) ((t - a.timeMs()) / span);
        // Outgoing segment uses the target keyframe's easing (standard Blockbench/timeline convention).
        float eased = b.easing().evaluate(alpha);
        return BoneTransform.lerp(a.transform(), b.transform(), eased);
    }

    /** Parses a JSON object representing a single clip (or unwraps a Blockbench {@code animations} wrapper). */
    public static AnimationClip fromJson(String id, JsonObject root) {
        if (root == null) return null;
        JsonObject obj = root;
        // Support Blockbench multi-animation wrapper: { "animations": { "<name>": { ... } } }
        if (!obj.has("bones") && obj.has("animations") && obj.get("animations").isJsonObject()) {
            JsonObject anims = obj.getAsJsonObject("animations");
            if (!anims.entrySet().isEmpty()) {
                var first = anims.entrySet().iterator().next();
                if (first.getValue().isJsonObject()) obj = first.getValue().getAsJsonObject();
            }
        }
        double durationMs;
        if (obj.has("durationMs")) durationMs = safeDouble(obj.get("durationMs"), 500.0);
        else if (obj.has("animation_length")) durationMs = safeDouble(obj.get("animation_length"), 0.5) * 1000.0;
        else if (obj.has("duration")) durationMs = safeDouble(obj.get("duration"), 0.5) * 1000.0;
        else durationMs = 500.0;

        boolean loop = obj.has("loop") && obj.get("loop").isJsonPrimitive()
                && (obj.get("loop").getAsJsonPrimitive().isBoolean()
                ? obj.get("loop").getAsBoolean()
                : "true".equalsIgnoreCase(obj.get("loop").getAsString()));
        int layer = obj.has("layer") ? (int) Math.round(safeDouble(obj.get("layer"), 4.0)) : 4;
        BoneMask mask = obj.has("mask") ? BoneMask.byName(obj.get("mask").getAsString())
                : (layer == 3 ? BoneMask.UPPER_BODY : BoneMask.FULL_BODY);

        Map<String, List<Keyframe>> tracks = new LinkedHashMap<>();
        double maxKeyMs = 0.0;
        if (obj.has("bones") && obj.get("bones").isJsonObject()) {
            JsonObject bones = obj.getAsJsonObject("bones");
            for (var entry : bones.entrySet()) {
                String boneName = entry.getKey();
                JsonElement val = entry.getValue();
                List<Keyframe> parsed = val.isJsonArray()
                        ? parseKeyframeArray(val.getAsJsonArray())
                        : val.isJsonObject() ? parseBlockbenchBone(val.getAsJsonObject()) : List.of();
                if (!parsed.isEmpty()) {
                    tracks.put(boneName, parsed);
                    for (Keyframe kf : parsed) maxKeyMs = Math.max(maxKeyMs, kf.timeMs());
                }
            }
        }
        if (durationMs <= 1.0 && maxKeyMs > 0.0) durationMs = maxKeyMs;

        List<AnimationNotify> notifies = new ArrayList<>();
        if (obj.has("notifies") && obj.get("notifies").isJsonArray()) {
            for (JsonElement elem : obj.getAsJsonArray("notifies")) {
                if (!elem.isJsonObject()) continue;
                JsonObject n = elem.getAsJsonObject();
                double timeMs = n.has("timeMs") ? safeDouble(n.get("timeMs"), 0.0)
                        : safeDouble(n.get("time"), 0.0) * 1000.0;
                String type = n.has("type") ? n.get("type").getAsString() : "";
                String payload = n.has("payload") ? n.get("payload").getAsString() : "";
                if (!type.isBlank()) notifies.add(new AnimationNotify(timeMs, type, payload));
            }
        }
        return new AnimationClip(id, durationMs, loop, layer, mask, tracks, notifies);
    }

    private static List<Keyframe> parseKeyframeArray(JsonArray arr) {
        List<Keyframe> out = new ArrayList<>(arr.size());
        for (JsonElement elem : arr) {
            if (!elem.isJsonObject()) continue;
            JsonObject kf = elem.getAsJsonObject();
            double timeMs = kf.has("timeMs") ? safeDouble(kf.get("timeMs"), 0.0)
                    : safeDouble(kf.get("time"), 0.0) * 1000.0;
            float[] rotDeg = readVec3(kf, "rot", "rotation", 0.0F);
            float[] pos = readVec3(kf, "pos", "position", 0.0F);
            float[] scale = readVec3(kf, "scale", "scale", 1.0F);
            RigEasing easing = kf.has("easing") ? RigEasing.parse(kf.get("easing").getAsString()) : RigEasing.EASE_IN_OUT;
            BoneTransform transform = BoneTransform.of(
                    pos[0], pos[1], pos[2],
                    (float) Math.toRadians(rotDeg[0]),
                    (float) Math.toRadians(rotDeg[1]),
                    (float) Math.toRadians(rotDeg[2]),
                    scale[0], scale[1], scale[2]
            );
            out.add(new Keyframe(timeMs, transform, easing));
        }
        return out;
    }

    /** Parses Blockbench bone object: {@code { "rotation": {"0.0": [x,y,z], ...}, "position": ..., "scale": ... }}. */
    private static List<Keyframe> parseBlockbenchBone(JsonObject boneObj) {
        Map<Double, float[]> rots = new LinkedHashMap<>();
        Map<Double, float[]> poss = new LinkedHashMap<>();
        Map<Double, float[]> scales = new LinkedHashMap<>();
        Map<Double, RigEasing> easings = new LinkedHashMap<>();
        readBlockbenchChannel(boneObj.get("rotation"), rots, easings, 0.0F);
        readBlockbenchChannel(boneObj.get("position"), poss, easings, 0.0F);
        readBlockbenchChannel(boneObj.get("scale"), scales, easings, 1.0F);

        List<Double> times = new ArrayList<>();
        for (Double t : rots.keySet()) if (!times.contains(t)) times.add(t);
        for (Double t : poss.keySet()) if (!times.contains(t)) times.add(t);
        for (Double t : scales.keySet()) if (!times.contains(t)) times.add(t);
        Collections.sort(times);

        List<Keyframe> out = new ArrayList<>(times.size());
        float[] curRot = {0, 0, 0}, curPos = {0, 0, 0}, curScale = {1, 1, 1};
        for (double timeMs : times) {
            if (rots.containsKey(timeMs)) curRot = rots.get(timeMs);
            if (poss.containsKey(timeMs)) curPos = poss.get(timeMs);
            if (scales.containsKey(timeMs)) curScale = scales.get(timeMs);
            BoneTransform tr = BoneTransform.of(
                    curPos[0], curPos[1], curPos[2],
                    (float) Math.toRadians(curRot[0]),
                    (float) Math.toRadians(curRot[1]),
                    (float) Math.toRadians(curRot[2]),
                    curScale[0], curScale[1], curScale[2]
            );
            out.add(new Keyframe(timeMs, tr, easings.getOrDefault(timeMs, RigEasing.EASE_IN_OUT)));
        }
        return out;
    }

    private static void readBlockbenchChannel(JsonElement channel, Map<Double, float[]> out,
                                              Map<Double, RigEasing> easings, float defVal) {
        if (channel == null) return;
        if (channel.isJsonArray()) {
            out.put(0.0, readArray3(channel.getAsJsonArray(), defVal));
            return;
        }
        if (!channel.isJsonObject()) return;
        for (var entry : channel.getAsJsonObject().entrySet()) {
            double timeMs;
            try {
                timeMs = Double.parseDouble(entry.getKey()) * 1000.0;
            } catch (NumberFormatException ignored) {
                continue;
            }
            JsonElement v = entry.getValue();
            if (v.isJsonArray()) {
                out.put(timeMs, readArray3(v.getAsJsonArray(), defVal));
            } else if (v.isJsonObject()) {
                JsonObject ko = v.getAsJsonObject();
                if (ko.has("vector") && ko.get("vector").isJsonArray()) {
                    out.put(timeMs, readArray3(ko.getAsJsonArray("vector"), defVal));
                } else if (ko.has("post") && ko.get("post").isJsonArray()) {
                    out.put(timeMs, readArray3(ko.getAsJsonArray("post"), defVal));
                }
                if (ko.has("lerp_mode")) {
                    easings.put(timeMs, RigEasing.parse(ko.get("lerp_mode").getAsString()));
                }
            }
        }
    }

    private static float[] readVec3(JsonObject obj, String primary, String alt, float defVal) {
        JsonElement el = obj.has(primary) ? obj.get(primary) : obj.get(alt);
        if (el != null && el.isJsonArray()) return readArray3(el.getAsJsonArray(), defVal);
        return new float[]{defVal, defVal, defVal};
    }

    private static float[] readArray3(JsonArray arr, float defVal) {
        float x = arr.size() > 0 ? (float) safeDouble(arr.get(0), defVal) : defVal;
        float y = arr.size() > 1 ? (float) safeDouble(arr.get(1), defVal) : defVal;
        float z = arr.size() > 2 ? (float) safeDouble(arr.get(2), defVal) : defVal;
        return new float[]{x, y, z};
    }

    private static double safeDouble(JsonElement el, double fallback) {
        if (el == null || !el.isJsonPrimitive()) return fallback;
        try {
            double v = el.getAsDouble();
            return Double.isFinite(v) ? v : fallback;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }
}
