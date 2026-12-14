package dev.mobarena.fullmod.server;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import static dev.mobarena.fullmod.server.HubBuilder.Column;
import static net.minecraft.world.level.block.Blocks.*;

/**
 * The floating Crown Court. Each call paints one vertical slice in local coordinates.
 * Built entirely from stable states, without entities, commands or a terrain schematic.
 */
final class CrownCourt {
    private static final Block MARBLE = SMOOTH_QUARTZ;
    private static final Block BRASS = WAXED_CUT_COPPER;
    private static final Block JADE = WAXED_OXIDIZED_CUT_COPPER;
    private static final Block GILT = GOLD_BLOCK;
    private static final Block FOOT = DEEPSLATE_TILES;
    private static final Block AZURE = LIGHT_BLUE_STAINED_GLASS;
    private static final Block GLOW = SEA_LANTERN;
    private static final Block AMBER = OCHRE_FROGLIGHT;

    private record Jewel(Block glass, Block stone, Block fabric, Block light) {}
    private static final Jewel SKY = new Jewel(AZURE, DIAMOND_BLOCK, CYAN_WOOL, GLOW);
    private static final Jewel SUN = new Jewel(YELLOW_STAINED_GLASS, GILT, YELLOW_WOOL, AMBER);
    private static final Jewel DAWN = new Jewel(ORANGE_STAINED_GLASS, BRASS, RED_WOOL, SHROOMLIGHT);
    private static final Jewel ROSE = new Jewel(PINK_STAINED_GLASS, PINK_GLAZED_TERRACOTTA, PINK_WOOL, PEARLESCENT_FROGLIGHT);
    private static final Jewel DUSK = new Jewel(PURPLE_STAINED_GLASS, AMETHYST_BLOCK, PURPLE_WOOL, PEARLESCENT_FROGLIGHT);

    private CrownCourt() {}

