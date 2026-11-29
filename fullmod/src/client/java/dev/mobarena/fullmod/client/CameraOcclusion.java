package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mobarena.fullmod.client.mixin.CombatPipelineAccess;
import net.fabricmc.fabric.api.client.rendering.v1.InvalidateRenderStateCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Local terrain/cursor presentation. No block state, mesh, actor visibility or server combat rule is changed. */
public final class CameraOcclusion {
    private static final Logger LOG = LoggerFactory.getLogger("MobArena/CameraOcclusion");
    private static final int MAX_CELLS = 128;
    private static final float ROOF_RADIUS = 1.65f;
    // Four header vec4s followed by the bounded block-center array (std140).
    private static final int UNIFORM_BYTES = (4 + MAX_CELLS) * 16;
    private static final Set<BlockPos> CELLS = new LinkedHashSet<>();
    private static final Map<BlockPos, BlockState> MASK_STATES = new HashMap<>();
    private static MappableRingBuffer uniform;
    private static GpuBufferSlice frameUniform;
    private static Vec3 eye = Vec3.ZERO, focus = Vec3.ZERO;
    private static long revision, uploadedRevision = -1;
    private static long renderFrame, maskFrame = -1;
    private static long boundRevision = -1;
    private static int terrainBindings;
    private static ClientLevel maskWorld;
    private static Entity maskPlayer;
    private static boolean registered, checked, disabled, graphCutaway, uniformUsed;
    private static volatile boolean invalidated;

    private CameraOcclusion() {}

    public static void init() {
        if (registered) return;
        registered = true;
        Pipelines.COPIES.size();
        InvalidateRenderStateCallback.EVENT.register(() -> invalidated = true);
    }

    public static void reset() {
        CELLS.clear();
        MASK_STATES.clear();
        frameUniform = null;
        maskFrame = -1;
        maskWorld = null;
        maskPlayer = null;
        revision++;
    }

    /** A duration/partial tick is not a frame identity; start a fresh render scope explicitly. */
    public static void beginFrame() { renderFrame++; terrainBindings = 0; }

    /** Resolve eight near-plane rays; roofs may fade, but walls always shorten the camera. */
    public static Vec3 resolve(Minecraft client, Vec3 pivot, Vec3 intended, float partialTick) {
        // Fence the PREVIOUS frame's draws, not merely this frame's upload.
        // The current slice remains unchanged across every terrain group in a frame.
        if (uniformUsed && uniform != null) { uniform.rotate(); uniformUsed = false; }
        reset();
        if (!MobaCamera.active() || client.level == null || client.player == null) return intended;
        if (invalidated) {
            invalidated = false;
            if (uniform != null) { uniform.close(); uniform = null; }
            checked = disabled = false;
        }
        boolean cutaway = available();
        Vec3 delta = intended.subtract(pivot);
        double distance = delta.length();
        if (distance < .001) return pivot;
        Vec3 direction = delta.scale(1 / distance);
        // Use the controlled actor, even when the unlocked camera has panned elsewhere.
        Vec3 actor = client.player.getPosition(partialTick);
        double roofFloor = actor.y + client.player.getBbHeight() + .25;
        Map<BlockPos, Boolean> overhead = new HashMap<>();
        double safe = distance;
        for (int i = 0; i < 8; i++) {
            Vec3 offset = new Vec3((i & 1) == 0 ? -.1 : .1,
                    (i & 2) == 0 ? -.1 : .1, (i & 4) == 0 ? -.1 : .1);
            Vec3 start = pivot.add(offset), end = intended.add(offset), from = start;
            for (int layer = 0; layer < 32; layer++) {
                var hit = client.level.clip(new ClipContext(from, end, ClipContext.Block.VISUAL,
                        ClipContext.Fluid.NONE, client.player));
                if (hit.getType() == HitResult.Type.MISS) break;
                BlockPos cell = hit.getBlockPos();
                if (ClientTerrain.isSkillObstacle(cell)) {
                    double exit = exitDistance(from, direction, cell);
                    if (!Double.isFinite(exit) || exit < 0) break;
                    from = from.add(direction.scale(exit + .002));
                    if (from.subtract(start).dot(direction) >= distance) break;
                    continue;
                }
                boolean roof = cutaway && overhead.computeIfAbsent(cell,
                        key -> overhead(client, key, roofFloor));
                if (!roof) {
                    safe = Math.min(safe, Math.max(0, hit.getLocation().subtract(start).dot(direction) - .12));
                    break;
                }
                // The center ray is expanded only to neighboring overhead cells, never entire sections.
                collect(client, cell, roofFloor, overhead);
                if (!CELLS.contains(cell)) {
                    safe = Math.min(safe, Math.max(0, hit.getLocation().subtract(start).dot(direction) - .12));
                    break;
                }
                double exit = exitDistance(from, direction, cell);
                if (!Double.isFinite(exit) || exit < 0) break;
                from = from.add(direction.scale(exit + .002));
                if (from.subtract(start).dot(direction) >= distance) break;
                if (layer == 31) safe = Math.min(safe, Math.max(0, from.subtract(start).dot(direction) - .12));
            }
        }
        Vec3 resolved = pivot.add(direction.scale(safe));
        // A roof between the intended camera and the actor needs a cutaway even with camera pan.
        if (cutaway) {
            Vec3 chest = actor.add(0, Math.min(client.player.getBbHeight() * .65, 1.4), 0);
            Vec3 ray = resolved.subtract(chest);
            double length = ray.length();
            if (length > .001) {
                Vec3 step = ray.scale(1 / length);
                for (double t = .25; t < Math.min(length, 48); t += .45)
                    collect(client, BlockPos.containing(chest.add(step.scale(t))), roofFloor, overhead);
            }
            eye = resolved;
            focus = chest;
            // Cells behind the actual camera cannot be involved in the cutaway.
            CELLS.removeIf(cell -> Vec3.atCenterOf(cell).subtract(pivot).dot(direction) > safeDistance(pivot, resolved) + 1.5);
            for (BlockPos cell : CELLS) MASK_STATES.put(cell, client.level.getBlockState(cell));
            maskFrame = renderFrame;
            maskWorld = client.level;
            maskPlayer = client.player;
        }
        // Camera.setup precedes LevelRenderer's render passes. Map/upload here, never from bind().
        // A failed upload disables cutaway and resolves the same camera again against solid roofs.
        if (!prepareFrame()) return resolve(client, pivot, intended, partialTick);
        return resolved;
    }

