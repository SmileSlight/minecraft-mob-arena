package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Native synchronized HP for visible living creatures, including neutral, passive and allied units. */
final class LivingHealthBars {
    private record Bar(Vec3 position, Quaternionf facing, float fraction, float absorption,
                       float maximum, int color, FormattedCharSequence text, int textWidth) {}
    private static final RenderStateDataKey<List<Bar>> FRAME = RenderStateDataKey.create();
    private static final int MAX_BARS = 256;
    private static boolean initialized;
    private LivingHealthBars() {}

    static void init() {
        if (initialized) return;
        initialized = true;
        WorldRenderEvents.END_EXTRACTION.register(LivingHealthBars::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(LivingHealthBars::render);
    }

    private static boolean eligible(Minecraft client, LivingEntity entity) {
        if (entity instanceof ArmorStand || !CombatVisibility.entity(client, entity)) return false;
        if (entity == client.player) {
            // First-person and concealed self presentations never gain a revealing floating bar.
            return client.gameRenderer.getMainCamera().isDetached() && !entity.isInvisible();
        }
        return client.player.hasLineOfSight(entity);
    }

    private static void extract(WorldExtractionContext context) {
        var client = Minecraft.getInstance();
        if (client.player == null || client.options.hideGui) {
            context.worldState().setData(FRAME, List.of());
            return;
        }
        Vec3 eye = context.camera().position();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        var candidates = new ArrayList<LivingEntity>();
        for (var entity : context.world().entitiesForRendering())
            if (entity instanceof LivingEntity living && eligible(client, living)
                    && living.position().distanceToSqr(eye) <= 64 * 64) candidates.add(living);
        candidates.sort(Comparator.<LivingEntity>comparingDouble(entity -> entity.position().distanceToSqr(eye))
                .thenComparingInt(LivingEntity::getId));
        var bars = new ArrayList<Bar>();
        for (var entity : candidates) {
            if (bars.size() >= MAX_BARS) break;
            float hp = entity.getHealth(), maximum = entity.getMaxHealth(), absorption = entity.getAbsorptionAmount();
            if (!Float.isFinite(hp) || !Float.isFinite(maximum) || maximum <= 0) continue;
            double height = entity.getBbHeight();
            if (entity instanceof Player) {
                String hero = HeroAppearance.all().get(entity.getId());
                var visual = HumanoidCostumes.visualBounds(hero);
                if (visual != null) height = Math.max(height, visual.maxY * (DefaultCostumes.isMonster(hero) ? 1 : 15.0 / 16));
                height += ClientHover.offset(entity.getId());
            }
            String text = entity == client.player
                    ? Math.max(0, (int)Math.ceil(hp)) + " / " + (int)Math.ceil(maximum) : "";
            boolean hostile = entity instanceof Player || entity instanceof net.minecraft.world.entity.monster.Enemy;
            int color = entity == client.player ? 0xff78e27e : client.player.isAlliedTo(entity) ? 0xff63bce8
                    : hostile ? 0xffdf6a5c : 0xffdfc878;
            bars.add(new Bar(entity.getPosition(partial).add(0, height + .34, 0),
                    new Quaternionf(context.camera().rotation()), Math.clamp(hp / maximum, 0, 1),
                    Math.max(0, Float.isFinite(absorption) ? absorption : 0), maximum, color,
                    Component.literal(text).getVisualOrderText(), client.font.width(text)));
        }
        context.worldState().setData(FRAME, List.copyOf(bars));
    }

    private static void render(WorldRenderContext context) {
        var bars = context.worldState().getData(FRAME);
        if (bars == null || bars.isEmpty()) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        PoseStack poses = context.matrices();
        for (var bar : bars) {
            poses.pushPose();
            poses.translate(bar.position.x - eye.x, bar.position.y - eye.y, bar.position.z - eye.z);
            poses.mulPose(bar.facing);
            poses.scale(.025f, -.025f, .025f);
            context.commandQueue().submitCustomGeometry(poses, RenderTypes.debugQuads(), (pose, buffer) -> {
                quad(pose, buffer, -24, -5, 24, 3, 0xee0a1117);
                quad(pose, buffer, -23, -4, 23, 2, 0xff3b2526);
                quad(pose, buffer, -23, -4, -23 + 46 * bar.fraction, 2, bar.color);
                // Fixed quarter divisions retain the readable League-style segmented silhouette.
                for (int mark = 1; mark < 4; mark++) {
                    float x = -23 + 46 * mark / 4f;
                    quad(pose, buffer, x, -4, x + .55f, 2, 0xa6101920);
                }
                if (bar.absorption > 0) quad(pose, buffer, -23, 3.5f,
                        -23 + 46 * Math.clamp(bar.absorption / bar.maximum, 0, 1), 5, 0xffc9e9f1);
            });
            if (bar.textWidth > 0) {
                poses.pushPose();
                poses.translate(0, -14, 0);
                poses.scale(.72f, .72f, .72f);
                context.commandQueue().order(1).submitText(poses, -bar.textWidth / 2f, 0, bar.text,
                        false, Font.DisplayMode.NORMAL, LightTexture.FULL_BRIGHT, 0xfff4f2df, 0, 0);
                poses.popPose();
            }
            poses.popPose();
        }
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, float left, float top, float right, float bottom, int color) {
        buffer.addVertex(pose, left, bottom, -.01f).setColor(color);
        buffer.addVertex(pose, right, bottom, -.01f).setColor(color);
        buffer.addVertex(pose, right, top, -.01f).setColor(color);
        buffer.addVertex(pose, left, top, -.01f).setColor(color);
    }
}
