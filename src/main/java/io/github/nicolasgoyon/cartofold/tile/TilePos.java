package io.github.nicolasgoyon.cartofold.tile;

import io.github.nicolasgoyon.cartofold.data.MapRegion;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The address of a tile of the tile pyramid. A tile is an image of {@link #PIXELS} x {@link #PIXELS} pixels.
 *
 * <ul>
 *   <li>A tile of the level {@code k} has one pixel for {@code 2^k} x {@code 2^k} blocks. Thus it covers
 *       {@code 512 * 2^k} blocks on each side.</li>
 *   <li>A tile of the level 0 covers one region (see {@link RegionPos}).</li>
 *   <li>A tile of the level {@code k + 1} covers the 4 tiles of the level {@code k} below it: its children.</li>
 * </ul>
 *
 * @param level the level, from 0 to {@link #LEVELS} - 1
 * @param x     the X of the tile: the block X divided by {@code 512 * 2^level}, rounded down
 * @param z     the Z of the tile: the block Z divided by {@code 512 * 2^level}, rounded down
 */
public record TilePos(int level, int x, int z) {
    /** The side of a tile, in pixels. */
    public static final int PIXELS = MapRegion.SIZE;
    /** The number of levels: 1 to 64 blocks for each pixel. */
    public static final int LEVELS = 7;

    private static final Pattern FILE_NAME = Pattern.compile("t\\.(-?\\d+)\\.(-?\\d+)\\.png");

    public TilePos {
        if (level < 0 || level >= LEVELS) {
            throw new IllegalArgumentException("No tile level " + level);
        }
    }

    /** The tile of the level 0 that covers a region. */
    public static TilePos ofRegion(RegionPos region) {
        return new TilePos(0, region.x(), region.z());
    }

    /** The tile of a level that contains a block. */
    public static TilePos ofBlock(int level, int blockX, int blockZ) {
        int shift = MapRegion.SHIFT + checkLevel(level);
        return new TilePos(level, blockX >> shift, blockZ >> shift);
    }

    /**
     * The tiles of a level that cover a box of blocks, row by row from the north-west corner.
     *
     * @param level the level
     * @param minX  the smallest block X
     * @param minZ  the smallest block Z
     * @param maxX  the largest block X
     * @param maxZ  the largest block Z
     * @return the tiles
     */
    public static List<TilePos> covering(int level, int minX, int minZ, int maxX, int maxZ) {
        TilePos min = ofBlock(level, Math.min(minX, maxX), Math.min(minZ, maxZ));
        TilePos max = ofBlock(level, Math.max(minX, maxX), Math.max(minZ, maxZ));
        List<TilePos> tiles = new ArrayList<>();
        for (int z = min.z; z <= max.z; z++) {
            for (int x = min.x; x <= max.x; x++) {
                tiles.add(new TilePos(level, x, z));
            }
        }
        return tiles;
    }

    private static int checkLevel(int level) {
        if (level < 0 || level >= LEVELS) {
            throw new IllegalArgumentException("No tile level " + level);
        }
        return level;
    }

    /** The number of blocks for each pixel, on each side. */
    public int blocksPerPixel() {
        return 1 << level;
    }

    /** The side of the tile, in blocks. */
    public int span() {
        return PIXELS << level;
    }

    /** The X of the first block of the tile. */
    public int minBlockX() {
        return x << (MapRegion.SHIFT + level);
    }

    /** The Z of the first block of the tile. */
    public int minBlockZ() {
        return z << (MapRegion.SHIFT + level);
    }

    /** True for the highest level: the tile has no parent. */
    public boolean top() {
        return level == LEVELS - 1;
    }

    /** The tile of the next level that contains this tile. */
    public TilePos parent() {
        if (top()) {
            throw new IllegalStateException("The tile " + this + " has no parent");
        }
        return new TilePos(level + 1, x >> 1, z >> 1);
    }

    /** The parent, the parent of the parent, and so on, up to the highest level. */
    public List<TilePos> ancestors() {
        List<TilePos> ancestors = new ArrayList<>();
        for (TilePos tile = this; !tile.top(); ) {
            tile = tile.parent();
            ancestors.add(tile);
        }
        return ancestors;
    }

    /**
     * The 4 tiles of the level below: north-west, north-east, south-west, south-east. The index of each child is its
     * {@link #quadrant()}.
     */
    public List<TilePos> children() {
        if (level == 0) {
            throw new IllegalStateException("A tile of the level 0 has no children");
        }
        int childX = x << 1;
        int childZ = z << 1;
        return List.of(new TilePos(level - 1, childX, childZ), new TilePos(level - 1, childX + 1, childZ),
                new TilePos(level - 1, childX, childZ + 1), new TilePos(level - 1, childX + 1, childZ + 1));
    }

    /** The place of the tile in its parent: 0 north-west, 1 north-east, 2 south-west, 3 south-east. */
    public int quadrant() {
        return (x & 1) + 2 * (z & 1);
    }

    /** The name of the file of the tile in the folder of its level, for example {@code t.-1.2.png}. */
    public String fileName() {
        return "t." + x + "." + z + ".png";
    }

    /** The tile of a level from the name of its file (see {@link #fileName}), or empty for another name. */
    public static Optional<TilePos> fromFileName(int level, String name) {
        Matcher matcher = FILE_NAME.matcher(name);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new TilePos(checkLevel(level), Integer.parseInt(matcher.group(1)),
                    Integer.parseInt(matcher.group(2))));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
