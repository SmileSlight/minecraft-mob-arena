package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Shared material graphs, separate immutable pose payloads per queued actor. */
public final class MotionRenderer extends Model<MotionPose> {
    private static final Map<String,List<MotionRenderer>> MODELS = new LinkedHashMap<>(24,.75F,true);
    private final String style;
    private final boolean primary, translucent, emissive, dragon;
    private final Map<String,ModelPart> parts;
    private final Function<String,ModelPart> lookup;
    private final ShieldFit.Geometry shield;
    private final float scale;

    private MotionRenderer(String hero, String material, ModelPart root, Map<String,ModelPart> parts,
                           boolean primary, boolean translucent, boolean emissive, float scale) {
        super(root, RenderTypes::entityCutoutNoCull);
        this.style=material;
        this.primary=primary;
        this.translucent=translucent;
        this.emissive=emissive;
        this.dragon=ShyvanaDragonMesh.handles(hero);
        this.parts=parts;
        this.lookup=dragon ? root.createPartLookup() : parts::get;
        this.scale=scale;
        shield=new ShieldFit.Geometry(root,scale,24,0);
    }

    /** A dismounted rider has no saddle or paired mount in the live model. */
    public static boolean equipped(String hero,int id) {
        return hero!=null && !hero.isEmpty()
                && !("skeleton_horse_rider".equals(hero) && id>=0 && SkeletonVisuals.hasStatus(id,"horse_dismounted_v6"))
                && MotionLibrary.get(hero)!=null;
    }

    static float worldScale(String style) {
        if ("ghast".equals(style)) return 0.72F;
        if (HumanoidCostumes.monster(style)) return 1F;
        return MultiJointHumanoidRig.costumeScale(style)*15F/16F;
    }

    static void invalidate() { MODELS.clear(); }

    private static List<MotionRenderer> bake(String style,float scale) {
        var models=new ArrayList<MotionRenderer>();
        if (ShyvanaDragonMesh.handles(style)) {
            for (var pass: HumanoidCostumes.renderPasses(style)) {
                var root=HumanoidCostumes.bake(style,pass.id());
                models.add(new MotionRenderer(style,style,root,null,models.isEmpty(),pass.translucent(),pass.emissive(),scale));
            }
        } else {
            for (var pass: MotionGeometry.bake(style)) {
                models.add(new MotionRenderer(style,pass.style(),pass.root(),pass.parts(),models.isEmpty(),
                        pass.translucent(),pass.emissive(),scale));
            }
        }
        return List.copyOf(models);
    }

    @Override public void setupAnim(MotionPose pose) {
        if (dragon) {
            pose.apply(lookup);
            ShyvanaDragonMesh.weld(root);
        } else {
            pose.apply(parts);
        }
        if (pose.actor >= 0) {
            if (primary) MotionSockets.update(pose.actor,pose.style,pose.rig,lookup,
                    scale*ClientHitFeedback.flashScale(pose.actor));
            shield.sample(pose.actor,pose.age);
        }
    }

    static boolean submit(SubmitNodeCollector collector,PoseStack stack,MotionPose pose,String skin,
                          int light,int overlay,int tint,int outline,int flash,boolean ghost) {
        if (pose==null) return false;
        boolean enlarged="charged_creeper".equals(pose.style) && pose.actor>=0
                && SkeletonVisuals.hasStatus(pose.actor,"volicreeper_stormform_v20");
        String key=enlarged ? "charged_creeper#storm" : pose.style;
        var models=MODELS.computeIfAbsent(key,ignored->bake(pose.style,worldScale(pose.style)*(enlarged?1.48F:1F)));
        if (MODELS.size()>24) MODELS.remove(MODELS.keySet().iterator().next());
        for (var model:models) {
            var material=HeroSkins.material(model.style,skin);
            collector.submitModel(model,pose,stack,HeroLighting.surface(material.base(),model.translucent||ghost),
                    model.emissive?0xF000F0:light,overlay,tint,null,outline,null);
            if (!ghost && !model.emissive && !model.translucent)
                DefaultCostumes.submitTrims(collector,model,pose,stack,model.style,skin,material,pose.actor);
            if ((flash>>>24)!=0) collector.submitModel(model,pose,stack,
                    RenderTypes.entityTranslucent(DefaultCostumes.HIT_FLASH_TEXTURE),0xF000F0,
                    OverlayTexture.NO_OVERLAY,flash,null,0,null);
        }
        return !models.isEmpty();
    }
}
