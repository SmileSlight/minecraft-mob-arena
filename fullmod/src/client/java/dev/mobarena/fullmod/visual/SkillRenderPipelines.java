package dev.mobarena.fullmod.visual;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mobarena.fullmod.client.mixin.CombatPipelineAccess;
import net.minecraft.resources.Identifier;

/** Separate shader names leave vanilla and third-party shader resources untouched. */
final class SkillRenderPipelines {
    static final RenderPipeline SURFACE = surface(false, false, false);
    static final RenderPipeline FLAT = surface(false, true, false);
    static final RenderPipeline EMISSION = surface(true, false, false);
    static final RenderPipeline SOLID = surface(false, true, true);
    static final RenderPipeline BLUR = screen("skill_bloom_blur", false);
    static final RenderPipeline COMPOSITE = screen("skill_bloom_composite", true);

    private SkillRenderPipelines() {}
    static void init() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("mobarena", path);
    }

    private static RenderPipeline surface(boolean emission, boolean flat, boolean solid) {
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(id("pipeline/skill_" + (solid ? "solid" : emission ? "emission" : flat ? "flat" : "surface")))
                .withVertexShader(id("core/skill_surface"))
                .withFragmentShader(id("core/skill_surface"))
                .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
                .withUniform("Projection", UniformType.UNIFORM_BUFFER)
                .withUniform("SkillFrame", UniformType.UNIFORM_BUFFER)
                .withSampler("HoneycombSampler")
                .withSampler("NoiseSampler")
                .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
                .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                .withDepthWrite(solid).withCull(false)
                .withBlend(emission ? BlendFunction.ADDITIVE : BlendFunction.TRANSLUCENT);
        if (emission) builder.withShaderDefine("SKILL_EMISSION");
        else if (flat) builder.withShaderDefine("SKILL_FLAT");
        else builder.withSampler("SceneSampler");
        return CombatPipelineAccess.mobarena$register(builder.build());
    }

    private static RenderPipeline screen(String shader, boolean additive) {
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(id("pipeline/" + shader))
                .withVertexShader(id("core/skill_screen"))
                .withFragmentShader(id("core/" + shader))
                .withSampler("GlowSampler")
                .withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false).withCull(false);
        if (additive) builder.withBlend(BlendFunction.ADDITIVE);
        else builder.withUniform("BloomDirection", UniformType.UNIFORM_BUFFER).withoutBlend();
        return CombatPipelineAccess.mobarena$register(builder.build());
    }
}
