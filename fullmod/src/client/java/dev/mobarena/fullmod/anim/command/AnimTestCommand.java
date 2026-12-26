package dev.mobarena.fullmod.anim.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.anim.presets.PilotChampionAssets;
import dev.mobarena.fullmod.anim.render.SkeletalEntityRenderer;
import dev.mobarena.fullmod.anim.state.AnimController;
import dev.mobarena.fullmod.anim.state.SkeletonPose;
import dev.mobarena.fullmod.vfx.core.VfxInstance;
import dev.mobarena.fullmod.vfx.presets.HeroVfxBridge;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.InvalidateRenderStateCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.List;

/**
 * Client command {@code /animtest <idle|run|cast_beam|run_cast|clear>} that spawns a live
 * client-side skeletal dummy champion rendered via {@link SkeletalEntityRenderer} (strict MC 1.21.11
 * {@code END_EXTRACTION -> BEFORE_ENTITIES} snapshot separation), verifying cross-fading,
 * upper/lower body masking ({@code run_cast}), and bone-locator VFX events ({@code vfx:cyan_beam}).
 */
public final class AnimTestCommand {
    private static final List<String> MODES = List.of("idle", "run", "cast_beam", "run_cast", "clear");
    private static final RenderStateDataKey<DummySnapshot> SNAPSHOT_KEY = RenderStateDataKey.create();

    private record DummySnapshot(Vec3 position, float yawRad, SkeletonPose pose) {}

    private static final class DummyActor {
        final AnimController controller = new AnimController();
        Vec3 position;
        float yawRad;
        long lastTickNanos = System.nanoTime();

        DummyActor(Vec3 position, float yawRad) {
            this.position = position;
            this.yawRad = yawRad;
            this.controller.addRichEventListener((event, ctrl) -> {
                SkeletalEntityRenderer.updateWorldLocators(
                        PilotChampionAssets.MODEL, ctrl.currentPose(), this.position, this.yawRad, 1.0F, ctrl);
                String bone = (event.payload() == null || event.payload().isEmpty()) ? "weapon_tip" : event.payload();
                Vec3 bonePos = ctrl.getBoneWorldPosition(bone);
                if (bonePos == null) bonePos = this.position.add(0.0, 1.35, 0.0);
                Vec3 fwd = new Vec3(Math.sin(this.yawRad), 0.0, Math.cos(this.yawRad));
                HeroVfxBridge.onAnimEvent(-999, "guardian", event.eventId(), bonePos, fwd, this.position);
            });
            this.controller.playBase(PilotChampionAssets.IDLE, 0.0F, false);
        }
    }

    private static DummyActor dummy;
    private static boolean registered;

    private AnimTestCommand() {}