    private static boolean prepareFrame() {
        if (!cutting()) return true;
        try {
            upload();
            return true;
        } catch (RuntimeException failure) {
            fail(failure);
            return false;
        }
    }

    /** Read-only diagnostics for the native acceptance fixture; no GPU commands, UI or network work. */
    public record Snapshot(boolean active, boolean enabled, boolean disabled, boolean cutting, int cells,
                           long maskFrame, long renderFrame, long uploadedRevision, long revision,
                           boolean uniformActive, boolean ready, int terrainBindings, long boundRevision) {}

    public static Snapshot snapshot() {
        boolean present = frameUniform != null;
        return new Snapshot(MobaCamera.active(), checked && !disabled && !invalidated, disabled, cutting(),
                CELLS.size(), maskFrame, renderFrame, uploadedRevision, revision, present,
                cutting() && present && uploadedRevision == revision, terrainBindings, boundRevision);
    }

    /**
     * Project through the displayed roof opening only. Native collider/interaction shapes still
     * decide the first remaining hit; gameplay rays and camera wall collision never call this helper.
     */
    public static BlockHitResult clipCursor(Minecraft client, Vec3 from, Vec3 to) {
        if (client.level == null || client.player == null) return cursorMiss(from, to);
        var context = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player);
        var camera = client.gameRenderer.getMainCamera();
        if (!cutting() || client.level != maskWorld || client.player != maskPlayer
                || !camera.isInitialized() || !camera.isDetached() || camera.entity() != client.player
                || from.distanceToSqr(eye) > 1.0e-10 || camera.position().distanceToSqr(eye) > 1.0e-10
                || !Double.isFinite(from.lengthSqr()) || !Double.isFinite(to.lengthSqr())
                || from.distanceToSqr(to) > 96 * 96 + .001) return client.level.clip(context);
        return BlockGetter.traverseBlocks(from, to, context, (ray, cell) -> {
            var state = client.level.getBlockState(cell);
            var shape = ray.getBlockShape(state, client.level, cell);
            BlockHitResult hit = client.level.clipWithInteractionOverride(from, to, cell, shape, state);
            if (hit == null || cursorOpening(client, cell, state, shape, hit.getLocation(), from, to)) return null;
            return hit;
        }, ray -> cursorMiss(from, to));
    }

    private static BlockHitResult cursorMiss(Vec3 from, Vec3 to) {
        Vec3 backwards = from.subtract(to);
        return BlockHitResult.miss(to, Direction.getApproximateNearest(backwards.x, backwards.y, backwards.z), BlockPos.containing(to));
    }

    private static boolean cursorOpening(Minecraft client, BlockPos cell, BlockState state, VoxelShape shape, Vec3 hit, Vec3 from, Vec3 to) {
        if (!CELLS.contains(cell) || MASK_STATES.get(cell) != state || !client.level.hasChunkAt(cell)
                || !CombatVisibility.region(client, hit)) return false;
        // The shader masks only the cell volume. Extended shapes outside that volume stay collidable.
        AABB localBounds = shape.bounds();
        if (localBounds.minX < 0 || localBounds.minY < 0 || localBounds.minZ < 0
                || localBounds.maxX > 1 || localBounds.maxY > 1 || localBounds.maxZ > 1) return false;
        AABB bounds = new AABB(cell).inflate(.00001);
        if (!bounds.contains(hit)) return false;
        Vec3 entry = bounds.clip(from, to).orElse(bounds.contains(from) ? from : null);
        Vec3 exit = bounds.clip(to, from).orElse(bounds.contains(to) ? to : null);
        // A capsule is convex: both endpoints inside its clear core guarantee the entire traversed
        // cell is faded. Testing only the first hit could skip an opaque far face at the feather edge.
        return entry != null && exit != null && insideOpening(entry) && insideOpening(exit);
    }

    private static boolean insideOpening(Vec3 point) {
        Vec3 axis = focus.subtract(eye), relative = point.subtract(eye);
        double t = Math.clamp(relative.dot(axis) / Math.max(axis.lengthSqr(), .0001), 0, 1);
        double core = ROOF_RADIUS * .72 - .002;
        return relative.subtract(axis.scale(t)).lengthSqr() < core * core;
    }

    private static double safeDistance(Vec3 pivot, Vec3 resolved) { return pivot.distanceTo(resolved); }

    private static double exitDistance(Vec3 from, Vec3 direction, BlockPos cell) {
        double x = direction.x > 0 ? (cell.getX() + 1 - from.x) / direction.x
                : direction.x < 0 ? (cell.getX() - from.x) / direction.x : Double.POSITIVE_INFINITY;
        double y = direction.y > 0 ? (cell.getY() + 1 - from.y) / direction.y
                : direction.y < 0 ? (cell.getY() - from.y) / direction.y : Double.POSITIVE_INFINITY;
        double z = direction.z > 0 ? (cell.getZ() + 1 - from.z) / direction.z
                : direction.z < 0 ? (cell.getZ() - from.z) / direction.z : Double.POSITIVE_INFINITY;
        return Math.min(x, Math.min(y, z));
    }

    private static void collect(Minecraft client, BlockPos center, double floor, Map<BlockPos, Boolean> cache) {
        for (int x = -1; x <= 1 && CELLS.size() < MAX_CELLS; x++)
            for (int z = -1; z <= 1 && CELLS.size() < MAX_CELLS; z++) {
                BlockPos cell = center.offset(x, 0, z);
                if (cache.computeIfAbsent(cell, key -> overhead(client, key, floor))) CELLS.add(cell);
            }
    }

    private static boolean overhead(Minecraft client, BlockPos cell, double floor) {
        if (cell.getY() < floor || !client.level.hasChunkAt(cell)) return false;
        var state = client.level.getBlockState(cell);
        if (state.isAir() || state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) return false;
        if (state.is(BlockTags.LEAVES)) return true;
        // A wall/pillar reaches down through this height. A roof has open space beneath its cap.
        int bottom = (int)Math.floor(floor);
        for (int y = cell.getY() - 1; y >= bottom && y >= cell.getY() - 12; y--) {
            BlockPos below = new BlockPos(cell.getX(), y, cell.getZ());
            if (!client.level.hasChunkAt(below)) return false;
            if (client.level.getBlockState(below).getCollisionShape(client.level, below).isEmpty()) return true;
        }
        return false;
    }

    public static boolean cutting() {
        return MobaCamera.active() && !disabled && !invalidated && maskFrame == renderFrame && !CELLS.isEmpty();
    }

    /** Recompute connectivity on mode transitions only, never rebuild a section mesh. */
    public static boolean smartCull(boolean vanilla) {
        boolean next = cutting();
        if (graphCutaway != next) {
            graphCutaway = next;
            Minecraft.getInstance().levelRenderer.getSectionOcclusionGraph().invalidate();
        }
        return vanilla && !next;
    }

    /** Called only at the terrain render-pass pipeline binding; entity/private-mark passes are untouched. */
    public static void bind(RenderPass pass, RenderPipeline original) {
        RenderPipeline replacement = cutting() ? Pipelines.COPIES.get(original) : null;
        if (replacement == null) { pass.setPipeline(original); return; }
        try {
            if (frameUniform == null || uploadedRevision != revision)
                throw new IllegalStateException("Roof uniform was not prepared before the terrain pass");
            // This method runs INSIDE a vanilla render pass: only existing resources may be bound.
            pass.setPipeline(replacement);
            pass.setUniform("MobaRoof", frameUniform);
            terrainBindings++;
            boundRevision = revision;
        } catch (RuntimeException failure) {
            fail(failure);
            pass.setPipeline(original);
        }
    }

    private static boolean available() {
        if (disabled) return false;
        try {
            if (!checked) {
                for (RenderPipeline pipeline : Pipelines.COPIES.values())
                    if (!RenderSystem.getDevice().precompilePipeline(pipeline).isValid())
                        throw new IllegalStateException("Roof shader failed: " + pipeline.getLocation());
                checked = true;
            }
            return true;
        } catch (RuntimeException failure) { fail(failure); return false; }
    }

    private static void fail(RuntimeException failure) {
        disabled = true;
        reset();
        LOG.warn("MOBA roof cutaway disabled until resource reload; solid camera collision remains active", failure);
    }

    private static void upload() {
        if (uploadedRevision == revision && frameUniform != null) return;
        if (uniform == null) uniform = new MappableRingBuffer(() -> "MobArena camera roof cells",
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, UNIFORM_BYTES);
        var buffer = uniform.currentBuffer();
        try (GpuBuffer.MappedView view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(buffer, false, true)) {
            var bytes = view.data().order(ByteOrder.nativeOrder());
            for (int i = 0; i < UNIFORM_BYTES; i += 4) bytes.putFloat(i, 0);
            Vec3 localFocus = focus.subtract(eye);
            bytes.putFloat(0, (float)localFocus.x); bytes.putFloat(4, (float)localFocus.y);
            bytes.putFloat(8, (float)localFocus.z); bytes.putFloat(12, CELLS.size());
            double minX = Double.POSITIVE_INFINITY, minY = minX, minZ = minX;
            double maxX = Double.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;
            int index = 64;
            for (BlockPos cell : CELLS) {
                Vec3 p = Vec3.atCenterOf(cell).subtract(eye);
                bytes.putFloat(index, (float)p.x); bytes.putFloat(index + 4, (float)p.y);
                bytes.putFloat(index + 8, (float)p.z); index += 16;
                minX = Math.min(minX, p.x - .51); minY = Math.min(minY, p.y - .51); minZ = Math.min(minZ, p.z - .51);
                maxX = Math.max(maxX, p.x + .51); maxY = Math.max(maxY, p.y + .51); maxZ = Math.max(maxZ, p.z + .51);
            }
            bytes.putFloat(16, (float)minX); bytes.putFloat(20, (float)minY); bytes.putFloat(24, (float)minZ);
            bytes.putFloat(32, (float)maxX); bytes.putFloat(36, (float)maxY); bytes.putFloat(40, (float)maxZ);
            bytes.putFloat(48, ROOF_RADIUS); bytes.putFloat(52, .14f);
        }
        frameUniform = buffer.slice();
        uniformUsed = true;
        uploadedRevision = revision;
    }

    private static final class Pipelines {
        static final Map<RenderPipeline, RenderPipeline> COPIES = Map.of(
                RenderPipelines.SOLID_TERRAIN, copy(RenderPipelines.SOLID_TERRAIN, "solid"),
                RenderPipelines.CUTOUT_TERRAIN, copy(RenderPipelines.CUTOUT_TERRAIN, "cutout"),
                RenderPipelines.TRANSLUCENT_TERRAIN, copy(RenderPipelines.TRANSLUCENT_TERRAIN, "translucent"),
                RenderPipelines.TRIPWIRE_TERRAIN, copy(RenderPipelines.TRIPWIRE_TERRAIN, "tripwire"));

        private static RenderPipeline copy(RenderPipeline original, String name) {
            var shader = Identifier.fromNamespaceAndPath("mobarena", "core/camera_roof");
            var builder = RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath("mobarena", "pipeline/camera_roof_" + name))
                    .withVertexShader(shader).withFragmentShader(shader)
                    .withVertexFormat(original.getVertexFormat(), original.getVertexFormatMode())
                    .withDepthTestFunction(original.getDepthTestFunction()).withDepthWrite(original.isWriteDepth())
                    .withColorWrite(original.isWriteColor(), original.isWriteAlpha()).withCull(original.isCull())
                    .withPolygonMode(original.getPolygonMode()).withColorLogic(original.getColorLogic())
                    .withDepthBias(original.getDepthBiasScaleFactor(), original.getDepthBiasConstant())
                    .withUniform("MobaRoof", UniformType.UNIFORM_BUFFER);
            original.getBlendFunction().ifPresentOrElse(builder::withBlend, builder::withoutBlend);
            for (String sampler : original.getSamplers()) builder.withSampler(sampler);
            for (var value : original.getUniforms()) {
                if (value.type() == UniformType.TEXEL_BUFFER) builder.withUniform(value.name(), value.type(), value.textureFormat());
                else builder.withUniform(value.name(), value.type());
            }
            for (String flag : original.getShaderDefines().flags()) builder.withShaderDefine(flag);
            original.getShaderDefines().values().forEach((key, value) -> builder.withShaderDefine(key, Float.parseFloat(value)));
            return CombatPipelineAccess.mobarena$register(builder.build());
        }
    }
}
