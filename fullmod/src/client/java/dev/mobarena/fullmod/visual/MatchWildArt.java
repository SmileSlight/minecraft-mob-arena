package dev.mobarena.fullmod.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mobarena.fullmod.client.ClientMatchMap;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.client.MatchFog;
import dev.mobarena.fullmod.client.MobaCamera;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.server.BasinPalette;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Small three-dimensional accents rooted in the rift's authored obstacle volume. */
public final class MatchWildArt {
    private static final RenderStateDataKey<Frame> FRAME = RenderStateDataKey.create();
    private static final Frame EMPTY = new Frame(Vec3.ZERO, List.of(), null);
    private static final int TILE = 8;
    private static final int[] DX = {1, 0, -1, 0}, DZ = {0, 1, 0, -1};
    private static Grove grove;
    private static boolean installed;

    private record Frame(Vec3 origin, List<Accent> visible, TextureAtlasSprite[] materials) {}
    private record Accent(BlockPos support, Block block, MatchWildMesh.Face[] faces) {}
    private static final class Tile {
        final int x, z;
        final AABB bounds;
        Accent[] accents;

        Tile(MatchMap map, int x, int z) {
            this.x = x;
            this.z = z;
            int wx = x + map.centerX(), wz = z + map.centerZ();
            bounds = new AABB(wx - .5, map.groundY(), wz - .5, wx + TILE + .5,
                    map.groundY() + BasinPalette.MAX + 2, wz + TILE + .5);
        }
    }

    private MatchWildArt() {}

