package dev.mobarena.fullmod.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.client.MatchFog;
import dev.mobarena.fullmod.client.MobaCamera;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.SightMask;
import dev.mobarena.fullmod.server.BasinPalette;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The minimap lens can move independently of the server's player tracking distance.
 * Reconstruct static terrain regardless of team sight. No chunk requests, local block
 * writes, or entity creation. Dynamic objects come from the team's snapshot separately.
 */
public final class MatchDistantTerrain {
    private static final int CHUNK_RADIUS = 3;
    private static final int MAX_CELLS = 4096, MAX_NEW_CELLS = 768, MAX_FACES = 12000;
    private static final Direction[] SIDES = {Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH};
    private static final RenderStateDataKey<Frame> FRAME = RenderStateDataKey.create();
    private static final Frame EMPTY = new Frame(0, 0, 0, List.of(), List.of(), List.of());
    private static Surface surface;
    private static boolean installed;

    private record Face(BakedQuad quad, float offset, int color, int light) {}
    private record Cell(int x, int z, Face[] solid, Face[] glass) {}
    private record Ground(int x, int z, int color) {}
    private record Frame(int x, int y, int z, List<Cell> solid, List<Cell> glass, List<Ground> pending) {}

    private MatchDistantTerrain() {}

    public static void init() {
        if (installed) return;
        installed = true;
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> surface = null);
        WorldRenderEvents.END_EXTRACTION.register(context -> context.worldState().setData(FRAME, extract(context)));
        WorldRenderEvents.BEFORE_ENTITIES.register(MatchDistantTerrain::render);
    }

    private static Frame extract(WorldExtractionContext context) {
        var state = MatchClient.state();
        if (!MatchFog.active() || !state.has("centerX") || !state.has("centerZ") || !state.has("groundY")) {
            surface = null;
            return EMPTY;
        }
        Vec3 focus = MobaCamera.mapCenter();
        if (focus == null) return EMPTY;
        int cx = state.get("centerX").getAsInt(), cz = state.get("centerZ").getAsInt();
        int y = state.get("groundY").getAsInt();
        var client = Minecraft.getInstance();
        // A resource reload invalidates the packed sprite UVs even when the atlas object survives.
        var sentinel = client.getBlockRenderer().getBlockModel(Blocks.STONE.defaultBlockState());
        if (surface == null || !surface.matches(cx, y, cz, sentinel))
            surface = new Surface(new MatchMap(cx, y, cz), sentinel);

        int chunkX = (int)Math.floor(focus.x) >> 4, chunkZ = (int)Math.floor(focus.z) >> 4;
        int faces = 0, built = 0;
        var solid = new ArrayList<Cell>();
        var glass = new ArrayList<Cell>();
        var pending = new ArrayList<Ground>();
        // Expand from the crosshair so a large camera jump fills its centre on the first frame.
        for (int ring = 0; ring <= CHUNK_RADIUS; ring++) {
            for (int dz = -ring; dz <= ring; dz++) for (int dx = -ring; dx <= ring; dx++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                int x0 = (chunkX + dx) * 16, z0 = (chunkZ + dz) * 16;
                if (x0 > cx + MatchMap.HALF || x0 + 15 < cx - MatchMap.HALF
                        || z0 > cz + MatchMap.HALF || z0 + 15 < cz - MatchMap.HALF) continue;
                // ClientLevel.hasChunk always returns true. A cache lookup distinguishes real
                // chunks from empty placeholders and does not request data for the remote lens.
                if (context.world().getChunkSource().getChunkNow(x0 >> 4, z0 >> 4) != null
                        && client.levelRenderer.isSectionCompiledAndVisible(new BlockPos(x0, y - 1, z0))) continue;
                if (!context.frustum().isVisible(new AABB(x0, y, z0, x0 + 16, y + BasinPalette.MAX + 1, z0 + 16))) continue;
                // Cull sub-tiles before spending the per-frame bake budget. Fast drags and
                // wide lenses still get a coloured ground plane for every pending column.
                for (int tz = z0; tz < z0 + 16; tz += 4) for (int tx = x0; tx < x0 + 16; tx += 4) {
                    if (!context.frustum().isVisible(new AABB(tx, y - 1, tz, tx + 4, y + BasinPalette.MAX + 1, tz + 4))) continue;
                    for (int z = tz; z < tz + 4; z++) for (int x = tx; x < tx + 4; x++) {
                        int index = surface.index(x, z);
                        if (index < 0) continue;
                        Cell cell = surface.cells[index];
                        if (faces >= MAX_FACES || solid.size() >= MAX_CELLS || cell == null && built >= MAX_NEW_CELLS) {
                            pending.add(surface.flat(x, z));
                            continue;
                        }
                        if (cell == null) {
                            surface.cells[index] = cell = surface.bake(x, z);
                            built++;
                        }
                        solid.add(cell);
                        if (cell.glass.length != 0) glass.add(cell);
                        faces += cell.solid.length + cell.glass.length;
                    }
                }
            }
        }
        return solid.isEmpty() && pending.isEmpty() ? EMPTY : new Frame(cx, y, cz, solid, glass, pending);
    }

    private static final class Surface {
        private final MatchMap map;
        private final BasinPalette palette;
        private final BlockStateModel sentinel;
        private final Cell[] cells = new Cell[SightMask.CELLS];
        private final BlockState[][] columns = new BlockState[SightMask.CELLS][];
        private final Map<BlockState, List<BlockModelPart>> models = new IdentityHashMap<>();
        private final RandomSource seed = RandomSource.create(5180L);

        Surface(MatchMap map, BlockStateModel sentinel) {
            this.map = map;
            this.palette = new BasinPalette(map);
            this.sentinel = sentinel;
        }

        boolean matches(int x, int y, int z, BlockStateModel current) {
            return x == map.centerX() && y == map.groundY() && z == map.centerZ() && current == sentinel;
        }

        int index(int x, int z) {
            return SightMask.index(x - map.centerX() + MatchMap.HALF, z - map.centerZ() + MatchMap.HALF);
        }

        Ground flat(int x, int z) {
            int dx = x - map.centerX(), dz = z - map.centerZ();
            int color = map.wall(x, z) ? 0xff464e55
                    : map.distanceToLane(x, z) <= 5.25 ? 0xff837878
                    : Math.abs(dx - dz) <= 10 ? 0xff39849b : 0xff526e42;
            return new Ground(dx, dz, color);
        }

        private BlockState at(int x, int h, int z) {
            if (h > BasinPalette.MAX) return null;
            int i = index(x, z);
            if (i < 0) return null;
            if (columns[i] == null) columns[i] = palette.snapshot(x, z);
            return columns[i][h - BasinPalette.MIN];
        }

        private static boolean open(BlockState state) { return state == null || !state.isSolidRender(); }

        Cell bake(int x, int z) {
            var solid = new ArrayList<Face>(4);
            var glass = new ArrayList<Face>(1);
            for (int h = -1; h <= BasinPalette.MAX; h++) {
                BlockState block = at(x, h, z);
                if (block == null) continue;
                if (open(at(x, h + 1, z))) {
                    // The river and fountain are stained glass over prismarine / light blocks.
                    // Keep the two layers just under the vision veil, above the void backing.
                    BlockState bed = h == -1 ? at(x, -2, z) : null;
                    if (bed != null) {
                        append(solid, bed, Direction.UP, -1);
                        append(glass, block, Direction.UP, -.995f);
                    } else append(solid, block, Direction.UP, h);
                }
                if (h < 0) continue;
                for (Direction side : SIDES) {
                    if (open(at(x + side.getStepX(), h, z + side.getStepZ())))
                        append(solid, block, side, h);
                }
                // Crossed planes for ferns, grass, flowers and other unculled model details.
                append(solid, block, null, h);
            }
            return new Cell(x - map.centerX(), z - map.centerZ(), solid.toArray(Face[]::new), glass.toArray(Face[]::new));
        }

        private void append(List<Face> faces, BlockState state, Direction side, float h) {
            var parts = models.computeIfAbsent(state, block ->
                    Minecraft.getInstance().getBlockRenderer().getBlockModel(block).collectParts(seed));
            int light = LightTexture.pack(Math.max(6, state.getLightEmission()), 15);
            for (var part : parts) for (var quad : part.getQuads(side)) {
                // No biome is available for an unloaded chunk. Only tint the model's tint layers.
                int color = !quad.isTinted() ? -1 : state.is(Blocks.GRASS_BLOCK) ? 0xff87ba58 : 0xff75ad50;
                faces.add(new Face(quad, h, color, light));
            }
        }
    }

    private static void render(WorldRenderContext context) {
        var frame = context.worldState().getData(FRAME);
        if (frame == null || frame == EMPTY) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        var poses = context.matrices();
        var atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).location();
        poses.pushPose();
        poses.translate(frame.x - eye.x, frame.y - eye.y, frame.z - eye.z);
        if (!frame.pending.isEmpty()) {
            context.commandQueue().order(-1).submitCustomGeometry(poses, MatchFog.groundPipeline(), (pose, out) -> {
                for (var tile : frame.pending) {
                    int x = tile.x, z = tile.z;
                    out.addVertex(pose, x, -.03f, z).setColor(tile.color);
                    out.addVertex(pose, x, -.03f, z + 1).setColor(tile.color);
                    out.addVertex(pose, x + 1, -.03f, z + 1).setColor(tile.color);
                    out.addVertex(pose, x + 1, -.03f, z).setColor(tile.color);
                }
            });
        }
        context.commandQueue().submitCustomGeometry(poses, RenderTypes.entityCutoutNoCull(atlas, false),
                (pose, out) -> emit(pose, out, frame.solid, false));
        if (!frame.glass.isEmpty()) {
            context.commandQueue().submitCustomGeometry(poses, RenderTypes.entityTranslucent(atlas, false),
                    (pose, out) -> emit(pose, out, frame.glass, true));
        }
        poses.popPose();
    }

    private static void emit(PoseStack.Pose pose, VertexConsumer out, List<Cell> cells, boolean glass) {
        for (Cell cell : cells) {
            for (Face face : glass ? cell.glass : cell.solid) {
                var normal = face.quad.direction().getUnitVec3f();
                for (int i = 0; i < 4; i++) {
                    var v = face.quad.position(i);
                    long uv = face.quad.packedUV(i);
                    out.addVertex(pose, cell.x + v.x(), face.offset + v.y(), cell.z + v.z())
                            .setColor(face.color).setUv(UVPair.unpackU(uv), UVPair.unpackV(uv))
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(face.light)
                            .setNormal(pose, normal.x(), normal.y(), normal.z());
                }
            }
        }
    }
}
