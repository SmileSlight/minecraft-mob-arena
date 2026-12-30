package dev.mobarena.fullmod.vfx.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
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
import dev.mobarena.fullmod.vfx.core.VfxBlendMode;
import dev.mobarena.fullmod.vfx.core.VfxInstance;
import dev.mobarena.fullmod.vfx.core.VfxLayer;
import dev.mobarena.fullmod.vfx.core.VfxRamp;
import dev.mobarena.fullmod.vfx.mesh.VfxMesh;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * MC 1.21.11 Blaze3D GPU renderer for stylized 3D {@link VfxLayer} meshes and textured stylized quads.
 * Uses a single packed vertex ring buffer + 256-byte-aligned per-draw uniform ring buffer so up to
 * 512 distinct shader layers render cleanly per frame with depth testing, UV scrolling, Perlin dissolve,
 * soft edge fade, and HDR brightness.
 */
public final class VfxRenderer {
    private static final Logger LOG = LoggerFactory.getLogger("MobArena/StylizedVFX");
    private static final int MAX_VERTICES = 65536;
    private static final int MAX_DRAWS = 512;
    private static final int UBO_SIZE = 112;    // 7 x vec4 in VfxParams
    private static final int UBO_STRIDE = 256;  // Universal GPU uniform buffer offset alignment
    private static final int VERTEX_BYTES = MAX_VERTICES * DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize();

    public record DrawCall(
            VfxBlendMode blendMode,
            Identifier mainTexture,
            Identifier noiseTexture,
            int firstVertex,
            int vertexCount,
            double distanceSq,
            float uTime,
            float uDissolve,
            float uDissolveSoftness,
            float uHdrMultiplier,
            float mainScrollU, float mainScrollV,
            float noiseScrollU, float noiseScrollV,
            float uvTileU, float uvTileV,
            float edgeFadeU, float edgeFadeV,
            float colorTexMode, float radialSoftEdge, float erodeRimGlow,
            VfxRamp ramp, float maskGain
    ) {}

    /** Snapshot of an external textured quad batch (e.g. upgraded {@code TexturedVfxRenderer}) rendered via {@code vfx_stylized}. */
    public record StylizedQuad(
            Identifier mainTexture,
            Identifier noiseTexture,
            VfxBlendMode blendMode,
            Vec3 a, Vec3 b, Vec3 c, Vec3 d,
            float u0, float v0, float u1, float v1,
            int argb,
            float dissolve,
            float hdrMultiplier,
            float scrollU, float scrollV,
            float edgeFadeU, float edgeFadeV,
            boolean colorTextureMode
    ) {}

    public record RenderSnapshot(
            Vec3 cameraEye,
            Quaternionf cameraRotation,
            float elapsedSeconds,
            List<LayerSnapshot> layers,
            List<StylizedQuad> externalQuads
    ) {}

    public record LayerSnapshot(
            VfxLayer layer,
            Vec3 worldOrigin,
            float yawRad,
            float pitchRad,
            float layerAgeSeconds,
            float normalizedAge,
            int instance
    ) {
        public LayerSnapshot(VfxLayer layer, Vec3 origin, float yaw, float pitch, float age, float phase) {
            this(layer, origin, yaw, pitch, age, phase, 0);
        }

        boolean sameEffect(LayerSnapshot other) {
            if (instance != 0 || other.instance != 0) return instance == other.instance;
            // Each frame-local submit loop shares one origin object, orientation and clock.
            return worldOrigin == other.worldOrigin && yawRad == other.yawRad && pitchRad == other.pitchRad
                    && layerAgeSeconds == other.layerAgeSeconds && normalizedAge == other.normalizedAge;
        }
    }

    private record Group(int first, int end, long vertices, double distanceSq) {}

