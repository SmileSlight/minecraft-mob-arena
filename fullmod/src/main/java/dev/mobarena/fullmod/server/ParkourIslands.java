package dev.mobarena.fullmod.server;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

import static dev.mobarena.fullmod.server.ParkourCourse.*;

/** The two layouts intentionally share identical citadel decoration and checkpoint plazas. */
final class ParkourIslands implements HubBuilder.Painter {
    // Retain the exact six-stage layout for HubBuilder's read-only migration survey.
    private static final List<Pad> ORIGINAL = List.of(
            gate(0, 0, 0), step(7, 0, 0), step(11, -1, 0), step(15, -2, 1), step(19, -2, 1),
            step(24, 0, 1), step(28, 2, 1), step(32, 1, 2), step(36, 0, 2),
            gate(43, 0, 2), step(43, -7, 2), step(41, -11, 3), step(39, -16, 3),
            step(41, -20, 3), step(44, -24, 4), step(47, -28, 4), step(47, -32, 5), step(45, -37, 5),
            gate(43, -44, 5), step(36, -44, 5), new Pad(32, -45, 5, 0, 1), step(28, -46, 5),
            step(24, -47, 6), step(19, -49, 6), new Pad(15, -49, 6, 0, 1), step(11, -48, 6), step(7, -46, 7),
            gate(0, -46, 7), step(-7, -46, 7), step(-11, -44, 8), step(-16, -46, 8),
            step(-20, -49, 8), step(-25, -51, 8), step(-29, -51, 9), new Pad(-33, -51, 9, 0, 1),
            step(-37, -50, 9), step(-41, -48, 10),
            gate(-48, -45, 10), step(-48, -38, 10), new Pad(-49, -34, 10, 1, 0), step(-51, -30, 10),
            step(-52, -26, 11), pin(-52, -22, 11), step(-52, -18, 11), step(-50, -14, 12),
            pin(-49, -10, 12), step(-48, -6, 12),
            gate(-47, 1, 12), step(-47, 8, 12), new Pad(-47, 12, 12, 1, 0), pin(-47, 15, 12),
            step(-46, 19, 12), step(-43, 23, 13), pin(-40, 26, 13), step(-37, 29, 13),
            step(-33, 31, 14), pin(-29, 32, 14), pin(-26, 32, 14), step(-22, 32, 14), step(-18, 32, 15),
            gate(-11, 32, 15));

    private final Map<Integer, Block[]> columns = new HashMap<>();

    ParkourIslands(boolean legacy) {
        // The course frames a floating citadel. No decoration intersects the run or its headroom.
        island(0, -23, -4, 11);
        tower(0, -23, -4, 4, 23);
        for (int s : new int[]{-1, 1}) {
            tower(s * 7, -23, -4, 2, 14);
            tower(0, -23 + s * 7, -4, 2, 14);
            for (int i = 0; i < 10; i++) {
                put(s * (5 + i / 2), 18 + i, -23, i % 4 == 0 ? Blocks.SEA_LANTERN : Blocks.GOLD_BLOCK);
                put(0, 18 + i, -23 + s * (5 + i / 2), i % 4 == 0 ? Blocks.SEA_LANTERN : Blocks.GOLD_BLOCK);
            }
        }
        jewel(0, -23, 32, 4, Blocks.PURPLE_STAINED_GLASS);
        outpost(23, -23, -2, 12);
        outpost(-28, -26, 0, 17);
        outpost(-24, 12, 0, 15);
        outpost(34, 24, -3, 18);
        outpost(64, -24, -3, 11);
        outpost(-65, 20, 3, 20);
        outpost(-33, 53, 5, 17);
        outpost(12, 56, 0, 13);
        outpost(55, -63, 6, 16);
        outpost(-60, -63, 4, 19);

        List<Pad> route = legacy ? ORIGINAL : COURSE;
        int stage = -1;
        for (int i = 0; i < route.size(); i++) {
            Pad pad = route.get(i);
            Pad next = i + 1 == route.size() ? null : route.get(i + 1);
            if (next != null) checkJump(pad, next);
            if (pad.gate()) {
                stage++;
                plaza(pad);
            } else if (legacy) originalTile(pad, stage);
            else obstacle(pad, stage);
            if (next != null && pad.kind() != Kind.ICE) arrow(pad, next);
        }
        if (stage != (legacy ? 6 : STAGES.size())) throw new IllegalStateException("Missing parkour checkpoint");
    }

