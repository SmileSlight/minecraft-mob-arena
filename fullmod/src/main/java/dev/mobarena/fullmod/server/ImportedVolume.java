package dev.mobarena.fullmod.server;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import dev.mobarena.fullmod.match.MatchMap;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import net.minecraft.world.level.block.state.BlockState;

/** One shared immutable block volume per map, in Z/X/Y order. Zero is empty even inside a column. */
final class ImportedVolume {
    private static final int WIDTH = MatchMap.HALF * 2 + 1;
    private static final int HEIGHT = BasinPalette.MAX - BasinPalette.MIN + 1;
    private record Header(String key, String[] palette) {}

    private final BlockState[] states;
    private final byte[] blocks;

    private static final class Rift { static final ImportedVolume DATA = load("rift"); }
    private static final class Abyss { static final ImportedVolume DATA = load("abyss"); }

    static ImportedVolume of(MatchMap map) {
        return map.singleLane() ? Abyss.DATA : Rift.DATA;
    }

    private static ImportedVolume load(String key) {
        String path = "/data/mobarena/maps/" + key + ".blocks.gz";
        try (var stream = ImportedVolume.class.getResourceAsStream(path)) {
            if (stream == null) throw new IOException("Missing block volume");
            try (var data = new DataInputStream(new GZIPInputStream(stream))) {
                return new ImportedVolume(key, data);
            }
        } catch (IOException | JsonParseException | IllegalArgumentException problem) {
            throw new IllegalStateException("Invalid arena terrain " + path, problem);
        }
    }

    ImportedVolume(String key, DataInputStream data) throws IOException {
        if (data.readInt() != 0x424c4b31) throw new IOException("Expected BLK1");
        int size = data.readInt();
        if (size < 1 || size > 65536) throw new IOException("Invalid terrain header length");
        byte[] json = new byte[size];
        data.readFully(json);
        Header header = new Gson().fromJson(new String(json, StandardCharsets.UTF_8), Header.class);
        if (header == null || !key.equals(header.key) || header.palette == null
                || header.palette.length < 2 || header.palette.length > 256 || !"air".equals(header.palette[0]))
            throw new IOException("Invalid terrain palette for " + key);
        states = new BlockState[header.palette.length];
        for (int i = 1; i < states.length; i++) states[i] = ImportedBlocks.resolve(header.palette[i]);
        blocks = new byte[WIDTH * WIDTH * HEIGHT];
        data.readFully(blocks);
        if (data.read() != -1) throw new IOException("Excess terrain bytes");
        // Never silently truncate blocks below the rift's original protected airspace.
        int first = key.equals("rift") ? -2 - BasinPalette.MIN : 0;
        for (int i = 0; i < blocks.length; i++) {
            if (blocks[i] == 0) continue;
            if (Byte.toUnsignedInt(blocks[i]) >= states.length || i % HEIGHT < first)
                throw new IOException("Invalid terrain cell " + i);
        }
    }

    void column(int x, int z, BlockState[] output) {
        int start = ((z + MatchMap.HALF) * WIDTH + x + MatchMap.HALF) * HEIGHT;
        for (int i = 0; i < HEIGHT; i++) output[i] = states[Byte.toUnsignedInt(blocks[start + i])];
    }
}
