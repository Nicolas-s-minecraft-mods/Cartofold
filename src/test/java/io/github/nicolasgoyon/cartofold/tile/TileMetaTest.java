package io.github.nicolasgoyon.cartofold.tile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.cartofold.data.ChunkColumns;
import io.github.nicolasgoyon.cartofold.data.MapRegion;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import org.junit.jupiter.api.Test;

class TileMetaTest {
    @Test
    void metaOfARegionCountsTheChunksWithASample() {
        MapRegion region = new MapRegion(new RegionPos(-1, 0));
        assertEquals(TileMeta.EMPTY, TileMeta.of(region));

        region.put(-1, 0, ChunkColumns.empty(), 40);
        region.put(-32, 31, ChunkColumns.empty(), 25);

        assertEquals(new TileMeta(40, 2), TileMeta.of(region));
    }

    @Test
    void mergeKeepsTheLastSampleAndAddsTheChunks() {
        TileMeta merged = TileMeta.EMPTY.merge(new TileMeta(10, 3)).merge(new TileMeta(7, 5));

        assertEquals(new TileMeta(10, 8), merged);
    }

    @Test
    void aTileIsCurrentOnlyWithNoNewerSampleAndNoMoreChunks() {
        TileMeta tile = new TileMeta(100, 20);

        assertTrue(tile.covers(new TileMeta(100, 20)));
        assertTrue(tile.covers(new TileMeta(90, 12)));
        assertTrue(tile.covers(TileMeta.EMPTY));
        assertFalse(tile.covers(new TileMeta(101, 20)));
        assertFalse(tile.covers(new TileMeta(100, 21)));
        assertFalse(TileMeta.EMPTY.covers(new TileMeta(0, 1)));
    }

    @Test
    void negativeChunksAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new TileMeta(0, -1));
    }
}
