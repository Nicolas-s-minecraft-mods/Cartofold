package io.github.nicolasgoyon.cartofold.tile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TileLimitTest {
    @TempDir
    Path root;

    @Test
    void theOldestUseGoesFirstUntilTheLimit() {
        TileLimit.Entry old = new TileLimit.Entry(Path.of("a.png"), 100, 1);
        TileLimit.Entry middle = new TileLimit.Entry(Path.of("b.png"), 100, 2);
        TileLimit.Entry recent = new TileLimit.Entry(Path.of("c.png"), 100, 3);

        assertEquals(List.of(), TileLimit.over(List.of(recent, old, middle), 300));
        assertEquals(List.of(old), TileLimit.over(List.of(recent, old, middle), 250));
        assertEquals(List.of(old, middle), TileLimit.over(List.of(recent, old, middle), 100));
        assertEquals(List.of(old, middle, recent), TileLimit.over(List.of(recent, old, middle), 0));
    }

    private Path file(String name, int bytes, long time) throws IOException {
        Path path = root.resolve(name);
        Files.createDirectories(path.getParent());
        Files.write(path, new byte[bytes]);
        Files.setLastModifiedTime(path, FileTime.fromMillis(time));
        return path;
    }

    @Test
    void trimRemovesOnlyOldTilesOfAllTheWorlds() throws IOException {
        Path format = file("world-a/format.txt", 5000, 1_000);
        Path oldA = file("world-a/minecraft/overworld/surface/0/t.0.0.png", 1000, 2_000);
        Path newA = file("world-a/minecraft/overworld/surface/0/t.1.0.png", 1000, 5_000);
        Path oldB = file("world-b/minecraft/overworld/surface/3/t.0.0.png", 1000, 3_000);

        assertEquals(2, TileLimit.trim(root, 1500));

        assertFalse(Files.exists(oldA));
        assertFalse(Files.exists(oldB));
        assertTrue(Files.exists(newA));
        assertTrue(Files.exists(format), "Only the tiles count and go out");
        assertEquals(0, TileLimit.trim(root, 1500));
        assertEquals(0, TileLimit.trim(root.resolve("missing"), 0));
    }

    @Test
    void aReadMakesATileRecent() throws IOException {
        Path first = file("w/0/t.0.0.png", 1000, 1_000);
        Path second = file("w/0/t.1.0.png", 1000, 2_000);

        TileLimit.touch(first, 9_000);
        TileLimit.trim(root, 1000);

        assertTrue(Files.exists(first));
        assertFalse(Files.exists(second));
    }
}
