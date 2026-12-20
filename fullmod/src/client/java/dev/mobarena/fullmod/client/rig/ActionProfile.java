package dev.mobarena.fullmod.client.rig;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Contact-anchored timing for a single local action. The profile contains additive
 * poses on the character's real bones. Bake once at resource reload, never per actor.
 * Event-driven clips keep their native time axis for channels, guards and repeated hits.
 */
record ActionProfile(double contactMs, double logicFreeAtMs, boolean eventDriven) {
    ActionProfile {
        if (!Double.isFinite(contactMs) || contactMs <= 0 || !Double.isFinite(logicFreeAtMs)
                || logicFreeAtMs < contactMs) throw new IllegalArgumentException("Invalid action timing");
    }

    static void install(String hero, JsonObject rows, Map<String, AnimationClip> clips) {
        var updates = new LinkedHashMap<String, AnimationClip>();
        for (var entry : rows.entrySet()) {
            JsonObject row = entry.getValue().getAsJsonObject();
            String id = hero + "/" + entry.getKey();
            // Some non-humanoids use a left and a right weight shift over one detailed swing.
            boolean alias = row.has("base");
            if (alias && clips.containsKey(id)) continue;
            AnimationClip base = clips.get(alias ? hero + "/" + row.get("base").getAsString() : id);
            // Leave resource-pack replacements with independent timings alone.
            if (base == null || base.durationMs() != row.get("baseDurationMs").getAsDouble()) continue;
            var profile = new ActionProfile(row.get("contactMs").getAsDouble(),
                    row.get("logicFreeAtMs").getAsDouble(), row.has("eventDriven") && row.get("eventDriven").getAsBoolean());
            updates.put(id, profile.bake(base, AnimationClip.fromJson(id, row), row.get("baseContactMs").getAsDouble()));
        }
        clips.putAll(updates);
    }

    // Preserve timing on both sides of contact even when a revision only changes the windup.
    static double mapTime(double t, double fromContact, double fromEnd, double toContact, double toEnd) {
        return t <= fromContact ? t * toContact / fromContact
                : toContact + (t - fromContact) * (toEnd - toContact) / (fromEnd - fromContact);
    }

    private AnimationClip bake(AnimationClip base, AnimationClip motion, double oldContact) {
        double end = motion.durationMs(), oldEnd = base.durationMs();
        if (!(oldContact > 0 && oldContact < oldEnd && contactMs < end && logicFreeAtMs <= end))
            throw new IllegalArgumentException("Contact outside " + base.id());
        var tracks = new LinkedHashMap<String, List<AnimationClip.Keyframe>>();
        for (var entry : base.tracks().entrySet()) {
            var frames = new ArrayList<AnimationClip.Keyframe>();
            for (var k : entry.getValue()) {
                double t = mapTime(k.timeMs(), oldContact, oldEnd, contactMs, end);
                frames.add(new AnimationClip.Keyframe(t, k.transform(), k.easing()));
            }
            tracks.put(entry.getKey(), frames);
        }
        for (var entry : motion.tracks().entrySet()) {
            String bone = entry.getKey();
            var times = new TreeMap<Double, RigEasing>();
            for (var k : entry.getValue()) times.put(k.timeMs(), k.easing());
            for (var k : tracks.getOrDefault(bone, List.of())) times.put(k.timeMs(), k.easing());
            var frames = new ArrayList<AnimationClip.Keyframe>();
            times.forEach((t, easing) -> {
                double original = mapTime(t, contactMs, end, oldContact, oldEnd);
                BoneTransform adjusted = BoneTransform.add(base.sampleBone(bone, original), motion.sampleBone(bone, t), 1);
                frames.add(new AnimationClip.Keyframe(t, adjusted, easing));
            });
            tracks.put(bone, frames);
        }
        // Existing weapon trails and bursts carry bespoke sockets, palette and widths.
        // Do not replay the same flash a second time at contact.
        var events = new ArrayList<AnimationNotify>();
        for (var n : base.notifies()) {
            events.add(new AnimationNotify(mapTime(n.timeMs(), oldContact, oldEnd, contactMs, end), n.type(), n.payload()));
        }
        for (var n : motion.notifies()) {
            if (events.stream().noneMatch(e -> (n.type().equals(e.type())
                    || AnimationNotify.MUZZLE_FLASH.equals(e.type())) && Math.abs(e.timeMs() - n.timeMs()) <= 65))
                events.add(n);
        }
        return new AnimationClip(motion.id(), end, base.loop(), base.layer(), base.mask(), tracks, events, this);
    }
}
