package io.github.nicolasgoyon.cartofold.tile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.cartofold.data.RegionPos;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TilePosTest {
    @Test
    void levelZeroIsOneRegion() {
        RegionPos region = RegionPos.ofBlock(-1, 700);

        TilePos tile = TilePos.ofRegion(region);

        assertEquals(new TilePos(0, -1, 1), tile);
        assertEquals(TilePos.ofBlock(0, -1, 700), tile);
        assertEquals(region.minBlockX(), tile.minBlockX());
        assertEquals(region.minBlockZ(), tile.minBlockZ());
        assertEquals(512, tile.span());
        assertEquals(1, tile.blocksPerPixel());
    }

    @Test
    void eachLevelDoublesTheBlocksOfAPixel() {
        for (int level = 0; level < TilePos.LEVELS; level++) {
            TilePos tile = TilePos.ofBlock(level, 0, 0);
            assertEquals(1 << level, tile.blocksPerPixel());
            assertEquals(TilePos.PIXELS * tile.blocksPerPixel(), tile.span());
        }
        assertEquals(64, TilePos.ofBlock(TilePos.LEVELS - 1, 0, 0).blocksPerPixel());
    }

    @Test
    void blocksRoundDownAlsoWhenNegative() {
        assertEquals(new TilePos(3, -1, -1), TilePos.ofBlock(3, -1, -4096));
        assertEquals(new TilePos(3, -2, 0), TilePos.ofBlock(3, -4097, 4095));
        assertEquals(new TilePos(3, 1, 0), TilePos.ofBlock(3, 4096, 0));
        assertEquals(-8192, new TilePos(3, -2, 0).minBlockX());
    }

    @Test
    void parentContainsTheChildren() {
        TilePos parent = new TilePos(2, -3, 5);

        List<TilePos> children = parent.children();

        assertEquals(List.of(new TilePos(1, -6, 10), new TilePos(1, -5, 10), new TilePos(1, -6, 11),
                new TilePos(1, -5, 11)), children);
        for (int i = 0; i < children.size(); i++) {
            TilePos child = children.get(i);
            assertEquals(parent, child.parent());
            assertEquals(i, child.quadrant());
            assertTrue(child.minBlockX() >= parent.minBlockX());
            assertTrue(child.minBlockX() + child.span() <= parent.minBlockX() + parent.span());
            assertTrue(child.minBlockZ() >= parent.minBlockZ());
            assertTrue(child.minBlockZ() + child.span() <= parent.minBlockZ() + parent.span());
        }
    }

    @Test
    void ancestorsGoUpToTheHighestLevel() {
        List<TilePos> ancestors = TilePos.ofRegion(new RegionPos(-1, 2)).ancestors();

        assertEquals(TilePos.LEVELS - 1, ancestors.size());
        assertEquals(new TilePos(1, -1, 1), ancestors.get(0));
        TilePos top = ancestors.get(ancestors.size() - 1);
        assertTrue(top.top());
        assertEquals(TilePos.ofBlock(top.level(), -1, 1024), top);
        assertTrue(top.ancestors().isEmpty());
    }

    @Test
    void limitsOfTheLevels() {
        assertThrows(IllegalArgumentException.class, () -> new TilePos(-1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new TilePos(TilePos.LEVELS, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> TilePos.ofBlock(TilePos.LEVELS, 0, 0));
        assertThrows(IllegalStateException.class, () -> new TilePos(0, 0, 0).children());
        assertThrows(IllegalStateException.class, () -> new TilePos(TilePos.LEVELS - 1, 0, 0).parent());
    }

    @Test
    void coveringGivesTheTilesOfABox() {
        List<TilePos> tiles = TilePos.covering(1, 1023, -1, -1, 1024);

        assertEquals(List.of(new TilePos(1, -1, -1), new TilePos(1, 0, -1), new TilePos(1, -1, 0),
                new TilePos(1, 0, 0), new TilePos(1, -1, 1), new TilePos(1, 0, 1)), tiles);
    }

    @Test
    void fileNameGoesBothWays() {
        TilePos tile = new TilePos(4, -12, 7);

        assertEquals("t.-12.7.png", tile.fileName());
        assertEquals(Optional.of(tile), TilePos.fromFileName(4, tile.fileName()));
        assertFalse(TilePos.fromFileName(4, "t.1.2.png.tmp").isPresent());
        assertFalse(TilePos.fromFileName(4, "r.1.2.dat").isPresent());
        assertFalse(TilePos.fromFileName(4, "t.99999999999.2.png").isPresent());
    }
}
