package io.github.nicolasgoyon.cartofold.tile;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.nicolasgoyon.cartofold.data.ChunkColumns;
import io.github.nicolasgoyon.cartofold.data.MapRegion;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import java.util.Arrays;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.material.MapColor;
import org.junit.jupiter.api.Test;

class TileImageTest {
    /** A chunk of one color at one height. */
    private static ChunkColumns flat(MapColor color, int height, int depth) {
        ChunkColumns columns = ChunkColumns.empty();
        Arrays.fill(columns.colors(), (byte) color.id);
        Arrays.fill(columns.heights(), (short) height);
        Arrays.fill(columns.depths(), (byte) depth);
        return columns;
    }

    @Test
    void chunksWithNoDataAreTransparent() {
        MapRegion region = new MapRegion(new RegionPos(0, 0));
        region.put(0, 0, flat(MapColor.GRASS, 64, 0), 1);

        int[] pixels = TileImage.render(region, null, 0);

        assertEquals(512 * 512, pixels.length);
        assertEquals(ARGB.toABGR(MapColor.GRASS.calculateARGBColor(MapColor.Brightness.NORMAL)), pixels[5 + 5 * 512]);
        assertEquals(0, pixels[16 + 5 * 512]);
    }

    @Test
    void higherLandIsLighter() {
        MapRegion region = new MapRegion(new RegionPos(0, 0));
        ChunkColumns columns = flat(MapColor.STONE, 64, 0);
        for (int x = 0; x < 16; x++) {
            columns.heights()[x + 8 * 16] = 70;
        }
        region.put(0, 0, columns, 1);

        int[] pixels = TileImage.render(region, null, 0);

        assertEquals(ARGB.toABGR(MapColor.STONE.calculateARGBColor(MapColor.Brightness.HIGH)), pixels[4 + 8 * 512]);
        assertEquals(ARGB.toABGR(MapColor.STONE.calculateARGBColor(MapColor.Brightness.LOW)), pixels[4 + 9 * 512]);
    }

    @Test
    void northRegionShadesTheFirstRow() {
        MapRegion region = new MapRegion(new RegionPos(0, 0));
        MapRegion north = new MapRegion(new RegionPos(0, -1));
        region.put(0, 0, flat(MapColor.STONE, 64, 0), 1);
        north.put(0, -1, flat(MapColor.STONE, 50, 0), 1);

        assertEquals(ARGB.toABGR(MapColor.STONE.calculateARGBColor(MapColor.Brightness.HIGH)),
                TileImage.render(region, north, 0)[2]);
        assertEquals(ARGB.toABGR(MapColor.STONE.calculateARGBColor(MapColor.Brightness.NORMAL)),
                TileImage.render(region, null, 0)[2]);
    }

    @Test
    void deepWaterIsDarker() {
        assertEquals(MapColor.Brightness.HIGH, TileImage.waterBrightness(1, 0));
        assertEquals(MapColor.Brightness.LOW, TileImage.waterBrightness(10, 0));
    }

    /** The water above coral gets its shade from its depth. A light blue block on land gets the shade of land. */
    @Test
    void coralWaterHasTheShadesOfWater() {
        MapRegion region = new MapRegion(new RegionPos(0, 0));
        region.put(0, 0, flat(TileImage.CORAL_WATER, 62, 20), 1);
        region.put(1, 0, flat(TileImage.CORAL_WATER, 62, 0), 1);

        int[] pixels = TileImage.render(region, null, 0);

        assertEquals(ARGB.toABGR(TileImage.coralColor(MapColor.Brightness.LOW)),
                pixels[5 + 5 * 512]);
        assertEquals(ARGB.toABGR(TileImage.CORAL_WATER.calculateARGBColor(MapColor.Brightness.NORMAL)),
                pixels[21 + 5 * 512]);
    }

    @Test
    void lowDetailHasFewerPixels() {
        MapRegion region = new MapRegion(new RegionPos(-1, 2));
        region.put(-32, 64, flat(MapColor.SAND, 64, 0), 1);

        int[] pixels = TileImage.render(region, null, 3);

        assertEquals(64 * 64, pixels.length);
        assertEquals(ARGB.toABGR(MapColor.SAND.calculateARGBColor(MapColor.Brightness.NORMAL)), pixels[0]);
        assertEquals(0, pixels[2]);
        assertThrows(IllegalArgumentException.class, () -> TileImage.size(TileImage.LODS));
    }

    /** An array that served for another region gives the same pixels as a new array. */
    @Test
    void reusedArrayGivesTheSamePixels() {
        MapRegion full = new MapRegion(new RegionPos(0, 0));
        MapRegion empty = new MapRegion(new RegionPos(0, 0));
        ChunkColumns columns = ChunkColumns.empty();
        Arrays.fill(columns.colors(), (byte) MapColor.GRASS.id);
        full.put(0, 0, columns, 1L);
        empty.put(1, 1, ChunkColumns.empty(), 1L);
        int[] pixels = new int[TileImage.size(0) * TileImage.size(0)];

        TileImage.render(full, null, 0, pixels);
        TileImage.render(empty, null, 0, pixels);

        assertArrayEquals(TileImage.render(empty, null, 0), pixels);
    }

    @Test
    void sampleTakesThePixelAtTheCenterOfEachCell() {
        int[] full = new int[512 * 512];
        for (int i = 0; i < full.length; i++) {
            full[i] = i;
        }

        int[] level2 = TileImage.sample(full, 2);

        assertEquals(128 * 128, level2.length);
        assertEquals(2 + 2 * 512, level2[0]);
        assertEquals(6 + 2 * 512, level2[1]);
        assertEquals(2 + 6 * 512, level2[128]);
        assertSame(full, TileImage.sample(full, 0));
        assertThrows(IllegalArgumentException.class, () -> TileImage.sample(new int[16], 1));
    }

    @Test
    void sampleOfARenderGivesTheRenderOfTheLevel() {
        MapRegion region = new MapRegion(new RegionPos(0, 0));
        region.put(1, 1, flat(MapColor.GRASS, 64, 0), 1);
        region.put(2, 1, flat(MapColor.WATER, 60, 2), 1);

        int[] sampled = TileImage.sample(TileImage.render(region, null, 0), 1);

        // On flat land and water, the shade does not depend on the level.
        assertEquals(ARGB.toABGR(MapColor.GRASS.calculateARGBColor(MapColor.Brightness.NORMAL)), sampled[8 + 8 * 256]);
        assertEquals(0, sampled[0]);
    }
}
