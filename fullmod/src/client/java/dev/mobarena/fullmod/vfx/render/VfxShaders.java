package dev.mobarena.fullmod.vfx.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mobarena.fullmod.client.mixin.CombatPipelineAccess;
import net.minecraft.resources.Identifier;

/**
 * Registers the stylized 3D VFX Core Shader ({@code core/vfx_stylized}) pipelines for Minecraft 1.21.11:
 * <ul>
 *   <li>{@link #VFX_ADDITIVE}: additive core glow ({@code SRC_ALPHA, ONE} via pre-multiplied alpha + {@code BlendFunction.ADDITIVE})</li>
 *   <li>{@link #VFX_ALPHA_BLEND}: standard alpha blend ({@code SRC_ALPHA, ONE_MINUS_SRC_ALPHA}) for dark underlays, decals, smoke</li>
 * </ul>
 * Both variants use {@code depthTest = LEQUAL}, {@code depthWrite = false}, {@code cull = false}.
 */
public final class VfxShaders {
    public static final RenderPipeline VFX_ADDITIVE = buildPipeline("vfx_stylized_additive", true);
    public static final RenderPipeline VFX_ALPHA_BLEND = buildPipeline("vfx_stylized_alpha", false);

    private VfxShaders() {}

    public static void init() {
        // Trigger static pipeline registration on client initialization.
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("mobarena", path);
    }

    private static RenderPipeline buildPipeline(String name, boolean additive) {
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(id("pipeline/" + name))
                .withVertexShader(id("core/vfx_stylized"))
                .withFragmentShader(id("core/vfx_stylized"))
                .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
                .withUniform("Projection", UniformType.UNIFORM_BUFFER)
                .withUniform("VfxParams", UniformType.UNIFORM_BUFFER)
                .withSampler("Sampler0")
                .withSampler("Sampler1")
                .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.TRIANGLES)
                .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                .withDepthWrite(false)
                .withCull(false)
                .withBlend(additive ? BlendFunction.ADDITIVE : BlendFunction.TRANSLUCENT);
        if (additive) {
            builder.withShaderDefine("VFX_ADDITIVE_PASS");
        }
        return CombatPipelineAccess.mobarena$register(builder.build());
    }
}
