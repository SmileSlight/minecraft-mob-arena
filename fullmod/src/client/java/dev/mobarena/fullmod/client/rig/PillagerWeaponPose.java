package dev.mobarena.fullmod.client.rig;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.client.ClientHitFeedback;
import dev.mobarena.fullmod.client.FeedbackActionAdapters;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The weapon and muzzle flash share the same grip, before the camera or body yaw is applied. */
public record PillagerWeaponPose(Matrix4f grip, float muzzleY, float muzzleZ) {
    // v7_pillager_weapon.py authors the trigger at (8, 6.16, 5.60), pointing along +Z.
    private static final float GRIP_Y = 6.16F, GRIP_Z = 5.60F;

    public static void apply(PoseStack pose, AvatarRenderState avatar, String selector) {
        var bones = MultiJointHumanoidRig.evaluatePose(avatar.id, "pillager", avatar.ageInTicks,
                avatar.walkAnimationPos, avatar.walkAnimationSpeed, avatar.xRot, avatar.yRot);
        var wrist = RigSocketRegistry.wrist(new Matrix4f(), bones, false);
        var weapon = solve(wrist, selector, FeedbackActionAdapters.pillagerAimWeight(avatar.id));
        float scale = MultiJointHumanoidRig.costumeScale("pillager") * ClientHitFeedback.flashScale(avatar.id);
        pose.translate(0F, 1.5F - MultiJointHumanoidRig.costumeLift("pillager"), 0F);
        pose.scale(scale, scale, scale);
        pose.translate(0F, -1.5F, 0F);
        pose.mulPose(weapon.itemTransform());
    }

    static PillagerWeaponPose solve(Matrix4f wrist, String selector, float aim) {
        boolean cannon = selector.contains("/cannon");
        float recoil = selector.endsWith("attack_0") ? 1 : selector.endsWith("attack_1") ? .52F
                : selector.endsWith("attack_2") ? .14F : 0;
        Matrix4f grip = new Matrix4f();
        if (cannon) {
            // The deployed barrel stays level while the firing shoulder kicks upward.
            grip.translation(0, .92F, -.78F + .04F * recoil).scale(.70F * 1.18F);
        } else {
            Vector3f hand = wrist.transformPosition(new Vector3f(0, .5F / 16, -1.5F / 16));
            // The length of the forearm is local +Y. Follow it in low carry, but let the
            // wrist counterrotate during the exaggerated shoulder recoil and slide clips.
            Vector3f axis = wrist.transformDirection(new Vector3f(0, 1, 0)).normalize();
            float carry = 1 - Math.clamp(aim, 0, 1);
            float yaw = Math.clamp(-axis.x * .68F, -.42F, .42F) * carry;
            float pitch = Math.clamp(axis.y * .75F, -.28F, .62F) * carry - .09F * recoil;
            grip.translation(hand).rotateY(yaw).rotateX(pitch).scale(.78F);
        }
        return new PillagerWeaponPose(grip, (GRIP_Y - (cannon ? 10.44F : 11.62F)) / 16,
                (GRIP_Z - (cannon ? 28.4F : 21.51F)) / 16);
    }

    /** ItemDisplayContext.NONE centers the mesh. ModelPart forward and up are -Z and -Y. */
    Matrix4f itemTransform() {
        return new Matrix4f(grip).rotateX((float) Math.PI)
                .translate(0, (8 - GRIP_Y) / 16, (8 - GRIP_Z) / 16);
    }
}
