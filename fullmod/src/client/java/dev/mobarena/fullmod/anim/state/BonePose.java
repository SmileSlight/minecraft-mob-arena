package dev.mobarena.fullmod.anim.state;

import dev.mobarena.fullmod.anim.clip.BoneChannel;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Mutable local bone transform (position in Bedrock px, ZYX Euler rotation in degrees, scale)
 * with shortest-arc Quaternion SLERP interpolation ({@link #lerp(BonePose, float)}) to guarantee
 * smooth cross-fades with zero 360-degree gimbal flips.
 */
public final class BonePose {
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);
    private static final float RAD_TO_DEG = (float) (180.0 / Math.PI);

    public double posX, posY, posZ;
    public double rotX, rotY, rotZ; // degrees (ZYX order)
    public double scaleX = 1.0, scaleY = 1.0, scaleZ = 1.0;

    public BonePose() {}

    public BonePose(double posX, double posY, double posZ,
                    double rotX, double rotY, double rotZ,
                    double scaleX, double scaleY, double scaleZ) {
        this.posX = posX; this.posY = posY; this.posZ = posZ;
        this.rotX = rotX; this.rotY = rotY; this.rotZ = rotZ;
        this.scaleX = scaleX; this.scaleY = scaleY; this.scaleZ = scaleZ;
    }

    public static BonePose identity() {
        return new BonePose();
    }

    public BonePose copy() {
        return new BonePose(posX, posY, posZ, rotX, rotY, rotZ, scaleX, scaleY, scaleZ);
    }

    public void setIdentity() {
        posX = posY = posZ = 0.0;
        rotX = rotY = rotZ = 0.0;
        scaleX = scaleY = scaleZ = 1.0;
    }

    public void set(BonePose other) {
        this.posX = other.posX; this.posY = other.posY; this.posZ = other.posZ;
        this.rotX = other.rotX; this.rotY = other.rotY; this.rotZ = other.rotZ;
        this.scaleX = other.scaleX; this.scaleY = other.scaleY; this.scaleZ = other.scaleZ;
    }

    public void setFromVectors(Vec3 pos, Vec3 rotDeg, Vec3 scale) {
        this.posX = pos.x; this.posY = pos.y; this.posZ = pos.z;
        this.rotX = rotDeg.x; this.rotY = rotDeg.y; this.rotZ = rotDeg.z;
        this.scaleX = scale.x; this.scaleY = scale.y; this.scaleZ = scale.z;
    }

    public Vec3 position() { return new Vec3(posX, posY, posZ); }
    public Vec3 rotationDeg() { return new Vec3(rotX, rotY, rotZ); }
    public Vec3 scale() { return new Vec3(scaleX, scaleY, scaleZ); }

    public Quaternionf toQuaternion(Quaternionf dest) {
        return dest.identity().rotationZYX(
                (float) rotZ * DEG_TO_RAD,
                (float) rotY * DEG_TO_RAD,
                (float) rotX * DEG_TO_RAD);
    }

    public void setFromQuaternion(Quaternionf q) {
        Vector3f euler = q.getEulerAnglesZYX(new Vector3f());
        this.rotX = euler.x * RAD_TO_DEG;
        this.rotY = euler.y * RAD_TO_DEG;
        this.rotZ = euler.z * RAD_TO_DEG;
    }

    /**
     * In-place blend from {@code this} toward {@code target} by {@code weight in [0, 1]}.
     * Position & scale lerp linearly; rotation uses shortest-arc Quaternion SLERP.
     */
    public BonePose lerp(BonePose target, float weight) {
        if (target == null || weight <= 0.0F) return this;
        if (weight >= 1.0F) {
            set(target);
            return this;
        }
        double w = weight;
        this.posX += (target.posX - this.posX) * w;
        this.posY += (target.posY - this.posY) * w;
        this.posZ += (target.posZ - this.posZ) * w;
        this.scaleX += (target.scaleX - this.scaleX) * w;
        this.scaleY += (target.scaleY - this.scaleY) * w;
        this.scaleZ += (target.scaleZ - this.scaleZ) * w;

        Vec3 blendedRot = BoneChannel.slerpEulerDeg(
                new Vec3(this.rotX, this.rotY, this.rotZ),
                new Vec3(target.rotX, target.rotY, target.rotZ),
                weight);
        this.rotX = blendedRot.x;
        this.rotY = blendedRot.y;
        this.rotZ = blendedRot.z;
        return this;
    }
}
