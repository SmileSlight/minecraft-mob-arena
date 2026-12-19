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
import java.util.List;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The minimap lens can move independently of the server's player tracking distance.
 * Reconstruct static terrain regardless of team sight. No chunk requests, local block
 * writes, or entity creation. Dynamic objects come from the team's snapshot separately.
 */
public final class MatchDistantTerrain {
    private static final Direction[] SIDES = Direction.values();
    private static final RenderStateDataKey<Frame> FRAME = RenderStateDataKey.create();
    private static final Frame EMPTY = new Frame(0, 0, 0, List.of(), List.of(), List.of());
    private static Surface surface;
    private static boolean installed;

    private record Face(BakedQuad quad, Direction side, float x, float y, float z, int color, int light) {
        // Cull only axis-aligned boundary faces. Plants and other unculled elements keep both sides.
        boolean facing(Vec3 eye) {
            return side == null || switch (side) {
                case UP -> eye.y >= y + 1;
                case DOWN -> eye.y <= y;
                case NORTH -> eye.z <= z;
                case SOUTH -> eye.z >= z + 1;
                case WEST -> eye.x <= x;
                case EAST -> eye.x >= x + 1;
            };
        }
    }

    private record Tile(AABB bounds, Face[] solid, Face[] cutout, Face[] glass) {
        private static final Tile EMPTY_TILE = new Tile(null, null, null, null);
    }
    private record Section(BlockPos origin, int low, int high, AABB bounds, Tile[] tiles) {}
    private record Frame(int x, int y, int z, List<Face[]> solid, List<Face[]> cutout, List<Face[]> glass) {}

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
        if (MobaCamera.mapCenter() == null) return EMPTY;
        var map = ClientMatchMap.from(state);
        var client = Minecraft.getInstance();
        // A resource reload invalidates the packed sprite UVs even when the atlas object survives.
        var sentinel = client.getBlockRenderer().getBlockModel(Blocks.STONE.defaultBlockState());
        var foliage = ItemBlockRenderTypes.getChunkRenderType(Blocks.OAK_LEAVES.defaultBlockState());
        if (surface == null || surface.map != map || surface.sentinel != sentinel || surface.foliage != foliage)
            surface = new Surface(map, sentinel, foliage);

