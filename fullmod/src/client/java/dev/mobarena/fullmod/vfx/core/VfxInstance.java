package dev.mobarena.fullmod.vfx.core;

import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Supplier;

/**
 * A live composite skill effect holding multiple {@link VfxLayer}s, world transform
 * (static or dynamically tracked to a bone locator / entity), and age timer.
 */
public final class VfxInstance {
    public record AnchorPose(Vec3 position, float yawRad, float pitchRad) {}

    private final String id;
    private final List<VfxLayer> layers;
    private final float totalDuration;
    private Vec3 origin;
    private float yawRad;
    private float pitchRad;
    private Supplier<AnchorPose> dynamicAnchor;
    private int ownerActorId = -1;
    private float ageSeconds;
    private boolean cancelled;

    public VfxInstance(String id, Vec3 origin, float yawRad, float pitchRad, List<VfxLayer> layers) {
        this.id = id == null ? "vfx" : id;
        this.origin = origin == null ? Vec3.ZERO : origin;
        this.yawRad = yawRad;
        this.pitchRad = pitchRad;
        this.layers = List.copyOf(layers);
        float maxEnd = 0.05F;
        for (VfxLayer layer : this.layers) {
            if (layer.endTime() > maxEnd) maxEnd = layer.endTime();
        }
        this.totalDuration = maxEnd;
    }

    public VfxInstance withDynamicAnchor(Supplier<AnchorPose> anchorSupplier) {
        this.dynamicAnchor = anchorSupplier;
        refreshAnchor();
        return this;
    }

    public VfxInstance withOwner(int actorId) {
        this.ownerActorId = actorId;
        return this;
    }

    public void tick(float deltaSeconds) {
        if (cancelled) return;
        ageSeconds += Math.max(0.0F, deltaSeconds);
        refreshAnchor();
    }

    public void refreshAnchor() {
        if (dynamicAnchor == null) return;
        AnchorPose pose = dynamicAnchor.get();
        if (pose != null) {
            if (pose.position() != null) this.origin = pose.position();
            this.yawRad = pose.yawRad();
            this.pitchRad = pose.pitchRad();
        }
    }

    public void cancel() {
        this.cancelled = true;
    }

    public boolean isAlive() {
        return !cancelled && ageSeconds <= totalDuration;
    }

    public String id() { return id; }
    public List<VfxLayer> layers() { return layers; }
    public Vec3 origin() { return origin; }
    public float yawRad() { return yawRad; }
    public float pitchRad() { return pitchRad; }
    public float ageSeconds() { return ageSeconds; }
    public float totalDuration() { return totalDuration; }
    public int ownerActorId() { return ownerActorId; }

    /** Computes horizontal yaw (in radians where +Z is 0 and +X is +PI/2) and pitch from a direction vector. */
    public static float yawFromDirection(Vec3 dir) {
        if (dir == null || dir.horizontalDistanceSqr() < 1.0e-6) return 0.0F;
        return (float) Math.atan2(dir.x, dir.z);
    }

    public static float pitchFromDirection(Vec3 dir) {
        if (dir == null || dir.lengthSqr() < 1.0e-6) return 0.0F;
        double horiz = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        return (float) -Math.atan2(dir.y, horiz);
    }
}
