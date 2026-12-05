package io.github.nicolasgoyon.cartofold.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

class FooterLayoutTest {
    private static final int LINE_HEIGHT = 9;
    /** The top buttons of the map of the world end at this height. */
    private static final int BUTTONS_BOTTOM = 24;
    /** A text width with 6 units for each character: wider than most characters of the font of the game. */
    private static int wide(String text) {
        return text.length() * 6;
    }

    /** A text width with 4 units for a space and 6 units for the other characters. */
    private static int mixed(String text) {
        int sum = 0;
        for (int i = 0; i < text.length(); i++) {
            sum += text.charAt(i) == ' ' ? 4 : 6;
        }
        return sum;
    }

    private static String text(String language, String key) throws IOException {
        String path = "/assets/cartofold/lang/" + language + ".json";
        try (InputStream in = FooterLayoutTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            return json.get(key).getAsString();
        }
    }

    private static boolean overlap(int[] a, int[] b) {
        return a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3];
    }

    /** Checks that the texts stay on the screen, do not overlap and keep all the words of the help. */
    private static void check(int width, int height, String coordinates, String hint, ToIntFunction<String> measure) {
        int coordinatesWidth = measure.applyAsInt(coordinates);
        FooterLayout.Result result = FooterLayout.layout(width, height, coordinatesWidth, hint, LINE_HEIGHT,
                measure);
        String at = width + "x" + height + " " + hint;
        List<int[]> boxes = new ArrayList<>();
        boxes.add(new int[] {result.coordinatesX(), result.coordinatesY(), result.coordinatesX() + coordinatesWidth,
            result.coordinatesY() + LINE_HEIGHT});
        StringBuilder words = new StringBuilder();
        for (FooterLayout.Line line : result.hint()) {
            assertEquals(measure.applyAsInt(line.text()), line.width(), at);
            boxes.add(new int[] {line.x(), line.y(), line.x() + line.width(), line.y() + LINE_HEIGHT});
            words.append(line.text()).append(' ');
        }
        for (int i = 0; i < boxes.size(); i++) {
            int[] box = boxes.get(i);
            assertTrue(box[0] >= 0 && box[2] <= width, at + ": text " + i + " is outside the screen");
            assertTrue(box[3] <= height, at + ": text " + i + " is below the screen");
            assertTrue(box[1] >= BUTTONS_BOTTOM, at + ": text " + i + " is under the top buttons");
            for (int j = i + 1; j < boxes.size(); j++) {
                assertFalse(overlap(box, boxes.get(j)), at + ": text " + i + " overlaps text " + j);
            }
        }
        assertEquals(hint.replace(FooterLayout.SEPARATOR, " ").replaceAll("\\s+", " ").trim(),
                words.toString().replace(FooterLayout.SEPARATOR, " ").replaceAll("\\s+", " ").trim(), at);
    }

    @Test
    void textsDoNotOverlapAtAnyWidth() throws IOException {
        for (String language : List.of("en_us", "fr_fr")) {
            String hint = text(language, "cartofold.worldmap.hint");
            String coordinates = text(language, "cartofold.worldmap.coordinates")
                    .replace("%s", "-30000000");
            // The scaled sizes of 854x480 with the GUI scales 4 to 1 are 213x120 to 854x480.
            for (int width = 160; width <= 2000; width++) {
                for (int height : new int[] {120, 240, 480}) {
                    check(width, height, coordinates, hint, FooterLayoutTest::wide);
                    check(width, height, coordinates, hint, FooterLayoutTest::mixed);
                }
            }
        }
    }

    @Test
    void helpGoesAtTheRightOfTheCoordinatesOnAWideScreen() {
        String hint = "Drag: move · Wheel: zoom";
        FooterLayout.Result result = FooterLayout.layout(400, 200, 60, hint, LINE_HEIGHT, FooterLayoutTest::wide);
        assertEquals(1, result.hint().size());
        FooterLayout.Line line = result.hint().get(0);
        assertEquals(hint, line.text());
        assertEquals(result.coordinatesY(), line.y());
        assertEquals(400 - FooterLayout.MARGIN - hint.length() * 6, line.x());
        assertEquals(200 - LINE_HEIGHT - FooterLayout.BOTTOM, result.coordinatesY());
    }

    @Test
    void helpWrapsAtTheSeparators() {
        // 12 + 60 + 8 + 160: the side has 160 units, the two parts need 144 units.
        FooterLayout.Result result = FooterLayout.layout(240, 200, 60, "Drag: move · Wheel: zoom", LINE_HEIGHT,
                FooterLayoutTest::wide);
        assertEquals(List.of("Drag: move · Wheel: zoom"), result.hint().stream().map(FooterLayout.Line::text)
                .toList());
        result = FooterLayout.layout(200, 200, 60, "Drag: move · Wheel: zoom", LINE_HEIGHT, FooterLayoutTest::wide);
        assertEquals(List.of("Drag: move", "Wheel: zoom"), result.hint().stream().map(FooterLayout.Line::text)
                .toList());
        assertEquals(result.coordinatesY(), result.hint().get(1).y());
        assertEquals(result.coordinatesY() - LINE_HEIGHT - FooterLayout.LINE_GAP, result.hint().get(0).y());
    }

    @Test
    void helpGoesAboveTheCoordinatesOnANarrowScreen() {
        FooterLayout.Result result = FooterLayout.layout(120, 200, 90, "Drag: move · Wheel: zoom", LINE_HEIGHT,
                FooterLayoutTest::wide);
        assertEquals(List.of("Drag: move", "Wheel: zoom"), result.hint().stream().map(FooterLayout.Line::text)
                .toList());
        assertEquals(result.coordinatesY() - LINE_HEIGHT - FooterLayout.LINE_GAP, result.hint().get(1).y());
    }

    @Test
    void longPartBreaksAtTheSpacesThenBetweenCharacters() {
        assertEquals(List.of("Right", "click:", "waypoi", "nt"), FooterLayout.wrap("Right click: waypoint", 36, FooterLayoutTest::wide));
        assertEquals(List.of(), FooterLayout.wrap("", 30, FooterLayoutTest::wide));
    }
}
