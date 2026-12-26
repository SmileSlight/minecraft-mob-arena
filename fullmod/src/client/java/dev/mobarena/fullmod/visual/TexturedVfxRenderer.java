package dev.mobarena.fullmod.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mobarena.fullmod.vfx.core.VfxBlendMode;
import dev.mobarena.fullmod.vfx.core.VfxManager;
import dev.mobarena.fullmod.vfx.render.VfxRenderer;
import dev.mobarena.fullmod.vfx.render.VfxTextures;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * High-detail textured world-space VFX renderer (decals, weapon trail ribbons, 3D canopies,
 * and impact bursts) backed by transparent PNG textures under {@code textures/vfx/v10/}.
 *
 * <p>Quads are collected during {@link GpuSkillFx}'s {@code END_EXTRACTION} pass into an
 * immutable per-frame snapshot stored on {@code WorldRenderState}, then submitted cleanly via
 * MC 1.21.11's {@code SubmitNodeCollector.submitCustomGeometry} during {@code BEFORE_ENTITIES}.</p>
 */
public final class TexturedVfxRenderer {
    public static final Identifier WITHER_BLADE_TRAIL = tex("wither_blade_trail");
    public static final Identifier WITHER_GROUND_SIGIL = tex("wither_ground_sigil");
    public static final Identifier WITHER_IMPACT_BURST = tex("wither_impact_burst");
    public static final Identifier STRAY_SNOWFLAKE_DECAL = tex("stray_snowflake_decal");
    public static final Identifier STRAY_FROST_RIBBON = tex("stray_frost_ribbon");
    public static final Identifier SPIDER_WHITE_WEB_DECAL = tex("spider_white_web_decal");
    public static final Identifier SPIDER_RED_WEB_CANOPY = tex("spider_red_web_canopy");
    public static final Identifier SPIDER_POUNCE_CLAW = tex("spider_pounce_claw");
    public static final Identifier ZOMBIE_SKULL_SIGIL = tex("zombie_skull_sigil");
    public static final Identifier DROWNED_STORM_CLOUD = tex("drowned_storm_cloud");
    public static final Identifier DROWNED_WHIRLPOOL = tex("drowned_whirlpool");

    private static final int MAX_QUADS = 1024;
    private static final RenderStateDataKey<Frame> FRAME = RenderStateDataKey.create();
    private static final List<TexQuad> STAGING = new ArrayList<>(256);
    private static Vec3 stagingEye = Vec3.ZERO;
    private static Quaternionf stagingCamRot = new Quaternionf();
    private static float stagingFov = 50.0F;
    private static boolean registered;

    private record BatchKey(Identifier texture, boolean additive) {}

    public record TexQuad(Identifier texture, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                          float u0, float v0, float u1, float v1, int argb, boolean additive, boolean doubleSided) {}

    private record Frame(List<TexQuad> quads) {}