    public static void init() {
        if (registered) return;
        registered = true;
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
                dispatcher.register(ClientCommandManager.literal("animtest")
                        .executes(ctx -> execute(ctx.getSource(), "run_cast"))
                        .then(ClientCommandManager.argument("mode", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(MODES, builder))
                                .executes(ctx -> execute(ctx.getSource(), StringArgumentType.getString(ctx, "mode"))))));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level == null) { dummy = null; return; }
            DummyActor d = dummy;
            if (d == null) return;
            long now = System.nanoTime();
            float dt = (float) Math.clamp((now - d.lastTickNanos) * 1.0e-9, 0.0, 0.10);
            d.lastTickNanos = now;
            d.controller.tick(dt);
            SkeletalEntityRenderer.updateWorldLocators(
                    PilotChampionAssets.MODEL, d.controller.currentPose(), d.position, d.yawRad, 1.0F, d.controller);
        });
        WorldRenderEvents.END_EXTRACTION.register(AnimTestCommand::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(AnimTestCommand::render);
        InvalidateRenderStateCallback.EVENT.register(PilotChampionAssets::invalidateTexture);
    }

    public static void clear() {
        dummy = null;
    }

    private static int execute(FabricClientCommandSource source, String mode) {
        var player = source.getPlayer();
        if (player == null) return 0;
        if ("clear".equalsIgnoreCase(mode)) {
            dummy = null;
            source.sendFeedback(Component.literal("[Anim] 已移除骨骼测试木桩英雄。").withColor(0x88E0ED));
            return 1;
        }
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() < 1.0e-5) flat = new Vec3(0.0, 0.0, 1.0);
        else flat = flat.normalize();
        Vec3 spawnPos = player.position().add(flat.scale(3.0));
        float yawRad = VfxInstance.yawFromDirection(flat);

        if (dummy == null || dummy.position.distanceToSqr(player.position()) > 400.0) {
            dummy = new DummyActor(spawnPos, yawRad);
        } else {
            dummy.yawRad = yawRad;
        }
        AnimController ctrl = dummy.controller;
        switch (mode.toLowerCase()) {
            case "idle" -> {
                ctrl.setLocomotionSpeed(1.0F);
                ctrl.stopUpperAction(0.15F);
                ctrl.playBase(PilotChampionAssets.IDLE, 0.15F, false);
                source.sendFeedback(Component.literal("[Anim] 过渡至 idle（平滑快照 SLERP 淡入）。").withColor(0x88E0ED));
            }
            case "run" -> {
                ctrl.setLocomotionSpeed(1.15F);
                ctrl.stopUpperAction(0.15F);
                ctrl.playBase(PilotChampionAssets.RUN, 0.15F, true);
                source.sendFeedback(Component.literal("[Anim] 过渡至 run（步态速度倍率 1.15x）。").withColor(0x88E0ED));
            }
            case "cast_beam" -> {
                ctrl.setLocomotionSpeed(1.0F);
                ctrl.playBase(PilotChampionAssets.IDLE, 0.15F, false);
                ctrl.playUpperAction(PilotChampionAssets.CAST_BEAM, PilotChampionAssets.UPPER_BODY_MASK, 1.0F);
                source.sendFeedback(Component.literal("[Anim] 播放 cast_beam（0.25s 从 weapon_tip 骨骼定位器触发 vfx:cyan_beam）。").withColor(0x38F2FF));
            }
            case "run_cast" -> {
                ctrl.setLocomotionSpeed(1.15F);
                ctrl.playBase(PilotChampionAssets.RUN, 0.15F, true);
                ctrl.playUpperAction(PilotChampionAssets.CAST_BEAM, PilotChampionAssets.UPPER_BODY_MASK, 1.0F);
                source.sendFeedback(Component.literal("[Anim] 播放 run_cast（下半身持续奔跑 + 上半身遮罩施法 + weapon_tip 触发光束）。").withColor(0x38F2FF));
            }
            default -> {
                source.sendError(Component.literal("[Anim] 未知动作: " + mode + "，可用: " + String.join(", ", MODES)));
                return 0;
            }
        }
        return 1;
    }

    private static void extract(WorldExtractionContext context) {
        DummyActor d = dummy;
        if (d == null) {
            context.worldState().setData(SNAPSHOT_KEY, null);
            return;
        }
        context.worldState().setData(SNAPSHOT_KEY, new DummySnapshot(d.position, d.yawRad, d.controller.currentPose().copy()));
    }

    private static void render(WorldRenderContext context) {
        DummySnapshot snap = context.worldState().getData(SNAPSHOT_KEY);
        if (snap == null) return;
        PilotChampionAssets.ensureTextureUploaded();
        Vec3 eye = context.worldState().cameraRenderState.pos;
        PoseStack poses = context.matrices();
        poses.pushPose();
        poses.translate(snap.position().x - eye.x, snap.position().y - eye.y, snap.position().z - eye.z);
        poses.mulPose(new Quaternionf().rotateY(snap.yawRad()));
        SkeletalEntityRenderer.submitSkeleton(
                PilotChampionAssets.MODEL, snap.pose(), PilotChampionAssets.TEXTURE, false,
                poses, context.commandQueue(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        poses.popPose();
    }
}
