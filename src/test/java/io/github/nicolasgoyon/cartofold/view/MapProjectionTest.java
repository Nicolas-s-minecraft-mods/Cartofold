package io.github.nicolasgoyon.cartofold.view;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.cartofold.data.RegionPos;
import io.github.nicolasgoyon.cartofold.tile.TilePos;
import java.util.List;
import org.junit.jupiter.api.Test;

class MapProjectionTest {
    @Test
    void containsTellsThePointsOfTheRectangle() {
        MapProjection projection = MapProjection.north(10, 20, 100, 50, 0, 0, 1);

        assertTrue(projection.contains(10, 20));
        assertTrue(projection.contains(110, 70));
        assertFalse(projection.contains(9, 30));
        assertFalse(projection.contains(50, 71));
    }

    private static final double EPSILON = 1e-9;

    /** A point near the rectangle, in the margin, counts: a marker there is partly visible. */
    @Test
    void containsWithAMarginTellsThePointsNearTheRectangle() {
        MapProjection projection = MapProjection.north(10, 20, 100, 50, 0, 0, 1);

        assertTrue(projection.contains(5, 20, 5));
        assertTrue(projection.contains(115, 75, 5));
        assertFalse(projection.contains(4, 30, 5));
        assertFalse(projection.contains(50, 76, 5));
    }

    @Test
    void centerOfTheRectangleShowsTheCenterBlock() {
        MapProjection projection = MapProjection.north(10, 20, 100, 60, 1000.5, -300.5, 2);

        assertArrayEquals(new double[] {60, 50}, projection.toScreen(1000.5, -300.5), EPSILON);
        assertArrayEquals(new double[] {64, 48}, projection.toScreen(1002.5, -301.5), EPSILON);
    }

    @Test
    void blockOfAPointReversesTheProjection() {
        MapProjection projection = new MapProjection(0, 0, 200, 100, 30_000_000.25, -12.75, 0.375, 1.1);
        double[] screen = projection.toScreen(29_999_990.5, 4.25);

        assertArrayEquals(new double[] {29_999_990.5, 4.25}, projection.toBlock(screen[0], screen[1]), 1e-6);
    }

    @Test
    void positiveRotationTurnsTheMapClockwise() {
        MapProjection projection = new MapProjection(0, 0, 100, 100, 0, 0, 1, Math.PI / 2);

        // With a quarter turn clockwise, the north goes to the right of the screen.
        assertArrayEquals(new double[] {60, 50}, projection.toScreen(0, -10), EPSILON);
    }

    @Test
    void regionsCoverTheRectangle() {
        MapProjection projection = MapProjection.north(0, 0, 100, 100, 0, 0, 0.25);

        // The rectangle shows the blocks from -200 to 200.
        assertEquals(List.of(new RegionPos(-1, -1), new RegionPos(0, -1), new RegionPos(-1, 0), new RegionPos(0, 0)),
                projection.regions());
        assertArrayEquals(new double[] {-200, -200, 200, 200}, projection.blockBounds(), EPSILON);
    }

    @Test
    void levelOfDetailFollowsTheBlocksForEachPixel() {
        assertEquals(0, MapProjection.north(0, 0, 10, 10, 0, 0, 1).lod(2));
        assertEquals(0, MapProjection.north(0, 0, 10, 10, 0, 0, 0.5).lod(2));
        assertEquals(1, MapProjection.north(0, 0, 10, 10, 0, 0, 0.25).lod(2));
        assertEquals(3, MapProjection.north(0, 0, 10, 10, 0, 0, 0.001).lod(1));
    }

    @Test
    void projectionRefusesAnEmptyRectangle() {
        assertThrows(IllegalArgumentException.class, () -> MapProjection.north(0, 0, 0, 10, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> MapProjection.north(0, 0, 10, 10, 0, 0, 0));
    }

    @Test
    void levelOfThePyramidFollowsTheBlocksOfAPixel() {
        assertEquals(0, MapProjection.north(0, 0, 100, 100, 0, 0, 1).level(2));
        assertEquals(2, MapProjection.north(0, 0, 100, 100, 0, 0, 1.0 / 8).level(2));
        assertEquals(5, MapProjection.north(0, 0, 100, 100, 0, 0, 1.0 / 64).level(2));
        assertEquals(TilePos.LEVELS - 1, MapProjection.north(0, 0, 100, 100, 0, 0, 1.0 / 1024).level(1));
    }

    @Test
    void regionsNearCenterHaveALimit() {
        MapProjection far = MapProjection.north(0, 0, 960, 540, 700, -300, 1.0 / 64);

        List<RegionPos> regions = far.regionsNearCenter(128);

        assertTrue(far.regions().size() > 4000);
        assertEquals(121, regions.size());
        assertTrue(regions.contains(RegionPos.ofBlock(700, -300)));
        MapProjection near = MapProjection.north(0, 0, 400, 300, 0, 0, 1);
        assertEquals(near.regions(), near.regionsNearCenter(128));
    }
}
