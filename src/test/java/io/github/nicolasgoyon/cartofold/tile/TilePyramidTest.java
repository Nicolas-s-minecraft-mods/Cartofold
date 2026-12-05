package io.github.nicolasgoyon.cartofold.tile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class TilePyramidTest {
    private static final int PIXELS = TilePos.PIXELS;

    private static TilePng.Tile filled(int color, TileMeta meta) {
        int[] pixels = new int[PIXELS * PIXELS];
        Arrays.fill(pixels, color);
        return new TilePng.Tile(PIXELS, pixels, meta);
    }

    @Test
    void eachChildGoesToItsQuarter() {
        TilePng.Tile parent = TilePyramid.parent(Arrays.asList(filled(0xFF000001, new TileMeta(1, 2)), null,
                filled(0xFF000003, new TileMeta(9, 4)), filled(0xFF000004, new TileMeta(5, 1))));

        int[] pixels = parent.pixels();
        assertEquals(0xFF000001, pixels[0]);
        assertEquals(0, pixels[PIXELS - 1], "The missing child is transparent");
        assertEquals(0xFF000003, pixels[(PIXELS - 1) * PIXELS]);
        assertEquals(0xFF000004, pixels[PIXELS * PIXELS - 1]);
        assertEquals(0xFF000001, pixels[255 + 255 * PIXELS]);
        assertEquals(0xFF000004, pixels[256 + 256 * PIXELS]);
        assertEquals(new TileMeta(9, 7), parent.meta());
    }

    @Test
    void aSmallExploredAreaStaysVisible() {
        int[] child = new int[PIXELS * PIXELS];
        // One opaque pixel in the north-east of the cell (2, 3) of the child.
        child[5 + 6 * PIXELS] = 0xFF00FF00;
        TilePng.Tile parent = TilePyramid.parent(Arrays.asList(new TilePng.Tile(PIXELS, child, new TileMeta(1, 1)),
                null, null, null));

        assertEquals(0xFF00FF00, parent.pixels()[2 + 3 * PIXELS]);
        assertEquals(0, parent.pixels()[3 + 3 * PIXELS]);
    }

    @Test
    void theSouthEastPixelGoesFirst() {
        int[] child = new int[PIXELS * PIXELS];
        child[0] = 0xFF0000AA;
        child[1 + PIXELS] = 0xFF0000BB;

        TilePng.Tile parent = TilePyramid.parent(Arrays.asList(new TilePng.Tile(PIXELS, child, TileMeta.EMPTY),
                null, null, null));

        assertEquals(0xFF0000BB, parent.pixels()[0]);
    }

    @Test
    void noChildGivesNoParent() {
        assertNull(TilePyramid.parent(Arrays.asList(null, null, null, null)));
        assertThrows(IllegalArgumentException.class, () -> TilePyramid.parent(List.of()));
    }
}
