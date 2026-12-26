package dev.mobarena.fullmod.anim.clip;

/** Keyframe timeline event triggered deterministically when clip playback crosses {@code timestamp}. */
public record AnimEvent(float timestamp, String eventId, String payload) implements Comparable<AnimEvent> {
    public AnimEvent(float timestamp, String eventId) {
        this(timestamp, eventId, "");
    }

    @Override
    public int compareTo(AnimEvent other) {
        return Float.compare(this.timestamp, other.timestamp);
    }
}