    static void paint(int x, int z, Column c) {
        int a = Math.abs(x), b = Math.abs(z);
        int h = height(z);
        if (!land(a, z)) {
            islet(c, a - 67, b - 63, z < 0 ? 13 : 9, z < 0 ? SKY : DUSK, true);
            islet(c, a - 71, z, 6, x < 0 ? SUN : ROSE, false);
            islet(c, a - 33, z - 69, 4, SKY, false);
            return;
        }
        island(c, x, z, h);
        pavement(c, x, z, h);
        if (!land(a + 1, z) || !land(a, z - 1) || !land(a, z + 1)) rail(c, h, a + b);
        if (a <= 7 && Math.abs(z - 13) <= 6) fountain(c, x, z - 13, 0, 5, SKY);
        if (Math.abs(a - 13) <= 5 && Math.abs(z + 22) <= 5) fountain(c, a - 13, z + 22, 3, 4, SKY);
        if (Math.abs(a - 40) <= 5 && Math.abs(z - 24) <= 5) fountain(c, a - 40, z - 24, 4, 4, DUSK);

        // Two walkable upper galleries and flanking arcades. The south terrace holds the stairs.
        if (a >= 12 && a <= 46 && Math.abs(z + 43) <= 4) arcade(c, a - 12, z + 43, 5, 17, true);
        if (a >= 46 && a <= 54 && b <= 35) arcade(c, z + 35, a - 50, h, 17, false);
        if (a <= 46 && Math.abs(z - 43) <= 4) arcade(c, a, z - 43, 4, 17, false);
        if (Math.abs(a - 19) <= 4 && z >= 26 && z <= 40) gallerySteps(c, a - 19, z);
        if (Math.abs(a - 45) <= 8 && Math.abs(z + 34) <= 8) tower(c, a - 45, z + 34, 3, 6, 26, SKY);
        if (Math.abs(a - 45) <= 8 && Math.abs(z - 34) <= 8) tower(c, a - 45, z - 34, 4, 6, 23, DUSK);
        if (a >= 46 && a <= 54 && b >= 26 && b <= 47) cornerPassage(c, a, b);

        // Broad north façade behind the five entrances, framed by a pair of spires.
        if (a <= 10 && z <= -44) tower(c, x, z + 55, 5, 8, 42, SKY);
        if (Math.abs(a - 14) <= 7 && z <= -40) tower(c, a - 14, z + 48, 5, 5, 33, SKY);
        if (a <= 9 && z >= 36 && z <= 50) shrine(c, x, z - 43);

        // Spaces facing the five gates remain clear above the floor for players and floating labels.
        if (a <= 12 && Math.abs(z + 40) <= 6) gate(c, x, z + 40, 5, 8, SKY);
        if (Math.abs(a - 25) <= 9 && Math.abs(z + 27) <= 5)
            gate(c, a - 25, z + 27, 3, 5, x < 0 ? DAWN : DUSK);
        if (Math.abs(a - 37) <= 5 && b <= 9)
            gate(c, z, 37 - a, 0, 5, x < 0 ? SUN : ROSE);
        if (Math.abs(a - 35) <= 4 && Math.abs(b - 13) <= 3)
            stall(c, 35 - a, b - 13, h, x < 0 ? SUN : ROSE);
        if (Math.abs(a - 38) <= 4 && Math.abs(z + 22) <= 3)
            stall(c, 38 - a, z + 22, h, x < 0 ? DAWN : DUSK);
        if (a >= 9 && a <= 11 && (Math.abs(z + 8) <= 1 || Math.abs(z + 30) <= 1 || Math.abs(z - 8) <= 1))
            standard(c, a - 10, Math.min(Math.abs(b - 8), Math.abs(z + 30)), h, SKY);
        if (Math.abs(a - 22) <= 1 && Math.abs(b - 7) <= 1) standard(c, a - 22, b - 7, h, x < 0 ? SUN : ROSE);

        garden(c, a - 16, z - 14, 0, x > 0);
        garden(c, a - 30, z - 22, 4, x < 0);
        garden(c, a - 41, z + 8, 0, x < 0);
        garden(c, a - 25, z + 36, 5, x > 0);
        garden(c, a - 8, z - 30, 4, true);
        garden(c, a - 34, z - 34, 4, false);
        if (a >= 8 && a <= 10 && z < -17 && z > -25) {
            if (a == 9) c.set(h, stair(QUARTZ_STAIRS, x < 0 ? Direction.WEST : Direction.EAST));
            if (a == 10 && (z == -18 || z == -24)) c.set(h, CHISELED_QUARTZ_BLOCK);
        }
    }

    private static boolean land(int a, int z) {
        return a <= 57 && (Math.abs(z) <= 55 && a + Math.abs(z) <= 96
                || a <= 24 && z <= -50 && z >= -66 && a - z <= 80);
    }

    private static int height(int z) {
        if (z <= -12) return Math.min(3, -z - 11) + Math.clamp(-z - 30, 0, 2);
        return Math.clamp(z - 18, 0, 4);
    }

    private static boolean step(int z) {
        return z <= -12 && z >= -14 || z == -31 || z == -32 || z >= 19 && z <= 22;
    }

    private static BlockState stair(Block block, Direction facing) {
        return block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }

    private static int variation(int x, int z) {
        int n = x * 31723 + z * 11117;
        return (n * 1426517 ^ n >>> 11) & 255;
    }

    private static void island(Column c, int x, int z, int h) {
        int a = Math.abs(x), b = Math.abs(z);
        int n = variation(a, z);
        c.set(h - 2, POLISHED_DEEPSLATE);
        c.set(h - 3, (n & 7) == 0 ? TUFF_BRICKS : DEEPSLATE_BRICKS);
        boolean perimeter = !land(a + 4, z) || !land(a, z - 4) || !land(a, z + 4);
        if (perimeter) {
            int depth = 5 + variation(a / 3, b / 3) % 6;
            c.fill(h - depth, h - 4, (n & 3) == 1 ? TUFF_BRICKS : COBBLED_DEEPSLATE);
            c.set(h - 3, DARK_PRISMARINE);
            c.set(h - 2, BRASS);
            if (n < 11) c.fill(h - depth - 2, h - depth - 1, AMETHYST_BLOCK);
        } else if (a % 13 < 2 && b % 13 < 2) {
            int depth = 7 + variation(a / 13, b / 13) % 10;
            c.fill(h - depth, h - 4, FOOT);
            c.set(h - depth, AZURE);
            c.set(h - depth + 1, GLOW);
        }
    }

