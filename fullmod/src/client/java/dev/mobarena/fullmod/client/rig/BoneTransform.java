package dev.mobarena.fullmod.client.rig;

import net.minecraft.client.model.geom.ModelPart;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Immutable local-space bone TRS transform for hierarchical multi-joint skeletons.
 *
 * <ul>
 *   <li>{@code tx, ty, tz}: local translation delta in Minecraft {@link ModelPart} pixel units
 *       ({@code 16.0px = 1.0 block}; {@code +Y} points downward in vanilla model space).</li>
 *   <li>{@code rx, ry, rz}: local Euler rotation delta in <b>radians</b> ({@code xRot, yRot, zRot}).</li>
 *   <li>{@code sx, sy, sz}: local scale multiplier (identity = {@code 1.0F}).</li>
 * </ul>
 *
 * <p>Cleanly decoupled from any game-mode logic so MOBA, For Honor, OW, FPS, and DBD rigs share
 * one unified transform primitive.</p>
 */
public record BoneTransform(
        float tx, float ty, float tz,
        float rx, float ry, float rz,
        float sx, float sy, float sz
) {
    /** Identity transform: zero translation/rotation, unit scale. */
    public static final BoneTransform IDENTITY = new BoneTransform(
            0.0F, 0.0F, 0.0F,
            0.0F, 0.0F, 0.0F,
            1.0F, 1.0F, 1.0F
    );

    private static final float EPS = 1.0e-5F;

    public static BoneTransform ofRotation(float rx, float ry, float rz) {
        return new BoneTransform(0.0F, 0.0F, 0.0F, rx, ry, rz, 1.0F, 1.0F, 1.0F);
    }

    public static BoneTransform ofRotationDegrees(float rxDeg, float ryDeg, float rzDeg) {
        return ofRotation(
                (float) Math.toRadians(rxDeg),
                (float) Math.toRadians(ryDeg),
                (float) Math.toRadians(rzDeg)
        );
    }

    public static BoneTransform ofTranslation(float tx, float ty, float tz) {
        return new BoneTransform(tx, ty, tz, 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    }

    public static BoneTransform ofScale(float sx, float sy, float sz) {
        return new BoneTransform(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, sx, sy, sz);
    }

    public static BoneTransform of(float tx, float ty, float tz, float rx, float ry, float rz) {
        return new BoneTransform(tx, ty, tz, rx, ry, rz, 1.0F, 1.0F, 1.0F);
    }

    public static BoneTransform of(float tx, float ty, float tz,
                                   float rx, float ry, float rz,
                                   float sx, float sy, float sz) {
        return new BoneTransform(tx, ty, tz, rx, ry, rz, sx, sy, sz);
    }

    /** Returns true when this transform is effectively {@link #IDENTITY}. */
    public boolean isIdentity() {
        return Math.abs(tx) < EPS && Math.abs(ty) < EPS && Math.abs(tz) < EPS
                && Math.abs(rx) < EPS && Math.abs(ry) < EPS && Math.abs(rz) < EPS
                && Math.abs(sx - 1.0F) < EPS && Math.abs(sy - 1.0F) < EPS && Math.abs(sz - 1.0F) < EPS;
    }

    /**
     * Interpolates between {@code a} and {@code b} by factor {@code t}:
     * linear on position/scale, shortest-arc Quaternion SLERP on rotation for {@code t in [0, 1]}
     * (with shortest-angle wrapped extrapolation for overshoot curves outside {@code [0, 1]}).
     */
    public static BoneTransform lerp(BoneTransform a, BoneTransform b, float t) {
        BoneTransform from = a != null ? a : IDENTITY;
        BoneTransform to = b != null ? b : IDENTITY;
        if (Math.abs(t) < EPS) return from;
        if (Math.abs(t - 1.0F) < EPS) return to;
        float rx, ry, rz;
        if (t > 0.0F && t < 1.0F) {
            Quaternionf qa = new Quaternionf().rotationZYX(from.rz, from.ry, from.rx);
            Quaternionf qb = new Quaternionf().rotationZYX(to.rz, to.ry, to.rx);
            if (qa.dot(qb) < 0.0F) qb.set(-qb.x, -qb.y, -qb.z, -qb.w);
            Vector3f e = qa.slerp(qb, t).normalize().getEulerAnglesZYX(new Vector3f());
            rx = e.x; ry = e.y; rz = e.z;
        } else {
            rx = from.rx + shortestAngleRad(from.rx, to.rx) * t;
            ry = from.ry + shortestAngleRad(from.ry, to.ry) * t;
            rz = from.rz + shortestAngleRad(from.rz, to.rz) * t;
        }
        return new BoneTransform(
                from.tx + (to.tx - from.tx) * t,
                from.ty + (to.ty - from.ty) * t,
                from.tz + (to.tz - from.tz) * t,
                rx, ry, rz,
                from.sx + (to.sx - from.sx) * t,
                from.sy + (to.sy - from.sy) * t,
                from.sz + (to.sz - from.sz) * t
        );
    }

    private static float shortestAngleRad(float from, float to) {
        float diff = (to - from) % ((float) Math.PI * 2.0F);
        if (diff > (float) Math.PI) diff -= (float) Math.PI * 2.0F;
        if (diff < -(float) Math.PI) diff += (float) Math.PI * 2.0F;
        return diff;
    }

    /**
     * Additive layer blend: adds {@code delta * weight} onto {@code base} (used for L2 aiming,
     * breathing, and directional hit-recoil flinches).
     */
    public static BoneTransform add(BoneTransform base, BoneTransform delta, float weight) {
        BoneTransform b = base != null ? base : IDENTITY;
        if (delta == null || Math.abs(weight) < EPS || delta.isIdentity()) return b;
        return new BoneTransform(
                b.tx + delta.tx * weight,
                b.ty + delta.ty * weight,
                b.tz + delta.tz * weight,
                b.rx + delta.rx * weight,
                b.ry + delta.ry * weight,
                b.rz + delta.rz * weight,
                b.sx * (1.0F + (delta.sx - 1.0F) * weight),
                b.sy * (1.0F + (delta.sy - 1.0F) * weight),
                b.sz * (1.0F + (delta.sz - 1.0F) * weight)
        );
    }

    /** Scales translation/rotation deltas and scale deviation from 1.0 by {@code weight}. */
    public BoneTransform weighted(float weight) {
        if (Math.abs(weight - 1.0F) < EPS) return this;
        if (Math.abs(weight) < EPS) return IDENTITY;
        return new BoneTransform(
                tx * weight, ty * weight, tz * weight,
                rx * weight, ry * weight, rz * weight,
                1.0F + (sx - 1.0F) * weight,
                1.0F + (sy - 1.0F) * weight,
                1.0F + (sz - 1.0F) * weight
        );
    }

    /** Applies this local TRS delta on top of a reset {@link ModelPart}'s bind pose. */
    public void applyTo(ModelPart part) {
        if (part == null || isIdentity()) return;
        part.x += tx;
        part.y += ty;
        part.z += tz;
        part.xRot += rx;
        part.yRot += ry;
        part.zRot += rz;
        part.xScale *= sx;
        part.yScale *= sy;
        part.zScale *= sz;
    }

    /** Applies this local TRS delta scaled by {@code weight} onto a {@link ModelPart}. */
    public void applyTo(ModelPart part, float weight) {
        if (part == null || Math.abs(weight) < EPS || isIdentity()) return;
        part.x += tx * weight;
        part.y += ty * weight;
        part.z += tz * weight;
        part.xRot += rx * weight;
        part.yRot += ry * weight;
        part.zRot += rz * weight;
        part.xScale *= 1.0F + (sx - 1.0F) * weight;
        part.yScale *= 1.0F + (sy - 1.0F) * weight;
        part.zScale *= 1.0F + (sz - 1.0F) * weight;
    }

    /**
     * Mutable scratch accumulator for allocation-free per-frame evaluation inside {@link LayeredAnimator}.
     */
    public static final class Mutable {
        public float tx, ty, tz;
        public float rx, ry, rz;
        public float sx = 1.0F, sy = 1.0F, sz = 1.0F;

        public Mutable reset() {
            tx = ty = tz = rx = ry = rz = 0.0F;
            sx = sy = sz = 1.0F;
            return this;
        }

        public Mutable set(BoneTransform t) {
            if (t == null) return reset();
            tx = t.tx; ty = t.ty; tz = t.tz;
            rx = t.rx; ry = t.ry; rz = t.rz;
            sx = t.sx; sy = t.sy; sz = t.sz;
            return this;
        }

        public Mutable blendWith(BoneTransform target, float weight) {
            if (target == null || weight <= EPS) return this;
            float w = Math.clamp(weight, 0.0F, 1.0F);
            tx += (target.tx - tx) * w;
            ty += (target.ty - ty) * w;
            tz += (target.tz - tz) * w;
            Quaternionf qa = new Quaternionf().rotationZYX(rz, ry, rx);
            Quaternionf qb = new Quaternionf().rotationZYX(target.rz, target.ry, target.rx);
            if (qa.dot(qb) < 0.0F) qb.set(-qb.x, -qb.y, -qb.z, -qb.w);
            Vector3f e = qa.slerp(qb, w).normalize().getEulerAnglesZYX(new Vector3f());
            rx = e.x; ry = e.y; rz = e.z;
            sx += (target.sx - sx) * w;
            sy += (target.sy - sy) * w;
            sz += (target.sz - sz) * w;
            return this;
        }

        public Mutable add(BoneTransform delta, float weight) {
            if (delta == null || Math.abs(weight) < EPS) return this;
            tx += delta.tx * weight;
            ty += delta.ty * weight;
            tz += delta.tz * weight;
            rx += delta.rx * weight;
            ry += delta.ry * weight;
            rz += delta.rz * weight;
            sx *= 1.0F + (delta.sx - 1.0F) * weight;
            sy *= 1.0F + (delta.sy - 1.0F) * weight;
            sz *= 1.0F + (delta.sz - 1.0F) * weight;
            return this;
        }

        public BoneTransform freeze() {
            return new BoneTransform(tx, ty, tz, rx, ry, rz, sx, sy, sz);
        }
    }
}
