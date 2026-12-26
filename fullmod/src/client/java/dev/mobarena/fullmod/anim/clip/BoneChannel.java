package dev.mobarena.fullmod.anim.clip;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;

/**
 * Per-bone animation channel storing independent Position, Rotation (degrees), and Scale keyframe tracks.
 * Supports LINEAR, STEP, true CATMULLROM spline, easing curves, and shortest-arc quaternion SLERP
 * on rotation tracks to prevent 360-degree gimbal flips.
 */
public final class BoneChannel {
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);
    private static final float RAD_TO_DEG = (float) (180.0 / Math.PI);

    private final Keyframe[] positionKeys;
    private final Keyframe[] rotationKeys;
    private final Keyframe[] scaleKeys;

    public BoneChannel(List<Keyframe> position, List<Keyframe> rotation, List<Keyframe> scale) {
        this.positionKeys = sortedArray(position);
        this.rotationKeys = sortedArray(rotation);
        this.scaleKeys = sortedArray(scale);
    }

    private static Keyframe[] sortedArray(List<Keyframe> list) {
        if (list == null || list.isEmpty()) return new Keyframe[0];
        Keyframe[] arr = list.toArray(Keyframe[]::new);
        Arrays.sort(arr);
        return arr;
    }

    public boolean hasPosition() { return positionKeys.length > 0; }
    public boolean hasRotation() { return rotationKeys.length > 0; }
    public boolean hasScale() { return scaleKeys.length > 0; }
    public int positionKeyCount() { return positionKeys.length; }
    public int rotationKeyCount() { return rotationKeys.length; }
    public int scaleKeyCount() { return scaleKeys.length; }

    public Vec3 samplePosition(float timeSec) {
        return sampleVector(positionKeys, timeSec, Vec3.ZERO, false);
    }

    public Vec3 sampleRotationDeg(float timeSec) {
        return sampleVector(rotationKeys, timeSec, Vec3.ZERO, true);
    }

    public Vec3 sampleScale(float timeSec) {
        return sampleVector(scaleKeys, timeSec, new Vec3(1.0, 1.0, 1.0), false);
    }

    private static Vec3 sampleVector(Keyframe[] keys, float timeSec, Vec3 defaultVal, boolean isRotation) {
        int n = keys.length;
        if (n == 0) return defaultVal;
        if (n == 1 || timeSec <= keys[0].timestamp()) return keys[0].value();
        if (timeSec >= keys[n - 1].timestamp()) return keys[n - 1].value();

        // Binary search for segment [lo, lo + 1]
        int lo = 0;
        int hi = n - 1;
        while (lo + 1 < hi) {
            int mid = (lo + hi) >>> 1;
            if (keys[mid].timestamp() <= timeSec) lo = mid;
            else hi = mid;
        }
        Keyframe k0 = keys[lo];
        Keyframe k1 = keys[lo + 1];
        float span = k1.timestamp() - k0.timestamp();
        if (span <= 1.0e-6F) return k1.value();
        float rawT = Math.clamp((timeSec - k0.timestamp()) / span, 0.0F, 1.0F);

        Keyframe.InterpolationMode mode = k0.interpolation();
        if (mode == Keyframe.InterpolationMode.STEP) {
            return k0.value();
        }
        if (mode == Keyframe.InterpolationMode.CATMULLROM && !isRotation) {
            Vec3 p0 = keys[Math.max(0, lo - 1)].value();
            Vec3 p1 = k0.value();
            Vec3 p2 = k1.value();
            Vec3 p3 = keys[Math.min(n - 1, lo + 2)].value();
            return catmullRom(p0, p1, p2, p3, rawT);
        }

        float t = switch (mode) {
            case EASE_OUT_EXPO -> rawT >= 1.0F ? 1.0F : 1.0F - (float) Math.pow(2.0, -10.0 * rawT);
            case EASE_OUT_BACK -> {
                float x = rawT - 1.0F;
                yield 1.0F + 2.70158F * x * x * x + 1.70158F * x * x;
            }
            case EASE_IN_OUT -> rawT * rawT * (3.0F - 2.0F * rawT);
            default -> rawT;
        };

        if (isRotation) {
            return slerpEulerDeg(k0.value(), k1.value(), t);
        }
        return k0.value().lerp(k1.value(), t);
    }

    /** Shortest-arc Quaternion SLERP between two ZYX Euler degree triples. */
    public static Vec3 slerpEulerDeg(Vec3 aDeg, Vec3 bDeg, float t) {
        if (t <= 0.0F) return aDeg;
        if (t >= 1.0F) return bDeg;
        Quaternionf qa = new Quaternionf().rotationZYX(
                (float) aDeg.z * DEG_TO_RAD, (float) aDeg.y * DEG_TO_RAD, (float) aDeg.x * DEG_TO_RAD);
        Quaternionf qb = new Quaternionf().rotationZYX(
                (float) bDeg.z * DEG_TO_RAD, (float) bDeg.y * DEG_TO_RAD, (float) bDeg.x * DEG_TO_RAD);
        // Antipodal hemisphere sign check guarantees shortest arc (zero 360-degree flips)
        if (qa.dot(qb) < 0.0F) {
            qb.set(-qb.x, -qb.y, -qb.z, -qb.w);
        }
        qa.slerp(qb, t).normalize();
        Vector3f euler = qa.getEulerAnglesZYX(new Vector3f());
        return new Vec3(euler.x * RAD_TO_DEG, euler.y * RAD_TO_DEG, euler.z * RAD_TO_DEG);
    }

    private static Vec3 catmullRom(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float t) {
        float t2 = t * t;
        float t3 = t2 * t;
        double x = 0.5 * ((2.0 * p1.x) + (-p0.x + p2.x) * t
                + (2.0 * p0.x - 5.0 * p1.x + 4.0 * p2.x - p3.x) * t2
                + (-p0.x + 3.0 * p1.x - 3.0 * p2.x + p3.x) * t3);
        double y = 0.5 * ((2.0 * p1.y) + (-p0.y + p2.y) * t
                + (2.0 * p0.y - 5.0 * p1.y + 4.0 * p2.y - p3.y) * t2
                + (-p0.y + 3.0 * p1.y - 3.0 * p2.y + p3.y) * t3);
        double z = 0.5 * ((2.0 * p1.z) + (-p0.z + p2.z) * t
                + (2.0 * p0.z - 5.0 * p1.z + 4.0 * p2.z - p3.z) * t2
                + (-p0.z + 3.0 * p1.z - 3.0 * p2.z + p3.z) * t3);
        return new Vec3(x, y, z);
    }
}
