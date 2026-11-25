package dev.mobarena.fullmod.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Let a caster look through only the faces of their own VFX that overlap the camera. */
@Mixin(ItemStackRenderState.LayerRenderState.class)
abstract class FirstPersonEffectFaces {
    @ModifyArg(method = "submit", index = 6, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitItem(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemDisplayContext;III[ILjava/util/List;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V"))
    private List<BakedQuad> mobarena$clearSight(List<BakedQuad> quads, @Local(argsOnly = true) PoseStack poses) {
        if (!SkeletonVisuals.renderingOwnCloseEffect()) return quads;
        Matrix4f pose = poses.last().pose();
        Vector3f point = new Vector3f(), min = new Vector3f(), max = new Vector3f();
        List<BakedQuad> visible = null;
        for (int i = 0; i < quads.size(); i++) {
            BakedQuad quad = quads.get(i);
            min.set(Float.POSITIVE_INFINITY); max.set(Float.NEGATIVE_INFINITY);
            for (int vertex = 0; vertex < 4; vertex++) {
                pose.transformPosition(quad.position(vertex), point);
                min.min(point); max.max(point);
            }
            float x = Math.clamp(0f, min.x, max.x), y = Math.clamp(0f, min.y, max.y), z = Math.clamp(0f, min.z, max.z);
            if (x*x + y*y + z*z < 1.5f * 1.5f) {
                if (visible == null) visible = new ArrayList<>(quads.subList(0, i));
            } else if (visible != null) visible.add(quad);
        }
        return visible == null ? quads : visible;
    }
}
