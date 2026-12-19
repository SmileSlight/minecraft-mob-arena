package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.HealthBarStyle;
import dev.mobarena.fullmod.client.MobaCamera;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.joml.Quaternionfc;

/** Towers share one billboard, whether their native body is loaded or only the team snapshot is visible. */
public final class MatchTowerBar {
    private static final int COUNT = 5;
    private static JsonObject last;
    private static final Map<Integer,Integer> visible = new HashMap<>();

    private MatchTowerBar() {}

    public static int plates(JsonObject snapshot, int id) {
        if (last != snapshot) {
            last = snapshot;
            visible.clear();
            var points = ClientRoster.object(snapshot, "units").getAsJsonArray("points");
            if (points != null) for (var item : points) {
                var row = item.getAsJsonObject();
                if (!"tower".equals(ClientRoster.string(row, "k", "")) || !row.has("plates")) continue;
                int tower = (int) ClientRoster.number(row, "id", -1);
                if (tower >= 0) visible.put(tower, Math.clamp((int) ClientRoster.number(row, "plates", 0), 0, COUNT));
            }
        }
        return visible.getOrDefault(id, -1);
    }

    /** Inherit the tower's current render-frame pose, without its independently bobbing crystal.
     * Pulling the bar towards the camera magnifies walk-bob translation in the projection matrix. */
    static void place(PoseStack poses, Quaternionfc facing) {
        poses.translate(0, MatchTowerArt.BAR, 0);
        poses.mulPose(facing);
        poses.translate(0, .22, 0);
        poses.scale(.035f, -.035f, .035f);
    }

    static void draw(WorldRenderContext context, HealthBarStyle style, float hp, int plates) {
        if (Minecraft.getInstance().options.hideGui || hp <= 0) return;
        var poses = context.matrices();
        poses.pushPose();
        place(poses, context.worldState().cameraRenderState.orientation);
        // Visibility was checked during extraction. In overview the marker draws after the veil
        // (order 1) without writing depth or competing with the lens. Keep native world occlusion.
        var layer = MobaCamera.active() ? RenderTypes.textBackgroundSeeThrough() : RenderTypes.textBackground();
        context.commandQueue().order(2).submitCustomGeometry(poses, layer, (pose, out) -> {
            int frame = 0xff10141c;
            rect(pose, out, -31, 31, -3.4f, -2.3f, frame);
            rect(pose, out, -31, 31, 2.3f, 3.4f, frame);
            rect(pose, out, -31, -30, -2.3f, 2.3f, frame);
            rect(pose, out, 30, 31, -2.3f, 2.3f, frame);
            float fill = -30 + Math.max(1, 60 * Math.clamp(hp, 0, 1));
            for (int i = 0; i < COUNT; i++) {
                float x = -30 + 12 * i;
                float left = i == 0 ? x : x + .65f;
                float right = i == COUNT - 1 ? x + 12 : x + 11.35f;
                float edge = Math.clamp(fill, left, right);
                rect(pose, out, left, edge, -2.3f, 2.3f, style.light);
                rect(pose, out, edge, right, -2.3f, 2.3f, 0xff252732);
                if (i > 0) rect(pose, out, x - .65f, x + .65f, -2.3f, 2.3f, 0xffdba95a);
                if (i >= plates) continue;
                rect(pose, out, x + 2, x + 10, -5.8f, -4.7f, 0xffffe8a0);
                rect(pose, out, x + 2, x + 10, -4.7f, -3.4f, 0xffc98527);
            }
        });
        poses.popPose();
    }

    private static void rect(PoseStack.Pose pose, VertexConsumer out, float x0, float x1, float y0, float y1, int color) {
        if (x1 <= x0) return;
        out.addVertex(pose, x0, y1, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
        out.addVertex(pose, x1, y1, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
        out.addVertex(pose, x1, y0, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
        out.addVertex(pose, x0, y0, 0).setColor(color).setLight(LightTexture.FULL_BRIGHT);
    }
}