    private TexturedVfxRenderer() {}

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath("mobarena", "textures/vfx/v10/" + name + ".png");
    }

    public static void init() {
        if (registered) return;
        registered = true;
        WorldRenderEvents.BEFORE_ENTITIES.register(TexturedVfxRenderer::render);
    }

    /** Called at the start of {@link GpuSkillFx}'s extraction pass. */
    static void beginFrame(WorldExtractionContext context) {
        STAGING.clear();
        stagingEye = context.camera().position();
        stagingCamRot = new Quaternionf(context.camera().rotation());
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc != null && mc.gameRenderer != null) {
            stagingFov = ((dev.mobarena.fullmod.client.mixin.CameraFovAccess) mc.gameRenderer)
                    .mobarena$fov(context.camera(), context.tickCounter().getGameTimeDeltaPartialTick(false), true);
        }
    }

    /** Freezes the extracted textured quads into {@code WorldRenderState}, routing world VFX through {@code vfx_stylized}. */
    static void finishFrame(WorldExtractionContext context) {
        if (STAGING.isEmpty()) {
            context.worldState().setData(FRAME, null);
        } else if (VfxRenderer.available()) {
            // Route world-space textured VFX through the new stylized Core Shader pipeline (HDR + Perlin dissolve + edge fade).
            // Overhead status badges stay crisp without dissolve/scroll.
            List<TexQuad> fallbackBadges = null;
            VfxManager vfx = VfxManager.getInstance();
            for (TexQuad q : STAGING) {
                boolean isBadge = q.texture().getPath().contains("status_badge/");
                if (isBadge) {
                    if (fallbackBadges == null) fallbackBadges = new ArrayList<>();
                    fallbackBadges.add(q);
                } else {
                    float alpha = ((q.argb() >>> 24) & 0xFF) / 255.0F;
                    float dissolve = alpha < 0.42F ? Math.clamp((0.42F - alpha) * 1.75F, 0.0F, 0.85F) : 0.0F;
                    float hdr = q.additive() ? 1.55F : 1.0F;
                    float edge = q.additive() ? 0.04F : 0.02F;
                    vfx.submitExternalQuad(new VfxRenderer.StylizedQuad(
                            q.texture(), VfxTextures.NOISE_PERLIN,
                            q.additive() ? VfxBlendMode.ADDITIVE : VfxBlendMode.ALPHA_BLEND,
                            q.a(), q.b(), q.c(), q.d(),
                            q.u0(), q.v0(), q.u1(), q.v1(),
                            q.argb(), dissolve, hdr, 0.0F, 0.0F, edge, edge, true));
                }
            }
            context.worldState().setData(FRAME, fallbackBadges == null ? null : new Frame(List.copyOf(fallbackBadges)));
        } else {
            context.worldState().setData(FRAME, new Frame(List.copyOf(STAGING)));
        }
        STAGING.clear();
    }

    public static void clear() {
        STAGING.clear();
    }

    public static Quaternionf cameraRotation() {
        return new Quaternionf(stagingCamRot);
    }

    public static Vec3 cameraEye() {
        return stagingEye;
    }

    /** Projects a world-space point into GUI-scaled screen coordinates, or null if behind camera. */
    public static double[] projectToGui(Vec3 worldPos) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || mc.gameRenderer == null || worldPos == null) return null;
        var win = mc.getWindow();
        int guiW = win.getGuiScaledWidth(), guiH = win.getGuiScaledHeight();
        if (guiW <= 0 || guiH <= 0) return null;
        org.joml.Vector3f rel = new org.joml.Vector3f(
                (float)(worldPos.x - stagingEye.x),
                (float)(worldPos.y - stagingEye.y),
                (float)(worldPos.z - stagingEye.z));
        // Transform world-relative vector into camera view space (camera looks down -Z)
        org.joml.Quaternionf inv = new org.joml.Quaternionf(stagingCamRot).conjugate();
        inv.transform(rel);
        if (rel.z >= -0.05F) return null;
        org.joml.Matrix4f proj = mc.gameRenderer.getProjectionMatrix(stagingFov);
        org.joml.Vector4f clip = new org.joml.Vector4f(rel.x, rel.y, rel.z, 1.0F).mul(proj);
        if (clip.w <= 1e-4F) return null;
        double ndcX = clip.x / clip.w;
        double ndcY = clip.y / clip.w;
        if (ndcX < -1.1 || ndcX > 1.1 || ndcY < -1.1 || ndcY > 1.1) return null;
        return new double[]{(ndcX * 0.5 + 0.5) * guiW, (0.5 - ndcY * 0.5) * guiH, clip.w};
    }

    /** Emits a world-space textured quad (automatically converted to camera-relative coords on render). */
    public static void addQuad(Identifier texture, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                               float u0, float v0, float u1, float v1,
                               int argb, boolean additive, boolean doubleSided) {
        if (texture == null || STAGING.size() >= MAX_QUADS || ((argb >>> 24) & 0xFF) < 3) return;
        STAGING.add(new TexQuad(texture, a, b, c, d, u0, v0, u1, v1,
                additive ? SkinEffects.tint(argb) : argb, additive, doubleSided));
    }

    /**
     * Emits a flat horizontal ground decal centered at {@code center} with radius {@code radius}
     * rotated by {@code yawRad} around Y.
     */
    public static void addGroundDecal(Identifier texture, Vec3 center, double radius, double yawRad,
                                      int argb, boolean additive) {
        if (radius <= 0.02 || center == null) return;
        double cos = Math.cos(yawRad) * radius;
        double sin = Math.sin(yawRad) * radius;
        // 4 corners in XZ plane rotated by yawRad
        Vec3 a = new Vec3(center.x - cos + sin, center.y, center.z - sin - cos);
        Vec3 b = new Vec3(center.x + cos + sin, center.y, center.z + sin - cos);
        Vec3 c = new Vec3(center.x + cos - sin, center.y, center.z + sin + cos);
        Vec3 d = new Vec3(center.x - cos - sin, center.y, center.z - sin + cos);
        addQuad(texture, a, b, c, d, 0.0F, 0.0F, 1.0F, 1.0F, argb, additive, true);
    }

    /** Emits a camera-facing billboard sprite centered at {@code center} with half-size {@code radius}. */
    public static void addBillboard(Identifier texture, Vec3 center, double radius, float rollRad,
                                    int argb, boolean additive) {
        if (radius <= 0.02 || center == null) return;
        Quaternionf q = new Quaternionf(stagingCamRot);
        if (Math.abs(rollRad) > 1.0e-4F) q.rotateZ(rollRad);
        Vector3f right = new Vector3f((float) radius, 0.0F, 0.0F).rotate(q);
        Vector3f up = new Vector3f(0.0F, (float) radius, 0.0F).rotate(q);
        Vec3 r = new Vec3(right.x, right.y, right.z);
        Vec3 u = new Vec3(up.x, up.y, up.z);
        Vec3 a = center.subtract(r).add(u);
        Vec3 b = center.add(r).add(u);
        Vec3 c = center.add(r).subtract(u);
        Vec3 d = center.subtract(r).subtract(u);
        addQuad(texture, a, b, c, d, 0.0F, 0.0F, 1.0F, 1.0F, argb, additive, true);
    }

    /** Emits a directional ribbon quad stretched from {@code tail} (u=0) to {@code head} (u=1) with half-width {@code halfW}. */
    public static void addDirectionalRibbon(Identifier texture, Vec3 tail, Vec3 head, Vec3 sideAxis,
                                            double halfW, int argb, boolean additive) {
        if (tail == null || head == null || sideAxis == null || halfW <= 0.005) return;
        Vec3 off = sideAxis.scale(halfW);
        addQuad(texture,
                tail.subtract(off), head.subtract(off), head.add(off), tail.add(off),
                0.0F, 0.0F, 1.0F, 1.0F, argb, additive, true);
    }

    public static int tint(int rgb, double alpha) {
        int a = (int) Math.clamp(Math.round(alpha * 255.0), 0, 255);
        return (a << 24) | (rgb & 0x00FFFFFF);
    }

    private static void render(WorldRenderContext context) {
        Frame frame = context.worldState().getData(FRAME);
        if (frame == null || frame.quads().isEmpty()) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        PoseStack poses = context.matrices();

        Map<BatchKey, List<TexQuad>> batches = new LinkedHashMap<>();
        for (TexQuad q : frame.quads()) {
            batches.computeIfAbsent(new BatchKey(q.texture(), q.additive()), ignored -> new ArrayList<>()).add(q);
        }

        poses.pushPose();
        for (var entry : batches.entrySet()) {
            BatchKey key = entry.getKey();
            List<TexQuad> quads = entry.getValue();
            RenderType renderType = key.additive()
                    ? RenderTypes.eyes(key.texture())
                    : RenderTypes.entityTranslucent(key.texture(), false);
            context.commandQueue().submitCustomGeometry(poses, renderType, (pose, consumer) -> {
                for (TexQuad q : quads) {
                    emitQuad(pose, consumer, q, eye, false);
                    if (q.doubleSided()) {
                        emitQuad(pose, consumer, q, eye, true);
                    }
                }
            });
        }
        poses.popPose();
    }

    private static void emitQuad(PoseStack.Pose pose, VertexConsumer consumer, TexQuad q, Vec3 eye, boolean flip) {
        int argb = q.argb();
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        if (!flip) {
            putVertex(pose, consumer, q.a(), eye, r, g, b, a, q.u0(), q.v0());
            putVertex(pose, consumer, q.b(), eye, r, g, b, a, q.u1(), q.v0());
            putVertex(pose, consumer, q.c(), eye, r, g, b, a, q.u1(), q.v1());
            putVertex(pose, consumer, q.d(), eye, r, g, b, a, q.u0(), q.v1());
        } else {
            putVertex(pose, consumer, q.d(), eye, r, g, b, a, q.u0(), q.v1());
            putVertex(pose, consumer, q.c(), eye, r, g, b, a, q.u1(), q.v1());
            putVertex(pose, consumer, q.b(), eye, r, g, b, a, q.u1(), q.v0());
            putVertex(pose, consumer, q.a(), eye, r, g, b, a, q.u0(), q.v0());
        }
    }

    private static void putVertex(PoseStack.Pose pose, VertexConsumer consumer, Vec3 worldPos, Vec3 eye,
                                  int r, int g, int b, int a, float u, float v) {
        consumer.addVertex(pose, (float) (worldPos.x - eye.x), (float) (worldPos.y - eye.y), (float) (worldPos.z - eye.z))
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