    /** Select complete groups before separating blends. The transparency sorts still run afterwards. */
    static List<LayerSnapshot> selectLayers(List<LayerSnapshot> layers, Vec3 eye, int quadCount,
                                             int drawLimit, int vertexLimit) {
        long vertices = quadCount * 6L;
        for (var ls : layers) vertices += ls.layer().mesh().indexCount();
        // One draw per external quad is an upper bound. The normal path does not allocate groups.
        if (vertices <= vertexLimit && layers.size() + quadCount <= drawLimit) return layers;

        var groups = new ArrayList<Group>();
        var visible = new ArrayList<LayerSnapshot>(layers.size());
        float[] rgba = new float[4];
        for (int i = 0; i < layers.size();) {
            var first = layers.get(i);
            int begin = visible.size();
            long cost = 0;
            do {
                var ls = layers.get(i++);
                var layer = ls.layer();
                int count = layer.mesh().indexCount();
                float t = ls.normalizedAge();
                if (count > 0 && drawable(layer, t, layer.scaleX().evaluate(t), layer.scaleY().evaluate(t),
                        layer.scaleZ().evaluate(t), rgba)) {
                    visible.add(ls);
                    cost += count;
                }
            } while (i < layers.size() && first.sameEffect(layers.get(i)));
            if (begin < visible.size())
                groups.add(new Group(begin, visible.size(), cost, first.worldOrigin().distanceToSqr(eye)));
        }
        groups.sort(Comparator.comparingDouble(Group::distanceSq));
        var selected = new ArrayList<LayerSnapshot>(Math.min(drawLimit, visible.size()));
        for (Group group : groups) {
            if (group.vertices > vertexLimit || group.end - group.first > drawLimit - selected.size()) continue;
            for (int i = group.first; i < group.end; i++) selected.add(visible.get(i));
            vertexLimit -= (int) group.vertices;
            if (selected.size() == drawLimit || vertexLimit == 0) break;
        }
        return selected;
    }

    private static ByteBufferBuilder cpu;
    private static MappableRingBuffer vertexBuffer;
    private static MappableRingBuffer uniformBuffer;
    private static boolean pipelinesChecked;
    private static volatile boolean disabled;
    private static volatile boolean pendingReset;
    private static volatile boolean pendingClose;

    private VfxRenderer() {}

    public static boolean available() { return !disabled; }

    /** Pre-compiles stylized VFX shaders, allocates GPU vertex/uniform ring buffers, and uploads all VFX PNGs upfront. */
    public static void warmup() {
        if (disabled || !RenderSystem.isOnRenderThread() || RenderSystem.tryGetDevice() == null) return;
        try {
            if (pendingClose) { close(); pendingClose = false; }
            if (pendingReset) { resetInternal(); pendingReset = false; }
            ensureResources();
            VfxTextures.warmupAllPngs();
        } catch (RuntimeException failure) {
            LOG.warn("Deferred stylized VFX warmup until next resource reload", failure);
        }
    }

    public static void clear() {
        pendingReset = true;
        VfxTextures.invalidate();
        if (RenderSystem.isOnRenderThread() && RenderSystem.tryGetDevice() != null) {
            resetInternal();
            pendingReset = false;
        }
    }

    public static void close() {
        if (!RenderSystem.isOnRenderThread()) {
            pendingClose = true;
            return;
        }
        pendingClose = false;
        if (cpu != null) { cpu.close(); cpu = null; }
        if (vertexBuffer != null) { vertexBuffer.close(); vertexBuffer = null; }
        if (uniformBuffer != null) { uniformBuffer.close(); uniformBuffer = null; }
        pipelinesChecked = false;
    }

    private static void resetInternal() {
        if (cpu != null) cpu.clear();
        disabled = false;
        pipelinesChecked = false;
    }

