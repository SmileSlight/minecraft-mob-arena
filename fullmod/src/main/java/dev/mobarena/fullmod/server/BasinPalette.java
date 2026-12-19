package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.BasinWater;
import dev.mobarena.fullmod.match.MatchMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/** Shared server and distant-camera painter. Prior layouts remain available for safe migration. */
public final class BasinPalette {
    public static final int MIN = -20;
    public static final int MAX = 14;
    public static int min(MatchMap map) { return map.singleLane() ? MIN : -2; }
    private record Plaza(Vec3 center, int side, int radius) {}
    private final MatchMap map;
    private final ImportedVolume volume;
    private final boolean legacy;
    private final Vec3[] fountains;
    private final Vec3[] shops;
    private final Vec3 baron, dragon;
    private final List<Plaza> plazas = new ArrayList<>();
    private final BlockState[] column = new BlockState[MAX - MIN + 1];

    public BasinPalette(MatchMap map) {
        this(map, map.layoutVersion() < 7 ? null : ImportedVolume.of(map));
    }

    /** The first Blender import used one coloured solid span per X/Z column. */
    static BasinPalette heightField(MatchMap map) {
        if (map.voxels() == null) throw new IllegalArgumentException("No imported height field");
        // Use the archived navigation grid too: old grass and merchant columns must match the save.
        return new BasinPalette(map.layoutVersion() == 8 ? map.riftV6Layout() : map, null);
    }

    private BasinPalette(MatchMap map, ImportedVolume volume) {
        this.map = map;
        this.volume = volume;
        legacy = map.layoutVersion() < 5;
        fountains = new Vec3[] {map.fountain(0), map.fountain(1)};
        shops = new Vec3[] {map.shop(0), map.shop(1)};
        if (map.voxels() != null) {
            baron = dragon = null;
            return;
        }
        baron = campCenter("baron");
        dragon = campCenter("dragon");
        for (int side = 0; side < 2; side++) {
            plazas.add(new Plaza(map.nexus(side), side, 6));
            for (int index = 0; index < 2; index++) plazas.add(new Plaza(map.baseTower(side, index), side, 3));
            for (int lane = 0; lane < 3; lane++) {
                plazas.add(new Plaza(map.inhibitor(side, lane), side, 4));
                for (int tier = 0; tier < 3; tier++) plazas.add(new Plaza(map.tower(side, lane, tier), side, 3));
            }
        }
    }

    private Vec3 campCenter(String kind) {
        return map.camps().stream().filter(c -> c.kind().equals(kind)).findFirst().orElseThrow().pos();
    }

    /** A stable snapshot for a distant camera. The server painter keeps using its scratch column. */
    public BlockState[] snapshot(int worldX, int worldZ) {
        prepare(worldX, worldZ);
        return column.clone();
    }

    BlockState at(int height) { return column[height - MIN]; }
    private void place(int height, Block block) { column[height - MIN] = block.defaultBlockState(); }

    void prepare(int worldX, int worldZ) {
        Arrays.fill(column, null);
        int x = worldX - map.centerX(), z = worldZ - map.centerZ();
        int variation = speckle(x, z);
        int edge = Math.max(Math.abs(x), Math.abs(z));
        if (map.voxels() != null) {
            imported(x,z,edge,variation);
            return;
        }
        Vec3 point = map.at(x, z);
        if (edge >= MatchMap.HALF - 1) {
            rim(x, z, edge, variation);
            return;
        }
        int side = z > x ? 0 : 1;
        int sign = side == 0 ? 1 : -1;
        Vec3 shop = shops[side];
        if (merchant((int) (point.x - shop.x) * sign, (int) (point.z - shop.z) * sign, side)) return;
        if (map.wall(point)) {
            ridge(x, z, variation, point);
            return;
        }
        if (map.brush(point)) {
            brush(variation);
            return;
        }
        Vec3 spring = fountains[side];
        if (fountain((int) (point.x - spring.x), (int) (point.z - spring.z), side)) return;
        // Building bodies belong to MatchUnits, so a destroyed structure leaves a walkable plinth.
        for (Plaza plaza : plazas) {
            double dx = point.x - plaza.center.x, dz = point.z - plaza.center.z;
            double radius = plaza.radius + .5;
            if (dx * dx + dz * dz <= radius * radius) {
                plinth((int) dx, (int) dz, plaza);
                return;
            }
        }
        double lane = map.distanceToLane(point.x, point.z);
        double river = map.distanceToRiver(point.x, point.z);
        if (lane <= 5.25) {
            road(x, z, lane, river, side, variation);
            return;
        }
        if (camp(point, variation)) return;
        if (river < 7.5 + (legacy ? (variation & 3) * .27 : 0)) {
            channel(x, z, river, variation);
        } else if (x * sign < -57 && z * sign > 57 && (z - x) * sign >= 133) {
            courtyard(x, z, side, variation);
        } else {
            undergrowth(x, z, variation);
        }
    }