    private static void pavement(Column c, int x, int z, int h) {
        int a = Math.abs(x), b = Math.abs(z), n = variation(a, z);
        int edge = Math.min(a, b);
        if (z <= 0 && z >= -29) edge = Math.min(edge, Math.abs(a - 25));
        if (z >= 0 && z <= 29) edge = Math.min(edge, Math.abs(a - 19));
        Block tile;
        if (edge <= 6) {
            tile = switch (edge) {
                case 0 -> (a + b) % 8 == 0 ? GLOW : PRISMARINE_BRICKS;
                case 1, 2 -> (a + b) % 7 == 0 ? POLISHED_DIORITE : QUARTZ_BRICKS;
                case 3 -> MARBLE;
                case 4 -> (a + b) % 6 == 0 ? AMBER : BRASS;
                case 5 -> DARK_PRISMARINE;
                default -> POLISHED_ANDESITE;
            };
        } else {
            int grid = Math.floorMod(a + z, 8);
            tile = grid == 0 || Math.floorMod(a - z, 8) == 0 ? POLISHED_TUFF
                    : n < 35 ? TUFF_BRICKS : n < 85 ? SMOOTH_STONE : STONE_BRICKS;
        }
        if (step(z)) {
            tile = edge == 4 ? WAXED_CUT_COPPER_STAIRS : edge <= 6 ? QUARTZ_STAIRS : STONE_BRICK_STAIRS;
            c.set(h - 1, stair(tile, z < 0 ? Direction.NORTH : Direction.SOUTH));
            return;
        }
        if (a <= 11 && b <= 11) {
            double r = Math.hypot(a, b);
            if (r < 11) {
                tile = r > 10 ? FOOT : r > 9 ? BRASS : r > 8 ? GLOW : r > 7 ? DARK_PRISMARINE
                        : a == b ? GILT : a == 0 || b == 0 ? PRISMARINE_BRICKS
                        : a + b == 5 ? GLOW : a + b < 5 ? CYAN_STAINED_GLASS : MARBLE;
                if (a + b < 5) c.set(h - 2, GLOW);
            }
        }
        c.set(h - 1, tile);
    }

