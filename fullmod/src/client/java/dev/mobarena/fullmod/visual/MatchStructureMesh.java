package dev.mobarena.fullmod.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

/** Small indexed material atlas. Local coordinates are baked once for each silhouette and LOD. */
final class MatchStructureMesh {
    static final int STONE = 0, METAL = 1, TRIM = 2, RUNE = 3, CRYSTAL = 4, WATER = 5, GLOW = 6, DARK = 7;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private record Face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int material, int tint, Vec3 normal) {}
    private final List<Face> opaque = new ArrayList<>(), glow = new ArrayList<>();

    boolean hasGlow() { return !glow.isEmpty(); }

    void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int material, int rgb) {
        // Trapezoids can degenerate to a top or bottom point. Diagonals still give a stable normal.
        Vec3 n = c.subtract(a).cross(d.subtract(b));
        if (n.lengthSqr() < 1e-15) return;
        n = n.normalize();
        if (n.y < -.01) n = n.scale(-1);
        boolean luminous = material >= RUNE && material <= GLOW;
        double shade = luminous ? 1 : .87 + .13 * n.y + .075 * n.x - .051 * n.z;
        int tint = (rgb >>> 24) == 0 ? 0xff000000 : rgb & 0xff000000;
        for (int shift = 0; shift <= 16; shift += 8)
            tint |= Math.min(255, (int) Math.round((rgb >>> shift & 255) * shade)) << shift;
        boolean glass = material == CRYSTAL && tint >>> 24 != 255;
        (material == GLOW || glass ? glow : opaque).add(new Face(a, b, c, d, material, tint, luminous ? UP : n));
    }

    /** A bright internal spine inside a second, translucent cut. Both layers share the same tips. */
    void shard(Vec3 center, double width, double height, int gem, int shade, int light, boolean near) {
        int n = near ? 7 : 5;
        Vec3 top = center.add(.10 * width, height, -.16 * width);
        Vec3 bottom = center.add(-.09 * width, -height, .08 * width);
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n, b = 2 * Math.PI * (i + 1) / n;
            Vec3 p = radial(center.x, center.z, center.y, width * .57, a);
            Vec3 q = radial(center.x, center.z, center.y, width * .57, b);
            quad(bottom, p, q, q, CRYSTAL, i % 3 == 0 ? light : gem);
            quad(p, top, top, q, CRYSTAL, i % 3 == 2 ? light : gem);
            Vec3 lo = radial(center.x, center.z, center.y - height * .34, width * .90, a);
            Vec3 ro = radial(center.x, center.z, center.y - height * .34, width * .90, b);
            Vec3 hi = radial(center.x, center.z, center.y + height * .27, width, a + .23);
            Vec3 ri = radial(center.x, center.z, center.y + height * .27, width, b + .23);
            quad(bottom, lo, ro, ro, CRYSTAL, 0x9a000000 | (i % 2 == 0 ? shade : gem));
            quad(lo, hi, ri, ri, CRYSTAL, 0x88000000 | (i % 3 == 0 ? light : gem));
            quad(lo, ri, ro, ro, CRYSTAL, 0xb9000000 | (i % 3 == 1 ? shade : gem));
            quad(hi, top, top, ri, CRYSTAL, 0xae000000 | (i % 3 == 2 ? light : gem));
            if (near && i % 3 == 0) {
                Vec3 glint = hi.lerp(lo, .26);
                quad(hi, hi.lerp(ri, .075), glint, glint, CRYSTAL, light);
                quad(hi, hi.lerp(ri, .075), top, top, CRYSTAL, light);
            }
        }
    }

    void taper(double x, double z, double y0, double r0, double y1, double r1,
               int sides, double yaw, int material, int rgb) {
        Vec3 a = radial(x, z, y0, r0, yaw);
        Vec3 b = radial(x, z, y1, r1, yaw);
        for (int k = 1; k <= sides; k++) {
            double angle = yaw + k * 2 * Math.PI / sides;
            Vec3 c = radial(x, z, y1, r1, angle);
            Vec3 d = radial(x, z, y0, r0, angle);
            quad(a, b, c, d, material, rgb);
            a = d;
            b = c;
        }
    }

    private static Vec3 radial(double x, double z, double y, double r, double a) {
        return new Vec3(x + r * Math.cos(a), y, z + r * Math.sin(a));
    }

    void box(double x, double y, double z, double width, double height, double depth,
             double yaw, int material, int rgb) {
        Vec3 axis = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        solid(new Vec3(x, y, z), new Vec3(x, y + height, z), axis.scale(width * .5),
                axis.cross(UP).scale(depth * .5), material, rgb);
    }

    void beam(Vec3 a, Vec3 b, double width, int material, int rgb) {
        Vec3 axis = b.subtract(a).normalize();
        if (axis.lengthSqr() < .01) return;
        Vec3 across = Math.abs(axis.y) > .99 ? new Vec3(1, 0, 0) : UP;
        Vec3 right = across.cross(axis).normalize().scale(width * .5);
        solid(a, b, right, right.cross(axis), material, rgb);
    }

    private void solid(Vec3 a, Vec3 b, Vec3 u, Vec3 v, int material, int rgb) {
        Vec3 p = a.subtract(u).subtract(v), q = a.add(u).subtract(v);
        Vec3 r = a.add(u).add(v), s = a.subtract(u).add(v);
        Vec3 t = b.subtract(u).subtract(v), j = b.add(u).subtract(v);
        Vec3 k = b.add(u).add(v), l = b.subtract(u).add(v);
        quad(p, t, j, q, material, rgb);
        quad(q, j, k, r, material, rgb);
        quad(r, k, l, s, material, rgb);
        quad(s, l, t, p, material, rgb);
        quad(t, l, k, j, material, rgb);
        quad(p, q, r, s, material, rgb);
    }

    void emit(PoseStack.Pose pose, VertexConsumer out, boolean halos) {
        for (Face f : halos ? glow : opaque) {
            // Avoid sampling neighbouring materials in the atlas when filtering is enabled.
            float u = ((f.material & 3) * 128 + 2) / 512f;
            float v = ((f.material >> 2) * 128 + 2) / 256f;
            float right = u + 124 / 512f, bottom = v + 124 / 256f;
            vertex(pose, out, f, f.a, u, bottom);
            vertex(pose, out, f, f.b, u, v);
            vertex(pose, out, f, f.c, right, v);
            vertex(pose, out, f, f.d, right, bottom);
        }
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, Face f, Vec3 p, float u, float v) {
        out.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(f.tint).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, (float) f.normal.x, (float) f.normal.y, (float) f.normal.z);
    }
}