    /** Keep the two ownership markers and interactive shop independent of the authored mesh. */
    private void imported(int x, int z, int edge, int variation) {
        if (z == -MatchMap.HALF && x <= -MatchMap.HALF + 1) {
            if (map.singleLane()) {
                place(-20, Blocks.DEEPSLATE_TILES);
                place(-19, Blocks.POLISHED_BLACKSTONE);
            } else rim(x, z, edge, variation);
            return;
        }
        int side = z > x ? 0 : 1, sign = side == 0 ? 1 : -1;
        var shop = shops[side];
        if (merchant((map.centerX()+x-(int)Math.floor(shop.x))*sign,
                (map.centerZ()+z-(int)Math.floor(shop.z))*sign,side)) return;
        var data = map.voxels();
        int top = data.height(x, z);
        if (volume != null) {
            volume.column(x, z, column);
        } else {
            if (top == -128) return;
            int form = data.formation(x, z);
            Block cap = ImportedBlocks.cap(data.material(x, z));
            for (int y = data.bottom(x, z); y < top; y++)
                place(y, ImportedBlocks.stratum(form, cap, y, top, x, z, variation));
        }
        if (top == 0 && map.brush(map.at(x, z))) {
            // Preserve the bridge underside but use the exact same grass and sight footprint.
            Arrays.fill(column, -MIN, column.length, null);
            brush(variation);
        }
    }

    private static Block inlay(int side) { return side == 0 ? Blocks.PRISMARINE_BRICKS : Blocks.RED_NETHER_BRICKS; }
    private static Block glass(int side) { return side == 0 ? Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.RED_STAINED_GLASS; }
    private static Block light(int side) { return side == 0 ? Blocks.SEA_LANTERN : Blocks.OCHRE_FROGLIGHT; }

    private void rim(int x, int z, int edge, int variation) {
        int along = Math.min(Math.abs(x), Math.abs(z));
        boolean post = along % 14 <= 1;
        place(-1, Blocks.DEEPSLATE_TILES);
        place(0, Blocks.DEEPSLATE_BRICKS);
        place(1, (variation & 3) == 0 ? Blocks.MOSSY_STONE_BRICKS : Blocks.TUFF_BRICKS);
        place(2, post ? Blocks.CHISELED_TUFF_BRICKS : Blocks.POLISHED_TUFF);
        if (post) {
            place(3, Blocks.WAXED_OXIDIZED_CUT_COPPER);
            place(4, Blocks.VERDANT_FROGLIGHT);
            place(5, Blocks.DARK_PRISMARINE);
        } else if (edge == MatchMap.HALF) {
            place(3, Blocks.MOSS_BLOCK);
            if ((variation & 7) < 5) leaves(4, variation);
        }
    }