    private static void rail(Column c, int h, int t) {
        c.set(h, DARK_PRISMARINE);
        if (t % 6 == 0) {
            c.set(h + 1, CHISELED_QUARTZ_BLOCK);
            c.set(h + 2, AMBER);
            c.set(h + 3, PRISMARINE_BRICK_SLAB);
        } else c.set(h + 1, QUARTZ_SLAB);
    }
    /** Pointed arch with an inner ribbon of light, fluted pillars and a suspended cut gem. */
    private static void gate(Column c, int u, int v, int h, int r, Jewel accent) {
        int a = Math.abs(u), depth = Math.abs(v);
        boolean royal = r == 8;
        int shaft = royal ? 10 : 7;
        double d = Math.hypot(u, v);
        if (d <= r * .81 && depth <= (royal ? 6 : 4)) {
            int diamond = a + depth;
            c.set(h - 2, accent.light);
            c.set(h - 1, d > r * .81 - 1 ? GILT : diamond == r / 2 ? accent.light
                    : u == 0 || v == 0 ? accent.glass : DARK_PRISMARINE);
        }
        if (a <= r + 2 && depth <= 2) {
            int curve = shaft + (int)Math.round(Math.sqrt(Math.max(0, r * r - a * a))) + Math.max(0, 2 - a);
            if (a >= r) {
                int cap = h + shaft;
                boolean side = a == r || a == r + 2 || depth == 2;
                c.fill(h, cap + 1, side ? QUARTZ_PILLAR : PRISMARINE_BRICKS);
                c.set(h, FOOT);
                c.set(h + 1, BRASS);
                c.set(cap - 1, GILT);
                c.set(cap, CHISELED_QUARTZ_BLOCK);
                if (depth == 2 && a == r + 1) {
                    c.fill(h + 2, cap - 2, accent.stone);
                    c.set(h + 3, accent.light);
                    c.set(cap - 2, accent.light);
                }
                c.fill(cap + 1, cap + 4 - (a - r), depth < 2 ? GILT : MARBLE);
                if (a == r + 1 && depth == 0) {
                    c.set(cap + 4, accent.light);
                    c.fill(cap + 5, cap + 7, accent.glass);
                    c.set(cap + 8, END_ROD);
                }
            } else {
                c.set(h + curve, depth == 2 ? GILT : accent.light);
                c.fill(h + curve + 1, h + curve + 3, depth == 2 ? BRASS : GILT);
                c.set(h + curve + 2, depth == 2 ? GILT : MARBLE);
                c.set(h + curve + 4, depth == 2 ? GILT : DARK_PRISMARINE);
                if (depth == 2 && a % 3 == 0) c.set(h + curve + 2, AMBER);
                if (depth == 1 && a >= r - 2) c.set(h + curve - 1, accent.glass);
            }
        }
        if (a <= 2 && depth <= 1) {
            int top = h + shaft + r + 1;
            if (u == 0 && v == 0) c.fill(top - 3, top + 6, GILT);
            jewel(c, u, v, top - 4, 3, 2, accent);
        }
        if (a == r + 3 && depth <= 1) {
            c.fill(h, h + shaft - 2, DEEPSLATE_BRICKS);
            c.set(h + shaft - 1, GILT);
            if (v == 0) c.set(h + shaft, accent.light);
        }
        if (depth == 3 && a >= r - 1 && a <= r + 3) {
            int k = a - r - 1;
            if (Math.abs(k) != 2) {
                c.set(h + shaft, GILT);
                c.fill(h + 3 + Math.abs(k), h + shaft - 1, accent.fabric);
                c.set(h + 3 + Math.abs(k), BRASS);
                c.set(h + shaft - 2 - Math.abs(k), MARBLE);
            }
        }
    }

    private static void jewel(Column c, int dx, int dz, int mid, int length, int radius, Jewel accent) {
        int ring = Math.abs(dx) + Math.abs(dz);
        if (ring > radius) return;
        int height = (int)Math.round(length * (1.0 - ring / (radius + .5)));
        c.fill(mid - height, mid + height, accent.glass);
        if (ring == 0) c.fill(mid - height + 1, mid + height - 1, accent.light);
        else if (ring < radius) c.fill(mid - 1, mid + 1, accent.stone);
    }

    private static void standard(Column c, int x, int z, int h, Jewel accent) {
        int d = Math.abs(x) + Math.abs(z);
        if (d > 1) return;
        c.set(h, FOOT);
        c.set(h + 1, d == 0 ? BRASS : CHISELED_QUARTZ_BLOCK);
        if (d == 0) {
            c.fill(h + 2, h + 4, QUARTZ_PILLAR);
            c.set(h + 5, GILT);
            c.set(h + 6, accent.light);
            c.set(h + 7, accent.glass);
            c.set(h + 8, END_ROD);
        } else {
            c.set(h + 5, DARK_PRISMARINE);
            c.set(h + 6, accent.glass);
        }
    }

