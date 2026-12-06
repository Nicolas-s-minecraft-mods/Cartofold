package io.github.nicolasgoyon.cartofold.view;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The rules of the icons of the entities on the maps: the head of a mob or a player, and the icon of an item on the
 * ground (see {@link #icon}). A head and an item icon have the same size (see {@link #headSide}) and the same outline
 * (see {@link #outlineOffsets}). An icon costs more
 * time to draw than a dot, so a view draws at most {@link #MAX_ICONS} icons. The entities nearest to the player get
 * the icons, and the other entities show as dots.
 */
public final class MarkerIcons {
    /** The maximum number of icons that a view draws in one frame. */
    public static final int MAX_ICONS = 64;
    /** The default side of a head on the minimap, in pixels of the window. */
    public static final int DEFAULT_HEAD_PIXELS = 12;
    /** The default side of a head on the map of the world, in pixels of the window. */
    public static final int DEFAULT_WORLD_MAP_HEAD_PIXELS = 16;
    /** The smallest side of a head in the settings, in pixels of the window. */
    public static final int MIN_HEAD_PIXELS = 4;
    /** The largest side of a head in the settings, in pixels of the window. */
    public static final int MAX_HEAD_PIXELS = 64;
    /** The name of the part of a model that is the head. */
    private static final String HEAD = "head";
    /** The words of the names of the pieces of a head (see {@link #isHeadPiece}). */
    private static final List<String> HEAD_PIECES =
            List.of("ear", "nose", "hat", "horn", "snout", "mouth", "jaw", "beard", "eye", "beak");

    /** The icon of an entity. */
    public enum Icon {
        /** No icon: the entity shows as a dot. */
        NONE,
        /** The head of the model of the entity. */
        HEAD,
        /** The icon of the item of an item entity on the ground. */
        ITEM
    }

    private MarkerIcons() {
    }

    /**
     * The icon of an entity.
     *
     * @param head  true if the entity is a mob or a player with a head in its model
     * @param item  true if the entity is an item on the ground
     * @param heads the setting {@code entities.heads}
     * @param items the setting {@code entities.itemIcons}
     */
    public static Icon icon(boolean head, boolean item, boolean heads, boolean items) {
        if (head && heads) {
            return Icon.HEAD;
        }
        return item && items ? Icon.ITEM : Icon.NONE;
    }

    /**
     * Selects the entities that get an icon: the {@code max} entities with the smallest distances. Two equal distances
     * keep the order of the entities.
     *
     * @param distances the distances of the entities to the player, in the order of the entities
     * @param max       the maximum number of icons
     * @return for each entity, true if it gets an icon
     */
    public static boolean[] nearest(double[] distances, int max) {
        boolean[] selected = new boolean[distances.length];
        if (max <= 0) {
            return selected;
        }
        if (distances.length <= max) {
            Arrays.fill(selected, true);
            return selected;
        }
        Integer[] order = new Integer[distances.length];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> Double.compare(distances[a], distances[b]));
        for (int i = 0; i < max; i++) {
            selected[order[i]] = true;
        }
        return selected;
    }

    /**
     * The side of a head in units of the screen. The setting gives the side in pixels of the window, so the GUI scale
     * does not change the size of a head on the window.
     *
     * @param pixels   the side of the head in pixels of the window
     * @param guiScale the number of pixels of the window for one unit of the screen
     * @return the side in units of the screen
     */
    public static float headSide(int pixels, double guiScale) {
        int side = Math.clamp(pixels, MIN_HEAD_PIXELS, MAX_HEAD_PIXELS);
        return guiScale > 0 ? (float) (side / guiScale) : side;
    }

    /**
     * The offsets of the copies of the outline of a head. The outline is the head in one color, drawn at each offset,
     * under the head. The 8 offsets go 1 pixel of the window to each side and to each corner. Thus the outline follows
     * the shape of the head (ears, horns, hats) and is 1 pixel wide.
     *
     * @param guiScale the number of pixels of the window for one unit of the screen
     * @return 8 pairs {x, y} in units of the screen
     */
    public static float[][] outlineOffsets(double guiScale) {
        float pixel = guiScale > 0 ? (float) (1 / guiScale) : 1;
        float[][] offsets = new float[8][];
        int i = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx != 0 || dy != 0) {
                    offsets[i++] = new float[] {dx * pixel, dy * pixel};
                }
            }
        }
        return offsets;
    }

    /**
     * The color of a vertex of a copy of the outline. The color of the outline replaces the color of the vertex. The
     * alpha of the vertex stays, so a transparent vertex stays transparent.
     *
     * @param outline the color of the outline, as ARGB
     * @param alpha   the alpha of the vertex, from 0 to 255
     * @return the color of the vertex, as ARGB
     */
    public static int outlineColor(int outline, int alpha) {
        int a = (outline >>> 24) * Math.clamp(alpha, 0, 255) / 255;
        return a << 24 | (outline & 0xFFFFFF);
    }

    /**
     * The scale that puts a box of a model in a square of the screen.
     *
     * @param width  the width of the box
     * @param height the height of the box
     * @param side   the side of the square
     * @return the scale, or 0 for an empty box
     */
    public static float fitScale(float width, float height, float side) {
        float largest = Math.max(width, height);
        return largest > 0 ? side / largest : 0;
    }

    /**
     * Selects the skull of a head: the box with the largest volume in the head part and its children. The frame of the
     * head icon uses only the skull. Thus the small boxes (ears, horns, snouts) and the flat boxes (hat rims) do not
     * change the size and the center of the frame.
     *
     * @param volumes the volumes of the boxes, the boxes of a part before the boxes of its children
     * @return the index of the skull, or -1 if there are no boxes. Of two equal volumes, the first box is the skull.
     */
    public static int skull(float[] volumes) {
        int best = -1;
        for (int i = 0; i < volumes.length; i++) {
            if (volumes[i] > 0 && (best < 0 || volumes[i] > volumes[best])) {
                best = i;
            }
        }
        return best;
    }

    /**
     * Finds the head in the parts of a model. The model gives the path of each part with boxes, for example
     * {@code /body/head/nose}. The result is the part with the name {@code head} that is nearest to the root.
     *
     * @param paths the paths of the parts of the model
     * @return the names of the parts from the root to the head, or empty if the model has no head
     */
    public static Optional<List<String>> headPath(Collection<String> paths) {
        return partPath(paths, HEAD);
    }

    /**
     * Finds the part with a name in the parts of a model. Of two parts with this name, the result is the part nearest
     * to the root. The case of the letters has no effect.
     *
     * @param paths the paths of the parts of the model, for example {@code /body/head/nose}
     * @param name  the name of the part
     * @return the names of the parts from the root to the part, or empty if the model has no such part
     */
    public static Optional<List<String>> partPath(Collection<String> paths, String name) {
        List<String> best = null;
        for (String path : paths) {
            List<String> names = names(path);
            for (int i = 0; i < names.size(); i++) {
                if (name.equals(names.get(i).toLowerCase(Locale.ROOT)) && (best == null || i + 1 < best.size())) {
                    best = names.subList(0, i + 1);
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * Finds the parts with a name that contains {@code head}, for example {@code center_head}, nearest to the root.
     * The model can then select one of them, for example the part with the largest skull.
     *
     * @param paths the paths of the parts of the model
     * @return the paths (names from the root) of the parts at the smallest depth, in the order of the paths, with no
     *     duplicates. Empty if no part has such a name.
     */
    public static List<List<String>> headLikePaths(Collection<String> paths) {
        List<List<String>> found = new ArrayList<>();
        int depth = Integer.MAX_VALUE;
        for (String path : paths) {
            List<String> names = names(path);
            for (int i = 0; i < names.size() && i <= depth; i++) {
                if (!names.get(i).toLowerCase(Locale.ROOT).contains(HEAD)) {
                    continue;
                }
                List<String> candidate = names.subList(0, i + 1);
                if (i < depth) {
                    depth = i;
                    found.clear();
                }
                if (i == depth && !found.contains(candidate)) {
                    found.add(candidate);
                }
                break;
            }
        }
        return found;
    }

    /**
     * True if a part of a model with this name is a piece of a head: an ear, a nose, a hat, a horn, a snout, a mouth,
     * a jaw, a beard, an eye or a beak. A model can keep these pieces next to the head, not in the head (for example
     * the ears of the rabbit). The maps draw them with the head when they have the same pivot as the head.
     *
     * <p>The test uses the words of the name: {@code rightEar} and {@code right_ear} have the word {@code ear}, but
     * {@code leftRearFoot} has no such word.
     *
     * @param name the name of the part, for example {@code rightEar} or {@code right_ear}
     */
    public static boolean isHeadPiece(String name) {
        for (String word : words(name)) {
            if (HEAD_PIECES.contains(word) || (word.endsWith("s") && HEAD_PIECES.contains(
                    word.substring(0, word.length() - 1)))) {
                return true;
            }
        }
        return false;
    }

    /**
     * The words of a name, in small letters. A word ends at an underscore, and at a capital letter after a small letter
     * or a digit.
     */
    private static List<String> words(String name) {
        List<String> words = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        char previous = 0;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean limit = c == '_' || (Character.isUpperCase(c) && (Character.isLowerCase(previous)
                    || Character.isDigit(previous)));
            if (limit && word.length() > 0) {
                words.add(word.toString().toLowerCase(Locale.ROOT));
                word.setLength(0);
            }
            if (c != '_') {
                word.append(c);
            }
            previous = c;
        }
        if (word.length() > 0) {
            words.add(word.toString().toLowerCase(Locale.ROOT));
        }
        return words;
    }

    private static List<String> names(String path) {
        return Arrays.stream(path.split("/")).filter(name -> !name.isEmpty()).toList();
    }
}
