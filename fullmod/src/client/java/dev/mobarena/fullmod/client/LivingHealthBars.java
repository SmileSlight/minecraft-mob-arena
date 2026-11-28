package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mobarena.fullmod.MobArena;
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
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.DisplaySlot;

/** Native synchronized HP for visible living creatures, including neutral, passive and allied units. */
final class LivingHealthBars {
    // Texture rows share an identical frame. Only the filled part of a relation row is sampled.
    private static final int SELF = 0, ALLY = 1, ENEMY = 2, EMPTY = 3;
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("mobarena", "textures/gui/overhead_health.png");
    private record Bar(Vec3 position, boolean aboveName, float fraction, float shieldFraction, int row,
                       FormattedCharSequence text, int textWidth) {}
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
            return client.gameRenderer.getMainCamera().isDetached()
                    && (!entity.isInvisible() || FriendlyConcealment.visible(entity));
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
            if (entity instanceof LivingEntity living && living.position().distanceToSqr(eye) <= 64 * 64
                    && eligible(client, living)) candidates.add(living);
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
            float shieldFraction = Float.isFinite(absorption) ? Math.clamp(absorption / maximum, 0, 1) : 0;
            Vec3 anchor = new Vec3(0, height + .34, 0);
            boolean aboveName = entity != client.player && (entity instanceof Player || entity.hasCustomName());
            if (aboveName) {
                Vec3 name = entity.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, entity.getYRot(partial));
                if (name != null) {
                    // Vanilla adds .5 above NAME_TAG and raises player names by a line for below-name scores.
                    boolean withScore = entity instanceof Player
                            && entity.level().getScoreboard().getDisplayObjective(DisplaySlot.BELOW_NAME) != null;
                    double nameY = name.y + .5 + (withScore ? client.font.lineHeight * 1.15 * .025 : 0);
                    anchor = new Vec3(name.x, Math.max(anchor.y, nameY), name.z);
                }
            }
            bars.add(new Bar(entity.getPosition(partial).add(anchor), aboveName,
                    Math.clamp(hp / maximum, 0, 1), shieldFraction, relation(client.player, entity),
                    text.isEmpty() ? FormattedCharSequence.EMPTY : Component.literal(text).getVisualOrderText(),
                    text.isEmpty() ? 0 : client.font.width(text)));
        }
        context.worldState().setData(FRAME, List.copyOf(bars));
    }

    private static int relation(Player viewer, LivingEntity target) {
        if (viewer == target) return SELF;
        if (viewer.isAlliedTo(target) || target.isAlliedTo(viewer)) return ALLY;
        String owner = target.getAttached(MobArena.SUMMON_OWNER);
        if (owner != null && (viewer.getScoreboardName().equals(owner)
                || viewer.isAlliedTo(viewer.level().getScoreboard().getPlayersTeam(owner)))) return ALLY;
        return ENEMY;
    }

    private static void render(WorldRenderContext context) {
        var bars = context.worldState().getData(FRAME);
        if (bars == null || bars.isEmpty()) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        PoseStack poses = context.matrices();
        for (var bar : bars) {
            poses.pushPose();
            poses.translate(bar.position.x - eye.x, bar.position.y - eye.y, bar.position.z - eye.z);
            poses.mulPose(context.worldState().cameraRenderState.orientation);
            // Camera-up keeps the name, shield and HP separated even when looking straight down.
            if (bar.aboveName) poses.translate(0, .4f, 0);
            poses.scale(.025f, -.025f, .025f);
            context.commandQueue().submitCustomGeometry(poses, RenderTypes.text(TEXTURE), (pose, buffer) -> {
                // World quads are distance sorted. Draw adjacent slices so no sorting order can hide HP.
                float split = (2 + 124 * bar.fraction) / 128f;
                slice(pose, buffer, 0, split, bar.row);
                slice(pose, buffer, split, 1, EMPTY);
            });
            if (bar.shieldFraction > 0)
                context.commandQueue().submitCustomGeometry(poses, RenderTypes.debugQuads(), (pose, buffer) ->
                        quad(pose, buffer, -27, 3.5f, -27 + 54 * bar.shieldFraction, 5, 0xffc9e9f1));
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

    private static void slice(PoseStack.Pose pose, VertexConsumer buffer, float u0, float u1, int row) {
        float left = 56 * u0 - 28, right = 56 * u1 - 28;
        float v0 = row / 4f, v1 = (row + 1) / 4f;
        buffer.addVertex(pose, left, 2.5f, 0).setColor(-1).setUv(u0, v1).setLight(LightTexture.FULL_BRIGHT);
        buffer.addVertex(pose, right, 2.5f, 0).setColor(-1).setUv(u1, v1).setLight(LightTexture.FULL_BRIGHT);
        buffer.addVertex(pose, right, -4.5f, 0).setColor(-1).setUv(u1, v0).setLight(LightTexture.FULL_BRIGHT);
        buffer.addVertex(pose, left, -4.5f, 0).setColor(-1).setUv(u0, v0).setLight(LightTexture.FULL_BRIGHT);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, float left, float top, float right, float bottom, int color) {
        buffer.addVertex(pose, left, bottom, -.01f).setColor(color);
        buffer.addVertex(pose, right, bottom, -.01f).setColor(color);
        buffer.addVertex(pose, right, top, -.01f).setColor(color);
        buffer.addVertex(pose, left, top, -.01f).setColor(color);
    }
}