    /** Octagonal keep with two balconies, lancet windows, stepped copper roof and a light spear. */
    private static void tower(Column c, int x, int z, int h, int r, int roof, Jewel accent) {
        int a = Math.abs(x), b = Math.abs(z);
        int d = Math.max(Math.max(a, b), (int)Math.round((a + b) * .71));
        if (d > r + 1) return;
        int gallery = h + (roof - h) / 2;
        boolean pillar = Math.min(a, b) == (r + 1) / 2 || a == b;
        boolean window = Math.min(a, b) <= 1;
        if (d <= r) {
            c.fill(h, h + 1, FOOT);
            c.set(h + 2, BRASS);
            c.set(h + 3, MARBLE);
            if (d == r || d == r - 1) {
                c.fill(h + 4, roof, d == r ? pillar ? QUARTZ_PILLAR : QUARTZ_BRICKS : DARK_PRISMARINE);
                for (int row = 0; row < 2; row++) {
                    int base = row == 0 ? h + 4 : gallery + 2;
                    int tip = (row == 0 ? gallery : roof) - 2 - Math.min(a, b);
                    if (window && tip >= base) {
                        c.fill(base, tip, d == r ? accent.glass : accent.light);
                        c.set(tip + 1, GILT);
                    }
                }
                c.set(gallery, PRISMARINE_BRICKS);
                c.set(gallery + 1, GILT);
                c.set(roof - 1, BRASS);
            }
            if (d == 0) c.fill(h, roof - 1, POLISHED_TUFF);
            c.set(gallery, DARK_PRISMARINE);
            c.set(roof, DARK_PRISMARINE);
        }
        if (d == r + 1) {
            c.set(h, CHISELED_QUARTZ_BLOCK);
            c.set(h + 1, QUARTZ_SLAB);
            c.set(gallery, BRASS);
            c.set(gallery + 1, pillar ? AMBER : QUARTZ_SLAB);
            if (pillar) {
                c.fill(h + 2, gallery - 1, QUARTZ_PILLAR);
                c.fill(roof - 3, roof, QUARTZ_PILLAR);
            }
        }
        int pitch = r == 8 ? 3 : 2;
        int crest = roof + 2 + (r + 1 - d) * pitch;
        c.fill(crest - pitch - 1, crest, pillar ? BRASS : JADE);
        c.set(crest, d == r + 1 || d == 1 ? GILT : pillar ? GILT : DARK_PRISMARINE);
        if (d == 0) {
            c.set(crest + 1, accent.light);
            c.set(crest + 2, accent.stone);
            c.fill(crest + 3, crest + 5, accent.glass);
            c.set(crest + 6, END_ROD);
        } else if (d == r + 1 && Math.min(a, b) == 0) {
            c.fill(crest + 1, crest + 3, MARBLE);
            c.set(crest + 4, accent.light);
            c.set(crest + 5, END_ROD);
        }
    }

    private static void arcade(Column c, int along, int across, int base, int floor, boolean roof) {
        int d = Math.abs(across);
        int t = Math.floorMod(along, 9), k = Math.min(t, 9 - t);
        if (d == 3) {
            if (k <= 1) {
                c.fill(base, floor - 2, k == 0 ? QUARTZ_PILLAR : MARBLE);
                c.set(base, FOOT);
                c.set(base + 1, BRASS);
                c.set(floor - 4, GILT);
            } else {
                int start = floor - 5 + (k - 2);
                c.fill(start, floor - 2, MARBLE);
                c.set(start, BRASS);
            }
        }
        c.set(floor - 2, d == 4 ? GILT : DARK_PRISMARINE);
        c.set(floor - 1, d == 4 ? PRISMARINE_BRICKS : d == 3 ? BRASS : QUARTZ_BRICKS);
        if (d == 4) {
            c.set(floor, k == 0 ? GILT : QUARTZ_SLAB);
            if (k == 0) c.set(floor + 1, AMBER);
        }
        if (d == 0 && k == 4) {
            c.set(floor - 3, BRASS);
            c.set(floor - 4, AMBER);
            c.set(floor - 5, DARK_PRISMARINE_SLAB);
        }
        if (roof) {
            if (d == 3 && k == 0) c.fill(floor, floor + 6, QUARTZ_PILLAR);
            c.set(floor + 6, DARK_PRISMARINE);
            c.fill(floor + 9 - d, floor + 10 - d, k == 0 ? BRASS : JADE);
            if (d == 0) c.set(floor + 11, GILT);
        }
    }

