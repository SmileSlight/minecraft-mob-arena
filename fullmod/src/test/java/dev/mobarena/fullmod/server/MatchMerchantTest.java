package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.*;

public class MatchMerchantTest {
    @BeforeClass public static void blocks() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test public void selectionMatchesEachMirroredStallIncludingTheCanopyAndOpenFront() {
        for (var map : new MatchMap[]{new MatchMap(8192, 276, 8192), new MatchMap(-9300, 61, -7100),
                new MatchMap(8192, 276, 8192, "rift"), new MatchMap(8192, 276, 8704, "abyss")}) {
            var palette = new BasinPalette(map);
            for (int side = 0; side < 2; side++) {
                var stall = BlockPos.containing(map.shop(side));
                int sign = side == 0 ? 1 : -1;
                var fabric = side == 0 ? Blocks.CYAN_WOOL : Blocks.RED_WOOL;
                assertTrue(palette.merchantBlock(side, stall.above(3)).is(fabric));
                assertTrue(palette.merchantBlock(side, stall.offset(0, 4, sign * 3)).is(fabric));
                assertTrue(palette.merchantBlock(side, stall.offset(0, 1, sign * 3)).is(Blocks.GOLD_BLOCK));
                assertTrue(palette.merchantBlock(side, stall.offset(2, 0, sign)).is(Blocks.STRIPPED_SPRUCE_LOG));
                assertTrue(palette.merchantBlock(side, stall.below()).is(Blocks.DARK_OAK_PLANKS));
                assertNull(palette.merchantBlock(side, stall.above()));
                assertNull(palette.merchantBlock(side, stall.offset(0, -1, -sign)));
                assertNull(palette.merchantBlock(side, stall.offset(4, -1, 0)));
                assertNull(palette.merchantBlock(side, BlockPos.containing(map.fountain(side)).below()));
                assertNull(palette.merchantBlock(-1, stall.above(3)));
                assertNull(palette.merchantBlock(2, stall.above(3)));
                for (int x = -3; x <= 3; x++) for (int z = 0; z <= 3; z++) {
                    var column = stall.offset(x, 0, z * sign);
                    var blocks = palette.snapshot(column.getX(), column.getZ());
                    for (int y = BasinPalette.MIN; y <= BasinPalette.MAX; y++) {
                        var pos = column.above(y);
                        assertSame(blocks[y - BasinPalette.MIN], palette.merchantBlock(side, pos));
                        assertNull(palette.merchantBlock(1 - side, pos));
                    }
                }
            }
        }
    }
}
