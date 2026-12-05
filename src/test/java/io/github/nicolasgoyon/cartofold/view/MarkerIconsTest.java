package io.github.nicolasgoyon.cartofold.view;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MarkerIconsTest {
    @Test
    void nearestSelectsAllEntitiesUnderTheLimit() {
        assertArrayEquals(new boolean[] {true, true, true}, MarkerIcons.nearest(new double[] {9, 1, 4}, 3));
    }

    @Test
    void nearestSelectsTheSmallestDistances() {
        boolean[] selected = MarkerIcons.nearest(new double[] {9, 1, 25, 4, 16}, 2);

        assertArrayEquals(new boolean[] {false, true, false, true, false}, selected);
    }

    @Test
    void nearestKeepsTheOrderOfEqualDistances() {
        assertArrayEquals(new boolean[] {true, false, false}, MarkerIcons.nearest(new double[] {1, 1, 1}, 1));
    }

    @Test
    void nearestSelectsNothingWithNoIcons() {
        assertArrayEquals(new boolean[] {false, false}, MarkerIcons.nearest(new double[] {1, 2}, 0));
    }

    @Test
    void theIconLimitStaysSmall() {
        assertEquals(64, MarkerIcons.MAX_ICONS);
    }

    @Test
    void skullIsTheLargestBox() {
        // A villager head: the head, the hat with the same box, the flat rim of the hat and the nose.
        assertEquals(0, MarkerIcons.skull(new float[] {640, 640, 256, 8}));
        // A fox head: the head, two ears and the snout.
        assertEquals(0, MarkerIcons.skull(new float[] {288, 4, 4, 24}));
        // A head part with no box of its own: the skull is in a child.
        assertEquals(1, MarkerIcons.skull(new float[] {0, 144, 4}));
    }

    @Test
    void skullIsAbsentWithNoBoxes() {
        assertEquals(-1, MarkerIcons.skull(new float[] {}));
        assertEquals(-1, MarkerIcons.skull(new float[] {0}));
    }

    @Test
    void fitScaleUsesTheLargestSide() {
        assertEquals(16, MarkerIcons.fitScale(0.5f, 0.25f, 8));
        assertEquals(20, MarkerIcons.fitScale(0.25f, 0.4f, 8), 1e-5);
        assertEquals(0, MarkerIcons.fitScale(0, 0, 8));
    }

    @Test
    void headPathFindsTheHeadNearestToTheRoot() {
        // A quadruped: the head is a child of the root, the nose is a child of the head.
        assertEquals(Optional.of(List.of("head")), MarkerIcons.headPath(List.of("/body", "/head", "/head/nose")));
        // A model with the head in the body, and a head part with no box of its own.
        assertEquals(Optional.of(List.of("body", "Head")),
                MarkerIcons.headPath(List.of("/body", "/body/Head/skull", "/body/Head/jaw")));
    }

    @Test
    void headPathIsEmptyForAModelWithNoHead() {
        // A slime has one cube and no head.
        assertEquals(Optional.empty(), MarkerIcons.headPath(List.of("", "/cube", "/right_eye", "/headband_x")));
    }

    @Test
    void iconIsTheHeadOfAMobWithAHead() {
        assertEquals(MarkerIcons.Icon.HEAD, MarkerIcons.icon(true, false, true, true));
        assertEquals(MarkerIcons.Icon.NONE, MarkerIcons.icon(true, false, false, true));
    }

    @Test
    void iconIsTheItemOfAnItemOnTheGround() {
        assertEquals(MarkerIcons.Icon.ITEM, MarkerIcons.icon(false, true, true, true));
        assertEquals(MarkerIcons.Icon.ITEM, MarkerIcons.icon(false, true, false, true));
        assertEquals(MarkerIcons.Icon.NONE, MarkerIcons.icon(false, true, true, false));
    }

    @Test
    void otherEntitiesHaveNoIcon() {
        // A boat, or a mob with no head in its model.
        assertEquals(MarkerIcons.Icon.NONE, MarkerIcons.icon(false, false, true, true));
    }
}
