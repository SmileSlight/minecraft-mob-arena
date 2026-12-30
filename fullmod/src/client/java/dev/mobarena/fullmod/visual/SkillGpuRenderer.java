package dev.mobarena.fullmod.visual;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mobarena.fullmod.vfx.render.VfxTextures;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteOrder;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/** Two world-geometry draws and three local post passes, independent of vanilla's global post chain. */
final class SkillGpuRenderer {
    private static final Logger LOG = LoggerFactory.getLogger("MobArena/SkillGPU");
    private static final int MAX_PIXELS = 3840 * 2160;
    private static final Identifier HONEYCOMB = Identifier.fromNamespaceAndPath("mobarena","textures/effect/honeycomb_tile.png");
    private static final int VERTEX_BYTES = GpuSkillFx.MAX_QUADS * 4 * DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize();
    private static ByteBufferBuilder cpu;
    private static MappableRingBuffer vertices, frameUniform, horizontalUniform, verticalUniform;
    private static TextureTarget scene, emission, blurA, blurB;
    private static volatile boolean pendingClear;
    private static volatile boolean pendingClose;
    private static volatile boolean disabled;
    private static boolean pipelinesChecked;

    private SkillGpuRenderer() {}

    static boolean available() { return !disabled; }

    /** Pre-compiles all 6 native skill GLSL pipelines, allocates screen FBOs & ring buffers, and uploads base textures upfront. */
    static boolean warmup() {
        if (disabled || !RenderSystem.isOnRenderThread() || RenderSystem.tryGetDevice() == null) return false;
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getTextureManager() == null) return false;
        var main = client.getMainRenderTarget();
        if (main == null) return false;
        GpuTextureView output = main.getColorTextureView();
        GpuTextureView depth = main.getDepthTextureView();
        if (output == null || depth == null || output.isClosed() || depth.isClosed()) return false;
        int width = output.getWidth(0), height = output.getHeight(0);
        if (width <= 0 || height <= 0 || depth.getWidth(0) != width || depth.getHeight(0) != height) return false;
        try {
            if (pendingClose) { close(); pendingClose = false; }
            if (pendingClear) { resetWorldResources(); pendingClear = false; }
            ensure(width, height, (long) width * height <= MAX_PIXELS);
            client.getTextureManager().getTexture(HONEYCOMB).getTextureView();
            VfxTextures.resolveView(VfxTextures.NOISE_PERLIN);
            return true;
        } catch (RuntimeException failure) {
            LOG.warn("Deferred native skill GPU warmup", failure);
            return false;
        }
    }

    static void render(GpuSkillFx.Frame frame, WorldRenderContext context) {
        if (pendingClose) { close(); pendingClose = false; }
        if (pendingClear) {
            resetWorldResources();
            pendingClear = false;
        }
        if (disabled || frame == null || frame.quads().isEmpty()) return;
        Minecraft client = Minecraft.getInstance();
        var main = client.getMainRenderTarget();
        GpuTextureView output = RenderSystem.outputColorTextureOverride != null
                ? RenderSystem.outputColorTextureOverride : main.getColorTextureView();
        GpuTextureView depth = RenderSystem.outputDepthTextureOverride != null
                ? RenderSystem.outputDepthTextureOverride : main.getDepthTextureView();
        if (output == null || depth == null || output.isClosed() || depth.isClosed()) return;
        int width = output.getWidth(0), height = output.getHeight(0);
        if (width <= 0 || height <= 0
                || depth.getWidth(0) != width || depth.getHeight(0) != height) return;
        boolean postEffects = (long)width * height <= MAX_PIXELS;
        try {
            ensure(width, height, postEffects);
            BufferBuilder builder = new BufferBuilder(cpu, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            int solidIndices = 0;
            for (GpuSkillFx.Quad quad : frame.quads()) if (PageSkillMaterials.writesDepth(quad)) {
                putQuad(builder, quad);
                solidIndices += 6;
            }
            for (GpuSkillFx.Quad quad : frame.quads()) if (!PageSkillMaterials.writesDepth(quad)) putQuad(builder, quad);
            try (MeshData mesh = builder.buildOrThrow()) {
                draw(mesh, frame, context, output, depth, width, height, postEffects, solidIndices);
            }
            cpu.clear();
        } catch (RuntimeException failure) {
            disabled = true;
            LOG.error("Native skill shader disabled until resource reload; gameplay and legacy meshes remain active", failure);
            close();
        }
    }

    private static void ensure(int width, int height, boolean postEffects) {
        if (!pipelinesChecked) {
            for (RenderPipeline pipeline : new RenderPipeline[]{SkillRenderPipelines.SURFACE, SkillRenderPipelines.FLAT, SkillRenderPipelines.SOLID, SkillRenderPipelines.EMISSION,
                    SkillRenderPipelines.BLUR, SkillRenderPipelines.COMPOSITE}) {
                if (!RenderSystem.getDevice().precompilePipeline(pipeline).isValid())
                    throw new IllegalStateException("Shader pipeline failed: " + pipeline.getLocation());
            }
            pipelinesChecked = true;
        }
        if (cpu == null) {
            cpu = new ByteBufferBuilder(VERTEX_BYTES, VERTEX_BYTES);
            vertices = new MappableRingBuffer(() -> "MobArena frame-rate skill vertices",
                    GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_MAP_WRITE, VERTEX_BYTES);
            frameUniform = uniform("MobArena shader frame");
            horizontalUniform = uniform("MobArena horizontal bloom");
            verticalUniform = uniform("MobArena vertical bloom");
        }
        if (!postEffects) { destroyTargets(); return; }
        if (scene != null && scene.width == width && scene.height == height) return;
        destroyTargets();
        scene = new TextureTarget("MobArena local refraction scene", width, height, false);
        emission = new TextureTarget("MobArena depth-tested skill emission", width, height, false);
        blurA = new TextureTarget("MobArena half-size bloom A", Math.max(1, width / 2), Math.max(1, height / 2), false);
        blurB = new TextureTarget("MobArena half-size bloom B", Math.max(1, width / 2), Math.max(1, height / 2), false);
    }

    private static MappableRingBuffer uniform(String name) {
        return new MappableRingBuffer(() -> name, GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, 16);
    }

    private static void vertex(BufferBuilder builder, GpuSkillFx.Vertex vertex) {
        builder.addVertex(vertex.x(), vertex.y(), vertex.z()).setUv(vertex.u(), vertex.v()).setColor(vertex.color());
    }

    private static void putQuad(BufferBuilder builder, GpuSkillFx.Quad quad) {
        vertex(builder, quad.a()); vertex(builder, quad.b()); vertex(builder, quad.c()); vertex(builder, quad.d());
    }

    private static void writeUniform(CommandEncoder encoder, MappableRingBuffer buffer, float a, float b, float c, float d) {
        try (GpuBuffer.MappedView view = encoder.mapBuffer(buffer.currentBuffer(), false, true)) {
            var bytes = view.data().order(ByteOrder.nativeOrder());
            bytes.putFloat(0, a); bytes.putFloat(4, b); bytes.putFloat(8, c); bytes.putFloat(12, d);
        }
    }

    private static void draw(MeshData mesh, GpuSkillFx.Frame frame, WorldRenderContext context,
                             GpuTextureView output, GpuTextureView depth, int width, int height, boolean postEffects, int solidIndices) {
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        try (GpuBuffer.MappedView view = encoder.mapBuffer(vertices.currentBuffer().slice(0, mesh.vertexBuffer().remaining()), false, true)) {
            view.data().put(mesh.vertexBuffer());
        }
        writeUniform(encoder, frameUniform, frame.time(), 1f / width, 1f / height, frame.warp());
        writeUniform(encoder, horizontalUniform, 2f / width, 0, 0, 0);
        writeUniform(encoder, verticalUniform, 0, 2f / height, 0, 0);
        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(context.matrices().last().pose());
        GpuBufferSlice transform = RenderSystem.getDynamicUniforms().writeTransform(modelView,
                new Vector4f(1, 1, 1, 1), new Vector3f(), new Matrix4f());
        var indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        GpuBuffer indexBuffer = indices.getBuffer(mesh.drawState().indexCount());
        // The first lookup may upload the texture, which requires an idle command encoder.
        GpuTextureView honeycomb = Minecraft.getInstance().getTextureManager().getTexture(HONEYCOMB).getTextureView();
        GpuTextureView noiseView = VfxTextures.resolveView(VfxTextures.NOISE_PERLIN);
        int translucentIndices = mesh.drawState().indexCount() - solidIndices;
        if (solidIndices > 0)
            geometry(encoder,SkillRenderPipelines.SOLID,output,depth,0,solidIndices,transform,indexBuffer,indices.type(),honeycomb,noiseView);
        if (postEffects && translucentIndices > 0) {
            encoder.copyTextureToTexture(output.texture(), scene.getColorTexture(), 0, 0, 0, 0, 0, width, height);
            encoder.clearColorTexture(emission.getColorTexture(), 0);
        }
        if (translucentIndices > 0) {
            geometry(encoder, postEffects ? SkillRenderPipelines.SURFACE : SkillRenderPipelines.FLAT, output, depth,
                    solidIndices, translucentIndices, transform, indexBuffer, indices.type(), honeycomb, noiseView);
        }
        if (postEffects && translucentIndices > 0) {
            geometry(encoder, SkillRenderPipelines.EMISSION, emission.getColorTextureView(), depth,
                    solidIndices,translucentIndices, transform, indexBuffer, indices.type(), honeycomb, noiseView);
            screen(encoder, SkillRenderPipelines.BLUR, emission.getColorTextureView(), blurA.getColorTextureView(), horizontalUniform.currentBuffer());
            screen(encoder, SkillRenderPipelines.BLUR, blurA.getColorTextureView(), blurB.getColorTextureView(), verticalUniform.currentBuffer());
            screen(encoder, SkillRenderPipelines.COMPOSITE, blurB.getColorTextureView(), output, null);
        }
        vertices.rotate(); frameUniform.rotate(); horizontalUniform.rotate(); verticalUniform.rotate();
    }

    private static void geometry(CommandEncoder encoder, RenderPipeline pipeline, GpuTextureView output,
                                 GpuTextureView depth, int firstIndex, int count, GpuBufferSlice transform,
                                 GpuBuffer indexBuffer, VertexFormat.IndexType indexType,
                                 GpuTextureView honeycomb, GpuTextureView noiseView) {
        try (RenderPass pass = encoder.createRenderPass(() -> "MobArena " + pipeline.getLocation(), output,
                OptionalInt.empty(), depth, OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", transform);
            pass.setUniform("SkillFrame", frameUniform.currentBuffer());
            pass.bindTexture("HoneycombSampler", honeycomb, RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR));
            pass.bindTexture("NoiseSampler", noiseView, RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR));
            if (pipeline == SkillRenderPipelines.SURFACE)
                pass.bindTexture("SceneSampler", scene.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.setVertexBuffer(0, vertices.currentBuffer());
            pass.setIndexBuffer(indexBuffer, indexType);
            pass.drawIndexed(0, firstIndex, count, 1);
        }
    }

    private static void screen(CommandEncoder encoder, RenderPipeline pipeline, GpuTextureView input,
                               GpuTextureView output, GpuBuffer direction) {
        try (RenderPass pass = encoder.createRenderPass(() -> "MobArena " + pipeline.getLocation(), output, OptionalInt.empty())) {
            pass.setPipeline(pipeline);
            pass.bindTexture("GlowSampler", input, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            if (direction != null) pass.setUniform("BloomDirection", direction);
            pass.draw(0, 3);
        }
    }

    static void clear() {
        // World changes / hero resets only clear transient CPU staging; keep compiled GLSL pipelines & screen FBOs warm!
        if (RenderSystem.isOnRenderThread() && cpu != null) {
            cpu.clear();
        }
    }

    static void invalidate() {
        pendingClear = true;
        if (RenderSystem.isOnRenderThread() && RenderSystem.tryGetDevice() != null) {
            resetWorldResources();
            pendingClear = false;
        }
    }

    private static void resetWorldResources() {
        destroyTargets();
        if (cpu != null) cpu.clear();
        disabled = false;
        pipelinesChecked = false;
    }

    static void close() {
        if (!RenderSystem.isOnRenderThread()) { pendingClose = true; return; }
        pendingClose = false;
        destroyTargets();
        if (cpu != null) { cpu.close(); cpu = null; }
        if (vertices != null) { vertices.close(); vertices = null; }
        if (frameUniform != null) { frameUniform.close(); frameUniform = null; }
        if (horizontalUniform != null) { horizontalUniform.close(); horizontalUniform = null; }
        if (verticalUniform != null) { verticalUniform.close(); verticalUniform = null; }
    }

    private static void destroyTargets() {
        if (scene != null) { scene.destroyBuffers(); scene = null; }
        if (emission != null) { emission.destroyBuffers(); emission = null; }
        if (blurA != null) { blurA.destroyBuffers(); blurA = null; }
        if (blurB != null) { blurB.destroyBuffers(); blurB = null; }
    }
}
