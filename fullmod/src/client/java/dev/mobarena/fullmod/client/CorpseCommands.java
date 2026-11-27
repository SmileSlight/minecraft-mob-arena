package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Frozen body/equipment submissions. No live entity, model, animation state or collision is retained. */
final class CorpseCommands implements SubmitNodeCollector {
    private static final int MAX_COMMANDS = 128;
    private static final int MAX_PARTS = 8192;
    private static final int MAX_CUBES = 16384;
    private static final Object STATIC_STATE = new Object();
    private interface Draw { void submit(OrderedSubmitNodeCollector queue, PoseStack pose); }
    private record Piece(int order, PoseStack.Pose pose, Draw draw) {}
    private final List<Piece> pieces = new ArrayList<>();
    private final Map<Integer, OrderedSubmitNodeCollector> orders = new HashMap<>();
    private int parts, cubes;

    private void add(int order, PoseStack pose, Draw draw) {
        if (pieces.size() >= MAX_COMMANDS) throw new IllegalArgumentException("Corpse body submission budget exceeded");
        pieces.add(new Piece(order, pose.last().copy(), draw));
    }

    private void account(FrozenCorpseVisual.FrozenModel model) {
        parts += model.partCount(); cubes += model.cubeCount();
        if (parts > MAX_PARTS || cubes > MAX_CUBES) throw new IllegalArgumentException("Corpse body geometry budget exceeded");
    }

    boolean empty() { return pieces.isEmpty(); }
    int cubeCount() { return cubes; }

    void submit(SubmitNodeCollector queue, PoseStack pose, double x, double y, double z) {
        for (var piece : pieces) {
            pose.pushPose();
            try {
                pose.translate(x, y, z);
                pose.mulPose(piece.pose.pose());
                piece.draw.submit(queue.order(piece.order), pose);
            } finally { pose.popPose(); }
        }
    }

    @Override public OrderedSubmitNodeCollector order(int order) { return orders.computeIfAbsent(order, Capture::new); }
    private final class Capture implements OrderedSubmitNodeCollector {
        private final int order;
        private Capture(int order) { this.order = order; }

        @Override public <S> void submitModel(Model<? super S> model, S state, PoseStack pose, RenderType type,
                int light, int overlay, int color, TextureAtlasSprite sprite, int outline,
                ModelFeatureRenderer.CrumblingOverlay breaking) {
            var frozen = FrozenCorpseVisual.capture(model, state,
                    Math.min(FrozenCorpseVisual.MAX_PARTS, MAX_PARTS - parts),
                    Math.min(FrozenCorpseVisual.MAX_CUBES, MAX_CUBES - cubes));
            account(frozen);
            add(order, pose, (queue, at) -> queue.submitModel(frozen, STATIC_STATE, at, type, light, overlay, color, sprite, 0, null));
        }
        @Override public void submitModelPart(ModelPart part, PoseStack pose, RenderType type, int light, int overlay,
                TextureAtlasSprite sprite, boolean sheeted, boolean glint, int color,
                ModelFeatureRenderer.CrumblingOverlay breaking, int outline) {
            var frozen = FrozenCorpseVisual.capturePart(part,
                    Math.min(FrozenCorpseVisual.MAX_PARTS, MAX_PARTS - parts),
                    Math.min(FrozenCorpseVisual.MAX_CUBES, MAX_CUBES - cubes));
            account(frozen);
            add(order, pose, (queue, at) -> queue.submitModelPart(frozen.root(), at, type, light, overlay, sprite,
                    sheeted, glint, color, null, 0));
        }
        @Override public void submitItem(PoseStack pose, ItemDisplayContext display, int light, int overlay, int outline,
                int[] tints, List<BakedQuad> quads, RenderType type, ItemStackRenderState.FoilType foil) {
            int[] colors = tints == null ? null : tints.clone();
            var geometry = List.copyOf(quads);
            add(order, pose, (queue, at) -> queue.submitItem(at, display, light, overlay, 0, colors, geometry, type, foil));
        }
        @Override public void submitBlock(PoseStack pose, BlockState block, int light, int overlay, int outline) {
            add(order, pose, (queue, at) -> queue.submitBlock(at, block, light, overlay, 0));
        }
        @Override public void submitBlockModel(PoseStack pose, RenderType type, BlockStateModel model,
                float red, float green, float blue, int light, int overlay, int outline) {
            add(order, pose, (queue, at) -> queue.submitBlockModel(at, type, model, red, green, blue, light, overlay, 0));
        }
        // A corpse keeps its body and equipment, not names, leads, hit outlines, fire or attack particles.
        @Override public void submitShadow(PoseStack p, float radius, List<EntityRenderState.ShadowPiece> pieces) {}
        @Override public void submitNameTag(PoseStack p, Vec3 at, int offset, Component name, boolean discrete, int light, double distance, CameraRenderState camera) {}
        @Override public void submitText(PoseStack p, float x, float y, FormattedCharSequence text, boolean shadow, Font.DisplayMode mode, int light, int color, int background, int outline) {}
        @Override public void submitFlame(PoseStack p, EntityRenderState state, Quaternionf rotation) {}
        @Override public void submitLeash(PoseStack p, EntityRenderState.LeashState leash) {}
        @Override public void submitMovingBlock(PoseStack p, MovingBlockRenderState state) {}
        @Override public void submitCustomGeometry(PoseStack p, RenderType type, CustomGeometryRenderer renderer) {}
        @Override public void submitParticleGroup(ParticleGroupRenderer renderer) {}
    }

    @Override public <S> void submitModel(Model<? super S> m, S s, PoseStack p, RenderType t, int l, int o, int c, TextureAtlasSprite a, int outline, ModelFeatureRenderer.CrumblingOverlay b) { order(0).submitModel(m,s,p,t,l,o,c,a,outline,b); }
    @Override public void submitModelPart(ModelPart m, PoseStack p, RenderType t, int l, int o, TextureAtlasSprite a, boolean s, boolean g, int c, ModelFeatureRenderer.CrumblingOverlay b, int outline) { order(0).submitModelPart(m,p,t,l,o,a,s,g,c,b,outline); }
    @Override public void submitItem(PoseStack p, ItemDisplayContext d, int l, int o, int outline, int[] t, List<BakedQuad> q, RenderType r, ItemStackRenderState.FoilType f) { order(0).submitItem(p,d,l,o,outline,t,q,r,f); }
    @Override public void submitBlock(PoseStack p, BlockState b, int l, int o, int outline) { order(0).submitBlock(p,b,l,o,outline); }
    @Override public void submitBlockModel(PoseStack p, RenderType r, BlockStateModel b, float red, float green, float blue, int l, int o, int outline) { order(0).submitBlockModel(p,r,b,red,green,blue,l,o,outline); }
    @Override public void submitShadow(PoseStack p, float r, List<EntityRenderState.ShadowPiece> s) {}
    @Override public void submitNameTag(PoseStack p, Vec3 v, int i, Component n, boolean d, int l, double distance, CameraRenderState c) {}
    @Override public void submitText(PoseStack p, float x, float y, FormattedCharSequence t, boolean s, Font.DisplayMode d, int l, int c, int b, int o) {}
    @Override public void submitFlame(PoseStack p, EntityRenderState s, Quaternionf q) {}
    @Override public void submitLeash(PoseStack p, EntityRenderState.LeashState l) {}
    @Override public void submitMovingBlock(PoseStack p, MovingBlockRenderState s) {}
    @Override public void submitCustomGeometry(PoseStack p, RenderType t, CustomGeometryRenderer r) {}
    @Override public void submitParticleGroup(ParticleGroupRenderer r) {}
}
