package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.client.rig.RigSkeleton;
import net.fabricmc.fabric.api.client.rendering.v1.SpecialGuiElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.gui.render.state.pip.PictureInPictureRenderState;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix3x2f;
import org.joml.Quaternionf;
import org.joml.Vector3fc;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Isolated costume previews. No live entity, equipment, actor sockets or server state are changed. */
public final class HeroSkinPreview {
    private static final LinkedHashMap<String, Figure> FIGURES = new LinkedHashMap<>(8, .75F, true);
    private static final Set<String> UNAVAILABLE = new HashSet<>();
    private static final Set<String> REMOTE_UNAVAILABLE = new HashSet<>();
    private static boolean registered;

    private HeroSkinPreview() {}

    static void init() {
        if (registered) return;
        SpecialGuiElementRegistry.register(context -> new Renderer(context.vertexConsumers()));
        registered = true;
    }

    static void invalidate() {
        FIGURES.clear();
        UNAVAILABLE.clear();
        REMOTE_UNAVAILABLE.clear();
    }

    /** A remote snapshot reuses the live geometry, with an isolated pose and no bone socket updates. */
    public static boolean submitDistant(WorldRenderContext context, int id, String hero, String skin, float yaw,
                                        double ageMs, float stride, float speed) {
        if (hero.isEmpty() || REMOTE_UNAVAILABLE.contains(hero) || RigSkeleton.archetypeFor(hero) == null
                || !HumanoidCostumes.has(hero)) return false;
        var stack = context.matrices();
        stack.pushPose();
        try {
            var pose = MotionPose.samplePreview(hero, ageMs, stride, speed, RecallVisuals.progress(id));
            stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180 - yaw));
            float scale = MotionRenderer.worldScale(hero);
            stack.scale(-scale, -scale, scale);
            stack.translate(0, -1.501, 0);
            return MotionRenderer.submit(context.commandQueue(), stack, pose, skin, 0xf000f0,
                    OverlayTexture.NO_OVERLAY, -1, 0, 0, false);
        } catch (RuntimeException badModel) {
            REMOTE_UNAVAILABLE.add(hero);
            LoggerFactory.getLogger("MobArena/Match").warn("Falling back to a roster marker for {}", hero, badModel);
            return false;
        } finally {
            stack.popPose();
        }
    }

    public static double height(String hero) {
        var box = HumanoidCostumes.visualBounds(hero);
        if (box != null) return Math.clamp(box.maxY, .8, 4);
        return switch (hero) {
            case "skeleton_horse_rider" -> 2.7;
            case "spider_jockey", "enderman" -> 2.4;
            default -> 2.05;
        };
    }

    static boolean draw(GuiGraphics gui, String hero, String skin, int x, int y, int width, int height) {
        if (!registered || width < 44 || height < 44 || hero == null || UNAVAILABLE.contains(hero)
                || RigSkeleton.archetypeFor(hero) == null || !HumanoidCostumes.has(hero)) return false;
        Matrix3x2f pose = new Matrix3x2f(gui.pose());
        ScreenRectangle clip = gui.scissorStack.peek();
        ScreenRectangle bounds = new ScreenRectangle(x, y, width, height).transformMaxBounds(pose);
        if (clip != null) bounds = bounds.intersection(clip);
        if (bounds == null) return true;
        try {
            Figure figure = FIGURES.computeIfAbsent(hero, Figure::new);
            // One rig is shared across colorways, and browsing the shop never retains the entire cast.
            if (FIGURES.size() > 6) FIGURES.remove(FIGURES.keySet().iterator().next());
            HeroSkins.Material[] materials = new HeroSkins.Material[figure.parts.size()];
            for (int i = 0; i < materials.length; i++) materials[i] = HeroSkins.material(figure.parts.get(i).style, skin);
            float scale = .88F * Math.min(width / figure.extent.width(), height / figure.extent.height());
            gui.guiRenderState.submitPicturesInPictureState(new State(x, y, x + width, y + height,
                    scale, pose, clip, bounds, figure, materials, HeroSkins.glowTint(skin, -1), "legend".equals(skin)));
            return true;
        } catch (RuntimeException badModel) {
            UNAVAILABLE.add(hero);
            LoggerFactory.getLogger("MobArena/SkinPreview").warn("Using portrait for {}", hero, badModel);
            return false;
        }
    }

    private record State(int x0, int y0, int x1, int y1, float scale, Matrix3x2f pose,
                         ScreenRectangle scissorArea, ScreenRectangle bounds, Figure figure,
                         HeroSkins.Material[] materials, int glowTint, boolean legendary)
            implements PictureInPictureRenderState {}

    record Part(ModelPart root, Function<String, ModelPart> lookup, String style, boolean translucent) {}

    private static final class Extent {
        float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;

        void include(Vector3fc vertex) {
            minX = Math.min(minX, vertex.x());
            maxX = Math.max(maxX, vertex.x());
            minY = Math.min(minY, vertex.y());
            maxY = Math.max(maxY, vertex.y());
        }

        float width() { return maxX - minX; }
        float height() { return maxY - minY; }
    }

    static final class Figure {
        final String hero;
        private final boolean dragon;
        final List<Part> parts;
        private final Extent extent = new Extent();
        private final Quaternionf view;
        private final long started = System.nanoTime();

        Figure(String hero) {
            this.hero = hero;
            dragon = ShyvanaDragonMesh.handles(hero);
            boolean wide = HumanoidCostumes.monster(hero) || hero.equals("skeleton_horse_rider") || hero.equals("spider_jockey");
            view = new Quaternionf().rotationX(wide ? .31F : .10F).rotateY(wide ? -.66F : -.39F);
            var layers = new ArrayList<Part>();
            if (dragon) {
                for (var pass : HumanoidCostumes.renderPasses(hero)) {
                    ModelPart root = HumanoidCostumes.bake(hero, pass.id());
                    layers.add(new Part(root, root.createPartLookup(), hero, pass.translucent()));
                }
            } else {
                // Each actor owns its mutable rig. The saddle, rider and articulated
                // weapon are already in the same local space as the body.
                for (var pass : MotionGeometry.bake(hero)) {
                    layers.add(new Part(pass.root(), pass.parts()::get, pass.style(), pass.translucent()));
                }
            }
            parts = List.copyOf(layers);
            if (parts.isEmpty()) throw new IllegalStateException("Missing model for " + hero);
            // One fit across the entire idle cycle avoids clipping a wing or rescaling the card each beat.
            PoseStack frame = new PoseStack();
            frame.mulPose(view);
            var rig = MotionLibrary.get(hero);
            var idle = rig == null ? null : rig.clips().get("idle");
            if (idle == null) throw new IllegalStateException("Missing idle clip for " + hero);
            double durationMs = 1000.0 * (idle.frames() - 1) / idle.fps();
            int samples = RigSkeleton.archetypeFor(hero) == RigSkeleton.Archetype.WINGED ? 8 : 3;
            for (int i = 0; i < samples; i++) {
                pose(i * durationMs / samples, 0, 0, -1);
                for (Part part : parts) part.root.getExtentsForGui(frame, extent::include);
            }
            if (!(extent.width() > .01F && extent.height() > .01F)
                    || !Float.isFinite(extent.width() + extent.height())) {
                throw new IllegalStateException("Invalid costume bounds for " + hero);
            }
        }

        void pose(double ageMs, float stride, float speed, float recall) {
            var sample = MotionPose.samplePreview(hero, ageMs, stride, speed, recall);
            if (sample == null) throw new IllegalStateException("Missing preview pose for " + hero);
            for (Part part : parts) {
                sample.apply(part.lookup);
                if (dragon) ShyvanaDragonMesh.weld(part.root);
            }
        }
    }

    private static final class Renderer extends PictureInPictureRenderer<State> {
        Renderer(MultiBufferSource.BufferSource buffers) { super(buffers); }
        @Override public Class<State> getRenderStateClass() { return State.class; }
        @Override protected String getTextureLabel() { return "MobArena costume"; }
        @Override protected float getTranslateY(int height, int guiScale) { return height * .5F; }

        @Override protected void renderToTexture(State state, PoseStack stack) {
            Minecraft.getInstance().gameRenderer.getLighting().setupFor(Lighting.Entry.PLAYER_SKIN);
            Figure figure = state.figure;
            figure.pose((System.nanoTime() - figure.started) * .000001, 0, 0, -1);
            Extent extent = figure.extent;
            stack.translate(-.5F * (extent.minX + extent.maxX), -.5F * (extent.minY + extent.maxY), 0);
            stack.mulPose(figure.view);
            for (int i = 0; i < figure.parts.size(); i++) {
                Part part = figure.parts.get(i);
                var material = state.materials[i];
                var type = part.translucent ? RenderTypes.entityTranslucent(material.base(), false)
                        : RenderTypes.entityCutoutNoCull(material.base(), false);
                part.root.render(stack, bufferSource.getBuffer(type), 0xf000f0, OverlayTexture.NO_OVERLAY);
                if (material.glow() != null) {
                    var emission = RenderTypes.entityTranslucentEmissive(material.glow(), false);
                    part.root.render(stack, bufferSource.getBuffer(emission), 0xf000f0,
                            OverlayTexture.NO_OVERLAY, state.glowTint);
                    if (state.legendary && !part.translucent) {
                        var sheen = HeroSkins.sheen(-1);
                        if (sheen != null) part.root.render(stack, bufferSource.getBuffer(sheen),
                                0xf000f0, OverlayTexture.NO_OVERLAY);
                    }
                }
            }
        }
    }
}
