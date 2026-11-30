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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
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
final class HeroResourceLabels {
    private record Label(Vec3 position, Quaternionf facing, FormattedCharSequence text, int textWidth,
                         int count, int maximum, int color, boolean detailed) {}
    private record Counter(String key, String name, int count, int maximum, int color, double remaining, String description) {}
    private static final RenderStateDataKey<List<Label>> FRAME = RenderStateDataKey.create();
    private static final int MAX_LABELS = 64;
    private static boolean initialized;

    private HeroResourceLabels() {}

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
        // Warden's blue acoustic waveform overhead mark is already sufficient; never render the 声纹 x/3 box.
        if ("sculk_echo".equals(key)) return null;
        int count = ClientStatusCounts.privateCount(entity, key);
        if (count <= 0) return null;
        var definition = ArenaCatalog.clientSnapshot().buff(key);
        int maximum = ClientStatusCounts.privateMaximum(entity, key);
        if (maximum <= 1 && !key.equals("pillager_omen")) return null;
        String name = ClientRoster.string(definition, "name", key);
        int color = parseColor(ClientRoster.string(definition, "color", "#9FDBDA"));
        double partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        return new Counter(key, name, count, maximum, color,
                Math.max(0, ClientStatusCounts.privateRemainingTicks(entity, key) - partial), ClientRoster.string(definition, "description", ""));
    }

    private static void extract(WorldExtractionContext context) {
        List<Label> labels = new ArrayList<>();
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
            for (String key : ClientStatusCounts.privateKeys(id).stream().sorted().toList()) {
                Counter value = counter(id, key);
                if (value == null || labels.size() >= MAX_LABELS) continue;
                // When Ctrl is not held, 1-stack marks (e.g. pillager_omen) rely on their overhead 3D emblem alone.
                if (!detailed && value.maximum() <= 1) continue;
                String text = detailed
                        ? (value.maximum() == 1 ? value.name() : value.name() + " " + value.count() + "/" + value.maximum())
                        : "";
                double rowStep = detailed ? .46 : .22;
                Vec3 position = entity.getPosition(partial).add(0, entity.getBbHeight() + .82 + row++ * rowStep, 0);
                labels.add(new Label(position, new Quaternionf(context.camera().rotation()),
                        detailed ? Component.literal(text).getVisualOrderText() : FormattedCharSequence.EMPTY,
                        detailed ? client.font.width(text) : 0, value.count(), value.maximum(), value.color(), detailed));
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
            poses.translate(0, .38f, 0);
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

    static void hover(GuiGraphics graphics, Minecraft client) {
        if (!CombatPanels.cursorAvailable() || CombatPanels.pointerOverPanel()) return;
        int x = (int)(client.mouseHandler.xpos() * graphics.guiWidth() / Math.max(1.0, client.getWindow().getScreenWidth()));
        int y = (int)(client.mouseHandler.ypos() * graphics.guiHeight() / Math.max(1.0, client.getWindow().getScreenHeight()));
        if (HeroResourceBars.hudContains(x, y) || StatusStrip.hudContains(x, y)) return;
        var target = MobaCamera.cursorTarget();
        if (!target.valid() || target.entity() <= 0 || client.level == null) return;
        var raw = client.level.getEntity(target.entity());
        if (!(raw instanceof LivingEntity entity) || !eligible(client, entity)) return;
        List<Component> lines = new ArrayList<>();
        for (String key : ClientStatusCounts.privateKeys(entity.getId()).stream().sorted().toList()) {
            Counter counter = counter(entity.getId(), key);
            if (counter == null) continue;
            lines.add(SkeletonGuide.text(counter.maximum() == 1 ? counter.name()
                    : counter.name() + " " + counter.count() + "/" + counter.maximum(), counter.color()));
            lines.add(SkeletonGuide.colored(counter.maximum() == 1 ? "本人施加的标记。"
                    : "本人施加 " + counter.count() + " 层；其他施加者的层数不计入此标记。", 0xb3c7c3));
            if (!counter.description().isEmpty()) lines.add(SkeletonGuide.colored(counter.description(), 0xe6e5d9));
            lines.add(SkeletonGuide.colored("本人标记最晚到期剩余 " + SkeletonGuide.value(EngineClock.ticksToSeconds(counter.remaining(), client.level)) + " 秒", 0xb3c7c3));
        }
        if (lines.isEmpty()) return;
        var tooltip = HeroResourceBars.components(lines, client.font, graphics.guiWidth());
        graphics.nextStratum();
        graphics.renderTooltip(client.font, tooltip, x, y, DefaultTooltipPositioner.INSTANCE, null);
    }

    private static int parseColor(String value) {
        try { return 0xff000000 | Integer.parseUnsignedInt(value.replace("#", ""), 16) & 0xffffff; }
        catch (NumberFormatException ignored) { return 0xff81c9ac; }
    }
}
