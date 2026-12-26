package dev.mobarena.fullmod.anim.clip;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable skeletal animation clip storing bone channels, playback length (seconds),
 * loop mode, sorted keyframe {@link AnimEvent} timeline, and optional default bone mask.
 */
public final class AnimationClip {
    public enum LoopMode {
        ONCE,
        LOOP,
        HOLD_ON_LAST_FRAME
    }

    private final String name;
    private final float length;
    private final LoopMode loopMode;
    private final Map<String, BoneChannel> boneChannels;
    private final List<AnimEvent> events;
    private final Set<String> defaultBoneMask;

    public AnimationClip(String name, float length, LoopMode loopMode,
                         Map<String, BoneChannel> boneChannels, List<AnimEvent> events,
                         Set<String> defaultBoneMask) {
        this.name = name == null ? "clip" : name;
        this.length = Math.max(0.01F, length);
        this.loopMode = loopMode == null ? LoopMode.ONCE : loopMode;
        this.boneChannels = boneChannels == null
                ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(boneChannels));
        if (events == null || events.isEmpty()) {
            this.events = List.of();
        } else {
            List<AnimEvent> sorted = new ArrayList<>(events);
            Collections.sort(sorted);
            this.events = Collections.unmodifiableList(sorted);
        }
        this.defaultBoneMask = defaultBoneMask == null || defaultBoneMask.isEmpty()
                ? Set.of() : Set.copyOf(defaultBoneMask);
    }

    public AnimationClip(String name, float length, boolean loop,
                         Map<String, BoneChannel> boneChannels, List<AnimEvent> events) {
        this(name, length, loop ? LoopMode.LOOP : LoopMode.ONCE, boneChannels, events, Set.of());
    }

    public String name() { return name; }
    public float length() { return length; }
    public LoopMode loopMode() { return loopMode; }
    public boolean isLooping() { return loopMode == LoopMode.LOOP; }
    public Map<String, BoneChannel> boneChannels() { return boneChannels; }
    public BoneChannel channel(String boneName) { return boneChannels.get(boneName); }
    public List<AnimEvent> events() { return events; }
    public Set<String> defaultBoneMask() { return defaultBoneMask; }
}