    public static void render(RenderSnapshot snapshot, WorldRenderContext context) {
        if (pendingClose) { close(); pendingClose = false; }
        if (pendingReset) { resetInternal(); pendingReset = false; }
        if (disabled || snapshot == null || (snapshot.layers().isEmpty() && snapshot.externalQuads().isEmpty())) return;

        Minecraft mc = Minecraft.getInstance();
        var main = mc.getMainRenderTarget();
        GpuTextureView output = RenderSystem.outputColorTextureOverride != null
                ? RenderSystem.outputColorTextureOverride : main.getColorTextureView();
        GpuTextureView depth = RenderSystem.outputDepthTextureOverride != null
                ? RenderSystem.outputDepthTextureOverride : main.getDepthTextureView();
        if (output == null || depth == null || output.isClosed() || depth.isClosed()) return;
        if (output.getWidth(0) <= 0 || output.getHeight(0) <= 0) return;

        try {
            ensureResources();
            VfxTextures.ensureUploaded();

            Vec3 eye = snapshot.cameraEye();
            Quaternionf camRot = snapshot.cameraRotation();

            // Build sorted draw list: ALPHA_BLEND back-to-front first, then ADDITIVE.
            List<LayerSnapshot> alphaLayers = new ArrayList<>();
            List<LayerSnapshot> additiveLayers = new ArrayList<>();
            int additiveVertices = 0;
            for (LayerSnapshot ls : selectLayers(snapshot.layers(), eye, snapshot.externalQuads().size(),
                    MAX_DRAWS, MAX_VERTICES)) {
                if (ls.layer().blendMode() == VfxBlendMode.ALPHA_BLEND) alphaLayers.add(ls);
                else {
                    additiveLayers.add(ls);
                    additiveVertices += ls.layer().mesh().indexCount();
                }
            }
            Comparator<LayerSnapshot> farFirst = Comparator.<LayerSnapshot>comparingDouble(
                    l -> l.worldOrigin().distanceToSqr(eye)).reversed();
            alphaLayers.sort(farFirst);
            additiveLayers.sort(farFirst);

            List<StylizedQuad> alphaQuads = new ArrayList<>();
            List<StylizedQuad> additiveQuads = new ArrayList<>();
            for (StylizedQuad q : snapshot.externalQuads()) {
                if (q.blendMode() == VfxBlendMode.ALPHA_BLEND) alphaQuads.add(q);
                else additiveQuads.add(q);
            }

            BufferBuilder builder = new BufferBuilder(cpu, VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
            List<DrawCall> draws = new ArrayList<>(alphaLayers.size() + additiveLayers.size() + 16);
            int[] emittedVerts = {0};

            // Emit ALPHA_BLEND layers first (dark underlays, decals, smoke)
            for (LayerSnapshot ls : alphaLayers) {
                if (draws.size() >= MAX_DRAWS) break;
                emitLayer(builder, ls, eye, camRot, snapshot.elapsedSeconds(), emittedVerts, draws);
            }
            // An alpha quad batch cannot consume the space reserved for a selected additive core.
            emitExternalQuadBatches(builder, alphaQuads, eye, snapshot.elapsedSeconds(), emittedVerts, draws,
                    MAX_DRAWS - additiveLayers.size(), MAX_VERTICES - additiveVertices);

            // Emit ADDITIVE layers second (bright cores, beams, impact stars)
            for (LayerSnapshot ls : additiveLayers) {
                if (draws.size() >= MAX_DRAWS) break;
                emitLayer(builder, ls, eye, camRot, snapshot.elapsedSeconds(), emittedVerts, draws);
            }
            emitExternalQuadBatches(builder, additiveQuads, eye, snapshot.elapsedSeconds(), emittedVerts, draws,
                    MAX_DRAWS, MAX_VERTICES);

            if (draws.isEmpty() || emittedVerts[0] == 0) {
                cpu.clear();
                return;
            }

            // Pre-resolve every GpuTextureView BEFORE opening CommandEncoder (texture upload requires idle encoder).
            List<GpuTextureView> mainViews = new ArrayList<>(draws.size());
            List<GpuTextureView> noiseViews = new ArrayList<>(draws.size());
            for (DrawCall call : draws) {
                mainViews.add(VfxTextures.resolveView(call.mainTexture()));
                noiseViews.add(VfxTextures.resolveView(call.noiseTexture()));
            }

            try (MeshData mesh = builder.buildOrThrow()) {
                submitDraws(mesh, draws, mainViews, noiseViews, context, output, depth);
            }
            cpu.clear();
        } catch (RuntimeException failure) {
            disabled = true;
            LOG.error("Stylized VFX shader renderer disabled until resource reload", failure);
            close();
        }
    }

    private static boolean drawable(VfxLayer layer, float age, float sx, float sy, float sz, float[] rgba) {
        if (Math.abs(sx) < 1.0e-4F || Math.abs(sy) < 1.0e-4F || Math.abs(sz) < 1.0e-4F) return false;
        layer.colorGradient().evaluate(age, rgba);
        rgba[3] *= layer.opacity().evaluate(age);
        return rgba[3] >= 0.005F;
    }

    private static void emitLayer(BufferBuilder builder, LayerSnapshot ls, Vec3 eye, Quaternionf camRot,
                                  float globalTime, int[] emittedVerts, List<DrawCall> draws) {
        VfxLayer layer = ls.layer();
        VfxMesh mesh = layer.mesh();
        int idxCount = mesh.indexCount();
        if (idxCount == 0 || emittedVerts[0] + idxCount > MAX_VERTICES) return;

        float normAge = ls.normalizedAge();
        float sx = layer.scaleX().evaluate(normAge);
        float sy = layer.scaleY().evaluate(normAge);
        float sz = layer.scaleZ().evaluate(normAge);
        float[] rgba = new float[4];
        if (!drawable(layer, normAge, sx, sy, sz, rgba)) return;

        int argb = (Math.clamp(Math.round(rgba[3] * 255.0F), 0, 255) << 24)
                | (Math.clamp(Math.round(rgba[0] * 255.0F), 0, 255) << 16)
                | (Math.clamp(Math.round(rgba[1] * 255.0F), 0, 255) << 8)
                | Math.clamp(Math.round(rgba[2] * 255.0F), 0, 255);

        // Compute instance world transform (relative to camera eye)
        Matrix4f model = new Matrix4f();
        Vec3 relOrigin = ls.worldOrigin().subtract(eye);
        // Keep the flash projected on the impact center while clearing the victim's body.
        // Retain depth testing and cap the offset when the camera is very close.
        if (layer.cameraPull() > 0 && layer.billboard()) {
            double distance = relOrigin.length();
            if (distance > 0) relOrigin = relOrigin.scale(1 - Math.min(.25, layer.cameraPull() / distance));
        }
        model.translate((float) relOrigin.x, (float) relOrigin.y, (float) relOrigin.z);

        // Rotate local offset by instance yaw/pitch
        Quaternionf instRot = new Quaternionf().rotateY(ls.yawRad()).rotateX(ls.pitchRad());
        Vec3 locOff = layer.positionAt(normAge);
        if (locOff.lengthSqr() > 1.0e-7) {
            Vector3f rotatedOff = new Vector3f((float) locOff.x, (float) locOff.y, (float) locOff.z).rotate(instRot);
            model.translate(rotatedOff.x, rotatedOff.y, rotatedOff.z);
        }

        float degrees = layer.turn().evaluate(normAge);
        if (Math.abs(layer.spinDegPerSec()) > 1.0e-3F) {
            degrees += layer.spinDegPerSec() * ls.layerAgeSeconds();
        }
        float spin = (float) Math.toRadians(degrees);
        if (layer.billboard()) {
            model.rotate(camRot);
            if (spin != 0.0F) model.rotateZ(spin);
            Vec3 rDeg = layer.localRotationDeg();
            if (Math.abs(rDeg.z) > 1.0e-3) model.rotateZ((float) Math.toRadians(rDeg.z));
        } else {
            model.rotate(instRot);
            Vec3 rDeg = layer.localRotationDeg();
            if (Math.abs(rDeg.y) > 1.0e-3) model.rotateY((float) Math.toRadians(rDeg.y));
            if (Math.abs(rDeg.x) > 1.0e-3) model.rotateX((float) Math.toRadians(rDeg.x));
            if (Math.abs(rDeg.z) > 1.0e-3) model.rotateZ((float) Math.toRadians(rDeg.z));
            if (spin != 0.0F) {
                if (dev.mobarena.fullmod.vfx.mesh.VfxSurface.isAxialZ(mesh)) {
                    model.rotateZ(spin);
                } else {
                    model.rotateY(spin);
                }
            }
        }
        model.scale(sx, sy, sz);

        int startVert = emittedVerts[0];
        Vector3f tmp = new Vector3f();
        for (int i = 0; i < idxCount; i++) {
            VfxMesh.Vertex v = mesh.vertex(mesh.index(i));
            tmp.set(v.x(), v.y(), v.z()).mulPosition(model);
            builder.addVertex(tmp.x, tmp.y, tmp.z).setUv(v.u(), v.v()).setColor(argb);
        }
        emittedVerts[0] += idxCount;

        float dissolve = Math.clamp(layer.dissolveCurve().evaluate(normAge), 0.0F, 1.0F);
        draws.add(new DrawCall(
                layer.blendMode(),
                layer.mainTexture(),
                layer.noiseTexture(),
                startVert,
                idxCount,
                ls.worldOrigin().distanceToSqr(eye),
                layer.ramp() == null ? globalTime : ls.layerAgeSeconds(),
                dissolve,
                layer.dissolveSoftness(),
                layer.hdrMultiplier(),
                layer.mainScrollU(), layer.mainScrollV(),
                layer.noiseScrollU(), layer.noiseScrollV(),
                layer.uvTileU(), layer.uvTileV(),
                layer.edgeFadeU(), layer.edgeFadeV(),
                layer.invertMask() ? -1.0F : layer.colorTextureMode() ? 1.0F : 0.0F,
                layer.radialSoftEdge(),
                layer.erodeRimGlow(),
                layer.ramp(), layer.maskGain()
        ));
    }

    private static void emitExternalQuadBatches(BufferBuilder builder, List<StylizedQuad> quads, Vec3 eye,
                                                float globalTime, int[] emittedVerts, List<DrawCall> draws,
                                                int drawLimit, int vertexLimit) {
        if (quads.isEmpty()) return;
        // Group consecutive compatible quads into a single draw call to minimize state switches
        int i = 0;
        while (i < quads.size() && draws.size() < drawLimit) {
            StylizedQuad first = quads.get(i);
            int startVert = emittedVerts[0];
            int count = 0;
            while (i < quads.size() && emittedVerts[0] + 6 <= vertexLimit) {
                StylizedQuad q = quads.get(i);
                if (!compatibleQuad(first, q)) break;
                putTriangleQuad(builder, q, eye);
                emittedVerts[0] += 6;
                count += 6;
                i++;
            }
            if (count > 0) {
                draws.add(new DrawCall(
                        first.blendMode(),
                        first.mainTexture(),
                        first.noiseTexture() != null ? first.noiseTexture() : VfxTextures.NOISE_PERLIN,
                        startVert,
                        count,
                        first.a().distanceToSqr(eye),
                        globalTime,
                        first.dissolve(),
                        0.12F,
                        first.hdrMultiplier(),
                        first.scrollU(), first.scrollV(),
                        first.scrollU() * 0.6F, first.scrollV() * 0.8F,
                        1.0F, 1.0F,
                        first.edgeFadeU(), first.edgeFadeV(),
                        first.colorTextureMode() ? 1.0F : 0.0F,
                        0.0F,
                        0.35F,
                        null, 1.0F
                ));
            } else {
                break;
            }
        }
    }

    private static boolean compatibleQuad(StylizedQuad a, StylizedQuad b) {
        return a.blendMode() == b.blendMode()
                && a.mainTexture().equals(b.mainTexture())
                && a.colorTextureMode() == b.colorTextureMode()
                && Math.abs(a.dissolve() - b.dissolve()) < 0.01F
                && Math.abs(a.hdrMultiplier() - b.hdrMultiplier()) < 0.05F
                && Math.abs(a.scrollU() - b.scrollU()) < 0.01F
                && Math.abs(a.scrollV() - b.scrollV()) < 0.01F
                && Math.abs(a.edgeFadeU() - b.edgeFadeU()) < 0.01F
                && Math.abs(a.edgeFadeV() - b.edgeFadeV()) < 0.01F;
    }

    private static void putTriangleQuad(BufferBuilder builder, StylizedQuad q, Vec3 eye) {
        float ax = (float) (q.a().x - eye.x), ay = (float) (q.a().y - eye.y), az = (float) (q.a().z - eye.z);
        float bx = (float) (q.b().x - eye.x), by = (float) (q.b().y - eye.y), bz = (float) (q.b().z - eye.z);
        float cx = (float) (q.c().x - eye.x), cy = (float) (q.c().y - eye.y), cz = (float) (q.c().z - eye.z);
        float dx = (float) (q.d().x - eye.x), dy = (float) (q.d().y - eye.y), dz = (float) (q.d().z - eye.z);
        int argb = q.argb();
        // Triangle 1: a, b, c
        builder.addVertex(ax, ay, az).setUv(q.u0(), q.v0()).setColor(argb);
        builder.addVertex(bx, by, bz).setUv(q.u1(), q.v0()).setColor(argb);
        builder.addVertex(cx, cy, cz).setUv(q.u1(), q.v1()).setColor(argb);
        // Triangle 2: a, c, d
        builder.addVertex(ax, ay, az).setUv(q.u0(), q.v0()).setColor(argb);
        builder.addVertex(cx, cy, cz).setUv(q.u1(), q.v1()).setColor(argb);
        builder.addVertex(dx, dy, dz).setUv(q.u0(), q.v1()).setColor(argb);
    }

    private static void putRampColor(ByteBuffer buf, int offset, int rgb) {
        buf.putFloat(offset, ((rgb >>> 16) & 255) / 255.0F);
        buf.putFloat(offset + 4, ((rgb >>> 8) & 255) / 255.0F);
        buf.putFloat(offset + 8, (rgb & 255) / 255.0F);
    }

    private static void submitDraws(MeshData mesh, List<DrawCall> draws,
                                    List<GpuTextureView> mainViews, List<GpuTextureView> noiseViews,
                                    WorldRenderContext context, GpuTextureView output, GpuTextureView depth) {
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        // Upload packed vertex buffer
        int vBytes = mesh.vertexBuffer().remaining();
        try (GpuBuffer.MappedView view = encoder.mapBuffer(vertexBuffer.currentBuffer().slice(0, vBytes), false, true)) {
            view.data().put(mesh.vertexBuffer());
        }
        // Upload all per-draw UBO blocks in one mapped write (256-byte stride)
        int totalUboBytes = draws.size() * UBO_STRIDE;
        try (GpuBuffer.MappedView view = encoder.mapBuffer(uniformBuffer.currentBuffer().slice(0, totalUboBytes), false, true)) {
            var buf = view.data().order(ByteOrder.nativeOrder());
            for (int i = 0; i < draws.size(); i++) {
                DrawCall d = draws.get(i);
                int off = i * UBO_STRIDE;
                // vec4 uTimeDissolveHdr
                buf.putFloat(off, d.uTime());
                buf.putFloat(off + 4, d.uDissolve());
                buf.putFloat(off + 8, d.uDissolveSoftness());
                buf.putFloat(off + 12, d.uHdrMultiplier());
                // vec4 uUvScroll
                buf.putFloat(off + 16, d.mainScrollU());
                buf.putFloat(off + 20, d.mainScrollV());
                buf.putFloat(off + 24, d.noiseScrollU());
                buf.putFloat(off + 28, d.noiseScrollV());
                // vec4 uUvTilingEdgeFade
                buf.putFloat(off + 32, d.uvTileU());
                buf.putFloat(off + 36, d.uvTileV());
                buf.putFloat(off + 40, d.edgeFadeU());
                buf.putFloat(off + 44, d.edgeFadeV());
                // vec4 uFlags
                buf.putFloat(off + 48, d.colorTexMode());
                buf.putFloat(off + 52, d.radialSoftEdge());
                buf.putFloat(off + 56, d.erodeRimGlow());
                VfxRamp ramp = d.ramp();
                buf.putFloat(off + 60, ramp == null ? 0.0F : ramp.threshold());
                if (ramp != null) {
                    putRampColor(buf, off + 64, ramp.shadow());
                    buf.putFloat(off + 76, d.maskGain() - 1.0F);
                    putRampColor(buf, off + 80, ramp.body());
                    putRampColor(buf, off + 96, ramp.highlight());
                }
            }
        }

        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(context.matrices().last().pose());
        GpuBufferSlice transform = RenderSystem.getDynamicUniforms().writeTransform(
                modelView, new Vector4f(1, 1, 1, 1), new Vector3f(), new Matrix4f());

        var repeatSampler = RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR);
        GpuBuffer uboBuf = uniformBuffer.currentBuffer();
        GpuBuffer vboBuf = vertexBuffer.currentBuffer();

        try (RenderPass pass = encoder.createRenderPass(() -> "MobArena Stylized VFX", output,
                OptionalInt.empty(), depth, OptionalDouble.empty())) {
            RenderPipeline activePipeline = null;
            for (int i = 0; i < draws.size(); i++) {
                DrawCall d = draws.get(i);
                RenderPipeline target = d.blendMode() == VfxBlendMode.ADDITIVE
                        ? VfxShaders.VFX_ADDITIVE : VfxShaders.VFX_ALPHA_BLEND;
                if (target != activePipeline) {
                    pass.setPipeline(target);
                    RenderSystem.bindDefaultUniforms(pass);
                    pass.setUniform("DynamicTransforms", transform);
                    pass.setVertexBuffer(0, vboBuf);
                    activePipeline = target;
                }
                pass.setUniform("VfxParams", uboBuf.slice(i * UBO_STRIDE, UBO_SIZE));
                pass.bindTexture("Sampler0", mainViews.get(i), repeatSampler);
                pass.bindTexture("Sampler1", noiseViews.get(i), repeatSampler);
                pass.draw(d.firstVertex(), d.vertexCount());
            }
        }

        vertexBuffer.rotate();
        uniformBuffer.rotate();
    }

    private static void ensureResources() {
        if (!pipelinesChecked) {
            for (RenderPipeline p : new RenderPipeline[]{VfxShaders.VFX_ADDITIVE, VfxShaders.VFX_ALPHA_BLEND}) {
                if (!RenderSystem.getDevice().precompilePipeline(p).isValid()) {
                    throw new IllegalStateException("Stylized VFX pipeline failed to compile: " + p.getLocation());
                }
            }
            pipelinesChecked = true;
        }
        if (cpu == null) {
            cpu = new ByteBufferBuilder(VERTEX_BYTES, VERTEX_BYTES);
            vertexBuffer = new MappableRingBuffer(() -> "MobArena stylized VFX vertices",
                    GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_MAP_WRITE, VERTEX_BYTES);
            uniformBuffer = new MappableRingBuffer(() -> "MobArena stylized VFX uniforms",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, MAX_DRAWS * UBO_STRIDE);
        }
    }
}
