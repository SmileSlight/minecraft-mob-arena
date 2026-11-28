package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.ClientTerrain;
import net.minecraft.world.phys.Vec3;
import java.util.Arrays;

/** Drape one continuous web over the authoritative support tiles, including slabs and holes. */
final class CaveWebSurface {
    private final int x0, z0, side;
    private final double[] heights;
    private final double centerX, centerZ, rightX, rightZ;
    private final Vec3[] first = new Vec3[10], second = new Vec3[10];

    CaveWebSurface(ClientTerrain.Sample terrain) {
        double radius = terrain.radius();
        centerX = terrain.origin().x;
        centerZ = terrain.origin().z;
        x0 = (int)Math.floor(centerX - radius) - 1;
        z0 = (int)Math.floor(centerZ - radius) - 1;
        side = (int)Math.ceil(radius * 2) + 4;
        heights = new double[side * side];
        Arrays.fill(heights, Double.NaN);
        for (Vec3 cell : terrain.cells()) {
            int x = (int)Math.floor(cell.x) - x0, z = (int)Math.floor(cell.z) - z0;
            if (x >= 0 && z >= 0 && x < side && z < side) heights[z * side + x] = cell.y;
        }
        // A cast has one stable orientation throughout its advance, even over a chunk boundary.
        double yaw = Math.atan2(terrain.direction().x, terrain.direction().z) + Math.floorMod(terrain.serial(), 17) * .19;
        rightX = Math.cos(yaw) * radius;
        rightZ = -Math.sin(yaw) * radius;
    }

    Vec3 framePoint(Vec3 p) {
        return new Vec3(centerX + p.x * rightX - p.z * rightZ, p.y, centerZ + p.x * rightZ + p.z * rightX);
    }

    void draw(GpuSkillFx.Geometry out, int stop, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, int material) {
        int left = Math.max(x0, (int)Math.floor(Math.min(Math.min(a.x, b.x), Math.min(c.x, d.x))));
        int right = Math.min(x0 + side - 1, (int)Math.floor(Math.max(Math.max(a.x, b.x), Math.max(c.x, d.x))));
        int near = Math.max(z0, (int)Math.floor(Math.min(Math.min(a.z, b.z), Math.min(c.z, d.z))));
        int far = Math.min(z0 + side - 1, (int)Math.floor(Math.max(Math.max(a.z, b.z), Math.max(c.z, d.z))));
        if (left > right || near > far) return;
        double height = heights[(near - z0) * side + left - x0];
        boolean flat = true;
        for (int z = near; z <= far && flat; z++) for (int x = left; x <= right; x++) {
            if (Double.compare(height, heights[(z - z0) * side + x - x0]) != 0) { flat = false; break; }
        }
        if (flat) {
            if (Double.isFinite(height)) out.surface(a.add(0,height,0), b.add(0,height,0), c.add(0,height,0), d.add(0,height,0), color, material);
            return;
        }
        // Clip only faces that actually cross a hole, height step or the leading edge.
        for (int z = near; z <= far && out.quads.size() < stop; z++) for (int x = left; x <= right && out.quads.size() < stop; x++) {
            height = heights[(z - z0) * side + x - x0];
            if (!Double.isFinite(height)) continue;
            first[0] = a; first[1] = b; first[2] = c; first[3] = d;
            int count = clip(first, second, 4, true, x, 1);
            count = clip(second, first, count, true, x + 1, -1);
            count = clip(first, second, count, false, z, 1);
            count = clip(second, first, count, false, z + 1, -1);
            if (count < 3) continue;
            for (int i = 0; i < count; i++) first[i] = first[i].add(0, height, 0);
            for (int i = 1; i + 1 < count && out.quads.size() < stop; i += 2) {
                out.surface(first[0], first[i], first[i+1], first[Math.min(i+2, count-1)], color, material);
            }
        }
    }

    private static int clip(Vec3[] in, Vec3[] out, int count, boolean xAxis, int edge, int sign) {
        if (count == 0) return 0;
        int written = 0;
        Vec3 p = in[count-1];
        double before = sign * ((xAxis ? p.x : p.z) - edge);
        for (int i = 0; i < count; i++) {
            Vec3 q = in[i];
            double after = sign * ((xAxis ? q.x : q.z) - edge);
            if (before < 0 && after > 0 || before > 0 && after < 0) out[written++] = p.lerp(q, before / (before-after));
            if (after >= 0) out[written++] = q;
            p = q;
            before = after;
        }
        return written;
    }
}