    private void leaves(int height, int variation) {
        Block foliage = (variation & 7) == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES;
        column[height - MIN] = foliage.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true);
    }

    private void ridge(int x, int z, int variation, Vec3 point) {
        boolean pit = point.distanceToSqr(x < 0 ? baron : dragon) < 185;
        int cliff = speckle(Math.floorDiv(x, 4), Math.floorDiv(z, 4));
        int height = 2 + (cliff & 1) + ((variation & 15) < 3 ? 1 : 0);
        // In the new basin, the two pits have different rock strata and lit seams.
        if (pit && !legacy) {
            boolean north = x < 0;
            Block vein = north ? Blocks.AMETHYST_BLOCK : Blocks.WAXED_EXPOSED_CUT_COPPER;
            place(-1, Blocks.DEEPSLATE_BRICKS);
            place(0, north ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.POLISHED_BASALT);
            for (int h = 1; h < height; h++)
                place(h, (variation >> (h * 2) & 3) == 0 ? vein :
                        north ? Blocks.BLACKSTONE : Blocks.TUFF_BRICKS);
            place(height, (variation & 15) == 0
                    ? north ? Blocks.PEARLESCENT_FROGLIGHT : Blocks.OCHRE_FROGLIGHT
                    : (cliff & 6) == 0 ? vein : Blocks.CHISELED_DEEPSLATE);
            return;
        }
        place(-1, Blocks.TUFF);
        for (int i = 0; i < height; i++) {
            Block rock = ((variation >> (i * 2)) & 3) == 0 ? Blocks.COBBLED_DEEPSLATE : Blocks.TUFF;
            if (i == 0 && (variation & 3) == 0) rock = Blocks.MOSSY_COBBLESTONE;
            if (pit && ((variation >> (i + 1)) & 7) == 1) {
                rock = x < 0 ? Blocks.AMETHYST_BLOCK : Blocks.WAXED_EXPOSED_CUT_COPPER;
            }
            place(i, rock);
        }
        if (pit) {
            place(height, (variation & 15) == 0 ? Blocks.PEARLESCENT_FROGLIGHT : Blocks.POLISHED_BLACKSTONE_BRICKS);
        } else {
            place(height, Blocks.MOSS_BLOCK);
            if ((cliff & 6) != 0) leaves(height + 1, variation);
        }
    }

    private void brush(int variation) {
        place(-1, Blocks.MOSS_BLOCK);
        if ((variation & 7) == 0) {
            place(0, Blocks.FERN);
            return;
        }
        BlockState plant = ((variation & 3) == 0 ? Blocks.LARGE_FERN : Blocks.TALL_GRASS).defaultBlockState();
        column[-MIN] = plant.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER);
        column[1 - MIN] = plant.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
    }

    // A striped awning and a pair of lanterns mark the shop without a container or extra NPC.
    private static boolean merchantColumn(int x, int z) {
        return Math.abs(x) <= 3 && z >= 0 && z <= 3;
    }

    /** Resolve only the actual shop blocks, including the open stall's deck and stepped canopy. */
    public BlockState merchantBlock(int side, BlockPos pos) {
        if (side < 0 || side >= shops.length) return null;
        int sign = side == 0 ? 1 : -1;
        int x = (pos.getX() - (int)Math.floor(shops[side].x)) * sign;
        int z = (pos.getZ() - (int)Math.floor(shops[side].z)) * sign;
        int y = pos.getY() - map.groundY();
        if (y < -1 || y > MAX || !merchantColumn(x, z)) return null;
        return snapshot(pos.getX(), pos.getZ())[y - MIN];
    }

    private boolean merchant(int x, int z, int side) {
        if (!merchantColumn(x, z)) return false;
        place(-1, Blocks.DARK_OAK_PLANKS);
        if (Math.abs(x) == 2 && (z == 1 || z == 3)) {
            for (int y = 0; y < 3; y++) place(y, Blocks.STRIPPED_SPRUCE_LOG);
        } else if (z == 3 && Math.abs(x) < 2) {
            place(0, Blocks.SPRUCE_PLANKS);
            place(1, x == 0 ? Blocks.GOLD_BLOCK : Blocks.BOOKSHELF);
            place(2, Blocks.DARK_OAK_PLANKS);
        }
        if (z == 0 && Math.abs(x) == 2) place(2, Blocks.OCHRE_FROGLIGHT);
        int roof = z >= 2 ? 4 : 3;
        if (z == 2) place(3, Blocks.DARK_OAK_PLANKS);
        if (z == 3) place(3, Blocks.SPRUCE_PLANKS);
        Block fabric = side == 0 ? Blocks.CYAN_WOOL : Blocks.RED_WOOL;
        place(roof, (x & 1) == 0 ? fabric : Blocks.SMOOTH_SANDSTONE);
        return true;
    }

    private boolean fountain(int x, int z, int side) {
        int distance = x * x + z * z;
        // The fountain now sits closer to the rim. Keep its full compass inside the walls.
        if (distance > (legacy ? 75 : 40)) return false;
        boolean ray = x == 0 || z == 0 || Math.abs(x) == Math.abs(z);
        if (distance <= (legacy ? 17 : 10)) {
            place(-2, ray ? light(side) : inlay(side));
            place(-1, glass(side));
        } else if (distance <= (legacy ? 25 : 15) || distance >= (legacy ? 59 : 29)) {
            place(-1, ray ? Blocks.GOLD_BLOCK : Blocks.DARK_PRISMARINE);
        } else {
            place(-1, ray ? inlay(side) : Blocks.QUARTZ_BRICKS);
        }
        return true;
    }

    private void plinth(int dx, int dz, Plaza plaza) {
        double distance = Math.sqrt(dx * dx + dz * dz);
        boolean cardinal = dx == 0 || dz == 0;
        if (distance >= plaza.radius - .5) {
            place(-1, cardinal ? light(plaza.side) : Blocks.POLISHED_BLACKSTONE_BRICKS);
        } else if (Math.abs(dx) + Math.abs(dz) == plaza.radius - 1) {
            place(-1, Blocks.WAXED_CUT_COPPER);
        } else {
            place(-1, cardinal || distance < 2 ? inlay(plaza.side) : Blocks.POLISHED_ANDESITE);
        }
    }

    private void road(int x, int z, double lane, double river, int side, int variation) {
        // Shallow ford. Expose the same waterline along both shoulders and leave a flat
        // run of worn stone across the river so the middle lane reads clearly from above.
        if (!legacy && river < 7.5) {
            if (lane > BasinWater.FORD_HALF_WIDTH) {
                channel(x, z, river, variation);
            } else if (lane > 3.4) {
                place(-1, Math.floorMod(x - z, 8) == 0 ? Blocks.SEA_LANTERN : Blocks.DARK_PRISMARINE);
            } else {
                place(-1, (variation & 7) == 0 ? Blocks.MOSSY_STONE_BRICKS : Blocks.POLISHED_TUFF);
            }
            return;
        }
        if (legacy && river < 9.5) {
            if (lane >= 4.2) {
                place(-1, Math.floorMod(x - z, 9) == 0 ? Blocks.SEA_LANTERN : Blocks.DARK_OAK_PLANKS);
            } else {
                place(-1, Math.floorMod(x - z, 7) == 0 ? Blocks.WAXED_CUT_COPPER : Blocks.SPRUCE_PLANKS);
            }
        } else if (lane > 4.15) {
            int stripe = Math.floorMod(x - z, 16);
            place(-1, stripe == 0 ? light(side) : stripe < 5 ? inlay(side) : Blocks.TUFF_BRICKS);
        } else {
            Block paving = switch (variation & 15) {
                case 0, 1 -> Blocks.CRACKED_STONE_BRICKS;
                case 2, 3 -> Blocks.MOSSY_STONE_BRICKS;
                case 4 -> Blocks.ANDESITE;
                default -> Blocks.STONE_BRICKS;
            };
            if (lane < .6 && Math.floorMod(x - z, 8) < 2) paving = Blocks.CHISELED_STONE_BRICKS;
            place(-1, paving);
        }
    }

    private boolean camp(Vec3 point, int variation) {
        for (MatchMap.Camp camp : map.camps()) {
            boolean boss = camp.kind().equals("baron") || camp.kind().equals("dragon");
            if (camp.kind().equals("scuttle")) continue;
            double radius = boss ? 9.5 : 5.5;
            double dx = point.x - camp.pos().x, dz = point.z - camp.pos().z;
            double d2 = dx * dx + dz * dz;
            if (d2 > radius * radius) continue;
            if (map.layoutVersion() >= 4 && camp.kind().equals("gromp")) {
                // A shallow pool under a flush glass surface. No water physics or change in elevation.
                if (d2 >= 20) {
                    place(-1, dx == 0 || dz == 0 ? Blocks.VERDANT_FROGLIGHT :
                            (variation & 3) == 0 ? Blocks.MOSS_BLOCK : Blocks.MOSSY_COBBLESTONE);
                } else if (d2 <= 4) {
                    place(-1, Blocks.MOSS_BLOCK);
                } else {
                    place(-2, (variation & 7) == 0 ? Blocks.SEA_LANTERN : Blocks.DARK_PRISMARINE);
                    place(-1, (variation & 3) == 0 ? Blocks.GREEN_STAINED_GLASS : Blocks.CYAN_STAINED_GLASS);
                }
                return true;
            }
            if (!legacy && !boss) {
                clearing(camp.kind(), (int) dx, (int) dz, (int) d2, variation);
                return true;
            }
            Block accent = switch (camp.kind()) {
                case "baron" -> Blocks.AMETHYST_BLOCK;
                case "dragon" -> Blocks.WAXED_CUT_COPPER;
                case "blue" -> Blocks.LAPIS_BLOCK;
                case "red" -> Blocks.RED_NETHER_BRICKS;
                default -> Blocks.MOSSY_COBBLESTONE;
            };
            if (d2 >= (radius - 1) * (radius - 1)) {
                place(-1, dx == 0 || dz == 0 ? Blocks.OCHRE_FROGLIGHT : accent);
            } else if (d2 <= 2 || boss && Math.abs(dx) + Math.abs(dz) == 6) {
                place(-1, accent);
            } else if (boss) {
                place(-1, (variation & 3) == 0 ? Blocks.COBBLED_DEEPSLATE : Blocks.DEEPSLATE_BRICKS);
            } else {
                place(-1, (variation & 3) == 0 ? Blocks.ROOTED_DIRT : Blocks.COARSE_DIRT);
            }
            return true;
        }
        return false;
    }

    private void clearing(String kind, int x, int z, int d2, int variation) {
        // Distinct, permanent ground motifs identify empty camps without revealing their timers.
        boolean axis = x == 0 || z == 0;
        boolean bevel = Math.abs(x) + Math.abs(z) == 4;
        if (kind.equals("red") || kind.equals("blue")) {
            boolean ember = kind.equals("red");
            if (d2 <= 2 || bevel && !axis) {
                place(-2, ember ? Blocks.OCHRE_FROGLIGHT : Blocks.SEA_LANTERN);
                place(-1, ember ? Blocks.ORANGE_STAINED_GLASS : Blocks.LIGHT_BLUE_STAINED_GLASS);
            } else if (axis || d2 >= 21) {
                place(-1, ember ? Blocks.RED_NETHER_BRICKS : Blocks.LAPIS_BLOCK);
            } else place(-1, ember ? Blocks.POLISHED_BLACKSTONE_BRICKS : Blocks.DARK_PRISMARINE);
            return;
        }
        boolean fleck = (variation & 3) == 0;
        Block floor = switch (kind) {
            case "wolves" -> d2 >= 21 ? Blocks.MOSSY_COBBLESTONE : fleck ? Blocks.PODZOL : Blocks.COARSE_DIRT;
            case "krugs" -> d2 >= 21 ? Blocks.TUFF_BRICKS : fleck ? Blocks.ANDESITE : Blocks.TUFF;
            case "raptors" -> d2 >= 21 ? Blocks.ROOTED_DIRT : fleck ? Blocks.TERRACOTTA : Blocks.PACKED_MUD;
            default -> Blocks.COARSE_DIRT;
        };
        place(-1, floor);
    }

    private void channel(int x, int z, double river, int variation) {
        if (river >= BasinWater.HALF_WIDTH) {
            place(-1, (variation & 3) == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.PRISMARINE);
            return;
        }
        boolean ripple = Math.floorMod(x + z + (int) Math.round(2 * Math.sin(river)), 12) < 2;
        Block bed = ripple ? Blocks.PRISMARINE_BRICKS : Blocks.DARK_PRISMARINE;
        place(-2, (variation & 127) == 0 ? Blocks.SEA_LANTERN : bed);
        place(-1, river < 3.5 ? Blocks.CYAN_STAINED_GLASS : Blocks.LIGHT_BLUE_STAINED_GLASS);
    }

    private void courtyard(int x, int z, int side, int variation) {
        if (Math.abs(z - x) < 136) {
            place(-1, (variation & 7) == 0 ? light(side) : inlay(side));
        } else if (Math.floorMod(x + z, 8) == 0 || Math.floorMod(x - z, 8) == 0) {
            place(-1, Blocks.POLISHED_TUFF);
        } else {
            place(-1, (variation & 3) == 0 ? Blocks.POLISHED_ANDESITE : Blocks.TUFF_BRICKS);
        }
    }

    private void undergrowth(int x, int z, int variation) {
        int patch = speckle(Math.floorDiv(x, 5), Math.floorDiv(z, 5));
        boolean meadow = (patch & 3) != 0;
        place(-1, meadow ? Blocks.GRASS_BLOCK : Blocks.MOSS_BLOCK);
        switch (variation & 63) {
            case 0, 1, 2 -> place(0, meadow ? Blocks.SHORT_GRASS : Blocks.FERN);
            case 3 -> place(0, (patch & 4) == 0 ? Blocks.BLUE_ORCHID : Blocks.OXEYE_DAISY);
            default -> { }
        }
    }

    /** Stable colour noise, shared by every room and independent of the world's random stream. */
    private static int speckle(int x, int z) {
        int n = x * 31604203 ^ z * 67867967;
        n = (n ^ n >>> 16) * 0x45d9f3b;
        return n ^ n >>> 16;
    }
}
