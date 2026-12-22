package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mobarena.fullmod.MinionBountyPacket;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;

/** Private world-space receipts survive the immediate removal of the slain minion. */
final class MinionBountyFeedback {
    private static final long DURATION = 1_050_000_000L;
    private record Receipt(MinionBountyPacket award, long start, int lane, FormattedCharSequence text, int width) {}
    private record Draw(Receipt receipt, float progress, float scale) {}
    private static final List<Receipt> active = new ArrayList<>();
    private static final RenderStateDataKey<List<Draw>> FRAME = RenderStateDataKey.create();
    private static long lastChime;

    private MinionBountyFeedback() {}

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(MinionBountyPacket.TYPE,
                (award, context) -> receive(context.client(), award));
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, level) -> clear());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> clear());
        WorldRenderEvents.END_EXTRACTION.register(MinionBountyFeedback::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(MinionBountyFeedback::render);
    }

    private static void clear() {
        active.clear();
        lastChime = 0;
    }

    private static boolean visible(Minecraft mc, MinionBountyPacket award) {
        var state = MatchClient.state();
        return mc.player != null && mc.level != null && MatchClient.playing() && MatchFog.active()
                && ClientRoster.number(state, "room", -1) == award.room()
                && ClientRoster.number(state, "round", -1) == award.round()
                && CombatVisibility.overviewVisible(mc, award.head());
    }

    private static void receive(Minecraft mc, MinionBountyPacket award) {
        Vec3 head = award.head();
        if (award.amount() <= 0 || !Double.isFinite(head.x) || !Double.isFinite(head.y)
                || !Double.isFinite(head.z) || !visible(mc, award)) return;
        long now = MatchClient.visualNanos(System.nanoTime());
        int occupied = 0;
        for (var prior : active) {
            if (prior.award.entity() == award.entity()) return;
            if (head.distanceToSqr(prior.award.head()) < 1.6 * 1.6) occupied |= 1 << prior.lane;
        }
        var text = Component.literal((award.entity() < 0 ? "塔皮 +" : award.assist() ? "助攻 +" : "+") + award.amount())
                .withStyle(ChatFormatting.BOLD);
        if (active.size() >= 32) active.removeFirst();
        int lane = Math.min(4, Integer.numberOfTrailingZeros(~occupied));
        active.add(new Receipt(award, now, lane, text.getVisualOrderText(), mc.font.width(text)));

        // Multiple minions can die in one cast. Play the chime once for the burst, at the listener.
        if ((lastChime == 0 || now - lastChime >= 60_000_000L)
                && mc.options.getSoundSourceVolume(SoundSource.MASTER) > 0) {
            var listener = mc.getSoundManager().getListenerTransform().position();
            float pitch = award.assist() ? 1.05f : award.amount() >= 60 ? 1.55f : 1.3f;
            mc.level.playLocalSound(listener.x, listener.y, listener.z, SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.PLAYERS, .32f, pitch, false);
            lastChime = now;
        }
    }

    private static void extract(WorldExtractionContext context) {
        context.worldState().setData(FRAME, List.of());
        if (active.isEmpty()) return;
        var mc = Minecraft.getInstance();
        long now = MatchClient.visualNanos(System.nanoTime());
        active.removeIf(entry -> now - entry.start >= DURATION || !visible(mc, entry.award));
        if (mc.options.hideGui || active.isEmpty()) return;
        var frame = new ArrayList<Draw>();
        for (var entry : active) {
            double distance = entry.award.head().distanceTo(context.camera().position());
            if (distance > 80) continue;
            float progress = (float)(now - entry.start) / DURATION;
            float pop = 1 + .14f * (float)Math.sin(Math.PI * Math.min(1, progress * 5));
            frame.add(new Draw(entry, progress, Math.clamp((float)distance * .0018f, .023f, .052f) * pop));
        }
        context.worldState().setData(FRAME, List.copyOf(frame));
    }

    private static void render(WorldRenderContext context) {
        var frame = context.worldState().getData(FRAME);
        if (frame == null) return;
        var camera = context.worldState().cameraRenderState;
        var poses = context.matrices();
        for (var draw : frame) {
            var receipt = draw.receipt;
            var delta = receipt.award.head().subtract(camera.pos);
            float t = draw.progress;
            int opacity = (int)(255 * Math.min(1, (1 - t) * 4)) << 24;
            int textColor = receipt.award.assist() ? 0xffd77c : 0xffec82;
            poses.pushPose();
            poses.translate(delta.x, delta.y, delta.z);
            poses.mulPose(camera.orientation);
            poses.scale(draw.scale, -draw.scale, draw.scale);
            poses.translate(-(receipt.width + 12) * .5f, -10 - receipt.lane * 12 - 21 * t * (2 - t), 0);
            context.commandQueue().submitText(poses, 12, 0, receipt.text, true,
                    Font.DisplayMode.NORMAL, LightTexture.FULL_BRIGHT, opacity | textColor, 0, 0);
            poses.translate(5, 4, 0);
            float spin = (float)Math.abs(Math.cos(Math.PI * 2 * Math.min(1, t * 2.5f)));
            poses.scale(.24f + .76f * spin, 1, 1);
            context.commandQueue().submitCustomGeometry(poses, RenderTypes.debugQuads(),
                    (pose, out) -> coin(pose, out, opacity));
            poses.popPose();
        }
    }

    // Disjoint strips give the rotating coin a bright bevel and embossed face even at small sizes.
    private static void coin(PoseStack.Pose pose, VertexConsumer out, int alpha) {
        strip(pose, out, -3, 3, -5, -4, alpha | 0xfff9b8);
        strip(pose, out, -4, 4, -4, -3, alpha | 0xffdb50);
        strip(pose, out, -5, -4, -3, 3, alpha | 0xffed91);
        strip(pose, out, -4, -2, -3, 3, alpha | 0xffc833);
        strip(pose, out, -2, 2, -3, 3, alpha | 0xf69614);
        strip(pose, out, 2, 4, -3, 3, alpha | 0xffce33);
        strip(pose, out, 4, 5, -3, 3, alpha | 0xb7620e);
        strip(pose, out, -4, 4, 3, 4, alpha | 0xe59312);
        strip(pose, out, -3, 3, 4, 5, alpha | 0x884105);
    }

    private static void strip(PoseStack.Pose pose, VertexConsumer out, float left, float right,
                              float top, float bottom, int color) {
        out.addVertex(pose, left, bottom, 0).setColor(color);
        out.addVertex(pose, right, bottom, 0).setColor(color);
        out.addVertex(pose, right, top, 0).setColor(color);
        out.addVertex(pose, left, top, 0).setColor(color);
    }
}
