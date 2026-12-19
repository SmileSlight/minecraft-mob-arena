package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.mobarena.fullmod.client.mixin.CombatPipelineAccess;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** Soft key and fill for submitted costume surfaces only. No extra pass or changes to depth/visibility. */
public final class HeroLighting {
    private static final Map<Identifier, RenderType> SOLID = new HashMap<>();
    private static final Map<Identifier, RenderType> SHEER = new HashMap<>();
    private static RenderPipeline solid, sheer;

    private HeroLighting() {}

    /** Held items use the item renderer, so keep a minimum light level on the costume's accessories. */
    public static int itemLight(int light) {
        return LightTexture.lightCoordsWithEmission(light, 13);
    }

    static void init() {
        if (solid != null) return;
        solid = pipeline("hero_cutout", false);
        sheer = pipeline("hero_translucent", true);
    }

    private static RenderPipeline pipeline(String name, boolean translucent) {
        // Keep the Minecraft entity fragment stage, including hit overlay, fog and alpha cutout.
        var builder = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath("mobarena", "pipeline/" + name))
                .withVertexShader(Identifier.fromNamespaceAndPath("mobarena", "core/hero_light"))
                .withSampler("Sampler1").withShaderDefine("ALPHA_CUTOUT", .1f)
                .withShaderDefine("PER_FACE_LIGHTING").withCull(false);
        if (translucent) builder.withBlend(BlendFunction.TRANSLUCENT);
        return CombatPipelineAccess.mobarena$register(builder.build());
    }

    static RenderType surface(Identifier texture, boolean translucent) {
        return translucent ? SHEER.computeIfAbsent(texture, t -> layer(t, true))
                : SOLID.computeIfAbsent(texture, t -> layer(t, false));
    }

    private static RenderType layer(Identifier texture, boolean translucent) {
        var setup = RenderSetup.builder(translucent ? sheer : solid).withTexture("Sampler0", texture)
                .useLightmap().useOverlay().affectsCrumbling()
                .setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE);
        if (translucent) setup.sortOnUpload();
        return RenderType.create(translucent ? "mobarena_hero_translucent" : "mobarena_hero_cutout",
                setup.createRenderSetup());
    }
}
