package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;

/** One local click confirmation. No block queries, visible-unit lookups or server events. */
record MoveMarker(Vec3 point, long started) {
    private static final int STEPS = 48;
    private static final float[] X = new float[STEPS + 1], Z = new float[STEPS + 1];
    static {
        for (int i = 0; i <= STEPS; i++) {
            double angle = i * 2 * Math.PI / STEPS;
            X[i] = (float)Math.cos(angle);
            Z[i] = (float)Math.sin(angle);
        }
    }

    record Frame(float tip, float radius, float opacity, float ripple) {}

    static MoveMarker forOrder(boolean classic, Vec3 goal, long now) {
        return classic && goal != null ? new MoveMarker(goal, now) : null;
    }

    Frame frame(long now) {
        long elapsed = now - started;
        if (elapsed < 0 || elapsed >= 380_000_000L) return null;
        float ms = elapsed / 1_000_000f;
        float close = Math.max(0, 1 - ms / 205);
        float wave = Math.max(0, 1 - ms / 305);
        float fade = Math.max(0, (ms - 145) / 235);
        return new Frame(.115f + .318f * close * close * close, .625f - .49f * wave * wave,
                1 - fade * fade * (3 - 2 * fade), wave * (2 - wave));
    }

    void draw(WorldRenderContext context, Frame frame) {
        var eye = context.worldState().cameraRenderState.pos;
        // Keep the footprint legible at both zoom limits while retaining ground perspective.
        float size = (float)(eye.distanceTo(point) * Math.tan(Math.toRadians(MobaCamera.fov() * .5)) * .108);
        var poses = context.matrices();
        poses.pushPose();
        poses.translate(point.x - eye.x, point.y - eye.y, point.z - eye.z);
        poses.scale(size, size, size);
        // Same unoccluded overlay as tower bars. Draw above the fog without revealing any units.
        context.commandQueue().order(2).submitCustomGeometry(poses, RenderTypes.textBackgroundSeeThrough(),
                (pose, out) -> emit(pose, out, frame));
        poses.popPose();
    }

    static void emit(PoseStack.Pose pose, VertexConsumer out, Frame frame) {
        float r = frame.radius, tip = frame.tip;
        int edge = tint(0x052c22, 232, frame.opacity);
        int mint = tint(0xcaffaa, 255, frame.opacity);
        int lime = tint(0x80fd48, 255, frame.opacity);
        int leaf = tint(0x14ba58, 255, frame.opacity);
        if (frame.ripple > 0) {
            int rim = tint(0x93ff75, 203, frame.ripple);
            band(pose, out, r - .105f, r - .032f, 0x0039f983, tint(0x39f983, 85, frame.ripple));
            band(pose, out, r - .032f, r, rim, rim);
            band(pose, out, r, r + .034f, tint(0x09392b, 168, frame.ripple), 0x0009392b);
        }
        for (int i = 0; i < STEPS; i += STEPS / 4) {
            float x = X[i], z = Z[i];
            arrow(pose, out, x, z, tip - .034f, tip + .267f, .212f, tip + .156f, edge, edge, edge);
            arrow(pose, out, x, z, tip, tip + .198f, .147f, tip + .117f, mint, lime, leaf);
        }
        diamond(pose, out, .093f, edge);
        diamond(pose, out, .062f, mint);
    }

    private static void arrow(PoseStack.Pose pose, VertexConsumer out, float x, float z, float tip,
                              float tail, float width, float notch, int a, int b, int c) {
        vertex(pose, out, x * tip, z * tip, a);
        vertex(pose, out, x * tail - z * width, z * tail + x * width, b);
        vertex(pose, out, x * notch, z * notch, c);
        vertex(pose, out, x * tail + z * width, z * tail - x * width, b);
    }

    private static void diamond(PoseStack.Pose pose, VertexConsumer out, float r, int color) {
        vertex(pose, out, -r, 0, color);
        vertex(pose, out, 0, r, color);
        vertex(pose, out, r, 0, color);
        vertex(pose, out, 0, -r, color);
    }

    private static void band(PoseStack.Pose pose, VertexConsumer out, float inner, float outer, int a, int b) {
        for (int i = 0; i < STEPS; i++) {
            vertex(pose, out, X[i] * inner, Z[i] * inner, a);
            vertex(pose, out, X[i+1] * inner, Z[i+1] * inner, a);
            vertex(pose, out, X[i+1] * outer, Z[i+1] * outer, b);
            vertex(pose, out, X[i] * outer, Z[i] * outer, b);
        }
    }

    private static int tint(int rgb, int alpha, float opacity) {
        return Math.round(alpha * opacity) << 24 | rgb;
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, float x, float z, int color) {
        out.addVertex(pose, x, 0, z).setColor(color).setLight(LightTexture.FULL_BRIGHT);
    }
}
