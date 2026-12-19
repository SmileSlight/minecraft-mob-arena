package dev.mobarena.fullmod.visual;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mobarena.fullmod.client.CameraOcclusion;
import dev.mobarena.fullmod.client.ClientMatchMap;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.client.MatchFog;
import dev.mobarena.fullmod.client.MobaCamera;
import dev.mobarena.fullmod.client.mixin.CombatPipelineAccess;
import dev.mobarena.fullmod.match.MatchMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Project the model's baked top colours onto the same voxel caps as the physical map.
 * Each patch is horizontal. Neither empty space nor a change of height can be bridged.
 */
public final class MatchSurfaceArt {
    private static final int HALF = MatchMap.HALF, WIDTH = 2 * HALF + 1, TILE = 16;
    private static final int EMPTY = -128;
    // Above the actual block and behind the world-space cast previews, decals and fog.
    private static final float LIFT = .009f;
    private static final RenderStateDataKey<Frame> FRAME = RenderStateDataKey.create();
    private static final Frame INACTIVE = new Frame(null, List.of(), null, false);
    private static Material rift, abyss;
    private static Surface cached;

    private record Material(RenderType overhead, RenderType normal) {}
    private record Patch(int x0, int z0, int x1, int z1, int height) {}
    private record Tile(AABB bounds, Patch[] patches) {}
    private record Surface(MatchMap map, List<Tile> tiles, Material material) {}
    private record Frame(Surface surface, List<Tile> visible, Vec3 focus, boolean overhead) {}

    private MatchSurfaceArt() {}

    public static void init() {
        if (rift != null) return;
        // Consistent baked colour under the tactical camera, even at minimum vanilla view distance.
        var pipeline = CombatPipelineAccess.mobarena$register(RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("mobarena", "pipeline/map_surface"))
                .withVertexShader("core/position_tex_color").withFragmentShader("core/position_tex_color")
                .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
                .withUniform("Projection", UniformType.UNIFORM_BUFFER)
                .withSampler("Sampler0")
                .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
                .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
                .withDepthWrite(true).withCull(true).withoutBlend().build());
        rift = material(pipeline, "rift");
        abyss = material(pipeline, "abyss");
        WorldRenderEvents.END_EXTRACTION.register(MatchSurfaceArt::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(MatchSurfaceArt::render);
    }

