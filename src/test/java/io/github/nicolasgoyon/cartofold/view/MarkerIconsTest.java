package io.github.nicolasgoyon.cartofold.view;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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

    @Test
    void headSideIsInPixelsOfTheWindow() {
        // The same 8 pixels at each GUI scale: 4 units at the scale 2, 2 units at the scale 4.
        assertEquals(8, MarkerIcons.headSide(8, 1), 1e-6);
        assertEquals(4, MarkerIcons.headSide(8, 2), 1e-6);
        assertEquals(8 / 3f, MarkerIcons.headSide(8, 3), 1e-6);
        assertEquals(2, MarkerIcons.headSide(8, 4), 1e-6);
        assertEquals(8, MarkerIcons.headSide(8, 2) * 2, 1e-6);
    }

    @Test
    void headSideStaysInTheLimitsOfTheSetting() {
        assertEquals(MarkerIcons.MIN_HEAD_PIXELS / 2f, MarkerIcons.headSide(1, 2), 1e-6);
        assertEquals(MarkerIcons.MAX_HEAD_PIXELS / 2f, MarkerIcons.headSide(500, 2), 1e-6);
        assertEquals(8, MarkerIcons.headSide(8, 0), 1e-6);
    }

    @Test
    void theDefaultHeadsAreSmallAndLargerOnTheMapOfTheWorld() {
        // The head of the owner: 48 pixels at the GUI scale 4. The default of the minimap is a quarter of it.
        assertEquals(12, MarkerIcons.DEFAULT_HEAD_PIXELS);
        assertEquals(16, MarkerIcons.DEFAULT_WORLD_MAP_HEAD_PIXELS);
        assertEquals(3, MarkerIcons.headSide(MarkerIcons.DEFAULT_HEAD_PIXELS, 4), 1e-6);
        assertEquals(4, MarkerIcons.headSide(MarkerIcons.DEFAULT_WORLD_MAP_HEAD_PIXELS, 4), 1e-6);
        assertTrue(MarkerIcons.DEFAULT_HEAD_PIXELS >= MarkerIcons.MIN_HEAD_PIXELS);
        assertTrue(MarkerIcons.DEFAULT_WORLD_MAP_HEAD_PIXELS <= MarkerIcons.MAX_HEAD_PIXELS);
    }

    @Test
    void outlineColorReplacesTheColorOfTheVertex() {
        assertEquals(0xFF000000, MarkerIcons.outlineColor(0xFF000000, 255));
        assertEquals(0xFFFFFF55, MarkerIcons.outlineColor(0xFFFFFF55, 255));
    }

    @Test
    void outlineColorKeepsTheTransparencyOfTheVertex() {
        // A transparent pixel of the texture stays transparent: the outline follows the shape of the icon.
        assertEquals(0x00000000, MarkerIcons.outlineColor(0xFF000000, 0));
        assertEquals(0x80000000, MarkerIcons.outlineColor(0xFF000000, 128));
        assertEquals(0x40FF0000, MarkerIcons.outlineColor(0x80FF0000, 128));
        assertEquals(0xFF000000, MarkerIcons.outlineColor(0xFF000000, 300));
    }

    @Test
    void outlineHasEightOffsetsOfOnePixel() {
        float[][] offsets = MarkerIcons.outlineOffsets(4);

        assertEquals(8, offsets.length);
        Set<String> seen = new HashSet<>();
        for (float[] offset : offsets) {
            assertEquals(2, offset.length);
            assertTrue(offset[0] != 0 || offset[1] != 0, "no copy at the center");
            assertEquals(0.25f, Math.max(Math.abs(offset[0]), Math.abs(offset[1])), 1e-6);
            assertTrue(Math.abs(offset[0]) == 0 || Math.abs(offset[0]) == 0.25f);
            assertTrue(Math.abs(offset[1]) == 0 || Math.abs(offset[1]) == 0.25f);
            seen.add(Math.signum(offset[0]) + "," + Math.signum(offset[1]));
        }
        assertEquals(8, seen.size(), "the 4 sides and the 4 corners");
    }

    @Test
    void outlineIsOnePixelAtEachGuiScale() {
        assertEquals(-1, MarkerIcons.outlineOffsets(1)[0][0], 1e-6);
        assertEquals(-0.5f, MarkerIcons.outlineOffsets(2)[0][0], 1e-6);
        assertEquals(-1, MarkerIcons.outlineOffsets(0)[0][0], 1e-6);
    }

    @Test
    void partPathFindsABodyNearestToTheRoot() {
        // A ghast: the body is the face, the tentacles are next to it.
        assertEquals(Optional.of(List.of("body")),
                MarkerIcons.partPath(List.of("/body", "/tentacle0", "/tentacle1"), "body"));
        assertEquals(Optional.of(List.of("Body")), MarkerIcons.partPath(List.of("/Body/fin", "/Body"), "body"));
        assertEquals(Optional.empty(), MarkerIcons.partPath(List.of("/cube", "/right_eye"), "body"));
    }

    @Test
    void headLikePathsFindTheHeadsOfTheWither() {
        List<List<String>> found = MarkerIcons.headLikePaths(
                List.of("/shoulders", "/center_head", "/right_head", "/left_head", "/ribcage/head_spike"));

        assertEquals(List.of(List.of("center_head"), List.of("right_head"), List.of("left_head")), found);
    }

    @Test
    void headLikePathsKeepOnlyTheSmallestDepth() {
        List<List<String>> found = MarkerIcons.headLikePaths(
                List.of("/body/neck/upper_head", "/body/lower_head", "/body/lower_head/jaw", "/tail"));

        assertEquals(List.of(List.of("body", "lower_head")), found);
        assertTrue(MarkerIcons.headLikePaths(List.of("/cube", "/mouth")).isEmpty());
    }

    @Test
    void headPiecesUseTheWordsOfTheName() {
        // The rabbit keeps its ears and its nose next to its head.
        assertTrue(MarkerIcons.isHeadPiece("rightEar"));
        assertTrue(MarkerIcons.isHeadPiece("left_ear"));
        assertTrue(MarkerIcons.isHeadPiece("nose"));
        assertTrue(MarkerIcons.isHeadPiece("hat"));
        assertTrue(MarkerIcons.isHeadPiece("hat_rim"));
        assertTrue(MarkerIcons.isHeadPiece("leftHorns"));
        // The feet and the body are not pieces of the head, also when a word contains "ear".
        assertFalse(MarkerIcons.isHeadPiece("leftRearFoot"));
        assertFalse(MarkerIcons.isHeadPiece("body"));
        assertFalse(MarkerIcons.isHeadPiece("bearing"));
    }
}
