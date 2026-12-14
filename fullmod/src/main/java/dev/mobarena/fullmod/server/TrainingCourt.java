package dev.mobarena.fullmod.server;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The suspended practice court. All coordinates are local, with the walking surface at y = 0. */
final class TrainingCourt {
    private record House(Block stone, Block fabric, Block glass, Block lamp) {}
    private static final House SAPPHIRE = new House(Blocks.LAPIS_BLOCK, Blocks.BLUE_CONCRETE,
            Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.SEA_LANTERN);
    private static final House JADE = new House(Blocks.PRISMARINE_BRICKS, Blocks.CYAN_CONCRETE,
            Blocks.CYAN_STAINED_GLASS, Blocks.VERDANT_FROGLIGHT);
    private static final House IRIS = new House(Blocks.AMETHYST_BLOCK, Blocks.PURPLE_CONCRETE,
            Blocks.PURPLE_STAINED_GLASS, Blocks.PEARLESCENT_FROGLIGHT);
    private static final House AMBER = new House(Blocks.WAXED_CUT_COPPER, Blocks.ORANGE_CONCRETE,
            Blocks.YELLOW_STAINED_GLASS, Blocks.OCHRE_FROGLIGHT);
    private static final int EDGE = 59, BEVEL = 84;
    private static final Block INK = Blocks.DARK_PRISMARINE;
    private static final Block IVORY = Blocks.SMOOTH_QUARTZ;
    private static final Block BRONZE = Blocks.WAXED_EXPOSED_CUT_COPPER;

    private TrainingCourt() {}

    static void paint(int x, int z, HubBuilder.Column col) {
        // Fold the eight octants onto one wedge. Each column has a single owner, including
        // the buttresses that overhang the diagonal parapets.
        int a = Math.abs(x), b = Math.abs(z);
        int u = Math.min(a, b), v = Math.max(a, b);
        int edge = Math.min(EDGE - v, BEVEL - a - b);
        boolean corner = octagon(a - 42, b - 42, 6);
        if (edge < 0 && !corner) return;
        House side = a > b ? (x < 0 ? JADE : IRIS) : (z < 0 ? SAPPHIRE : AMBER);
        House quarter = x < 0 ? (z < 0 ? IRIS : JADE) : (z < 0 ? SAPPHIRE : AMBER);
        boolean turret = octagon(u - 24, v - 55, 4);
        Block tile = edge < 0 ? INK : pavement(x, z, a, b, u, v, edge, side, quarter);
        col.set(-1, tile);
        if (corner || turret || edge <= 4) {
            int depth = corner ? 8 : turret ? 6 : edge <= 1 ? 4 : 2;
            for (int y = -depth; y <= -2; y++) {
                Block base = y == -2 ? BRONZE : y == -depth ? INK : Blocks.DEEPSLATE_TILES;
                col.set(y, base);
            }
        } else if (tile == side.glass || tile == quarter.glass || tile == SAPPHIRE.glass) {
            col.set(-2, Blocks.SEA_LANTERN);
        }
        if (corner) spire(col, a - 42, b - 42, quarter, true);
        else if (turret) spire(col, u - 24, v - 55, side, false);
        else if (v >= 54 && u <= 17) arch(col, u, EDGE - v, side);
        else if (edge == 0 || a + b == BEVEL - 1) parapet(col, u, side);
    }

    private static boolean octagon(int x, int z, int radius) {
        int a = Math.abs(x), b = Math.abs(z);
        return Math.max(a, b) <= radius && a + b <= radius * 3 / 2;
    }

    private static Block pavement(int x, int z, int a, int b, int u, int v, int edge, House side, House quarter) {
        if (a + b <= 5) {
            if (v == 0) return Blocks.SEA_LANTERN;
            if (a + b == 5) return u == 0 ? Blocks.GOLD_BLOCK : INK;
            if (u == 0 || a + b == 3) return SAPPHIRE.glass;
            return a == b ? Blocks.GOLD_BLOCK : IVORY;
        }
        // The north target is deliberately near the arrival compass. The other seven
        // circles sit on the outer 31-block grid, with paired marks facing outwards.
        if (x * x + (z + 13) * (z + 13) <= 90) return ring(x, z + 13, SAPPHIRE, false);
        if ((v - 31) * (v - 31) + u * u <= 90 && (a > b || z > 0))
            return ring(u, v - 31, side, false);
        if ((a - 31) * (a - 31) + (b - 31) * (b - 31) <= 90)
            return ring(a - 31, b - 31, quarter, true);
        if (edge < 2) return Blocks.DEEPSLATE_TILES;
        if (edge == 2 || edge == 5) return u % 8 == 0 ? side.lamp : INK;
        if (edge == 3) return side.stone;
        if (edge == 4) return BRONZE;

        // Longitudinal inlays and paired chevrons remain visible from a low camera.
        int road = Math.min(Math.min(u, Math.abs(v - 31)), Math.abs(u - 31));
        if (road < 4) {
            if (road == 3) return (x + z) % 8 == 0 ? side.lamp : Blocks.QUARTZ_BRICKS;
            if (u <= 2 && (v + u == 15 || v + u == 18 || v + u == 47)) return BRONZE;
            return road == 0 && v % 5 == 0 ? Blocks.CHISELED_STONE_BRICKS : Blocks.SMOOTH_STONE;
        }
        if (v - u <= 3 && v < 31) {
            if (u == v) return u % 6 == 0 ? quarter.lamp : quarter.glass;
            return v - u == 1 ? INK : Blocks.QUARTZ_BRICKS;
        }
        if (u % 8 == 0 && v % 8 == 0) return side.lamp;
        if (u % 8 == 0 || v % 8 == 0) return Blocks.POLISHED_TUFF;
        return (u / 8 + v / 8) % 2 == 0 ? Blocks.STONE_BRICKS : Blocks.POLISHED_ANDESITE;
    }

