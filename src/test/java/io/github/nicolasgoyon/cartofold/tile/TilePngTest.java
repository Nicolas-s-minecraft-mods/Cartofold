package io.github.nicolasgoyon.cartofold.tile;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.cartofold.data.ChunkColumns;
import io.github.nicolasgoyon.cartofold.data.MapRegion;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.CRC32;
import net.minecraft.world.level.material.MapColor;
import org.junit.jupiter.api.Test;

class TilePngTest {
    private static int[] noise(int size, long seed) {
        Random random = new Random(seed);
        int[] pixels = new int[size * size];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = random.nextInt();
        }
        return pixels;
    }

    @Test
    void noiseGoesBothWays() throws IOException {
        // Random pixels use all the filters and all the values of the bytes, also the alpha.
        int[] pixels = noise(37, 1);
        TilePng.Tile tile = new TilePng.Tile(37, pixels, new TileMeta(-5, 12));

        TilePng.Tile decoded = TilePng.decode(TilePng.encode(tile));

        assertEquals(37, decoded.size());
        assertArrayEquals(pixels, decoded.pixels());
        assertEquals(new TileMeta(-5, 12), decoded.meta());
    }

    @Test
    void aRegionGoesBothWaysAndIsSmall() throws IOException {
        MapRegion region = new MapRegion(new RegionPos(0, 0));
        ChunkColumns columns = ChunkColumns.empty();
        for (int i = 0; i < ChunkColumns.COLUMNS; i++) {
            columns.colors()[i] = (byte) (i % 3 == 0 ? MapColor.WATER.id : MapColor.GRASS.id);
            columns.heights()[i] = (short) (60 + i % 7);
            columns.depths()[i] = (byte) (i % 5);
        }
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 32; x++) {
                region.put(x, z, columns, 100 + x);
            }
        }
        int[] pixels = TileImage.render(region, null, 0);
        TilePng.Tile tile = new TilePng.Tile(TilePos.PIXELS, pixels, TileMeta.of(region));

        byte[] bytes = TilePng.encode(tile);
        TilePng.Tile decoded = TilePng.decode(bytes);

        assertArrayEquals(pixels, decoded.pixels());
        assertEquals(new TileMeta(131, 512), decoded.meta());
        // The raw pixels use 1 MiB.
        assertTrue(bytes.length < 128 * 1024, "The tile uses " + bytes.length + " bytes");
    }

    @Test
    void anEmptyTileIsVerySmall() throws IOException {
        TilePng.Tile tile = new TilePng.Tile(TilePos.PIXELS, new int[TilePos.PIXELS * TilePos.PIXELS],
                TileMeta.EMPTY);

        byte[] bytes = TilePng.encode(tile);

        assertTrue(bytes.length < 4096, "The tile uses " + bytes.length + " bytes");
        assertEquals(TileMeta.EMPTY, TilePng.decode(bytes).meta());
    }

    @Test
    void anotherVersionIsRefused() {
        byte[] bytes = TilePng.encode(new TilePng.Tile(4, new int[16], TileMeta.EMPTY));
        int meta = indexOf(bytes, "cfMd");
        // The version is the first field of the chunk. The CRC must stay correct: only the version is wrong.
        ByteBuffer.wrap(bytes, meta + 4, 4).putInt(TilePng.FORMAT + 1);
        fixCrc(bytes, meta, 16);

        IOException error = assertThrows(IOException.class, () -> TilePng.decode(bytes));
        assertTrue(error.getMessage().contains("version"));
    }

    @Test
    void anIncorrectCrcIsRefused() {
        byte[] bytes = TilePng.encode(new TilePng.Tile(4, noise(4, 2), TileMeta.EMPTY));
        int data = indexOf(bytes, "IDAT");
        bytes[data + 5] ^= 1;

        assertThrows(IOException.class, () -> TilePng.decode(bytes));
    }

    @Test
    void aShortFileIsRefused() {
        byte[] bytes = TilePng.encode(new TilePng.Tile(4, noise(4, 3), TileMeta.EMPTY));

        assertThrows(IOException.class, () -> TilePng.decode(Arrays.copyOf(bytes, bytes.length - 20)));
        assertThrows(IOException.class, () -> TilePng.decode(new byte[] {1, 2, 3}));
    }

    @Test
    void aPngWithNoMetaIsRefused() {
        byte[] bytes = TilePng.encode(new TilePng.Tile(4, new int[16], TileMeta.EMPTY));
        int meta = indexOf(bytes, "cfMd");
        // An unknown ancillary chunk in place of the meta: the decoder ignores it and finds no meta.
        bytes[meta + 1] = 'x';
        fixCrc(bytes, meta, 16);

        assertThrows(IOException.class, () -> TilePng.decode(bytes));
    }

    @Test
    void aTileMustHaveItsSize() {
        assertThrows(IllegalArgumentException.class, () -> new TilePng.Tile(4, new int[15], TileMeta.EMPTY));
        assertThrows(IllegalArgumentException.class, () -> new TilePng.Tile(0, new int[0], TileMeta.EMPTY));
    }

    @Test
    void theMetaReadsWithNoDecode() throws IOException {
        byte[] bytes = TilePng.encode(new TilePng.Tile(8, noise(8, 4), new TileMeta(99, 3)));

        assertEquals(new TileMeta(99, 3), TilePng.readMeta(bytes));
        assertThrows(IOException.class, () -> TilePng.readMeta(new byte[] {1, 2}));
        int meta = indexOf(bytes, "cfMd");
        ByteBuffer.wrap(bytes, meta + 4, 4).putInt(TilePng.FORMAT + 1);
        assertThrows(IOException.class, () -> TilePng.readMeta(bytes));
    }

    /** The index of the type of a chunk. */
    private static int indexOf(byte[] bytes, String type) {
        for (int i = 0; i + 4 <= bytes.length; i++) {
            if (bytes[i] == type.charAt(0) && bytes[i + 1] == type.charAt(1) && bytes[i + 2] == type.charAt(2)
                    && bytes[i + 3] == type.charAt(3)) {
                return i;
            }
        }
        throw new AssertionError("No chunk " + type);
    }

    private static void fixCrc(byte[] bytes, int type, int length) {
        CRC32 crc = new CRC32();
        crc.update(bytes, type, 4 + length);
        ByteBuffer.wrap(bytes, type + 4 + length, 4).putInt((int) crc.getValue());
    }
}
