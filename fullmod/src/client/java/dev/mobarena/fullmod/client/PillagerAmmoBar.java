package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;

/** Disjoint, fully lit slices avoid distance sorting a dark backplate over the ammunition. */
final class PillagerAmmoBar {
    private static final int EDGE = 0xff10151d, EMPTY = 0xff344251;
    private static final float WIDTH = 54, HEIGHT = 5.2f, GAP = 1.35f;

    private PillagerAmmoBar() {}

    static void draw(PoseStack.Pose pose, VertexConsumer out, PillagerClient.AmmoView ammo, float top) {
        layout(ammo, (left, y0, right, y1, color) -> {
            vertex(pose, out, left, top + y1, color);
            vertex(pose, out, right, top + y1, color);
            vertex(pose, out, right, top + y0, color);
            vertex(pose, out, left, top + y0, color);
        });
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, int color) {
        buffer.addVertex(pose, x, y, 0).setColor(color).setUv(.5f, .5f).setLight(LightTexture.FULL_BRIGHT);
    }

    interface Slice { void draw(float left, float top, float right, float bottom, int color); }

    static void layout(PillagerClient.AmmoView ammo, Slice out) {
        out.draw(-28, -.9f, 28, 0, EDGE);
        out.draw(-28, HEIGHT, 28, HEIGHT + .9f, EDGE);
        out.draw(-28, 0, -27, HEIGHT, EDGE);
        out.draw(27, 0, 28, HEIGHT, EDGE);
        if (ammo.reloading()) {
            float head = -27 + WIDTH * Math.clamp(ammo.reloadProgress(), 0, 1);
            float base = Math.max(-27, head - 1.1f);
            if (base > -27) {
                out.draw(-27, 0, base, 1.4f, 0xffb7fbff);
                out.draw(-27, 1.4f, base, HEIGHT, 0xff28cbfb);
            }
            if (head > base) out.draw(base, 0, head, HEIGHT, 0xffffffff);
            if (head < 27) out.draw(head, 0, 27, HEIGHT, EMPTY);
            return;
        }
        int count = Math.clamp(ammo.capacity(), 1, 4);
        int next = count - Math.clamp(ammo.remaining(), 0, count);
        float width = (WIDTH - GAP * (count - 1)) / count;
        for (int i = 0; i < count; i++) {
            float x = -27 + (width + GAP) * i;
            float end = i == count - 1 ? 27 : x + width;
            if (i > 0) out.draw(x - GAP, 0, x, HEIGHT, EDGE);
            if (i < next) {
                out.draw(x, 0, end, HEIGHT, EMPTY);
                continue;
            }
            boolean last = i == count - 1;
            int body = last ? 0xffff7136 : ammo.salvo() ? 0xffffaa40 : 0xffffdc61;
            int cap = i == next && ammo.boosted() ? 0xffffffff : last ? 0xffffc255 : 0xfffff0a6;
            out.draw(x, 0, x + 1.85f, HEIGHT, cap);
            out.draw(x + 1.85f, 0, end, 1.35f, last ? 0xffffd77a : 0xfffff6ce);
            out.draw(x + 1.85f, 1.35f, end, HEIGHT, body);
        }
    }
}