    private static Block ring(int dx, int dz, House house, boolean group) {
        int a = Math.abs(dx), b = Math.abs(dz);
        int r = (int) Math.round(Math.sqrt(a * a + b * b));
        boolean axis = a == 0 || b == 0;
        if (r == 0 || group && (dx == 2 && dz == 0 || dx == 0 && dz == 2)) return house.lamp;
        if (r == 9) return axis ? Blocks.GOLD_BLOCK : INK;
        if (r == 8) return a == b ? house.lamp : house.stone;
        if (r == 7) return axis ? house.stone : IVORY;
        if (r == 6 && a == b || axis && r == 5) return BRONZE;
        if (r == 4) return group ? house.stone : BRONZE;
        if (r <= 2) return axis ? house.stone : INK;
        return axis ? Blocks.QUARTZ_BRICKS : Blocks.SMOOTH_STONE;
    }

    private static void parapet(HubBuilder.Column col, int u, House house) {
        int post = u % 6;
        col.set(0, Blocks.TUFF_BRICKS);
        col.set(1, post == 0 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_BRICKS);
        col.set(2, BRONZE);
        if (post <= 1) {
            col.set(3, post == 0 ? house.lamp : IVORY);
            col.set(4, INK);
        }
    }

    /** A hollow fluted drum carries a luminous, double-ended crystal and four gold prongs. */
    private static void spire(HubBuilder.Column col, int dx, int dz, House house, boolean tall) {
        int a = Math.abs(dx), b = Math.abs(dz), u = Math.min(a, b), v = Math.max(a, b);
        int radius = tall ? 6 : 4, collar = tall ? 11 : 7, crown = tall ? 14 : 9;
        boolean outer = !octagon(dx, dz, radius - 1);
        boolean flute = u == 0 || a == b || u == radius / 2;
        for (int y = 0; y <= collar + 2; y++) {
            Block material;
            if (y == 0) material = INK;
            else if (y == 1 || y == collar) material = Blocks.QUARTZ_BRICKS;
            else if (y == 2) material = BRONZE;
            else if (y == collar + 1) material = outer ? house.stone : INK;
            else if (y == collar + 2) material = outer ? Blocks.GOLD_BLOCK : house.lamp;
            else if (outer) {
                if (flute) material = y == 3 || y == collar - 1 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_PILLAR;
                else material = y == 3 || y == collar - 1 ? INK : house.glass;
            } else if (u == 0 && v == 1) material = house.lamp;
            else continue;
            col.set(y, material);
        }
        if (u == 0 && v == radius) {
            for (int t = 1; t <= 4; t++)
                col.set(collar + 2 + t, t == 4 ? house.lamp : BRONZE);
        }
        for (int t = 0; t < crown; t++) {
            int width = Math.min(radius - 2, Math.min(1 + t, (crown - 1 - t) / 2));
            if (!octagon(dx, dz, width)) continue;
            Block facet = v == 0 ? house.lamp : u == 0 ? house.glass : a == b ? IVORY : house.stone;
            col.set(collar + 3 + t, facet);
        }
    }

    /** Sealed lancet window, stepped archivolt and two forked standards in solid mosaic. */
    private static void arch(HubBuilder.Column col, int u, int depth, House house) {
        if (u <= 7) {
            int apex = 14 - (u * u + 7) / 8;
            if (depth == 0) {
                for (int y = 0; y < apex; y++) {
                    int rose = Math.abs(y - 7) + u;
                    Block pane = y == 0 ? INK : y == 1 ? BRONZE : y == 2 ? Blocks.QUARTZ_BRICKS
                            : rose == 0 ? house.lamp : rose == 3 ? Blocks.GOLD_BLOCK
                            : u == 0 || y == 7 || rose == 5 ? IVORY : rose < 3 ? house.stone : house.glass;
                    col.set(y, pane);
                }
            }
            if (depth <= 3) {
                col.set(apex, depth == 3 ? Blocks.GOLD_BLOCK : Blocks.QUARTZ_BRICKS);
                col.set(apex + 1, IVORY);
                col.set(apex + 2, INK);
            }
            if (depth == 4 && u <= 3) {
                for (int y = 12 + u; y <= 20 - u; y++) {
                    int jewel = Math.abs(y - 16) + u;
                    Block block = jewel >= 3 ? BRONZE : jewel == 0 ? house.lamp : house.glass;
                    col.set(y, block);
                }
            }
            return;
        }
        if (u <= 10 || u >= 16) {
            int height = u <= 10 ? 15 : 11;
            if (depth == 5) return;
            for (int y = 0; y <= height; y++) {
                Block block = y == 0 || y == height ? INK : y == 2 || y == height - 2 ? BRONZE
                        : y == height - 1 ? house.lamp : depth == 4 ? Blocks.QUARTZ_PILLAR : Blocks.QUARTZ_BRICKS;
                col.set(y, block);
            }
            return;
        }
        if (depth == 0) parapet(col, u, house);
        if (depth == 4) {
            int border = Math.abs(u - 13);
            for (int y = 4 - border; y <= 11; y++) {
                int crest = border + Math.abs(y - 7);
                Block cloth = y == 11 ? BRONZE : crest == 0 ? house.lamp : crest == 2 ? IVORY
                        : border == 2 || y == 4 - border ? Blocks.GOLD_BLOCK : house.fabric;
                col.set(y, cloth);
            }
        }
    }
}
