package dev.mobarena.fullmod.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mobarena.fullmod.client.ClientMatchMap;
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
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The minimap lens can move independently of the server's player tracking distance.
 * Reconstruct static terrain regardless of team sight. No chunk requests, local block
 * writes, or entity creation. Dynamic objects come from the team's snapshot separately.
 */
public final class MatchDistantTerrain {
    private static final int CHUNK_RADIUS = 3, DEEP_RADIUS = 5;
    private static final int MAX_CELLS = 4096, MAX_NEW_CELLS = 768, MAX_FACES = 12000;
    private static final Direction[] SIDES = {Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH};
    private static final RenderStateDataKey<Frame> FRAME = RenderStateDataKey.create();
    private static final Frame EMPTY = new Frame(0, 0, 0, List.of(), List.of(), List.of());
    private static Surface surface;
    private static boolean installed;

    private record Face(BakedQuad quad, float offset, int color, int light) {}
    private record Cell(int x, int z, Face[] solid, Face[] glass, Ground top) {}
    private record Ground(int x, int height, int z, int color) {}
    private record Frame(int x, int y, int z, List<Cell> solid, List<Cell> glass, List<Ground> pending) {}

    private MatchDistantTerrain() {}

    public static void init() {
        if (installed) return;
        installed = true;
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> surface = null));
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
        var map = ClientMatchMap.from(state);
        int cx = map.centerX(), cz = map.centerZ(), y = map.groundY();
        var client = Minecraft.getInstance();
        // A resource reload invalidates the packed sprite UVs even when the atlas object survives.
        var sentinel = client.getBlockRenderer().getBlockModel(Blocks.STONE.defaultBlockState());
        if (surface == null || surface.map != map || surface.sentinel != sentinel)
            surface = new Surface(map, sentinel);

        int chunkX = (int)Math.floor(focus.x) >> 4, chunkZ = (int)Math.floor(focus.z) >> 4;
        var batch = new Batch();
        var section = new BlockPos.MutableBlockPos();
        int radius = map.singleLane() ? DEEP_RADIUS : CHUNK_RADIUS;
        // Expand from the crosshair so a large camera jump fills its centre on the first frame.
        for (int ring = 0; ring <= radius; ring++) {
            for (int dz = -ring; dz <= ring; dz++) for (int dx = -ring; dx <= ring; dx++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                int x0 = (chunkX + dx) * 16, z0 = (chunkZ + dz) * 16;
                if (x0 > cx + MatchMap.HALF || x0 + 15 < cx - MatchMap.HALF
                        || z0 > cz + MatchMap.HALF || z0 + 15 < cz - MatchMap.HALF) continue;
                // Compiled bridge decks do not imply that the ravine below or high landmarks
                // above are loaded. Test each vertical chunk section without requesting chunks.
                boolean loaded = context.world().getChunkSource().getChunkNow(x0 >> 4, z0 >> 4) != null;
                for (Band band : surface.bands) {
                    int low = y + band.low, high = y + band.high + 1;
                    if (loaded && client.levelRenderer.isSectionCompiledAndVisible(section.set(x0, low, z0))) continue;
                    if (!context.frustum().isVisible(new AABB(x0, low, z0, x0 + 16, high, z0 + 16))) continue;
                    for (int tz = z0; tz < z0 + 16; tz += 4) for (int tx = x0; tx < x0 + 16; tx += 4) {
                        if (!context.frustum().isVisible(new AABB(tx, low, tz, tx + 4, high, tz + 4))) continue;
                        for (int z = tz; z < tz + 4; z++) for (int x = tx; x < tx + 4; x++)
                            batch.include(surface, band, x, z);
                    }
                }
            }
        }
        if (batch.solid.isEmpty() && batch.glass.isEmpty() && batch.pending.isEmpty()) return EMPTY;
        return new Frame(cx, y, cz, batch.solid, batch.glass, batch.pending);
    }

    private static final class Batch {
        private final List<Cell> solid = new ArrayList<>();
        private final List<Cell> glass = new ArrayList<>();
        private final List<Ground> pending = new ArrayList<>();
        private int faces, built;

        void include(Surface surface, Band band, int x, int z) {
            int i = surface.index(x, z);
            if (i < 0) return;
            Cell cell = band.cells[i];
            if (cell == Band.EMPTY_CELL) return;
            if (cell == null) {
                var column = surface.column(i, x, z);
                int top = band.high;
                while (top >= band.low && !drawable(column[top - BasinPalette.MIN])) top--;
                if (top < band.low) {
                    band.cells[i] = Band.EMPTY_CELL;
                    return;
                }
                if (built >= MAX_NEW_CELLS || full()) {
                    // Do not bridge the void during a fast camera drag. Use actual height
                    // and material while this slice waits to be baked.
                    pending.add(surface.flat(x, z, top, column[top - BasinPalette.MIN]));
                    return;
                }
                band.cells[i] = cell = surface.bake(x, z, band.low, top);
                built++;
            }
            if (full()) {
                pending.add(cell.top);
                return;
            }
            if (cell.solid.length > 0) solid.add(cell);
            if (cell.glass.length > 0) glass.add(cell);
            faces += cell.solid.length + cell.glass.length;
        }

        private boolean full() { return faces >= MAX_FACES || solid.size() + glass.size() >= MAX_CELLS; }
    }

    private record Band(int low, int high, Cell[] cells) {
        private static final Cell EMPTY_CELL = new Cell(0, 0, new Face[0], new Face[0], null);
    }

    private static boolean drawable(BlockState state) {
        return state != null && !state.isAir() && state.getRenderShape() == RenderShape.MODEL;
    }

    private static final class Surface {
        private final MatchMap map;
        private final BasinPalette palette;
        private final BlockStateModel sentinel;
        private final List<Band> bands = new ArrayList<>();
        private final BlockState[][] columns = new BlockState[SightMask.CELLS][];
        private final Map<BlockState, List<BlockModelPart>> models = new IdentityHashMap<>();
        private final RandomSource seed = RandomSource.create(5180L);

        Surface(MatchMap map, BlockStateModel sentinel) {
            this.map = map;
            this.palette = new BasinPalette(map);
            this.sentinel = sentinel;
            int floor = map.groundY();
            for (int low = BasinPalette.min(map); low <= BasinPalette.MAX;) {
                int high = Math.min(BasinPalette.MAX, ((floor + low) | 15) - floor);
                var band = new Band(low, high, new Cell[SightMask.CELLS]);
                // Spend the bake budget on the playable deck before scenery.
                if (low <= -1 && high >= -1) bands.addFirst(band);
                else bands.add(band);
                low = high + 1;
            }
        }

        int index(int x, int z) {
            return SightMask.index(x - map.centerX() + MatchMap.HALF, z - map.centerZ() + MatchMap.HALF);
        }

        Ground flat(int x, int z, int h, BlockState block) {
            var material = block.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            int color = material == MapColor.NONE ? 0xff485766 : material.calculateARGBColor(MapColor.Brightness.NORMAL);
            return new Ground(x - map.centerX(), h + 1, z - map.centerZ(), color);
        }

        private BlockState[] column(int index, int x, int z) {
            if (columns[index] == null) columns[index] = palette.snapshot(x, z);
            return columns[index];
        }

        private BlockState at(int x, int h, int z) {
            if (h < BasinPalette.MIN || h > BasinPalette.MAX) return null;
            int i = index(x, z);
            return i < 0 ? null : column(i, x, z)[h - BasinPalette.MIN];
        }

        private static boolean exposed(BlockState block, BlockState adjacent, Direction side) {
            return adjacent == null || !adjacent.isSolidRender() && !block.skipRendering(adjacent, side);
        }

        Cell bake(int x, int z, int low, int top) {
            var solid = new ArrayList<Face>(4);
            var glass = new ArrayList<Face>(1);
            for (int h = low; h <= top; h++) {
                BlockState block = at(x, h, z);
                if (!drawable(block)) continue;
                // The block beneath a fully opaque bridge deck must not be projected onto it.
                // Conversely, river glass needs its own material pass above the real bed.
                var layer = ItemBlockRenderTypes.getChunkRenderType(block) == ChunkSectionLayer.TRANSLUCENT
                        ? glass : solid;
                if (exposed(block, at(x, h + 1, z), Direction.UP)) append(layer, block, Direction.UP, h);
                if (h > 0 && exposed(block, at(x, h - 1, z), Direction.DOWN)) append(layer, block, Direction.DOWN, h);
                for (Direction side : SIDES) {
                    if (exposed(block, at(x + side.getStepX(), h, z + side.getStepZ()), side))
                        append(layer, block, side, h);
                }
                // Crossed planes for ferns, grass, flowers and other unculled model details.
                append(layer, block, null, h);
            }
            if (solid.isEmpty() && glass.isEmpty()) return Band.EMPTY_CELL;
            return new Cell(x - map.centerX(), z - map.centerZ(), solid.toArray(Face[]::new),
                    glass.toArray(Face[]::new), flat(x, z, top, at(x, top, z)));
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
                    float height = tile.height - .03f;
                    out.addVertex(pose, x, height, z).setColor(tile.color);
                    out.addVertex(pose, x, height, z + 1).setColor(tile.color);
                    out.addVertex(pose, x + 1, height, z + 1).setColor(tile.color);
                    out.addVertex(pose, x + 1, height, z).setColor(tile.color);
                }
            });
        }
        if (!frame.solid.isEmpty()) {
            context.commandQueue().submitCustomGeometry(poses, RenderTypes.entityCutoutNoCull(atlas, false),
                    (pose, out) -> emit(pose, out, frame.solid, false));
        }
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
