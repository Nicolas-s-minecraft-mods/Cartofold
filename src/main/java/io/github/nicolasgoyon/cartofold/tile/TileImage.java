package io.github.nicolasgoyon.cartofold.tile;

import io.github.nicolasgoyon.cartofold.data.MapRegion;
import java.util.Arrays;
import javax.annotation.Nullable;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.material.MapColor;

/**
 * Makes the pixels of a region, with the shades of the vanilla maps.
 *
 * <p>A level of detail {@code lod} gives an image of {@code 512 >> lod} pixels on each side: one pixel for each cell of
 * {@code 2^lod} x {@code 2^lod} blocks. A pixel shows the column at the center of its cell.
 *
 * <ul>
 *   <li>A land pixel is lighter when its column is higher than the column of the cell to the north, and darker when it
 *       is lower.</li>
 *   <li>A water pixel is darker when the water is deeper. The water above coral reefs has a lighter color
 *       ({@link #CORAL_WATER}).</li>
 *   <li>A pixel of a chunk with no data, or of a column with no color, is transparent.</li>
 * </ul>
 *
 * <p>The pixels are in the ABGR format of {@code NativeImage}, at the index {@code x + z * size}.
 */
public final class TileImage {
    /** The number of levels of detail: images of 512, 256, 128 and 64 pixels. */
    public static final int LODS = 4;
    /**
     * The map color of the water in the biomes where coral grows. The survey maps show this color: they have only the
     * colors of the vanilla maps. The tiles show {@link #CORAL_WATER_RGB}.
     */
    public static final MapColor CORAL_WATER = MapColor.COLOR_LIGHT_BLUE;
    /** The color of the water above coral reefs on the tiles: lighter than the water of the other oceans. */
    static final int CORAL_WATER_RGB = 0x4090FF;

    private TileImage() {
    }

    /** The size of the image of a region at a level of detail, in pixels. */
    public static int size(int lod) {
        if (lod < 0 || lod >= LODS) {
            throw new IllegalArgumentException("No level of detail " + lod);
        }
        return MapRegion.SIZE >> lod;
    }

    /**
     * Makes the pixels of a region.
     *
     * @param region the region
     * @param north  the region to the north, for the shade of the first row, or null
     * @param lod    the level of detail
     * @return the pixels in ABGR
     */
    public static int[] render(MapRegion region, @Nullable MapRegion north, int lod) {
        return render(region, north, lod, new int[size(lod) * size(lod)]);
    }

    /**
     * Makes the pixels of a region in an array: the same array can serve for all the regions.
     *
     * @param region the region
     * @param north  the region to the north, for the shade of the first row, or null
     * @param lod    the level of detail
     * @param pixels the array of the pixels, with a length of {@code size(lod) * size(lod)} or more
     * @return the array of the pixels, in ABGR
     */
    public static int[] render(MapRegion region, @Nullable MapRegion north, int lod, int[] pixels) {
        int size = size(lod);
        int cell = 1 << lod;
        int half = cell / 2;
        int minX = region.pos().minBlockX();
        int minZ = region.pos().minBlockZ();
        if (pixels.length < size * size) {
            throw new IllegalArgumentException("The array has " + pixels.length + " pixels, not " + size * size);
        }
        Arrays.fill(pixels, 0, size * size, 0);
        for (int z = 0; z < size; z++) {
            int blockZ = minZ + z * cell + half;
            for (int x = 0; x < size; x++) {
                int blockX = minX + x * cell + half;
                if (!known(region, blockX, blockZ)) {
                    continue;
                }
                int id = region.color(blockX, blockZ);
                if (id == 0) {
                    continue;
                }
                int checker = ((blockX >> lod) + (blockZ >> lod)) & 1;
                MapColor.Brightness brightness;
                boolean coral = false;
                int depth = region.depth(blockX, blockZ);
                if (isWater(id, depth)) {
                    brightness = waterBrightness(depth, checker);
                    coral = id == CORAL_WATER.id;
                } else {
                    int height = region.height(blockX, blockZ);
                    int northZ = blockZ - cell;
                    MapRegion source = z > 0 ? region : north;
                    int northHeight = source != null && known(source, blockX, northZ)
                            ? source.height(blockX, northZ) : height;
                    brightness = landBrightness(height - northHeight, cell, checker);
                }
                pixels[x + z * size] = ARGB.toABGR(coral ? coralColor(brightness)
                        : MapColor.byId(id).calculateARGBColor(brightness));
            }
        }
        return pixels;
    }

    /**
     * Makes the pixels of a level of detail from the pixels of the level 0: each pixel of the result is the pixel at the
     * center of its cell, as in {@link #render}.
     *
     * @param full the pixels of the level 0, {@link MapRegion#SIZE} pixels on each side
     * @param lod  the level of detail
     * @return the pixels of the level of detail: the same array for the level 0
     */
    public static int[] sample(int[] full, int lod) {
        int size = size(lod);
        if (full.length != MapRegion.SIZE * MapRegion.SIZE) {
            throw new IllegalArgumentException("The array has " + full.length + " pixels");
        }
        if (lod == 0) {
            return full;
        }
        int cell = 1 << lod;
        int half = cell / 2;
        int[] pixels = new int[size * size];
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                pixels[x + z * size] = full[x * cell + half + (z * cell + half) * MapRegion.SIZE];
            }
        }
        return pixels;
    }

    private static boolean known(MapRegion region, int blockX, int blockZ) {
        return region.sampled(blockX >> 4, blockZ >> 4) != MapRegion.NEVER;
    }

    /**
     * Tells if a column has the shades of water.
     *
     * @param id    the id of the map color of the column
     * @param depth the depth of the water of the column: a light blue block on land has the depth 0
     * @return true for water
     */
    public static boolean isWater(int id, int depth) {
        return id == MapColor.WATER.id || (id == CORAL_WATER.id && depth > 0);
    }

    /** The color of the water above coral reefs on the tiles, as ARGB. */
    static int coralColor(MapColor.Brightness brightness) {
        return ARGB.scaleRGB(ARGB.opaque(CORAL_WATER_RGB), brightness.modifier);
    }

    /** The shade of water, as on the vanilla maps. */
    public static MapColor.Brightness waterBrightness(int depth, int checker) {
        double value = depth * 0.1 + checker * 0.2;
        if (value < 0.5) {
            return MapColor.Brightness.HIGH;
        }
        return value > 0.9 ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
    }

    /** The shade of land from the difference of height with the north, as on the vanilla maps. */
    public static MapColor.Brightness landBrightness(int difference, int cell, int checker) {
        double value = difference * 4.0 / (cell + 4) + (checker - 0.5) * 0.4;
        if (value > 0.6) {
            return MapColor.Brightness.HIGH;
        }
        return value < -0.6 ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
    }
}