        var solid = new ArrayList<Face[]>();
        var cutout = new ArrayList<Face[]>();
        var glass = new ArrayList<Face[]>();
        var frustum = context.frustum();
        for (Section section : surface.sections) {
            if (!frustum.isVisible(section.bounds)) continue;
            // A compiled deck does not imply that the ravine below or high landmarks above are
            // loaded. Let vanilla own each section as soon as its real mesh is on screen.
            int x0 = section.origin.getX(), z0 = section.origin.getZ();
            if (context.world().getChunkSource().getChunkNow(x0 >> 4, z0 >> 4) != null
                    && client.levelRenderer.isSectionCompiledAndVisible(section.origin)) continue;
            for (int i = 0; i < section.tiles.length; i++) {
                Tile tile = section.tiles[i];
                if (tile == null) {
                    int x = x0 + (i & 3) * 4, z = z0 + (i >> 2) * 4;
                    if (!frustum.isVisible(bounds(x, section.bounds.minY, z, 4, section.bounds.maxY))) continue;
                    section.tiles[i] = tile = surface.bake(x, z, section.low, section.high);
                }
                if (tile == Tile.EMPTY_TILE || !frustum.isVisible(tile.bounds)) continue;
                if (tile.solid.length > 0) solid.add(tile.solid);
                if (tile.cutout.length > 0) cutout.add(tile.cutout);
                if (tile.glass.length > 0) glass.add(tile.glass);
            }
        }
        if (solid.isEmpty() && cutout.isEmpty() && glass.isEmpty()) return EMPTY;
        return new Frame(map.centerX(), map.groundY(), map.centerZ(), solid, cutout, glass);
    }

    // Allow for random plant offsets at tile and section edges.
    private static AABB bounds(int x, double minY, int z, int width, double maxY) {
        return new AABB(x - .5, minY, z - .5, x + width + .5, maxY, z + width + .5);
    }

    private static final class Surface {
        private final MatchMap map;
        private final BasinPalette palette;
        private final BlockStateModel sentinel;
        private final ChunkSectionLayer foliage;
        private final List<Section> sections = new ArrayList<>();
        private final BlockState[][] columns = new BlockState[SightMask.CELLS][];
        private final RandomSource seed = RandomSource.create(5180L);
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        private final List<BlockModelPart> parts = new ArrayList<>();

        Surface(MatchMap map, BlockStateModel sentinel, ChunkSectionLayer foliage) {
            this.map = map;
            this.palette = new BasinPalette(map);
            this.sentinel = sentinel;
            this.foliage = foliage;
            int floor = map.groundY();
            // The finite arena bounds the cache. Keep off-screen tiles unbaked, including
            // sections initially served by vanilla. Never replace a busy view with flat colours.
            for (int low = BasinPalette.min(map); low <= BasinPalette.MAX;) {
                int high = Math.min(BasinPalette.MAX, ((floor + low) | 15) - floor);
                for (int z = (map.centerZ() - MatchMap.HALF) & ~15; z <= map.centerZ() + MatchMap.HALF; z += 16) {
                    for (int x = (map.centerX() - MatchMap.HALF) & ~15; x <= map.centerX() + MatchMap.HALF; x += 16) {
                        sections.add(new Section(new BlockPos(x, floor + low, z), low, high,
                                bounds(x, floor + low - .25, z, 16, floor + high + 1), new Tile[16]));
                    }
                }
                low = high + 1;
            }
        }

        private BlockState[] column(int x, int z) {
            int i = SightMask.index(x - map.centerX() + MatchMap.HALF, z - map.centerZ() + MatchMap.HALF);
            if (i < 0) return null;
            if (columns[i] == null) columns[i] = palette.snapshot(x, z);
            return columns[i];
        }

        private boolean exposed(BlockState block, int x, int h, int z, Direction side) {
            int y = h + side.getStepY();
            if (y < BasinPalette.MIN || y > BasinPalette.MAX) return true;
            var adjacent = column(x + side.getStepX(), z + side.getStepZ());
            if (adjacent == null) return true;
            var other = adjacent[y - BasinPalette.MIN];
            if (other == null) return true;
            if (other.isSolidRender() || block.skipRendering(other, side)) return false;
            return !(block.getBlock() instanceof LeavesBlock && other.getBlock() instanceof LeavesBlock);
        }

        Tile bake(int x0, int z0, int low, int high) {
            var solid = new ArrayList<Face>();
            var cutout = new ArrayList<Face>();
            var glass = new ArrayList<Face>();
            int min = high + 1, max = low - 1;
            for (int z = z0; z < z0 + 4; z++) for (int x = x0; x < x0 + 4; x++) {
                var column = column(x, z);
                if (column == null) continue;
                // Even an unrendered upper section can shade the road or river bed below.
                int sky = 15;
                for (int h = BasinPalette.MAX; h >= low; h--) {
                    var block = column[h - BasinPalette.MIN];
                    if (block == null || block.isAir()) continue;
                    if (h <= high && block.getRenderShape() == RenderShape.MODEL) {
                        var layer = switch (ItemBlockRenderTypes.getChunkRenderType(block)) {
                            case TRANSLUCENT, TRIPWIRE -> glass;
                            case CUTOUT -> cutout;
                            case SOLID -> solid;
                        };
                        int before = layer.size();
                        bakeBlock(layer, x, h, z, block, sky);
                        if (layer.size() > before) {
                            min = Math.min(min, h);
                            max = Math.max(max, h);
                        }
                    }
                    if (block.isSolidRender()) sky = 10;
                    else if (block.getBlock() instanceof LeavesBlock) sky = Math.max(10, sky - 1);
                }
            }
            if (max < min) return Tile.EMPTY_TILE;
            return new Tile(bounds(x0, map.groundY() + min - .25, z0, 4, map.groundY() + max + 1),
                    solid.toArray(Face[]::new), cutout.toArray(Face[]::new), glass.toArray(Face[]::new));
        }

        private void bakeBlock(List<Face> layer, int x, int h, int z, BlockState state, int sky) {
            // Match vanilla's per-position model selection and grass offsets at the chunk seam.
            pos.set(x, map.groundY() + h, z);
            seed.setSeed(state.getSeed(pos));
            parts.clear();
            Minecraft.getInstance().getBlockRenderer().getBlockModel(state).collectParts(seed, parts);
            Vec3 offset = state.getOffset(pos);
            float dx = x - map.centerX() + (float)offset.x;
            float dy = h + (float)offset.y;
            float dz = z - map.centerZ() + (float)offset.z;
            for (Direction side : SIDES) {
                if (exposed(state, x, h, z, side)) append(layer, state, side, dx, dy, dz, sky);
            }
            append(layer, state, null, dx, dy, dz, sky);
        }

        private void append(List<Face> layer, BlockState state, Direction side, float x, float y, float z, int sky) {
            for (var part : parts) for (var quad : part.getQuads(side)) {
                int color = -1;
                if (quad.isTinted()) {
                    // Use the model's own fallback tint. Never query biomes in an unloaded chunk.
                    color = 0xff000000 | Minecraft.getInstance().getBlockColors()
                            .getColor(state, null, null, quad.tintIndex());
                }
                if (quad.shade()) color = ARGB.scaleRGB(color, switch (quad.direction()) {
                    case UP -> 1f;
                    case DOWN -> .5f;
                    case NORTH, SOUTH -> .8f;
                    case EAST, WEST -> .6f;
                });
                int light = LightTexture.pack(Math.max(state.getLightEmission(), quad.lightEmission()), sky);
                layer.add(new Face(quad, side, x, y, z, color, light));
            }
        }
    }

    private static void render(WorldRenderContext context) {
        var frame = context.worldState().getData(FRAME);
        if (frame == null || frame == EMPTY) return;
        Vec3 eye = context.worldState().cameraRenderState.pos.subtract(frame.x, frame.y, frame.z);
        var poses = context.matrices();
        poses.pushPose();
        poses.translate(-eye.x, -eye.y, -eye.z);
        if (!frame.solid.isEmpty()) {
            context.commandQueue().submitCustomGeometry(poses, RenderTypes.solidMovingBlock(),
                    (pose, out) -> emit(pose, out, frame.solid, eye));
        }
        if (!frame.cutout.isEmpty()) {
            context.commandQueue().submitCustomGeometry(poses, RenderTypes.cutoutMovingBlock(),
                    (pose, out) -> emit(pose, out, frame.cutout, eye));
        }
        if (!frame.glass.isEmpty()) {
            context.commandQueue().submitCustomGeometry(poses, RenderTypes.translucentMovingBlock(),
                    (pose, out) -> emit(pose, out, frame.glass, eye));
        }
        poses.popPose();
    }

    private static void emit(PoseStack.Pose pose, VertexConsumer out, List<Face[]> tiles, Vec3 eye) {
        for (Face[] faces : tiles) {
            for (Face face : faces) {
                if (!face.facing(eye)) continue;
                var normal = face.quad.direction().getUnitVec3f();
                for (int i = 0; i < 4; i++) {
                    var v = face.quad.position(i);
                    long uv = face.quad.packedUV(i);
                    out.addVertex(pose, face.x + v.x(), face.y + v.y(), face.z + v.z())
                            .setColor(face.color).setUv(UVPair.unpackU(uv), UVPair.unpackV(uv))
                            .setLight(face.light).setNormal(pose, normal.x(), normal.y(), normal.z());
                }
            }
        }
    }
}
