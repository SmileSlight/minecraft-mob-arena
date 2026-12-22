package dev.mobarena.fullmod.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mobarena.fullmod.client.BowCycle;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.DefaultCostumes;
import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.HeroLighting;
import dev.mobarena.fullmod.client.PillagerWeaponVisuals;
import dev.mobarena.fullmod.client.PlayerActions;
import dev.mobarena.fullmod.client.rig.PillagerWeaponPose;
import dev.mobarena.fullmod.client.SkeletonArcherCostume;
import dev.mobarena.fullmod.client.SkeletonClient;
import dev.mobarena.fullmod.data.BasicAttackRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Map;

@Mixin(ItemInHandLayer.class)
abstract class HiddenHeroHandMixin {
    @Unique private static final Map<Identifier, ItemStack> mobarena$bows = new HashMap<>();

    @Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/EntityRenderState;FF)V",
            at = @At("HEAD"), cancellable = true)
    private void mobarena$hideConcealedWeapon(PoseStack pose, SubmitNodeCollector collector, int light,
                                            EntityRenderState state, float yaw, float pitch, CallbackInfo ci) {
        if (state instanceof AvatarRenderState avatar) {
            String hero = HeroAppearance.all().get(avatar.id);
            boolean bare = "zombie".equals(hero) || "warden".equals(hero)
                    || hero != null && BasicAttackRules.unarmed(ClientRoster.hero(hero));
            boolean preview = HeroAppearance.inventoryState(avatar) && !avatar.isSpectator;
            if (HeroAppearance.concealed(avatar) || preview && bare
                    || HeroAppearance.disguised(avatar) && (preview || bare || DefaultCostumes.isMonster(hero)
                            || dev.mobarena.fullmod.client.MotionRenderer.equipped(hero,avatar.id)))
                ci.cancel();
        }
    }

    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void mobarena$heroWeaponPose(ArmedEntityRenderState state, ItemStackRenderState original, ItemStack item,
                                       HumanoidArm arm, PoseStack pose, SubmitNodeCollector collector, int light,
                                       CallbackInfo ci) {
        if (!(state instanceof AvatarRenderState avatar) || HeroAppearance.inventoryState(avatar) || arm != avatar.mainArm) return;
        String hero = HeroAppearance.all().get(avatar.id);
        if ("pillager".equals(hero)) {
            String model = SkeletonClient.model(item);
            if (model.startsWith("kit/pillager/") || model.startsWith("skill_icon/pillager/")
                    || model.startsWith("weapon/pillager/") || model.equals("pillager_crossbow"))
                PlayerActions.pillagerCarry(avatar.id, pose);
        } else if ("wither_skeleton".equals(hero) && ClientRoster.basic(SkeletonClient.model(item))) {
            var av = PlayerActions.actionView(avatar.id);
            if (av != null && "wither_skeleton".equals(av.hero()) && "sentence".equals(av.skill())) {
                float boost = Math.clamp(av.weight(), 0F, 1F);
                float scale = 1.0F + 0.78F * boost;
                pose.translate(0, -0.05F * (scale - 1.0F), 0.05F * (scale - 1.0F));
                pose.scale(scale, scale, scale);
            }
        }
    }

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void mobarena$multiJointWeapon(ArmedEntityRenderState state, ItemStackRenderState original, ItemStack stack,
                                           HumanoidArm arm, PoseStack pose, SubmitNodeCollector collector, int light,
                                           CallbackInfo ci) {
        if (!(state instanceof AvatarRenderState avatar) || HeroAppearance.inventoryState(avatar)
                || !HeroAppearance.disguised(avatar) || original.isEmpty()) return;
        String hero = HeroAppearance.all().get(avatar.id);
        if (!dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig.enabled(hero)) return;
        light = HeroLighting.itemLight(light);
        var client = Minecraft.getInstance();

        // 05. Enderman: bare void rift claws by default; holds glowing 3D obsidian shadow_block ONLY during W1 (enderman_cargo_060)!
        if ("enderman".equals(hero)) {
            if (arm == avatar.mainArm && client.level != null
                    && dev.mobarena.fullmod.visual.SkeletonVisuals.hasStatus(avatar.id, "enderman_cargo_060")) {
                Identifier blockId = Identifier.fromNamespaceAndPath("mobarena", "weapon/enderman/shadow_block");
                ItemStack blockItem = mobarena$bows.computeIfAbsent(blockId, identifier -> {
                    var item = new ItemStack(Items.PAPER);
                    item.set(DataComponents.ITEM_MODEL, identifier);
                    return item;
                });
                var renderedBlock = new ItemStackRenderState();
                client.getItemModelResolver().updateForTopItem(renderedBlock, blockItem, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                        client.level, null, avatar.id);
                if (!renderedBlock.isEmpty()) {
                    pose.pushPose();
                    dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig.applyHeldWeaponChain(
                            avatar.id, hero, HumanoidArm.RIGHT, pose, avatar.ageInTicks, avatar.walkAnimationPos,
                            avatar.walkAnimationSpeed, avatar.xRot, avatar.yRot);
                    renderedBlock.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, avatar.outlineColor);
                    pose.popPose();
                }
            }
            ci.cancel();
            return;
        }

        // Use the same accepted shot frame as first person, including rifle and salvo recoil.
        if ("pillager".equals(hero) && arm == avatar.mainArm && client.level != null) {
            String selector = PillagerWeaponVisuals.selector(avatar.id);
            Identifier id = Identifier.fromNamespaceAndPath("mobarena", selector);
            ItemStack wep = mobarena$bows.computeIfAbsent(id, identifier -> {
                var item = new ItemStack(Items.PAPER);
                item.set(DataComponents.ITEM_MODEL, identifier);
                return item;
            });
            var dynamicGun = new ItemStackRenderState();
            client.getItemModelResolver().updateForTopItem(dynamicGun, wep, ItemDisplayContext.NONE,
                    client.level, null, avatar.id);
            if (!dynamicGun.isEmpty()) {
                pose.pushPose();
                PillagerWeaponPose.apply(pose, avatar, selector);
                dynamicGun.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, avatar.outlineColor);
                pose.popPose();
                ci.cancel();
                return;
            }
        }

        String heldModel = SkeletonClient.model(stack);
        boolean leftHandBow = dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig.leftHandBow(hero)
                && arm == avatar.mainArm && (ClientRoster.basic(heldModel)
                || ClientRoster.hasBasicIcon(hero) && (heldModel.startsWith("kit/") || heldModel.startsWith("skill_icon/")));
        // All archer rigs draw the string with the right hand.
        HumanoidArm targetArm = leftHandBow ? HumanoidArm.LEFT : arm;
        ItemStackRenderState toSubmit = original;
        if (leftHandBow && client.level != null) {
            int frame = BowCycle.weaponFrame(hero, avatar.id, client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            boolean charged = PlayerActions.empowered(avatar.id) || BowCycle.charged(avatar.id)
                    || SkeletonClient.charged(avatar.id)
                    || ("skeleton".equals(hero) && dev.mobarena.fullmod.visual.SkeletonVisuals.hasStatus(avatar.id, "skeleton_draw"));
            Identifier id = Identifier.fromNamespaceAndPath("mobarena",
                    ClientRoster.weaponSelector(hero, charged, frame));
            ItemStack bow = mobarena$bows.computeIfAbsent(id, identifier -> {
                var item = new ItemStack(Items.PAPER);
                item.set(DataComponents.ITEM_MODEL, identifier);
                return item;
            });
            var dynamicBow = new ItemStackRenderState();
            client.getItemModelResolver().updateForTopItem(dynamicBow, bow, ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                    client.level, null, avatar.id);
            if (!dynamicBow.isEmpty()) toSubmit = dynamicBow;
        }
        pose.pushPose();
        dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig.applyHeldWeaponChain(
                avatar.id, hero, targetArm, pose, avatar.ageInTicks, avatar.walkAnimationPos,
                avatar.walkAnimationSpeed, avatar.xRot, avatar.yRot);
        if (arm == avatar.mainArm && "wither_skeleton".equals(hero) && ClientRoster.basic(SkeletonClient.model(stack))) {
            var av = PlayerActions.actionView(avatar.id);
            if (av != null && "wither_skeleton".equals(av.hero()) && "sentence".equals(av.skill())) {
                float boost = Math.clamp(av.weight(), 0F, 1F);
                float scale = 1.0F + 0.78F * boost;
                pose.translate(0, -0.05F * (scale - 1.0F), 0.05F * (scale - 1.0F));
                pose.scale(scale, scale, scale);
            }
        }
        toSubmit.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, avatar.outlineColor);
        pose.popPose();

        // The second flintlock is cosmetic. Never occupy a slot or cover a real offhand item.
        if (arm == avatar.mainArm && "parched".equals(hero) && client.level != null
                && (heldModel.startsWith("kit/parched/") || heldModel.startsWith("skill_icon/parched/"))
                && client.level.getEntity(avatar.id) instanceof net.minecraft.world.entity.LivingEntity owner
                && owner.getOffhandItem().isEmpty()) {
            HumanoidArm other = arm.getOpposite();
            var pistol = new ItemStackRenderState();
            var display = other == HumanoidArm.LEFT ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                    : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            client.getItemModelResolver().updateForTopItem(pistol, stack, display, client.level, owner, avatar.id);
            if (!pistol.isEmpty()) {
                pose.pushPose();
                dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig.applyHeldWeaponChain(
                        avatar.id, hero, other, pose, avatar.ageInTicks, avatar.walkAnimationPos,
                        avatar.walkAnimationSpeed, avatar.xRot, avatar.yRot);
                pistol.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, avatar.outlineColor);
                pose.popPose();
            }
        }
        ci.cancel();
    }

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void mobarena$holdLongbow(ArmedEntityRenderState state, ItemStackRenderState original, ItemStack stack,
                                     HumanoidArm arm, PoseStack pose, SubmitNodeCollector collector, int light,
                                     CallbackInfo ci) {
        if (!(state instanceof AvatarRenderState avatar) || arm != avatar.mainArm || original.isEmpty()
                || !"skeleton".equals(HeroAppearance.all().get(avatar.id))
                || !HeroAppearance.disguised(avatar) || !ClientRoster.basic(SkeletonClient.model(stack))) return;
        if (!(((RenderLayer<?, ?>)(Object)this).getParentModel() instanceof PlayerModel player)) return;
        var client = Minecraft.getInstance();
        if (client.level == null) return;
        var shot = BowCycle.pose(avatar.id, client.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        boolean charged = PlayerActions.empowered(avatar.id) || BowCycle.charged(avatar.id)
                || SkeletonClient.charged(avatar.id);
        Identifier id = Identifier.fromNamespaceAndPath("mobarena",
                ClientRoster.weaponSelector("skeleton", charged, shot.frame()));
        ItemStack bow = mobarena$bows.computeIfAbsent(id, identifier -> {
            var item = new ItemStack(Items.PAPER);
            item.set(DataComponents.ITEM_MODEL, identifier);
            return item;
        });
        var renderedBow = new ItemStackRenderState();
        client.getItemModelResolver().updateForTopItem(renderedBow, bow, ItemDisplayContext.NONE,
                client.level, null, avatar.id);
        if (renderedBow.isEmpty()) return;

        boolean left = arm == HumanoidArm.LEFT;
        float side = left ? 1 : -1;
        var hand = left ? player.leftArm : player.rightArm;
        float bend = SkeletonArcherCostume.forearmPitch(hand.xRot);
        var forearm = new Quaternionf().rotationZYX(hand.zRot, hand.yRot, hand.xRot).rotateX(bend);
        pose.pushPose();
        hand.translateAndRotate(pose);
        float elbowY = SkeletonArcherCostume.ELBOW_Y;
        pose.translate(0, elbowY / 16, 0);
        pose.mulPose(Axis.XP.rotation(bend));
        pose.translate(side * .94F / 16, (9.16F - elbowY) / 16, -1.16F / 16);
        pose.mulPose(forearm.conjugate(new Quaternionf()));
        float restingYaw = (float)Math.toRadians(-side * 38 * (1 - shot.raise()));
        pose.mulPose(SkeletonArcherCostume.bowRotation(forearm, restingYaw));
        pose.scale(-.87F, -1.19F, .95F);
        // Local grip is (.5, .5, 7.35/16) in the authored bow models.
        pose.translate(0, 0, .65F / 16);
        renderedBow.submit(pose, collector, HeroLighting.itemLight(light), OverlayTexture.NO_OVERLAY, avatar.outlineColor);
        pose.popPose();
        ci.cancel();
    }
}
