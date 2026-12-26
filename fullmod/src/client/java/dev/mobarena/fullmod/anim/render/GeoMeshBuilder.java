package dev.mobarena.fullmod.anim.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mobarena.fullmod.anim.model.GeoBone;
import dev.mobarena.fullmod.anim.model.GeoCube;
import dev.mobarena.fullmod.anim.model.GeoModel;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/**
 * Converts {@link GeoBone} cuboids (Bedrock pixel units, {@code 16px = 1 block}, {@code +Y} up)
 * into baked quads supporting box UV, per-face UV, inflate, mirror, and per-cube pivot/rotation,
 * then emits them cleanly into Minecraft 1.21.11 {@link VertexConsumer}.
 */
public final class GeoMeshBuilder {
    private static final float PX = 1.0F / 16.0F;
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);

    public record BakedVertex(float x, float y, float z, float u, float v) {}
    public record BakedQuad(BakedVertex v0, BakedVertex v1, BakedVertex v2, BakedVertex v3,
                            float nx, float ny, float nz) {}

    private GeoMeshBuilder() {}

    /** Bakes a single {@link GeoCube} into 6 outward-facing quads in bone-local meter coordinates. */
    public static List<BakedQuad> bakeCube(GeoCube cube, int texW, int texH) {
        Vec3 o = cube.origin();
        Vec3 s = cube.size();
        float inf = cube.inflate();
        float x0 = ((float) o.x - inf) * PX;
        float y0 = ((float) o.y - inf) * PX;
        float z0 = ((float) o.z - inf) * PX;
        float x1 = ((float) (o.x + s.x) + inf) * PX;
        float y1 = ((float) (o.y + s.y) + inf) * PX;
        float z1 = ((float) (o.z + s.z) + inf) * PX;

        float dx = (float) Math.max(0.0, s.x);
        float dy = (float) Math.max(0.0, s.y);
        float dz = (float) Math.max(0.0, s.z);
        float invW = 1.0F / Math.max(1, texW);
        float invH = 1.0F / Math.max(1, texH);

        List<BakedQuad> quads = new ArrayList<>(6);
        if (cube.hasPerFaceUv()) {
            addFace(quads, cube, "north", x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0, 0, 0, -1, invW, invH);
            addFace(quads, cube, "south", x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, 0, 0, 1, invW, invH);
            addFace(quads, cube, "west",  x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, -1, 0, 0, invW, invH);
            addFace(quads, cube, "east",  x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1, 1, 0, 0, invW, invH);
            addFace(quads, cube, "up",    x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, 0, 1, 0, invW, invH);
            addFace(quads, cube, "down",  x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, 0, -1, 0, invW, invH);
        } else {
            float u = cube.boxU();
            float v = cube.boxV();
            boolean mir = cube.mirror();
            // Standard Bedrock box UV unfolding
            addBoxQuad(quads, x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0, 0, 0, -1,
                    u + dz, v + dz, dx, dy, invW, invH, mir); // north (-Z)
            addBoxQuad(quads, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, 0, 0, 1,
                    u + dz + dx + dz, v + dz, dx, dy, invW, invH, mir); // south (+Z)
            addBoxQuad(quads, x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, -1, 0, 0,
                    u, v + dz, dz, dy, invW, invH, mir); // west (-X)
            addBoxQuad(quads, x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1, 1, 0, 0,
                    u + dz + dx, v + dz, dz, dy, invW, invH, mir); // east (+X)
            addBoxQuad(quads, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, 0, 1, 0,
                    u + dz, v, dx, dz, invW, invH, mir); // up (+Y)
            addBoxQuad(quads, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, 0, -1, 0,
                    u + dz + dx, v, dx, dz, invW, invH, mir); // down (-Y)
        }
        return quads;
    }

    private static void addFace(List<BakedQuad> out, GeoCube cube, String faceName,
                                float ax, float ay, float az, float bx, float by, float bz,
                                float cx, float cy, float cz, float dx, float dy, float dz,
                                float nx, float ny, float nz, float invW, float invH) {
        GeoCube.FaceUv f = cube.faceUvs().get(faceName);
        if (f == null) return;
        float u0 = f.u() * invW;
        float v0 = f.v() * invH;
        float u1 = (f.u() + f.uSize()) * invW;
        float v1 = (f.v() + f.vSize()) * invH;
        out.add(new BakedQuad(
                new BakedVertex(ax, ay, az, u0, v0),
                new BakedVertex(bx, by, bz, u1, v0),
                new BakedVertex(cx, cy, cz, u1, v1),
                new BakedVertex(dx, dy, dz, u0, v1),
                nx, ny, nz));
    }

    private static void addBoxQuad(List<BakedQuad> out,
                                   float ax, float ay, float az, float bx, float by, float bz,
                                   float cx, float cy, float cz, float dx, float dy, float dz,
                                   float nx, float ny, float nz,
                                   float u, float v, float uw, float vh,
                                   float invW, float invH, boolean mirror) {
        float u0 = (mirror ? (u + uw) : u) * invW;
        float u1 = (mirror ? u : (u + uw)) * invW;
        float v0 = v * invH;
        float v1 = (v + vh) * invH;
        out.add(new BakedQuad(
                new BakedVertex(ax, ay, az, u0, v0),
                new BakedVertex(bx, by, bz, u1, v0),
                new BakedVertex(cx, cy, cz, u1, v1),
                new BakedVertex(dx, dy, dz, u0, v1),
                nx, ny, nz));
    }

    /** Emits all cubes of a {@link GeoBone} into the active {@link PoseStack} + {@link VertexConsumer}. */
    public static void emitBoneCubes(GeoModel model, GeoBone bone, PoseStack poseStack,
                                     VertexConsumer consumer, int packedLight, int packedOverlay, int argb) {
        if (bone.cubes().isEmpty()) return;
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        for (GeoCube cube : bone.cubes()) {
            boolean hasCubeRot = cube.rotationDeg().lengthSqr() > 1.0e-5;
            if (hasCubeRot) {
                poseStack.pushPose();
                float px = (float) cube.pivot().x * PX;
                float py = (float) cube.pivot().y * PX;
                float pz = (float) cube.pivot().z * PX;
                poseStack.translate(px, py, pz);
                poseStack.mulPose(new Quaternionf().rotationZYX(
                        (float) cube.rotationDeg().z * DEG_TO_RAD,
                        (float) cube.rotationDeg().y * DEG_TO_RAD,
                        (float) cube.rotationDeg().x * DEG_TO_RAD));
                poseStack.translate(-px, -py, -pz);
            }
            PoseStack.Pose pose = poseStack.last();
            for (BakedQuad q : bakeCube(cube, model.textureWidth(), model.textureHeight())) {
                put(pose, consumer, q.v0(), q.nx(), q.ny(), q.nz(), r, g, b, a, packedOverlay, packedLight);
                put(pose, consumer, q.v1(), q.nx(), q.ny(), q.nz(), r, g, b, a, packedOverlay, packedLight);
                put(pose, consumer, q.v2(), q.nx(), q.ny(), q.nz(), r, g, b, a, packedOverlay, packedLight);
                put(pose, consumer, q.v3(), q.nx(), q.ny(), q.nz(), r, g, b, a, packedOverlay, packedLight);
            }
            if (hasCubeRot) {
                poseStack.popPose();
            }
        }
    }

    private static void put(PoseStack.Pose pose, VertexConsumer consumer, BakedVertex v,
                            float nx, float ny, float nz, int r, int g, int b, int a,
                            int overlay, int light) {
        consumer.addVertex(pose, v.x(), v.y(), v.z())
                .setColor(r, g, b, a)
                .setUv(v.u(), v.v())
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }
}
