package io.github.nicolasgoyon.cartofold.view;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;

/**
 * The positions of the texts at the bottom of the map of the world: the coordinates at the left and the help at the
 * right. The help text has parts with {@link #SEPARATOR} between them. The layout wraps the help at the separators,
 * so that the texts do not overlap and stay on the screen:
 *
 * <ul>
 *   <li>If each part of the help fits at the right of the coordinates, the help lines go there, from the bottom line
 *       upward.</li>
 *   <li>If not, the help lines use the full width of the screen, above the coordinates.</li>
 * </ul>
 *
 * <p>A part that is wider than a line breaks at its spaces. A word that is wider than a line breaks between two
 * characters.
 */
public final class FooterLayout {
    /** The text between two parts of the help. */
    public static final String SEPARATOR = " · ";
    /** The space between a text and the side of the screen. */
    public static final int MARGIN = 6;
    /** The space between the bottom line and the bottom of the screen. */
    public static final int BOTTOM = 4;
    /** The smallest space between the coordinates and the help. */
    public static final int GAP = 8;
    /** The space between two lines. */
    public static final int LINE_GAP = 1;

    private FooterLayout() {
    }

    /**
     * A line of text at a position of the screen.
     *
     * @param text  the text
     * @param x     the left side
     * @param y     the top side
     * @param width the width of the text
     */
    public record Line(String text, int x, int y, int width) {
    }

    /**
     * The positions of the texts.
     *
     * @param coordinatesX the left side of the coordinates
     * @param coordinatesY the top side of the coordinates
     * @param hint         the lines of the help, from the top line to the bottom line
     */
    public record Result(int coordinatesX, int coordinatesY, List<Line> hint) {
    }

    /**
     * Calculates the positions of the texts at the bottom of the screen.
     *
     * @param screenWidth      the width of the screen
     * @param screenHeight     the height of the screen
     * @param coordinatesWidth the largest width of the coordinates text
     * @param hint             the help text
     * @param lineHeight       the height of a line of text
     * @param width            the width of a text on the screen
     */
    public static Result layout(int screenWidth, int screenHeight, int coordinatesWidth, String hint, int lineHeight,
            ToIntFunction<String> width) {
        int coordinatesY = screenHeight - lineHeight - BOTTOM;
        int sideWidth = screenWidth - 2 * MARGIN - coordinatesWidth - GAP;
        List<String> lines;
        int bottomY;
        if (sideWidth > 0 && fits(parts(hint), sideWidth, width)) {
            lines = wrap(hint, sideWidth, width);
            bottomY = coordinatesY;
        } else {
            lines = wrap(hint, Math.max(1, screenWidth - 2 * MARGIN), width);
            bottomY = coordinatesY - lineHeight - LINE_GAP;
        }
        List<Line> placed = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String text = lines.get(i);
            int textWidth = width.applyAsInt(text);
            int y = bottomY - (lines.size() - 1 - i) * (lineHeight + LINE_GAP);
            placed.add(new Line(text, screenWidth - MARGIN - textWidth, y, textWidth));
        }
        return new Result(MARGIN, coordinatesY, List.copyOf(placed));
    }

    /**
     * Breaks a help text into lines that are not wider than a width. The text breaks at the separators first, then at
     * the spaces, then between two characters.
     */
    public static List<String> wrap(String text, int maxWidth, ToIntFunction<String> width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String part : parts(text)) {
            String joined = line.isEmpty() ? part : line + SEPARATOR + part;
            if (width.applyAsInt(joined) <= maxWidth) {
                line.setLength(0);
                line.append(joined);
                continue;
            }
            if (!line.isEmpty()) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (width.applyAsInt(part) <= maxWidth) {
                line.append(part);
            } else {
                List<String> pieces = wrapWords(part, maxWidth, width);
                lines.addAll(pieces.subList(0, pieces.size() - 1));
                line.append(pieces.get(pieces.size() - 1));
            }
        }
        if (!line.isEmpty()) {
            lines.add(line.toString());
        }
        return lines;
    }

    /** The parts of a help text, with no empty part. */
    private static List<String> parts(String text) {
        List<String> parts = new ArrayList<>();
        for (String part : text.split(Pattern.quote(SEPARATOR), -1)) {
            if (!part.isEmpty()) {
                parts.add(part);
            }
        }
        return parts;
    }

    private static List<String> wrapWords(String part, int maxWidth, ToIntFunction<String> width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : part.split(" ", -1)) {
            if (word.isEmpty()) {
                continue;
            }
            String joined = line.isEmpty() ? word : line + " " + word;
            if (width.applyAsInt(joined) <= maxWidth) {
                line.setLength(0);
                line.append(joined);
                continue;
            }
            if (!line.isEmpty()) {
                lines.add(line.toString());
                line.setLength(0);
            }
            String rest = word;
            while (width.applyAsInt(rest) > maxWidth && rest.length() > 1) {
                int end = 1;
                while (end < rest.length() && width.applyAsInt(rest.substring(0, end + 1)) <= maxWidth) {
                    end++;
                }
                lines.add(rest.substring(0, end));
                rest = rest.substring(end);
            }
            line.append(rest);
        }
        if (!line.isEmpty() || lines.isEmpty()) {
            lines.add(line.toString());
        }
        return lines;
    }

    private static boolean fits(List<String> lines, int maxWidth, ToIntFunction<String> width) {
        for (String line : lines) {
            if (width.applyAsInt(line) > maxWidth) {
                return false;
            }
        }
        return true;
    }
}