    public static void init() {
        if (installed) return;
        installed = true;
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> grove = null));
        WorldRenderEvents.END_EXTRACTION.register(context -> context.worldState().setData(FRAME, extract(context)));
        WorldRenderEvents.BEFORE_ENTITIES.register(MatchWildArt::render);
    }

    private static Frame extract(WorldExtractionContext context) {
        var state = MatchClient.state();
        if (!MatchFog.active() || !state.has("groundY") || !state.has("centerX") || !state.has("centerZ")
                || !state.has("mapId") || !"rift".equals(state.get("mapId").getAsString())) {
            grove = null;
            return EMPTY;
        }
        var client = Minecraft.getInstance();
        if (client.player == null) return EMPTY;
        var map = ClientMatchMap.from(state);
        // Reuse the actual terrain sprites, including resource pack replacements.
        var sentinel = client.getBlockRenderer().getBlockModel(Blocks.TUFF.defaultBlockState()).particleIcon();
        if (grove == null || grove.map != map || grove.sprites[0] != sentinel) grove = new Grove(map, sprites(client));
        Vec3 eye = context.camera().position();
        Vec3 hero = client.player.getPosition(context.tickCounter().getGameTimeDeltaPartialTick(false));
        boolean remote = MobaCamera.mapCenter() != null;
        boolean overhead = MobaCamera.active();
        var visible = new ArrayList<Accent>();
        for (var tile : grove.tiles) {
            if (tile.bounds.distanceToSqr(eye) > 62 * 62 || !context.frustum().isVisible(tile.bounds)) continue;
            if (tile.accents == null) tile.accents = grove.bake(tile.x, tile.z);
            for (var accent : tile.accents) {
                BlockPos root = accent.support;
                if (overhead && hidesHero(eye, hero, root)) continue;
                // Only the remote terrain reconstruction supplies support in absent chunks.
                if (context.world().getChunkSource().getChunkNow(root.getX() >> 4, root.getZ() >> 4) != null) {
                    if (!context.world().getBlockState(root).is(accent.block)) continue;
                } else if (!remote) continue;
                visible.add(accent);
            }
        }
        return visible.isEmpty() ? EMPTY : new Frame(grove.origin, visible, grove.sprites);
    }

    private static TextureAtlasSprite[] sprites(Minecraft client) {
        var materials = MatchWildMesh.Material.values();
        var icons = new TextureAtlasSprite[materials.length];
        for (var mat : materials)
            icons[mat.ordinal()] = client.getBlockRenderer().getBlockModel(mat.block.defaultBlockState()).particleIcon();
        return icons;
    }

    // The terrain renderer cuts a window over the hero. Keep its body and bar clear through
    // that window even when the breaking crest sits directly in front of the overhead lens.
    private static boolean hidesHero(Vec3 eye, Vec3 hero, BlockPos p) {
        double rise = eye.y - hero.y;
        if (rise < 1) return false;
        double t = Math.clamp((p.getY() + 1 - hero.y) / rise, 0, 1);
        double dx = p.getX() + .5 - (hero.x + (eye.x - hero.x) * t);
        double dz = p.getZ() + .5 - (hero.z + (eye.z - hero.z) * t);
        double vx = (hero.x - eye.x) * 3.8 / rise, vz = (hero.z - eye.z) * 3.8 / rise;
        double f = Math.clamp((dx * vx + dz * vz) / Math.max(.0001, vx * vx + vz * vz), 0, 1);
        dx -= f * vx;
        dz -= f * vz;
        return dx * dx + dz * dz < 1.85 * 1.85;
    }

    private static final class Grove {
        final MatchMap map;
        final BasinPalette palette;
        final Vec3 origin;
        final List<Tile> tiles = new ArrayList<>();
        final TextureAtlasSprite[] sprites;

        Grove(MatchMap map, TextureAtlasSprite[] sprites) {
            this.map = map;
            palette = new BasinPalette(map);
            origin = new Vec3(map.centerX(), map.groundY(), map.centerZ());
            this.sprites = sprites;
            for (int z = -MatchMap.HALF; z < MatchMap.HALF; z += TILE)
                for (int x = -MatchMap.HALF; x < MatchMap.HALF; x += TILE) tiles.add(new Tile(map, x, z));
        }

        Accent[] bake(int x0, int z0) {
            var result = new ArrayList<Accent>();
            for (int z = z0; z < z0 + TILE; z++) for (int x = x0; x < x0 + TILE; x++) {
                if (Math.max(Math.abs(x), Math.abs(z)) >= MatchMap.HALF - 2) continue;
                int wx = map.centerX() + x, wz = map.centerZ() + z;
                if (!map.wall(wx + .5, wz + .5)) continue;
                int seed = mix(x, z);
                int edge = -1;
                for (int i = 0; i < 4; i++) {
                    int side = (seed + i) & 3;
                    if (!map.wall(wx + .5 + DX[side], wz + .5 + DZ[side])) {
                        edge = side;
                        break;
                    }
                }
                // Leave the forest interior quiet. Only irregular patches break the rim.
                if ((seed >>> 4 & 255) >= (edge < 0 ? 15 : 86)) continue;
                BlockState[] column = palette.snapshot(wx, wz);
                int y = 0;
                while (y <= BasinPalette.MAX && solid(column[y - BasinPalette.MIN])) y++;
                if (y == 0 || (y <= BasinPalette.MAX && column[y - BasinPalette.MIN] != null)) continue;
                Block cap = column[y - 1 - BasinPalette.MIN].getBlock();
                boolean trees = cap instanceof LeavesBlock;
                boolean green = cap == Blocks.MOSS_BLOCK || cap == Blocks.ROOTED_DIRT;
                boolean masonry = cap == Blocks.CHISELED_TUFF_BRICKS || cap == Blocks.CHISELED_STONE_BRICKS
                        || cap == Blocks.TUFF_BRICKS || cap == Blocks.MOSSY_STONE_BRICKS || cap == Blocks.STONE_BRICKS;
                boolean rock = cap == Blocks.TUFF || cap == Blocks.ANDESITE || cap == Blocks.STONE
                        || cap == Blocks.COBBLESTONE || cap == Blocks.MOSSY_COBBLESTONE || cap == Blocks.POLISHED_ANDESITE;
                if (!trees && !green && !masonry && !rock) continue;
                if (map.distanceToLane(wx + .5, wz + .5) < 4.5) continue;
                double direction = (edge < 0 ? seed & 3 : edge) * Math.PI * .5;
                double wet = map.distanceToRiver(wx + .5, wz + .5);
                int variation = seed >>> 13 & 15;
                var art = new MatchWildMesh(x + .5, y, z + .5, direction, seed);
                if (trees) art.sprig();
                else if (masonry && variation < 7) art.ruin();
                else if (wet < 11.5 && y <= 3 && variation < 12) art.reeds();
                else if (edge >= 0 && y < BasinPalette.MAX && variation < 9
                        && map.wall(wx + .5 - DX[edge], wz + .5 - DZ[edge])
                        && solid(palette.snapshot(wx - DX[edge], wz - DZ[edge])[y - BasinPalette.MIN]))
                    art.scree();
                else if (green && variation < 10) art.fern();
                else art.crag(green || wet < 13 || variation < 6);
                result.add(new Accent(new BlockPos(wx, map.groundY() + y - 1, wz), cap, art.bake()));
            }
            return result.toArray(Accent[]::new);
        }

        private static boolean solid(BlockState s) {
            return s != null && (s.isSolidRender() || s.getBlock() instanceof LeavesBlock);
        }

        private static int mix(int x, int z) {
            int h = x * 0x1f1f1f1f ^ z * 0x5bd1e995;
            h = (h ^ h >>> 15) * 0x7feb352d;
            return h ^ h >>> 16;
        }
    }

    private static void render(WorldRenderContext context) {
        var frame = context.worldState().getData(FRAME);
        if (frame == null || frame == EMPTY) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        var poses = context.matrices();
        poses.pushPose();
        poses.translate(frame.origin.x - eye.x, frame.origin.y - eye.y, frame.origin.z - eye.z);
        context.commandQueue().submitCustomGeometry(poses, RenderTypes.entityCutoutNoCull(frame.materials[0].atlasLocation(), false),
                (pose, out) -> emit(pose, out, frame));
        poses.popPose();
    }

    private static void emit(PoseStack.Pose pose, VertexConsumer out, Frame frame) {
        int light = LightTexture.pack(0, 15);
        for (var accent : frame.visible) for (var face : accent.faces) {
            TextureAtlasSprite s = frame.materials[face.material().ordinal()];
            float u = s.getU(.025f), v = s.getV(.025f), r = s.getU(.975f), b = s.getV(.975f);
            vertex(pose, out, face, face.a(), u, b, light);
            vertex(pose, out, face, face.b(), u, v, light);
            vertex(pose, out, face, face.c(), r, v, light);
            vertex(pose, out, face, face.d(), r, b, light);
        }
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, MatchWildMesh.Face f,
                               Vec3 p, float u, float v, int light) {
        out.addVertex(pose, (float)p.x, (float)p.y, (float)p.z).setColor(f.color()).setUv(u, v)
                .setLight(light).setOverlay(OverlayTexture.NO_OVERLAY)
                .setNormal(pose, (float)f.normal().x, (float)f.normal().y, (float)f.normal().z);
    }
}