    private static void gallerySteps(Column c, int x, int z) {
        int h = Math.min(17, 5 + z - 26);
        c.clear(h, 20);
        c.fill(4, h - 2, POLISHED_TUFF);
        if (z < 39) c.set(h - 1, stair(QUARTZ_STAIRS, Direction.SOUTH));
        else c.set(h - 1, MARBLE);
        if (Math.abs(x) == 4) {
            c.set(h - 1, BRASS);
            c.set(h, z % 4 == 0 ? AMBER : DARK_PRISMARINE);
        }
    }

    private static void cornerPassage(Column c, int a, int b) {
        // A covered passage cuts through each flanking tower, then turns onto the cross gallery.
        if (a >= 49 && a <= 51 && b <= 41) {
            c.clear(17, 20);
            c.set(16, QUARTZ_BRICKS);
            if (b >= 29 && b <= 39) c.set(21, b == 34 ? GLOW : DARK_PRISMARINE);
        }
        if (b < 36 || a < 49 && b < 40) return;
        boolean rim = a == 54 || b == 47 || a + b >= 96 || a == 46 && b < 40;
        c.set(15, rim ? GILT : DARK_PRISMARINE);
        c.set(16, rim ? PRISMARINE_BRICKS : QUARTZ_BRICKS);
        if (rim) {
            c.set(17, DARK_PRISMARINE);
            c.set(18, (a + b) % 8 == 0 ? AMBER : QUARTZ_SLAB);
        }
    }

    private static void shrine(Column c, int x, int z) {
        int a = Math.abs(x), b = Math.abs(z);
        if (a <= 5 && b <= 4) {
            c.clear(17, 29);
            jewel(c, x, z, 28, 8, 4, SKY);
            if (a + b <= 3) {
                c.set(17, DARK_PRISMARINE);
                c.set(18, a + b == 3 ? GILT : GLOW);
            }
        }
        if (a == 7 && b <= 2) {
            c.fill(17, 27, QUARTZ_PILLAR);
            c.set(26, GILT);
            c.set(28, GLOW);
            c.fill(29, 33 - b, AZURE);
        }
    }
    /** A sealed reflecting basin. Glass ribs draw each water arc without leaking flowing blocks. */
    private static void fountain(Column c, int x, int z, int h, int radius, Jewel accent) {
        double d = Math.hypot(x, z);
        if (d > radius + .5) return;
        if (d > radius - .6) {
            c.set(h - 1, DARK_PRISMARINE);
            c.set(h, x == 0 || z == 0 ? accent.light : QUARTZ_SLAB);
            return;
        }
        c.set(h - 2, (x + z) % 3 == 0 ? accent.light : PRISMARINE_BRICKS);
        c.set(h - 1, WATER);
        if (d < 1.6) {
            c.set(h - 1, MARBLE);
            c.set(h, BRASS);
            c.fill(h + 1, h + 2, QUARTZ_PILLAR);
            c.set(h + 3, d == 0 ? accent.light : GILT);
            if (d == 0) {
                c.set(h + 4, accent.light);
                c.fill(h + 5, h + 7, accent.glass);
                c.set(h + 8, END_ROD);
            }
        } else if (x == 0 || z == 0) {
            int crown = d <= 2 ? 4 : d <= 3 ? 3 : 2;
            c.fill(h + (d >= radius - 1 ? 0 : crown - 1), h + crown, accent.glass);
        } else if (Math.abs(x) == Math.abs(z)) c.set(h, accent.glass);
    }

