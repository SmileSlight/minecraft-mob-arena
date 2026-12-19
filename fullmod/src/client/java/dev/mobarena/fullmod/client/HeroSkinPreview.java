package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.client.rig.BoneTransform;
import dev.mobarena.fullmod.client.rig.LayeredAnimator;
import dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig;
import dev.mobarena.fullmod.client.rig.RecallPose;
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
    private static final LinkedHashMap<Integer, Figure> REMOTE = new LinkedHashMap<>(12, .75F, true);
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
        REMOTE.clear();
        UNAVAILABLE.clear();
        REMOTE_UNAVAILABLE.clear();
    }

    /** Remote actors get isolated rigs. Never add avatars to ClientLevel or update live bone sockets. */
    public static boolean submitDistant(WorldRenderContext context, int id, String hero, String skin, float yaw,
                                        double ageMs, float stride, float speed) {
        if (hero.isEmpty() || REMOTE_UNAVAILABLE.contains(hero) || RigSkeleton.archetypeFor(hero) == null
                || !HumanoidCostumes.has(hero)) return false;
        Figure figure = REMOTE.get(id);
        try {
            if (figure == null || !hero.equals(figure.hero)) {
                figure = new Figure(hero, false);
                REMOTE.put(id, figure);
                if (REMOTE.size() > 10) REMOTE.remove(REMOTE.keySet().iterator().next());
            }
            figure.pose(ageMs, stride, speed, RecallVisuals.progress(id));
        } catch (RuntimeException badModel) {
            REMOTE.remove(id);
            REMOTE_UNAVAILABLE.add(hero);
            LoggerFactory.getLogger("MobArena/Match").warn("Falling back to a roster marker for {}", hero, badModel);
            return false;
        }
        var stack = context.matrices();
        stack.pushPose();
        stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180 - yaw));
        float scale = figure.monster ? 1 : 15F / 16;
        stack.scale(-scale, -scale, scale);
        stack.translate(0, -1.501, 0);
        for (Part part : figure.parts) {
            var material = HeroSkins.material(part.mount ? figure.mount : hero, skin);
            stack.pushPose();
            part.transform(stack);
            var type = part.translucent ? RenderTypes.entityTranslucent(material.base(), false)
                    : RenderTypes.entityCutoutNoCull(material.base(), false);
            context.commandQueue().submitModelPart(part.root, stack, type, 0xf000f0, OverlayTexture.NO_OVERLAY, null);
            if (material.glow() != null) {
                var glow = RenderTypes.entityTranslucentEmissive(material.glow(), false);
                context.commandQueue().submitModelPart(part.root, stack, glow, 0xf000f0, OverlayTexture.NO_OVERLAY,
                        null, HeroSkins.glowTint(skin, id), null);
            }
            stack.popPose();
        }
        stack.popPose();
        return true;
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
            var base = HeroSkins.material(hero, skin);
            var mount = figure.mount == null ? null : HeroSkins.material(figure.mount, skin);
            float scale = .88F * Math.min(width / figure.extent.width(), height / figure.extent.height());
            gui.guiRenderState.submitPicturesInPictureState(new State(x, y, x + width, y + height,
                    scale, pose, clip, bounds, figure, base, mount, HeroSkins.glowTint(skin, -1), "legend".equals(skin)));
            return true;
        } catch (RuntimeException badModel) {
            UNAVAILABLE.add(hero);
            LoggerFactory.getLogger("MobArena/SkinPreview").warn("Using portrait for {}", hero, badModel);
            return false;
        }
    }

    private record State(int x0, int y0, int x1, int y1, float scale, Matrix3x2f pose,
                         ScreenRectangle scissorArea, ScreenRectangle bounds, Figure figure,
                         HeroSkins.Material base, HeroSkins.Material mount, int glowTint, boolean legendary)
            implements PictureInPictureRenderState {}

    private record Part(ModelPart root, Function<String, ModelPart> lookup, boolean mount,
                        boolean translucent, float scale, float lift) {
        void transform(PoseStack stack) {
            stack.translate(0, 1.5F - lift, 0);
            stack.scale(scale, scale, scale);
            stack.translate(0, -1.5F, 0);
        }
    }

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

    private static final class Figure {
        final String hero, mount;
        final boolean monster;
        final List<Part> parts = new ArrayList<>();
        final LayeredAnimator animator;
        final Extent extent = new Extent();
        final Quaternionf view;
        final long started = System.nanoTime();

        Figure(String hero) {
            this(hero, true);
        }

        Figure(String hero, boolean measure) {
            this.hero = hero;
            monster = HumanoidCostumes.monster(hero);
            mount = switch (hero) {
                case "skeleton_horse_rider" -> "skeleton_horse_mount";
                case "spider_jockey" -> "spider_mount";
                default -> null;
            };
            animator = new LayeredAnimator(RigSkeleton.archetypeFor(hero));
            animator.setHero(hero);
            if (mount != null) animator.setSaddleMotion(BoneTransform.IDENTITY);
            view = new Quaternionf().rotationX(monster || mount != null ? .31F : .10F)
                    .rotateY(monster || mount != null ? -.66F : -.39F);
            if (mount != null) bake(mount, true, hero.equals("skeleton_horse_rider") ? 1.26F : 1, 0);
            bake(hero, false, MultiJointHumanoidRig.costumeScale(hero), MultiJointHumanoidRig.costumeLift(hero));
            if (!measure) return;
            // Measure actual posed vertices once, including tapered meshes, rider and mount.
            // Holding these bounds fixed avoids rescaling the card on every wing beat or breath.
            PoseStack frame = new PoseStack();
            frame.mulPose(view);
            int samples = animator.archetype() == RigSkeleton.Archetype.WINGED ? 3 : 1;
            for (int i = 0; i < samples; i++) {
                pose(i * 340.0);
                for (Part part : parts) {
                    frame.pushPose();
                    part.transform(frame);
                    part.root.getExtentsForGui(frame, extent::include);
                    frame.popPose();
                }
            }
            if (!(extent.width() > .01F && extent.height() > .01F)
                    || !Float.isFinite(extent.width() + extent.height())) {
                throw new IllegalStateException("Invalid costume bounds");
            }
        }

        void bake(String style, boolean mounted, float scale, float lift) {
            for (var pass : HumanoidCostumes.renderPasses(style)) {
                ModelPart root = HumanoidCostumes.bake(style, pass.id());
                parts.add(new Part(root, root.createPartLookup(), mounted, pass.translucent(), scale, lift));
            }
        }

        void pose(double ageMs) {
            pose(ageMs, 0, 0, -1);
        }

        void pose(double ageMs, float stride, float speed, float recall) {
            var idle = RecallPose.layer(animator.evaluate(ageMs, new LayeredAnimator.LocomotionInput(
                    ageMs, stride, speed, 0, .09F, false, false, false)), hero, mount != null, recall);
            for (Part part : parts) {
                part.root.getAllParts().forEach(ModelPart::resetPose);
                if (part.mount) {
                    for (var track : idle.entrySet()) {
                        if (track.getKey().startsWith("mount_")) {
                            track.getValue().applyTo(part.lookup.apply(track.getKey().substring(6)));
                        }
                    }
                } else {
                    if (monster && !"spider".equals(hero)) {
                        MonsterCostumePose.animate(part.lookup, hero, -1, (float) (ageMs / 50.0),
                                stride, speed, 0, 0, BonePose.REST);
                    }
                    RigSkeleton.applyPose(part.lookup, idle);
                }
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
            figure.pose((System.nanoTime() - figure.started) * .000001);
            Extent extent = figure.extent;
            stack.translate(-.5F * (extent.minX + extent.maxX), -.5F * (extent.minY + extent.maxY), 0);
            stack.mulPose(figure.view);
            for (Part part : figure.parts) {
                var material = part.mount ? state.mount : state.base;
                stack.pushPose();
                part.transform(stack);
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
                stack.popPose();
            }
        }
    }
}
