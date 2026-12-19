package dev.mobarena.fullmod.match;

import dev.mobarena.fullmod.data.PlanarGeometry;
import net.minecraft.world.phys.Vec3;

/** Visual anchors and pointer silhouettes only. Combat radii and movement stay on the arena floor. */
public enum StructureProfile {
    TOWER(7.10, new Band(.55, 1.37), new Band(3.18, .89), new Band(4.45, 1.21),
            new Band(5.21, .42), new Band(6.74, .53)),
    NEXUS(4.68, new Band(.74, 1.75), new Band(1.54, 1.55), new Band(2.56, 1.30), new Band(4.25, .90)),
    INHIBITOR(3.12, new Band(.56, 1.30), new Band(2.72, .56));

    public static final double TOWER_LENS = 6.0;
    public static final double TOWER_BOUNTY = 7.95;

    private record Band(double top, double radius) {}
    private final double barY;
    private final Band[] bands;

    StructureProfile(double barY, Band... bands) {
        this.barY = barY;
        this.bands = bands;
    }

    public double barY() { return barY; }

    public static StructureProfile of(String kind) {
        return switch (kind) {
            case "tower" -> TOWER;
            case "nexus" -> NEXUS;
            case "inhibitor" -> INHIBITOR;
            default -> null;
        };
    }

    /** First contact on a ray already clipped to terrain. Empty space beside the shaft stays clickable. */
    public double contact(Vec3 from, Vec3 end, Vec3 foot) {
        double dx = end.x - from.x, dy = end.y - from.y, dz = end.z - from.z;
        double nearest = Double.POSITIVE_INFINITY;
        double lower = foot.y;
        for (var band : bands) {
            double bottom = lower, top = foot.y + band.top;
            lower = top;
            double near = 0, far = 1;
            if (Math.abs(dy) < 1e-9) {
                if (from.y < bottom || from.y > top) continue;
            } else {
                double a = (bottom - from.y) / dy, b = (top - from.y) / dy;
                near = Math.max(0, Math.min(a, b));
                far = Math.min(1, Math.max(a, b));
                if (near > far || near >= nearest) continue;
            }
            double t = PlanarGeometry.segmentContact(from.x + near * dx, from.z + near * dz,
                    from.x + far * dx, from.z + far * dz, foot.x, foot.z, band.radius);
            if (Double.isFinite(t)) nearest = Math.min(nearest, near + t * (far - near));
        }
        return nearest;
    }
}
