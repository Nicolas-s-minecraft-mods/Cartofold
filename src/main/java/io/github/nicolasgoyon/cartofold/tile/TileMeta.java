package io.github.nicolasgoyon.cartofold.tile;

import io.github.nicolasgoyon.cartofold.data.MapRegion;

/**
 * The data that a tile shows: the time of the last sample of its chunks and its number of chunks with a sample. The
 * server uses the same two values to send only the newer chunks (see
 * {@link io.github.nicolasgoyon.cartofold.network.ExplorationRequestPayload.Known}).
 *
 * @param sampled the game time of the last sample of the chunks of the tile, or {@link MapRegion#NEVER}
 * @param chunks  the number of chunks with a sample in the tile
 */
public record TileMeta(long sampled, int chunks) {
    /** A tile with no chunk. */
    public static final TileMeta EMPTY = new TileMeta(MapRegion.NEVER, 0);

    public TileMeta {
        if (chunks < 0) {
            throw new IllegalArgumentException("A tile has " + chunks + " chunks");
        }
    }

    /** The data of a region: the last sample of its chunks and the number of chunks with a sample. */
    public static TileMeta of(MapRegion region) {
        long last = MapRegion.NEVER;
        int chunks = 0;
        int minX = region.pos().x() << MapRegion.CHUNK_SHIFT;
        int minZ = region.pos().z() << MapRegion.CHUNK_SHIFT;
        for (int z = minZ; z < minZ + MapRegion.CHUNKS; z++) {
            for (int x = minX; x < minX + MapRegion.CHUNKS; x++) {
                long time = region.sampled(x, z);
                if (time != MapRegion.NEVER) {
                    chunks++;
                    last = Math.max(last, time);
                }
            }
        }
        return new TileMeta(last, chunks);
    }

    /** The data of a tile of a higher level, from the data of two of its children. */
    public TileMeta merge(TileMeta other) {
        return new TileMeta(Math.max(sampled, other.sampled), chunks + other.chunks);
    }

    /**
     * True if a tile with this data shows all the data of a source: the source has no later sample and no more
     * chunks. A tile that is not current must be made again from the source.
     *
     * @param source the data of the source, for example a region of the client
     * @return true if the tile is current
     */
    public boolean covers(TileMeta source) {
        return sampled >= source.sampled && chunks >= source.chunks;
    }
}