    private void plaza(Pad pad) {
        int cx = pad.x(), cz = pad.z(), y = pad.height() - 1;
        island(cx, cz, y - 1, 4);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                int ring = Math.max(Math.abs(x), Math.abs(z)), diagonal = Math.abs(x) + Math.abs(z);
                Block floor = ring == 4 ? Blocks.QUARTZ_BRICKS : diagonal == 3 ? Blocks.GOLD_BLOCK
                        : diagonal == 2 ? Blocks.AMETHYST_BLOCK : ring <= 1 ? Blocks.DIAMOND_BLOCK : Blocks.SMOOTH_QUARTZ;
                if (diagonal == 0 || ring == 4 && diagonal % 2 == 0) floor = Blocks.SEA_LANTERN;
                put(cx + x, y, cz + z, floor);
                put(cx + x, y - 1, cz + z, ring == 4 ? Blocks.WAXED_OXIDIZED_CUT_COPPER : Blocks.DARK_PRISMARINE);
            }
        }
        for (int x : new int[]{-5, 5}) {
            for (int z : new int[]{-5, 5}) {
                int dx = cx + x, dz = cz + z;
                for (int i = -4; i <= 3; i++)
                    put(dx, y + i, dz, i == 0 || i == 3 ? Blocks.GOLD_BLOCK : Blocks.QUARTZ_PILLAR);
                put(dx, y - 5, dz, Blocks.PURPLE_STAINED_GLASS);
                put(dx, y + 4, dz, Blocks.SEA_LANTERN);
                put(dx, y + 5, dz, Blocks.AMETHYST_BLOCK);
                put(dx, y + 6, dz, Blocks.PURPLE_STAINED_GLASS);
            }
        }
    }

    private void obstacle(Pad pad, int stage) {
        int x = pad.x(), z = pad.z(), y = pad.height() - 1;
        Block trim = switch (stage) {
            case 0 -> Blocks.LIGHT_BLUE_STAINED_GLASS;
            case 1 -> Blocks.PACKED_ICE;
            case 2 -> Blocks.BAMBOO_MOSAIC;
            case 3 -> Blocks.AMETHYST_BLOCK;
            case 4 -> Blocks.WAXED_CUT_COPPER;
            case 5 -> Blocks.STRIPPED_SPRUCE_LOG;
            case 6 -> Blocks.CRYING_OBSIDIAN;
            default -> Blocks.GOLD_BLOCK;
        };
        for (int u = -pad.rx(); u <= pad.rx(); u++) {
            for (int v = -pad.rz(); v <= pad.rz(); v++) {
                boolean rim = Math.abs(u) == pad.rx() || Math.abs(v) == pad.rz();
                boolean center = u == 0 && v == 0;
                Block top = switch (pad.kind()) {
                    case ICE -> rim ? Blocks.PACKED_ICE : Blocks.BLUE_ICE;
                    case TUNNEL -> Math.abs(v) == 2 ? Blocks.GREEN_TERRACOTTA : Blocks.BAMBOO_MOSAIC;
                    case DROP -> rim ? Blocks.PURPLE_STAINED_GLASS : center ? Blocks.SEA_LANTERN : Blocks.AMETHYST_BLOCK;
                    case EMBER -> center ? Blocks.SHROOMLIGHT : Blocks.RED_NETHER_BRICKS;
                    case BRIDGE -> center ? Blocks.STRIPPED_OAK_LOG : Blocks.SPRUCE_PLANKS;
                    case SIGNAL -> center ? Blocks.SEA_LANTERN : Blocks.POLISHED_BLACKSTONE_BRICKS;
                    case RELAY -> center ? Blocks.SEA_LANTERN : Blocks.DIAMOND_BLOCK;
                    default -> center ? Blocks.SEA_LANTERN : rim && u != 0 && v != 0 ? trim : Blocks.SMOOTH_QUARTZ;
                };
                put(x + u, y, z + v, top);
                if (pad.kind() != Kind.BRIDGE)
                    put(x + u, y - 1, z + v, pad.kind() == Kind.EMBER ? Blocks.ORANGE_STAINED_GLASS
                            : rim ? trim : Blocks.DARK_PRISMARINE);
            }
        }
        switch (pad.kind()) {
            case TUNNEL -> {
                // The middle three blocks leave 1.5 blocks of headroom. Three blocks
                // of full-height floor at each end let a sprint jump settle safely.
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        put(x + dx, y + 2, z + dz, Blocks.SMOOTH_QUARTZ_SLAB);
                        put(x + dx, y + 3, z + dz, dz == 0 ? Blocks.VERDANT_FROGLIGHT : Blocks.DARK_PRISMARINE);
                    }
                    for (int side : new int[]{-3, 3}) {
                        for (int dy = -1; dy <= 3; dy++) put(x + dx, y + dy, z + side, Blocks.BAMBOO_BLOCK);
                        put(x + dx, y + 4, z + side, Blocks.MOSS_BLOCK);
                    }
                }
            }
            case ICE -> {
                // Never put gold in the skating line. Light the next frozen floe from below.
                for (int side : new int[]{-1, 1}) {
                    put(x + 2 * side, y - 2, z, Blocks.SEA_LANTERN);
                    for (int i = 3; i < 6; i++) put(x + 2 * side, y - i, z, Blocks.LIGHT_BLUE_STAINED_GLASS);
                }
            }
            case BRIDGE -> {
                for (int side : new int[]{-1, 1}) {
                    int dx = pad.rx() * side, dz = pad.rz() * side;
                    put(x + dx, y - 1, z + dz, Blocks.STRIPPED_SPRUCE_LOG);
                    put(x + dx, y - 2, z + dz, Blocks.WAXED_CUT_COPPER);
                    put(x + dx, y - 3, z + dz, Blocks.OCHRE_FROGLIGHT);
                }
            }
            case EMBER -> {
                for (int i = 2; i <= 4; i++) put(x, y - i, z, i == 3 ? Blocks.SHROOMLIGHT : Blocks.BLACKSTONE);
            }
            case SIGNAL -> {
                for (int side : new int[]{-2, 2}) {
                    put(x, y - 1, z + side, Blocks.POLISHED_BLACKSTONE);
                    put(x, y, z + side, Blocks.CYAN_STAINED_GLASS);
                    put(x, y + 1, z + side, Blocks.SEA_LANTERN);
                }
            }
            default -> {
                put(x, y - 2, z, Blocks.QUARTZ_PILLAR);
                put(x, y - 3, z, trim);
                put(x, y - 4, z, Blocks.SEA_LANTERN);
                put(x, y - 5, z, pad.kind() == Kind.DROP ? Blocks.MAGENTA_STAINED_GLASS : Blocks.CYAN_STAINED_GLASS);
            }
        }
    }

    private void originalTile(Pad pad, int stage) {
        int y = pad.height() - 1;
        Block trim = switch (stage) {
            case 0 -> Blocks.LIGHT_BLUE_STAINED_GLASS;
            case 1 -> Blocks.WAXED_OXIDIZED_CUT_COPPER;
            case 2 -> Blocks.AMETHYST_BLOCK;
            case 3 -> Blocks.LAPIS_BLOCK;
            case 4 -> Blocks.WAXED_CUT_COPPER;
            default -> Blocks.GOLD_BLOCK;
        };
        boolean narrow = pad.rx() == 0 || pad.rz() == 0;
        for (int dx = -pad.rx(); dx <= pad.rx(); dx++) {
            for (int dz = -pad.rz(); dz <= pad.rz(); dz++) {
                int d = Math.abs(dx) + Math.abs(dz);
                put(pad.x() + dx, y, pad.z() + dz, d == 0 ? Blocks.SEA_LANTERN : d == 2 || narrow ? trim : Blocks.SMOOTH_QUARTZ);
                put(pad.x() + dx, y - 1, pad.z() + dz, d == 2 ? Blocks.GOLD_BLOCK : Blocks.DARK_PRISMARINE);
            }
        }
        put(pad.x(), y - 2, pad.z(), Blocks.QUARTZ_PILLAR);
        put(pad.x(), y - 3, pad.z(), trim);
        put(pad.x(), y - 4, pad.z(), Blocks.SEA_LANTERN);
        put(pad.x(), y - 5, pad.z(), Blocks.CYAN_STAINED_GLASS);
    }

    private void arrow(Pad pad, Pad next) {
        int dx = next.x() - pad.x(), dz = next.z() - pad.z();
        boolean alongX = Math.abs(dx) >= Math.abs(dz);
        int x = alongX ? Integer.signum(dx) : 0, z = alongX ? 0 : Integer.signum(dz);
        int r = alongX ? pad.rx() : pad.rz(), y = pad.height() - 1;
        if (r == 0) {
            put(pad.x(), y, pad.z(), Blocks.GOLD_BLOCK);
            put(pad.x(), y - 1, pad.z(), Blocks.SEA_LANTERN);
            return;
        }
        put(pad.x() + x * r, y, pad.z() + z * r, Blocks.GOLD_BLOCK);
        if (pad.kind() == Kind.BRIDGE) return;
        for (int side : new int[]{-1, 1}) {
            put(pad.x() + x * (r - 1) + side * z, y, pad.z() + z * (r - 1) + side * x, Blocks.GOLD_BLOCK);
        }
    }

    private void outpost(int x, int z, int y, int height) {
        island(x, z, y, 5);
        tower(x, z, y, 2, height);
    }

    private void island(int cx, int cz, int y, int r) {
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                double distance = Math.hypot(x, z);
                if (distance > r + .3) continue;
                int depth = (int)((r + .5 - distance) * 1.12) + 2 + Math.floorMod(x * 7 + z * 13, 3);
                put(cx + x, y, cz + z, distance >= r - .6 ? Blocks.QUARTZ_BRICKS : Blocks.DARK_PRISMARINE);
                for (int i = 1; i <= depth; i++) {
                    Block block = i == 1 ? Blocks.WAXED_OXIDIZED_CUT_COPPER : i == 2 ? Blocks.GOLD_BLOCK
                            : i == depth && depth % 3 == 0 ? Blocks.AMETHYST_BLOCK : Blocks.POLISHED_DEEPSLATE;
                    put(cx + x, y - i, cz + z, block);
                }
            }
        }
    }

    private void tower(int cx, int cz, int y, int r, int height) {
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                int d = Math.max(Math.abs(x), Math.abs(z));
                boolean rib = Math.abs(x) == Math.abs(z);
                if (d == r) {
                    for (int i = 1; i <= height; i++) {
                        boolean band = i == 2 || i == height - 1 || i % 7 == 0;
                        boolean window = (x == 0 || z == 0) && i % 7 >= 3;
                        Block material = band ? Blocks.GOLD_BLOCK : rib ? Blocks.QUARTZ_PILLAR
                                : window ? Blocks.CYAN_STAINED_GLASS : Blocks.QUARTZ_BRICKS;
                        put(cx + x, y + i, cz + z, material);
                        if (window) put(cx + x - Integer.signum(x), y + i, cz + z - Integer.signum(z), Blocks.SEA_LANTERN);
                    }
                }
                int roof = (r - d) * 2;
                for (int i = 0; i <= 1; i++) put(cx + x, y + height + roof + i, cz + z,
                        rib ? Blocks.GOLD_BLOCK : i == 0 ? Blocks.DEEPSLATE_TILES : Blocks.WAXED_OXIDIZED_CUT_COPPER);
            }
        }
        put(cx, y + height + 2 * r + 2, cz, Blocks.SEA_LANTERN);
        put(cx, y + height + 2 * r + 3, cz, Blocks.AMETHYST_BLOCK);
        put(cx, y + height + 2 * r + 4, cz, Blocks.PURPLE_STAINED_GLASS);
    }

    private void jewel(int x, int z, int y, int r, Block glass) {
        for (int dy = -r * 2; dy <= r * 2; dy++) {
            int width = r - Math.abs(dy) / 2;
            for (int dx = -width; dx <= width; dx++) {
                for (int dz = -width; dz <= width; dz++) {
                    int distance = Math.abs(dx) + Math.abs(dz);
                    if (distance > width) continue;
                    Block block = distance == width ? (dy == 0 ? Blocks.GOLD_BLOCK : glass)
                            : distance + 1 == width ? Blocks.AMETHYST_BLOCK : Blocks.SEA_LANTERN;
                    put(x + dx, y + dy, z + dz, block);
                }
            }
        }
    }

    private static int key(int x, int z) { return (z + HALF) * (HALF * 2 + 1) + x + HALF; }

    private void put(int x, int y, int z, Block block) {
        if (Math.abs(x) > HALF || Math.abs(z) > HALF || y < LOW || y > HIGH)
            throw new IllegalStateException("Parkour decoration outside reserved airspace");
        columns.computeIfAbsent(key(x, z), ignored -> new Block[HIGH - LOW + 1])[y - LOW] = block;
    }

    @Override public void paint(int dx, int dz, HubBuilder.Column out) {
        Block[] stack = columns.get(key(dx, dz));
        if (stack == null) return;
        for (int i = 0; i < stack.length; i++) {
            Block block = stack[i];
            if (block == null) continue;
            if (block == Blocks.SMOOTH_QUARTZ_SLAB)
                out.set(LOW + i, block.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
            else out.set(LOW + i, block);
        }
    }
}
