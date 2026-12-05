package io.github.nicolasgoyon.cartofold.tile;

import java.util.List;
import javax.annotation.Nullable;

/**
 * Makes a tile of the tile pyramid from the 4 tiles of the level below it (see {@link TilePos}).
 *
 * <ul>
 *   <li>Each pixel of the parent covers 2 x 2 pixels of a child. It takes the first of these pixels that is not
 *       transparent, in this order: south-east, north-west, north-east, south-west. Thus a small explored area stays
 *       visible at a far zoom.</li>
 *   <li>A missing child gives transparent pixels.</li>
 *   <li>The {@link TileMeta} of the parent merges the data of the children.</li>
 * </ul>
 *
 * <p>This class uses no class of the game: the IO threads use it.
 */
public final class TilePyramid {
    private static final int PIXELS = TilePos.PIXELS;
    private static final int HALF = PIXELS / 2;
    /** The offsets of the 4 pixels of a cell, in the order of the choice. */
    private static final int[][] ORDER = {{1, 1}, {0, 0}, {1, 0}, {0, 1}};

    private TilePyramid() {
    }

    /**
     * Makes a parent tile.
     *
     * @param children the 4 children in the order of {@link TilePos#children()}, with null for a missing child
     * @return the parent, or null if all the children are missing
     */
    @Nullable
    public static TilePng.Tile parent(List<TilePng.Tile> children) {
        if (children.size() != 4) {
            throw new IllegalArgumentException("A tile has 4 children, not " + children.size());
        }
        int[] pixels = new int[PIXELS * PIXELS];
        TileMeta meta = TileMeta.EMPTY;
        boolean any = false;
        for (int quadrant = 0; quadrant < 4; quadrant++) {
            TilePng.Tile child = children.get(quadrant);
            if (child == null) {
                continue;
            }
            if (child.size() != PIXELS) {
                throw new IllegalArgumentException("A child has " + child.size() + " pixels on each side");
            }
            any = true;
            meta = meta.merge(child.meta());
            int offsetX = (quadrant & 1) * HALF;
            int offsetZ = (quadrant >> 1) * HALF;
            int[] source = child.pixels();
            for (int z = 0; z < HALF; z++) {
                for (int x = 0; x < HALF; x++) {
                    int color = 0;
                    for (int[] offset : ORDER) {
                        color = source[2 * x + offset[0] + (2 * z + offset[1]) * PIXELS];
                        if (color >>> 24 != 0) {
                            break;
                        }
                    }
                    pixels[offsetX + x + (offsetZ + z) * PIXELS] = color >>> 24 != 0 ? color : 0;
                }
            }
        }
        return any ? new TilePng.Tile(PIXELS, pixels, meta) : null;
    }
}
