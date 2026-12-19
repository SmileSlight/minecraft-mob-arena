package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.*;

public class ImportedVolumeTest {
    private static final int WIDTH = MatchMap.HALF * 2 + 1;
    private static final int HEIGHT = BasinPalette.MAX - BasinPalette.MIN + 1;
    private static final int CELLS = WIDTH * WIDTH * HEIGHT;

    @BeforeClass public static void blocks() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ImportedVolume decode(String key, String palette, byte[] blocks) throws IOException {
        var header = new ByteArrayOutputStream();
        try (var data = new DataOutputStream(header)) {
            byte[] json = ("{\"key\":\"" + key + "\",\"palette\":[" + palette + "]}").getBytes(StandardCharsets.UTF_8);
            data.writeInt(0x424c4b31);
            data.writeInt(json.length);
            data.write(json);
        }
        try (var input = new DataInputStream(new SequenceInputStream(
                new ByteArrayInputStream(header.toByteArray()), new ByteArrayInputStream(blocks)))) {
            return new ImportedVolume(key, input);
        }
    }

    @Test public void orientationUnsignedIndicesAndInternalAirSurviveDecoding() throws IOException {
        var cells = new byte[CELLS];
        int x = -16, z = 11;
        int start = ((z + MatchMap.HALF) * WIDTH + x + MatchMap.HALF) * HEIGHT;
        cells[start] = 1;
        cells[start + HEIGHT - 1] = (byte) 128;
        var volume = decode("abyss", "\"air\"," + "\"stone\",".repeat(127) + "\"oak_leaves\"", cells);
        var col = new BlockState[HEIGHT];
        volume.column(x, z, col);
        assertTrue(col[0].is(Blocks.STONE));
        assertTrue(col[HEIGHT - 1].is(Blocks.OAK_LEAVES));
        assertTrue(col[HEIGHT - 1].getValue(BlockStateProperties.PERSISTENT));
        for (int i = 1; i < HEIGHT - 1; i++) assertNull(col[i]);
        volume.column(z, x, col);
        for (var state : col) assertNull(state);
    }

    @Test public void badIndicesDimensionsOrGroundDepthAbortBeforeWritingAnyBlocks() {
        String palette = "\"air\",\"stone\"";
        byte[] data = new byte[CELLS];
        data[0] = 1;
        assertThrows(IOException.class, () -> decode("rift", palette, data));
        data[0] = 2;
        assertThrows(IOException.class, () -> decode("abyss", palette, data));
        assertThrows(IOException.class, () -> decode("rift", palette, new byte[CELLS - 1]));
        assertThrows(IOException.class, () -> decode("rift", palette, new byte[CELLS + 1]));
        assertThrows(IOException.class, () -> decode("rift", "\"dirt\",\"stone\"", data));
        for (String name : new String[]{"missing_terrain_block", "air", "chest", "water", "gravel"})
            assertThrows(IllegalArgumentException.class, () -> ImportedBlocks.resolve(name));
    }
}
