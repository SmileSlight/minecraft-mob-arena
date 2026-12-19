package dev.mobarena.fullmod.server;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Palette entries are resolved once from bundled resources, never from network input. */
final class ImportedBlocks {
    private ImportedBlocks() {}

    static BlockState resolve(String name) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Missing terrain material");
        var key = Identifier.withDefaultNamespace(name);
        var block = BuiltInRegistries.BLOCK.getValue(key);
        var state = block.defaultBlockState();
        if (!key.equals(BuiltInRegistries.BLOCK.getKey(block)) || state.isAir() || state.hasBlockEntity()
                || !state.getFluidState().isEmpty() || block instanceof FallingBlock)
            throw new IllegalArgumentException("Invalid static terrain material " + name);
        return state.hasProperty(BlockStateProperties.PERSISTENT)
                ? state.setValue(BlockStateProperties.PERSISTENT, true) : state;
    }

    /** Frozen material mapping for recognising complete columns from the height-field release. */
    static Block cap(String name) {
        return switch (name) {
            case "tuff" -> Blocks.TUFF;
            case "polished_tuff" -> Blocks.POLISHED_TUFF;
            case "tuff_bricks" -> Blocks.TUFF_BRICKS;
            case "mossy_stone_bricks" -> Blocks.MOSSY_STONE_BRICKS;
            case "deepslate_tiles" -> Blocks.DEEPSLATE_TILES;
            case "gray_concrete" -> Blocks.GRAY_CONCRETE;
            case "cyan_terracotta" -> Blocks.CYAN_TERRACOTTA;
            case "gray_terracotta" -> Blocks.GRAY_TERRACOTTA;
            case "green_terracotta" -> Blocks.GREEN_TERRACOTTA;
            case "green_concrete" -> Blocks.GREEN_CONCRETE;
            case "moss_block" -> Blocks.MOSS_BLOCK;
            case "green_wool" -> Blocks.GREEN_WOOL;
            case "dark_prismarine" -> Blocks.DARK_PRISMARINE;
            case "warped_planks" -> Blocks.WARPED_PLANKS;
            case "waxed_oxidized_copper" -> Blocks.WAXED_OXIDIZED_COPPER;
            case "blue_terracotta" -> Blocks.BLUE_TERRACOTTA;
            case "brown_terracotta" -> Blocks.BROWN_TERRACOTTA;
            case "spruce_planks" -> Blocks.SPRUCE_PLANKS;
            case "dark_oak_planks" -> Blocks.DARK_OAK_PLANKS;
            case "spruce_wood" -> Blocks.SPRUCE_WOOD;
            case "mud_bricks" -> Blocks.MUD_BRICKS;
            case "dripstone_block" -> Blocks.DRIPSTONE_BLOCK;
            case "polished_deepslate" -> Blocks.POLISHED_DEEPSLATE;
            case "packed_mud" -> Blocks.PACKED_MUD;
            case "polished_andesite" -> Blocks.POLISHED_ANDESITE;
            case "stone_bricks" -> Blocks.STONE_BRICKS;
            case "light_gray_concrete" -> Blocks.LIGHT_GRAY_CONCRETE;
            case "clay" -> Blocks.CLAY;
            case "polished_diorite" -> Blocks.POLISHED_DIORITE;
            case "calcite" -> Blocks.CALCITE;
            case "light_blue_terracotta" -> Blocks.LIGHT_BLUE_TERRACOTTA;
            case "light_blue_concrete" -> Blocks.LIGHT_BLUE_CONCRETE;
            case "dark_oak_wood" -> Blocks.DARK_OAK_WOOD;
            case "polished_blackstone" -> Blocks.POLISHED_BLACKSTONE;
            case "deepslate_bricks" -> Blocks.DEEPSLATE_BRICKS;
            case "purple_terracotta" -> Blocks.PURPLE_TERRACOTTA;
            default -> throw new IllegalArgumentException("Unknown terrain block " + name);
        };
    }

    /** Cross sections of the Blender projection. Numbers correspond to voxelize.py formations. */
    static Block stratum(int form, Block cap, int y, int top, int x, int z, int variation) {
        boolean surface = y == top - 1;
        boolean moss = (variation & 7) < 3;
        boolean band = Math.floorMod(y + 1, 5) == 0;
        return switch (form) {
            case 1 -> surface ? cap : y == -2 ? Blocks.POLISHED_ANDESITE : Blocks.STONE_BRICKS;
            case 2 -> surface ? Blocks.CHISELED_TUFF_BRICKS : band ? Blocks.POLISHED_TUFF :
                    Math.floorMod(x + z, 4) == 1 ? Blocks.DEEPSLATE_BRICKS : Blocks.TUFF_BRICKS;
            case 3 -> Blocks.POLISHED_BLACKSTONE;
            case 4 -> surface ? Blocks.DARK_PRISMARINE : Blocks.DEEPSLATE_TILES;
            case 5 -> surface ? Blocks.OCHRE_FROGLIGHT :
                    y == top - 2 ? Blocks.WAXED_WEATHERED_CUT_COPPER : Blocks.POLISHED_BLACKSTONE_BRICKS;
            case 6 -> surface ? cap : y == top - 2 ? Blocks.TUFF_BRICKS :
                    band ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_BRICKS;
            case 7 -> surface ? Blocks.DARK_PRISMARINE : Blocks.PRISMARINE_BRICKS;
            case 8 -> surface ? cap : Blocks.STONE_BRICKS;
            case 9 -> surface ? Blocks.MOSS_BLOCK : y >= top - 2 && moss ? Blocks.MOSSY_COBBLESTONE :
                    y > 1 ? Blocks.TUFF : Blocks.COBBLED_DEEPSLATE;
            case 10 -> band ? Blocks.POLISHED_TUFF : Blocks.DEEPSLATE_BRICKS;
            default -> surface ? cap : y >= 0 && moss ? Blocks.MOSSY_COBBLESTONE :
                    y >= 0 ? Blocks.TUFF : Blocks.COBBLED_DEEPSLATE;
        };
    }
}
