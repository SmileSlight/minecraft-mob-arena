package dev.mobarena.fullmod.client;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

/** Mouse pixels and the rendered camera define a world ray, independent of player yaw or HUD layout. */
final class MobaPointer {
    private MobaPointer() {}

    static Vec3 ray(int width, int height, double x, double y, Matrix4fc projection, Quaternionfc rotation) {
        if (width <= 0 || height <= 0 || !Double.isFinite(x) || !Double.isFinite(y)
                || x < 0 || x > width || y < 0 || y > height) return null;
        var ray = new Vector3f((float)(2*x/width - 1), (float)(1 - 2*y/height), -1);
        new Matrix4f(projection).invert().transformProject(ray);
        ray.normalize().rotate(rotation);
        return ray.isFinite() ? new Vec3(ray) : null;
    }

    static Vec3 ground(Vec3 origin, Vec3 direction, double floor) {
        if (direction == null || direction.y >= -.001) return null;
        double t = (floor - origin.y) / direction.y;
        if (!Double.isFinite(t) || t <= 0) return null;
        double x = origin.x + direction.x * t;
        double z = origin.z + direction.z * t;
        return Double.isFinite(x) && Double.isFinite(z) ? new Vec3(x, floor, z) : null;
    }
}
