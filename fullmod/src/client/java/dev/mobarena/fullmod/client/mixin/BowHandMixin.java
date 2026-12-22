package dev.mobarena.fullmod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mobarena.fullmod.client.BowCycle;
import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.SkeletonClient;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.PlayerActions;
import dev.mobarena.fullmod.data.BasicAttackRules;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class BowHandMixin {
    @Shadow private void renderPlayerArm(PoseStack pose, SubmitNodeCollector collector, int light, float equip,
                                         float swing, HumanoidArm arm) { throw new AssertionError(); }

    @Shadow private void renderArmWithItem(AbstractClientPlayer player, float partialTick, float pitch,
                                           InteractionHand hand, float swing, ItemStack item, float equip,
                                           PoseStack pose, SubmitNodeCollector collector, int light) {
        throw new AssertionError();
    }

    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void mobarena$pairedFlintlock(AbstractClientPlayer player, float partialTick, float pitch,
                                          InteractionHand hand, float swing, ItemStack item, float equip,
                                          PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (hand != InteractionHand.MAIN_HAND || !player.getOffhandItem().isEmpty()
                || !"parched".equals(HeroAppearance.all().get(player.getId()))) return;
        String model = SkeletonClient.model(item);
        if (model.startsWith("kit/parched/") || model.startsWith("skill_icon/parched/")) {
            // The offhand pass has its own arm transform but uses the same accepted shot frame.
            renderArmWithItem(player, partialTick, pitch, InteractionHand.OFF_HAND, swing, item, equip,
                    pose, collector, light);
        }
    }

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void mobarena$zombieBareHands(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand,
                                          float swing, ItemStack item, float equip, PoseStack pose, SubmitNodeCollector collector,
                                          int light, CallbackInfo ci) {
        String hero = HeroAppearance.all().get(player.getId());
        if (hand != InteractionHand.MAIN_HAND || hero == null) return;
        String path = SkeletonClient.model(item);
        if (BasicAttackRules.unarmed(ClientRoster.hero(hero))) {
            if (!item.isEmpty() && !path.startsWith("kit/") && !path.startsWith("skill_icon/")) return;
        } else if (!("zombie".equals(hero) || "warden".equals(hero)) || !ClientRoster.basic(path)) return;
        // The first slot of unarmed kits really is empty. Apply the accepted
        // attack to the bare arm without synthesizing a held item.
        if (!player.isInvisible()) {
            HumanoidArm arm = player.getMainArm();
            pose.pushPose();
            PlayerActions.hand(player.getId(), arm, pose);
            renderPlayerArm(pose, collector, light, equip, swing, arm);
            pose.popPose();
        }
        ci.cancel();
    }

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
    private void mobarena$draw(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand,
                              float swing, ItemStack item, float equip, PoseStack pose, SubmitNodeCollector collector,
                              int light, CallbackInfo ci) {
        String model = SkeletonClient.model(item);
        if (hand == InteractionHand.OFF_HAND && player.getOffhandItem().isEmpty()
                && (model.startsWith("kit/parched/") || model.startsWith("skill_icon/parched/"))) {
            if (PlayerActions.active(player.getId())) PlayerActions.hand(player.getId(), player.getMainArm().getOpposite(), pose);
            return;
        }
        if (hand != InteractionHand.MAIN_HAND || !(ClientRoster.basic(model)
                || (model.startsWith("kit/") || model.startsWith("skill_icon/"))
                && ClientRoster.hasBasicIcon(ClientRoster.heroOfModel(model)))) return;
        HumanoidArm arm = player.getMainArm();
        if (PlayerActions.active(player.getId())) {
            if (!player.isInvisible()) {
                pose.pushPose();
                PlayerActions.hand(player.getId(), arm, pose);
                renderPlayerArm(pose, collector, light, 0, 0, arm);
                pose.popPose();
                if (player.getOffhandItem().isEmpty()) {
                    pose.pushPose();
                    PlayerActions.hand(player.getId(), arm.getOpposite(), pose);
                    renderPlayerArm(pose, collector, light, 0, 0, arm.getOpposite());
                    pose.popPose();
                }
            }
            PlayerActions.hand(player.getId(), arm, pose);
            if ("wither_skeleton".equals(HeroAppearance.all().get(player.getId()))) {
                var av = PlayerActions.actionView(player.getId());
                if (av != null && "wither_skeleton".equals(av.hero()) && "sentence".equals(av.skill())) {
                    float s = 1.0F + 0.45F * Math.clamp(av.weight(), 0F, 1F);
                    pose.scale(s, s, s);
                }
            }
            return;
        }
        var shot = BowCycle.pose(player.getId(), partialTick);
        if (shot.frame() < 0) return;
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float lift = shot.raise(), draw = shot.draw(), recoil = shot.recoil();
        String hero = ClientRoster.heroOfModel(model);
        if (!ClientRoster.bow(hero)) {
            // The mesh supplies the species-specific swing. This small grip motion keeps the arm attached.
            pose.translate(side * -.035F * lift, .055F * lift, -.07F * lift + .035F * recoil);
            pose.mulPose(Axis.ZP.rotationDegrees(side * -5 * lift));
            return;
        }
        if (!player.isInvisible() && player.getOffhandItem().isEmpty()) {
            // Only the empty draw hand enters the sight line, from below the resting weapon.
            pose.pushPose();
            pose.translate(side * (.47F + .30F * draw), -.85F * (1 - lift) + .30F * lift,
                    .22F * draw - .14F * recoil);
            pose.mulPose(Axis.ZP.rotationDegrees(side * (21 - 13 * draw)));
            renderPlayerArm(pose, collector, light, 0, 0, arm.getOpposite());
            pose.popPose();
        }
        // Move the grip inward as the shaft is nocked. Keep the fully drawn weapon on a steady line.
        pose.translate(side * (-.19F * lift + .025F * recoil), .31F * lift - .025F * recoil,
                -.11F * lift + .11F * recoil);
        pose.mulPose(Axis.XP.rotationDegrees(-4 * lift - 5 * recoil));
        pose.mulPose(Axis.ZP.rotationDegrees(side * (-7 * lift + 3 * recoil)));
    }
}
