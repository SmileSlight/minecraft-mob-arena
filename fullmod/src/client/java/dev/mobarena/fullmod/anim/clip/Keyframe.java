package dev.mobarena.fullmod.anim.clip;

import net.minecraft.world.phys.Vec3;

/** Single animation keyframe (timestamp in seconds, 3D vector value, interpolation mode). */
public record Keyframe(float timestamp, Vec3 value, InterpolationMode interpolation) implements Comparable<Keyframe> {
    public enum InterpolationMode {
        LINEAR,
        STEP,
        CATMULLROM,
        EASE_OUT_EXPO,
        EASE_OUT_BACK,
        EASE_IN_OUT
    }

    public Keyframe(float timestamp, Vec3 value) {
        this(timestamp, value, InterpolationMode.LINEAR);
    }

    public static Keyframe of(float timestamp, double x, double y, double z) {
        return new Keyframe(timestamp, new Vec3(x, y, z), InterpolationMode.LINEAR);
    }

    public static Keyframe of(float timestamp, double x, double y, double z, InterpolationMode mode) {
        return new Keyframe(timestamp, new Vec3(x, y, z), mode == null ? InterpolationMode.LINEAR : mode);
    }

    @Override
    public int compareTo(Keyframe other) {
        return Float.compare(this.timestamp, other.timestamp);
    }
}