    private static void garden(Column c, int x, int z, int h, boolean pink) {
        int a = Math.abs(x), b = Math.abs(z);
        if (a > 4 || b > 4) return;
        int n = variation(x, z);
        if (a + b <= 5 && Math.max(a, b) <= 3) {
            if (a + b == 5 || a == 3 || b == 3) {
                c.set(h, a == 0 || b == 0 ? AMBER : POLISHED_DEEPSLATE_SLAB);
            } else {
                c.set(h - 1, MOSS_BLOCK);
                if (n < 120) c.set(h, n < 40 ? AZURE_BLUET : n < 80 ? CORNFLOWER : PINK_TULIP);
            }
        }
        if (x == 0 && z == 0) c.fill(h, h + 7, pink ? CHERRY_LOG : DARK_OAK_LOG);
        else if (a + b == 1) c.fill(h + 4, h + 6, pink ? CHERRY_LOG : DARK_OAK_LOG);
        Block leaf = pink ? CHERRY_LEAVES : n < 55 ? FLOWERING_AZALEA_LEAVES : AZALEA_LEAVES;
        var foliage = leaf.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true);
        int span = a * a + b * b;
        if (span < 18 && (span < 11 || n > 60)) {
            c.fill(h + 6 - n % 2, h + 7, foliage);
            if (span <= 10) c.set(h + 8, foliage);
            if (span <= 4) c.set(h + 9, foliage);
            if (a + b == 3 && n % 4 == 0) c.set(h + 4, AMBER);
        }
    }

    private static void stall(Column c, int x, int z, int h, Jewel accent) {
        if (Math.abs(x) > 3) return;
        c.set(h - 1, DARK_OAK_PLANKS);
        if (Math.abs(z) == 3 && Math.abs(x) == 2) {
            c.fill(h, h + 4, STRIPPED_DARK_OAK_LOG);
            c.set(h + 1, BRASS);
            c.set(h + 4, GILT);
        }
        if (x == 1 && Math.abs(z) <= 2) {
            c.set(h, z == 0 ? CHISELED_QUARTZ_BLOCK : POLISHED_TUFF);
            if (Math.abs(z) == 2) c.set(h + 1, accent.stone);
        }
        if (x == -2 && Math.abs(z) <= 2) {
            c.fill(h, h + 2, z == 0 ? BOOKSHELF : DARK_OAK_PLANKS);
            c.set(h + 1, z == 0 ? accent.light : BOOKSHELF);
            c.set(h + 3, BRASS);
        }
        int roof = h + 6 - Math.abs(x) / 2;
        c.set(roof, Math.abs(z) == 3 ? BRASS : (z & 1) == 0 ? accent.fabric : WHITE_WOOL);
        if (x == 3) c.set(roof - 1, z == 0 ? accent.light : accent.fabric);
        if (x == 0 && Math.abs(z) == 3) c.set(roof + 1, GILT);
    }

    private static void islet(Column c, int x, int z, int h, Jewel accent, boolean grand) {
        int radius = grand ? 10 : 6;
        double d = Math.hypot(x, z);
        int n = variation(x, z);
        if (d >= radius + (n % 3) * .35) return;
        int depth = h - 4 - (int)((radius - d) * 1.4) - n % 3;
        c.fill(depth, h - 3, (n & 3) == 0 ? COBBLED_DEEPSLATE : TUFF_BRICKS);
        c.set(depth, n % 8 == 0 ? accent.stone : DARK_PRISMARINE);
        c.set(h - 2, d >= radius - 2 ? BRASS : FOOT);
        c.set(h - 1, d >= radius - 2 ? MOSS_BLOCK : QUARTZ_BRICKS);
        if (d > radius - 2 && n < 70) c.set(h, n < 28 ? AZURE_BLUET : SHORT_GRASS);
        if (grand) {
            tower(c, x, z, h, 4, h + 17, accent);
            if (Math.abs(x) == 7 && Math.abs(z) <= 1) {
                c.fill(h, h + 2, MARBLE);
                c.set(h + 3, accent.light);
                c.fill(h + 4, h + 7 - Math.abs(z), accent.glass);
            }
        } else {
            if (d < 4) c.set(h, DARK_PRISMARINE);
            if (d < 3) c.set(h + 1, GILT);
            if (d < 2) c.set(h + 2, accent.light);
            jewel(c, x, z, h + 10, 6, 3, accent);
        }
    }
}