    private static Material material(RenderPipeline pipeline, String key) {
        var texture = Identifier.fromNamespaceAndPath("mobarena", "textures/maps/" + key + ".png");
        var layer = RenderSetup.builder(pipeline)
                .withTexture("Sampler0", texture, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
                .createRenderSetup();
        // First-person view keeps vanilla light and distance fog.
        return new Material(RenderType.create("mobarena_surface_" + key, layer), RenderTypes.entityCutout(texture));
    }

    private static Surface bake(MatchMap map) {
        var tiles = new ArrayList<Tile>();
        var model = map.voxels();
        int[] caps = new int[TILE * TILE];
        for (int z = -HALF; z <= HALF; z += TILE) for (int x = -HALF; x <= HALF; x += TILE) {
            int w = Math.min(TILE, HALF + 1 - x), d = Math.min(TILE, HALF + 1 - z);
            int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
            for (int row = 0; row < d; row++) for (int col = 0; col < w; col++) {
                int dx = x + col, dz = z + row;
                int h = model.painted(dx, dz) ? model.height(dx, dz) : EMPTY;
                caps[row * TILE + col] = h;
                if (h == EMPTY) continue;
                low = Math.min(low, h);
                high = Math.max(high, h);
            }
            if (high < low) continue;
            int wx = map.centerX() + x, wz = map.centerZ() + z;
            var box = new AABB(wx, map.groundY() + low, wz, wx + w, map.groundY() + high + .02, wz + d);
            tiles.add(new Tile(box, merge(caps, x, z, w, d)));
        }
        return new Surface(map, List.copyOf(tiles), map.singleLane() ? abyss : rift);
    }

    // Consume identical runs once at map change. The flat bridge and roads need few draws.
    private static Patch[] merge(int[] caps, int x, int z, int width, int depth) {
        var patches = new ArrayList<Patch>();
        for (int row = 0; row < depth; row++) for (int col = 0; col < width;) {
            int h = caps[row * TILE + col];
            if (h == EMPTY) { col++; continue; }
            int end = col + 1;
            while (end < width && caps[row * TILE + end] == h) end++;
            int next = row + 1;
            rows: while (next < depth) {
                for (int i = col; i < end; i++) if (caps[next * TILE + i] != h) break rows;
                Arrays.fill(caps, next * TILE + col, next * TILE + end, EMPTY);
                next++;
            }
            patches.add(new Patch(x + col, z + row, x + end, z + next, h));
            col = end;
        }
        return patches.toArray(Patch[]::new);
    }

    private static void extract(WorldExtractionContext context) {
        var state = MatchClient.state();
        if (!MatchFog.active() || !state.has("mapId")
                || !state.has("centerX") || !state.has("centerZ") || !state.has("groundY")) {
            cached = null;
            context.worldState().setData(FRAME, INACTIVE);
            return;
        }
        var map = ClientMatchMap.from(state);
        if (cached == null || cached.map != map) cached = bake(map);
        boolean overhead = MobaCamera.active();
        var visible = new ArrayList<Tile>();
        var camera = context.camera().position();
        for (var tile : cached.tiles) {
            var box = tile.bounds;
            if (camera.y <= box.minY || !context.frustum().isVisible(box)) continue;
            if (!overhead && context.world().getChunkSource().getChunkNow((int)box.minX >> 4, (int)box.minZ >> 4) == null)
                continue;
            visible.add(tile);
        }
        var player = Minecraft.getInstance().player;
        Vec3 focus = CameraOcclusion.cutting() && player != null
                ? player.getPosition(context.tickCounter().getGameTimeDeltaPartialTick(false))
                .add(0, Math.min(player.getBbHeight() * .65, 1.4), 0) : null;
        context.worldState().setData(FRAME, new Frame(cached, visible, focus, overhead));
    }

    private static void render(WorldRenderContext context) {
        var frame = context.worldState().getData(FRAME);
        if (frame == null || frame.visible.isEmpty()) return;
        var map = frame.surface.map;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        var poses = context.matrices();
        poses.pushPose();
        poses.translate(map.centerX() - eye.x, map.groundY() - eye.y, map.centerZ() - eye.z);
        var material = frame.surface.material;
        // Terrain depth before actor, range, effect and visibility passes.
        context.commandQueue().order(-1).submitCustomGeometry(poses, frame.overhead ? material.overhead : material.normal,
                (pose, out) -> {
                    for (var tile : frame.visible) for (var patch : tile.patches) {
                        if (frame.focus != null && patch.height > 0 && obstructs(map, patch, eye, frame.focus)) continue;
                        vertex(out, pose, patch.x0, patch.height, patch.z0, frame.overhead);
                        vertex(out, pose, patch.x0, patch.height, patch.z1, frame.overhead);
                        vertex(out, pose, patch.x1, patch.height, patch.z1, frame.overhead);
                        vertex(out, pose, patch.x1, patch.height, patch.z0, frame.overhead);
                    }
                });
        poses.popPose();
    }

    // The native camera shader cuts a small window through obstructing blocks. Leave the
    // original material there instead of sealing that window with a second opaque face.
    private static boolean obstructs(MatchMap map, Patch patch, Vec3 eye, Vec3 focus) {
        double dy = eye.y - focus.y;
        if (dy <= 0) return false;
        double t = Math.clamp((map.groundY() + patch.height - focus.y) / dy, 0, 1);
        double x = focus.x + (eye.x - focus.x) * t - map.centerX();
        double z = focus.z + (eye.z - focus.z) * t - map.centerZ();
        return x > patch.x0 - 2 && x < patch.x1 + 2 && z > patch.z0 - 2 && z < patch.z1 + 2;
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, int x, int height, int z, boolean overhead) {
        out.addVertex(pose, x, height + LIFT, z).setUv((x + HALF) / (float)WIDTH, (z + HALF) / (float)WIDTH).setColor(-1);
        if (!overhead) out.setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.pack(6, 15)).setNormal(pose, 0, 1, 0);
    }
}
