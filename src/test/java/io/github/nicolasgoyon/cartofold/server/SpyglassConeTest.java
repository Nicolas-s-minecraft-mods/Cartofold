package io.github.nicolasgoyon.cartofold.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SpyglassConeTest {
    @Test
    void lengthIsTheRadiusTimesTheRange() {
        assertEquals(24, SpyglassCone.length(12, SpyglassCone.DEFAULT_RANGE));
        assertEquals(18, SpyglassCone.length(12, 1.5));
        assertEquals(12, SpyglassCone.length(12, 0.5));
        assertEquals(48, SpyglassCone.length(12, 10));
        assertEquals(12, SpyglassCone.length(12, Double.NaN));
    }

    @Test
    void defaultRangeIsInTheTargetOfTheOwner() {
        assertTrue(SpyglassCone.DEFAULT_RANGE >= 1.5 && SpyglassCone.DEFAULT_RANGE <= 2.0);
    }

    @Test
    void yawZeroLooksToTheSouth() {
        SpyglassCone cone = new SpyglassCone(0, 24, 30);

        assertTrue(cone.contains(0, 24), "The end of the axis");
        assertTrue(cone.contains(0, 1), "The chunk in front of the player");
        assertTrue(cone.contains(0, 0), "The chunk of the player");
        assertFalse(cone.contains(0, -5), "Behind the player");
        assertFalse(cone.contains(0, 25), "Farther than the length");
        assertFalse(cone.contains(10, 0), "At the side of the player");
    }

    @Test
    void yawNinetyLooksToTheWest() {
        SpyglassCone cone = new SpyglassCone(90, 20, 30);

        assertTrue(cone.contains(-20, 0));
        assertFalse(cone.contains(20, 0));
        assertFalse(cone.contains(0, 20));
    }

    @Test
    void angleSelectsTheWidthOfTheCone() {
        SpyglassCone narrow = new SpyglassCone(0, 24, 10);
        SpyglassCone wide = new SpyglassCone(0, 24, 60);

        // The chunk (5, 18) is at about 15.5 degrees from the axis.
        assertFalse(narrow.contains(5, 18));
        assertTrue(wide.contains(5, 18));
        // The cone of 60 degrees has sides at 30 degrees: (10, 16) is at about 32 degrees.
        assertFalse(wide.contains(10, 16));
    }

    @Test
    void narrowConeStaysContinuousOnItsAxis() {
        SpyglassCone cone = new SpyglassCone(45, 20, SpyglassCone.MIN_ANGLE);

        // The yaw 45 looks to the south-west: -X and +Z.
        for (int step = 1; step <= 14; step++) {
            assertTrue(cone.contains(-step, step), "The chunk on the axis at the step " + step);
        }
    }

    @Test
    void angleOutOfTheRangeGoesToTheLimit() {
        SpyglassCone tooWide = new SpyglassCone(0, 24, 360);

        // With the limit of 90 degrees, a chunk at 60 degrees from the axis is out of the cone.
        assertFalse(tooWide.contains(17, 10));
        assertTrue(tooWide.contains(10, 12));
    }

    @Test
    void conePastTheNormalRadiusHasFewChunks() {
        int radius = 12;
        SpyglassCone cone = new SpyglassCone(30, SpyglassCone.length(radius, SpyglassCone.DEFAULT_RANGE),
                SpyglassCone.DEFAULT_ANGLE);
        int count = 0;
        for (int dz = -cone.length(); dz <= cone.length(); dz++) {
            for (int dx = -cone.length(); dx <= cone.length(); dx++) {
                if (cone.contains(dx, dz) && Math.max(Math.abs(dx), Math.abs(dz)) > radius) {
                    count++;
                }
            }
        }
        // The square of the normal radius has 625 chunks. The cone adds less than a third of it.
        assertTrue(count > 40 && count < 200, "Chunks past the normal radius: " + count);
    }
}
