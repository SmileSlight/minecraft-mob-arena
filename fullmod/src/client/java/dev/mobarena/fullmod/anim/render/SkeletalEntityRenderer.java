package dev.mobarena.fullmod.anim.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mobarena.fullmod.anim.model.GeoBone;
import dev.mobarena.fullmod.anim.model.GeoModel;
import dev.mobarena.fullmod.anim.state.AnimController;
import dev.mobarena.fullmod.anim.state.BonePose;
import dev.mobarena.fullmod.anim.state.SkeletonPose;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.function.Function;

/**
 * MC 1.21.11 {@link EntityRenderState}-compliant hierarchical skeletal renderer.
 * Separates state extraction ({@link #extractRenderState}) from geometry submission
 * ({@link #submit}), never accessing live {@link Entity} objects during render.
 * Also provides static {@link #submitSkeleton} and {@link #updateWorldLocators} helpers
 * so both custom entities and client-side preview/costume rigs share the exact same traversal.
 */
public class SkeletalEntityRenderer<T extends Entity> extends EntityRenderer<T, SkeletalEntityRenderer.SkeletalRenderState> {
    private static final float PX = 1.0F / 16.0F;
    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);

    public static final class SkeletalRenderState extends EntityRenderState {
        public GeoModel model;
        public SkeletonPose pose;
        public Identifier texture;
        public float yawRad;
        public float scale = 1.0F;
        public int tintArgb = 0xFFFFFFFF;
        public int packedOverlay = OverlayTexture.NO_OVERLAY;
        public boolean translucent = false;
    }

    private final Function<T, GeoModel> modelProvider;
    private final Function<T, Identifier> textureProvider;
    private final Function<T, AnimController> controllerProvider;

    public SkeletalEntityRenderer(EntityRendererProvider.Context context,
                                  Function<T, GeoModel> modelProvider,
                                  Function<T, Identifier> textureProvider,
                                  Function<T, AnimController> controllerProvider) {
        super(context);
        this.modelProvider = modelProvider;
        this.textureProvider = textureProvider;
        this.controllerProvider = controllerProvider;
    }

    @Override
    public SkeletalRenderState createRenderState() {
        return new SkeletalRenderState();
    }

    @Override
    public void extractRenderState(T entity, SkeletalRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.model = modelProvider.apply(entity);
        state.texture = textureProvider.apply(entity);
        state.yawRad = (float) Math.toRadians(-entity.getYRot(partialTick));
        AnimController ctrl = controllerProvider.apply(entity);
        if (ctrl != null) {
            state.pose = ctrl.currentPose().copy();
            if (state.model != null) {
                updateWorldLocators(state.model, state.pose, entity.getPosition(partialTick), state.yawRad, state.scale, ctrl);
            }
        }
    }

    @Override
    public void submit(SkeletalRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submit(state, poseStack, collector, camera);
        if (state.model == null || state.pose == null || state.texture == null) return;
        poseStack.pushPose();
        poseStack.mulPose(new Quaternionf().rotateY(state.yawRad));
        if (Math.abs(state.scale - 1.0F) > 1.0e-4F) {
            poseStack.scale(state.scale, state.scale, state.scale);
        }
        submitSkeleton(state.model, state.pose, state.texture, state.translucent,
                poseStack, collector, state.lightCoords, state.packedOverlay, state.tintArgb);
        poseStack.popPose();
    }

    /** Submits a complete hierarchical {@link GeoModel} + {@link SkeletonPose} via MC 1.21.11 {@link SubmitNodeCollector}. */
    public static void submitSkeleton(GeoModel model, SkeletonPose pose, Identifier texture, boolean translucent,
                                      PoseStack poseStack, SubmitNodeCollector collector,
                                      int packedLight, int packedOverlay, int tintArgb) {
        if (model == null || pose == null || texture == null) return;
        RenderType renderType = translucent
                ? RenderTypes.entityTranslucent(texture)
                : RenderTypes.entityCutoutNoCull(texture);
        SkeletonPose frozen = pose.copy();
        collector.submitCustomGeometry(poseStack, renderType, (rootPose, consumer) -> {
            PoseStack localStack = new PoseStack();
            localStack.last().pose().set(rootPose.pose());
            localStack.last().normal().set(rootPose.normal());
            for (GeoBone rootBone : model.roots()) {
                renderBoneRecursive(model, rootBone, frozen, localStack, consumer, packedLight, packedOverlay, tintArgb);
            }
        });
    }

    private static void renderBoneRecursive(GeoModel model, GeoBone bone, SkeletonPose pose,
                                            PoseStack poseStack, VertexConsumer consumer,
                                            int packedLight, int packedOverlay, int tintArgb) {
        poseStack.pushPose();
        applyBoneTransform(bone, pose.get(bone.name()), poseStack);
        GeoMeshBuilder.emitBoneCubes(model, bone, poseStack, consumer, packedLight, packedOverlay, tintArgb);
        for (GeoBone child : bone.children()) {
            renderBoneRecursive(model, child, pose, poseStack, consumer, packedLight, packedOverlay, tintArgb);
        }
        poseStack.popPose();
    }

    private static void applyBoneTransform(GeoBone bone, BonePose bp, PoseStack poseStack) {
        float pivX = (float) bone.pivot().x * PX;
        float pivY = (float) bone.pivot().y * PX;
        float pivZ = (float) bone.pivot().z * PX;

        poseStack.translate(pivX, pivY, pivZ);
        if (bp != null && (bp.posX != 0.0 || bp.posY != 0.0 || bp.posZ != 0.0)) {
            poseStack.translate((float) bp.posX * PX, (float) bp.posY * PX, (float) bp.posZ * PX);
        }
        float rx = (float) (bone.bindRotationDeg().x + (bp != null ? bp.rotX : 0.0)) * DEG_TO_RAD;
        float ry = (float) (bone.bindRotationDeg().y + (bp != null ? bp.rotY : 0.0)) * DEG_TO_RAD;
        float rz = (float) (bone.bindRotationDeg().z + (bp != null ? bp.rotZ : 0.0)) * DEG_TO_RAD;
        if (Math.abs(rx) > 1.0e-5F || Math.abs(ry) > 1.0e-5F || Math.abs(rz) > 1.0e-5F) {
            poseStack.mulPose(new Quaternionf().rotationZYX(rz, ry, rx));
        }
        if (bp != null && (Math.abs(bp.scaleX - 1.0) > 1.0e-4 || Math.abs(bp.scaleY - 1.0) > 1.0e-4 || Math.abs(bp.scaleZ - 1.0) > 1.0e-4)) {
            poseStack.scale((float) bp.scaleX, (float) bp.scaleY, (float) bp.scaleZ);
        }
        poseStack.translate(-pivX, -pivY, -pivZ);
    }

    /**
     * Traverses the exact same hierarchical bone matrix stack in world space to capture
     * live world-space locator matrices on {@code controller} (e.g. {@code weapon_tip}, {@code right_arm}).
     */
    public static void updateWorldLocators(GeoModel model, SkeletonPose pose, Vec3 worldOrigin,
                                           float yawRad, float scale, AnimController controller) {
        if (model == null || pose == null || controller == null || worldOrigin == null) return;
        Matrix4f rootMat = new Matrix4f()
                .translate((float) worldOrigin.x, (float) worldOrigin.y, (float) worldOrigin.z)
                .rotateY(yawRad);
        if (Math.abs(scale - 1.0F) > 1.0e-4F) {
            rootMat.scale(scale, scale, scale);
        }
        for (GeoBone root : model.roots()) {
            captureLocatorRecursive(root, pose, rootMat, controller);
        }
    }

    private static void captureLocatorRecursive(GeoBone bone, SkeletonPose pose, Matrix4f parentWorld, AnimController controller) {
        Matrix4f cur = new Matrix4f(parentWorld);
        float pivX = (float) bone.pivot().x * PX;
        float pivY = (float) bone.pivot().y * PX;
        float pivZ = (float) bone.pivot().z * PX;
        BonePose bp = pose.get(bone.name());

        cur.translate(pivX, pivY, pivZ);
        if (bp != null && (bp.posX != 0.0 || bp.posY != 0.0 || bp.posZ != 0.0)) {
            cur.translate((float) bp.posX * PX, (float) bp.posY * PX, (float) bp.posZ * PX);
        }
        float rx = (float) (bone.bindRotationDeg().x + (bp != null ? bp.rotX : 0.0)) * DEG_TO_RAD;
        float ry = (float) (bone.bindRotationDeg().y + (bp != null ? bp.rotY : 0.0)) * DEG_TO_RAD;
        float rz = (float) (bone.bindRotationDeg().z + (bp != null ? bp.rotZ : 0.0)) * DEG_TO_RAD;
        if (Math.abs(rx) > 1.0e-5F || Math.abs(ry) > 1.0e-5F || Math.abs(rz) > 1.0e-5F) {
            cur.rotateZYX(rz, ry, rx);
        }
        if (bp != null) {
            cur.scale((float) bp.scaleX, (float) bp.scaleY, (float) bp.scaleZ);
        }

        // Record the bone pivot's exact world transform (before translating back by -pivot)
        controller.recordBoneWorldMatrix(bone.name(), new Matrix4f(cur));

        // Translate back to model space for child bones and named locators
        cur.translate(-pivX, -pivY, -pivZ);
        if (!bone.locators().isEmpty()) {
            for (var entry : bone.locators().entrySet()) {
                Vec3 loc = entry.getValue();
                Matrix4f locMat = new Matrix4f(cur).translate((float) loc.x * PX, (float) loc.y * PX, (float) loc.z * PX);
                controller.recordBoneWorldMatrix(entry.getKey(), locMat);
            }
        }
        for (GeoBone child : bone.children()) {
            captureLocatorRecursive(child, pose, cur, controller);
        }
    }
}
