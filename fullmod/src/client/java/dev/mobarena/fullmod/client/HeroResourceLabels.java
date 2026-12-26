package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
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
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;

/** Source-private billboards for authorized enemy stacks, respecting the arena visibility provider. */
public final class HeroResourceLabels {
    private record Label(Vec3 position, Quaternionf facing, FormattedCharSequence text, int textWidth,
                         int count, int maximum, int color, boolean detailed, float lift, float echoPulse) {}
    private record Counter(String name, int count, int maximum, int color) {}
    private static final RenderStateDataKey<List<Label>> FRAME = RenderStateDataKey.create();
    private static final int MAX_LABELS = 64;
    private static final java.util.Map<Integer, Integer> VISIBLE_ROWS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<Integer, java.util.Set<String>> VISIBLE_KEYS = new java.util.concurrent.ConcurrentHashMap<>();
    private static boolean initialized;

    private HeroResourceLabels() {}

    public static int visibleRows(int entityId) { return VISIBLE_ROWS.getOrDefault(entityId, 0); }
    public static boolean rendersKey(int entityId, String key) {
        var set = VISIBLE_KEYS.get(entityId);
        return set != null && set.contains(key);
    }

    static void init() {
        if (initialized) return;
        initialized = true;
        WorldRenderEvents.END_EXTRACTION.register(HeroResourceLabels::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(HeroResourceLabels::render);
    }

    private static boolean eligible(Minecraft client, LivingEntity entity) {
        return SkeletonClient.active() && client.player != null && entity != client.player
                && !client.player.isAlliedTo(entity) && CombatVisibility.entity(client, entity);
    }

    private static Counter counter(int entity, String key) {
        if ("sculk_echo".equals(key) && !"warden".equals(SkeletonClient.hero())) return null;
        int count = ClientStatusCounts.privateCount(entity, key);
        if (count <= 0) return null;
        var definition = ArenaCatalog.clientSnapshot().buff(key);
        int maximum = ClientStatusCounts.privateMaximum(entity, key);
        if (maximum <= 1 && !ClientRoster.flag(definition, "privateMark")) return null;
        String name = ClientRoster.string(definition, "name", key);
        int color = "sculk_echo".equals(key) ? WardenEchoGlyph.color(count)
                : parseColor(ClientRoster.string(definition, "color", "#9FDBDA"));
        return new Counter(name, count, maximum, color);
    }

    private static void extract(WorldExtractionContext context) {
        List<Label> labels = new ArrayList<>();
        VISIBLE_ROWS.clear();
        VISIBLE_KEYS.clear();
        var client = Minecraft.getInstance();
        if (client.options.hideGui || !SkeletonClient.active() || client.player == null) {
            context.worldState().setData(FRAME, List.of());
            return;
        }
        boolean detailed = SkeletonClient.ctrl();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        Vec3 eye = context.camera().position();
        for (int id : ClientStatusCounts.privateEntities()) {
            var raw = context.world().getEntity(id);
            if (!(raw instanceof LivingEntity entity) || !eligible(client, entity)
                    || entity.position().distanceToSqr(eye) > 64 * 64) continue;
            int row = 0;
            java.util.Set<String> shownKeys = null;
            boolean aboveName = LivingHealthBars.aboveName(client, entity);
            Vec3 position = entity.getPosition(partial).add(LivingHealthBars.overheadAnchor(client, entity, partial, aboveName));
            for (String key : ClientStatusCounts.privateKeys(id).stream().sorted().toList()) {
                Counter value = counter(id, key);
                if (value == null || labels.size() >= MAX_LABELS) continue;
                // When Ctrl is not held, 1-stack marks (e.g. pillager_omen) rely on their overhead 3D emblem alone.
                if (!detailed && value.maximum() <= 1) continue;
                String text = detailed
                        ? (value.maximum() == 1 ? value.name() : value.name() + " " + value.count() + "/" + value.maximum())
                        : "";
                // Stack in the camera plane, so a steep camera never projects a glyph into the HP bar.
                float lift = (aboveName ? .4f : 0) + .63f + row++ * (detailed ? .49f : .4f);
                float pulse = -1;
                if (!detailed && "sculk_echo".equals(key)) {
                    double remaining = EngineClock.engineTicksToLegacy(
                            ClientStatusCounts.privateRemainingTicks(id, key) - partial, context.world());
                    if (remaining <= 0) continue;
                    pulse = WardenEchoGlyph.pulse(remaining);
                }
                if (shownKeys == null) shownKeys = new java.util.HashSet<>();
                shownKeys.add(key);
                labels.add(new Label(position, new Quaternionf(context.camera().rotation()),
                        detailed ? Component.literal(text).getVisualOrderText() : FormattedCharSequence.EMPTY,
                        detailed ? client.font.width(text) : 0, value.count(), value.maximum(), value.color(), detailed, lift, pulse));
            }
            if (row > 0) {
                VISIBLE_ROWS.put(id, row);
                if (shownKeys != null) VISIBLE_KEYS.put(id, shownKeys);
            }
            if (labels.size() >= MAX_LABELS) break;
        }
        context.worldState().setData(FRAME, List.copyOf(labels));
    }

    private static void render(WorldRenderContext context) {
        var labels = context.worldState().getData(FRAME);
        if (labels == null || labels.isEmpty()) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        PoseStack poses = context.matrices();
        for (Label label : labels) {
            poses.pushPose();
            poses.translate(label.position().x - eye.x, label.position().y - eye.y, label.position().z - eye.z);
            poses.mulPose(label.facing());
            // Camera-up keeps overhead marks cleanly above the health bar and nameplate in top-down view.
            poses.translate(0, label.lift(), 0);
            poses.scale(.025f, -.025f, .025f);
            if (label.detailed()) {
                int span = Math.max(label.textWidth() + 8, Math.min(label.maximum(), 12) * 10 + 4), left = -span / 2;
                context.commandQueue().submitCustomGeometry(poses, RenderTypes.debugQuads(), (pose, buffer) -> {
                    quad(pose, buffer, left, -2, left + span, 15, 0xc9132024);
                    int slots = span - 4;
                    if (label.maximum() <= 12) {
                        for (int i = 0; i < label.maximum(); i++) {
                            int x = left + 2 + slots * i / label.maximum(), right = left + 2 + slots * (i + 1) / label.maximum() - 1;
                            quad(pose, buffer, x, 10, right, 13, i < label.count() ? label.color() : 0xff45554e);
                        }
                    } else {
                        // Large configurable capacities use a bounded meter; the numeric total remains exact.
                        quad(pose, buffer, left + 2, 10, left + span - 2, 13, 0xff45554e);
                        quad(pose, buffer, left + 2, 10, left + 2 + slots * Math.clamp(label.count() / (float)label.maximum(), 0, 1), 13, label.color());
                    }
                });
                context.commandQueue().order(1).submitText(poses, -label.textWidth() / 2f, 0, label.text(), false,
                        Font.DisplayMode.NORMAL, LightTexture.FULL_BRIGHT, label.color(), 0, 0);
            } else if (label.echoPulse() >= 0) {
                // The waveform uses the same private, depth-tested billboard as all other stack pips.
                context.commandQueue().submitCustomGeometry(poses, RenderTypes.debugQuads(), (pose, buffer) -> {
                    for (int i = -2; i <= 2; i++) {
                        float height = WardenEchoGlyph.halfHeight(label.count(), i, label.echoPulse());
                        float x = i * 4.5f;
                        quad(pose, buffer, x - 2, 4 - height, x + 2, 6 + height, 0xd60a1621);
                        quad(pose, buffer, x - 1.1f, 5 - height, x + 1.1f, 5 + height,
                                Math.abs(i) < label.count() ? label.color() : 0xff516977);
                    }
                });
            } else {
                // Compact stack pips only (no explanatory text or dark label box unless Ctrl is held).
                context.commandQueue().submitCustomGeometry(poses, RenderTypes.debugQuads(), (pose, buffer) -> {
                    if (label.maximum() <= 12) {
                        int pipW = 5, gap = 2;
                        int totalW = label.maximum() * pipW + (label.maximum() - 1) * gap;
                        float startX = -totalW / 2f;
                        for (int i = 0; i < label.maximum(); i++) {
                            float px = startX + i * (pipW + gap);
                            quad(pose, buffer, px - .75f, 8.25f, px + pipW + .75f, 12.75f, 0xb80d161a);
                            quad(pose, buffer, px, 9f, px + pipW, 12f, i < label.count() ? label.color() : 0x883c4c47);
                        }
                    } else {
                        int barW = 28;
                        float left = -barW / 2f;
                        quad(pose, buffer, left - 1f, 8.25f, left + barW + 1f, 12.75f, 0xb80d161a);
                        quad(pose, buffer, left, 9f, left + barW, 12f, 0x883c4c47);
                        quad(pose, buffer, left, 9f, left + barW * Math.clamp(label.count() / (float)label.maximum(), 0, 1), 12f, label.color());
                    }
                });
            }
            poses.popPose();
        }
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float right, float bottom, int color) {
        buffer.addVertex(pose, x, bottom, -.01f).setColor(color);
        buffer.addVertex(pose, right, bottom, -.01f).setColor(color);
        buffer.addVertex(pose, right, y, -.01f).setColor(color);
        buffer.addVertex(pose, x, y, -.01f).setColor(color);
    }

    private static int parseColor(String value) {
        try { return 0xff000000 | Integer.parseUnsignedInt(value.replace("#", ""), 16) & 0xffffff; }
        catch (NumberFormatException ignored) { return 0xff81c9ac; }
    }
}
