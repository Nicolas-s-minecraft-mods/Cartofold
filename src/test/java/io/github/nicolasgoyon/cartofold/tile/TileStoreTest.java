package io.github.nicolasgoyon.cartofold.tile;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.cartofold.data.ExplorationKey;
import io.github.nicolasgoyon.cartofold.data.MapSlice;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TileStoreTest {
    private static final ExplorationKey SURFACE = ExplorationKey.surface(Level.OVERWORLD);
    private static final ExplorationKey CAVES = new ExplorationKey(Level.NETHER, new MapSlice(-2));

    @TempDir
    Path root;

    private static TilePng.Tile tile(int color, TileMeta meta) {
        int[] pixels = new int[TilePos.PIXELS * TilePos.PIXELS];
        Arrays.fill(pixels, color);
        return new TilePng.Tile(TilePos.PIXELS, pixels, meta);
    }

    @Test
    void theFilesHaveTheLayoutOfTheDocumentation() {
        TileStore store = new TileStore(root);

        assertEquals(root.resolve("minecraft/overworld/surface/0/t.-1.2.png"),
                store.file(SURFACE, new TilePos(0, -1, 2)));
        assertEquals(root.resolve("minecraft/the_nether/caves/-2/3/t.0.0.png"),
                store.file(CAVES, new TilePos(3, 0, 0)));
    }

    @Test
    void aTileGoesBothWays() throws IOException {
        TileStore store = new TileStore(root);
        store.open();
        TilePos pos = new TilePos(2, 3, -4);
        TilePng.Tile written = tile(0xFF336699, new TileMeta(77, 9));

        store.write(SURFACE, pos, written);
        Optional<TilePng.Tile> read = store.read(SURFACE, pos);

        assertArrayEquals(written.pixels(), read.orElseThrow().pixels());
        assertEquals(new TileMeta(77, 9), read.orElseThrow().meta());
        assertTrue(store.read(CAVES, pos).isEmpty());
        assertTrue(store.read(SURFACE, new TilePos(2, 3, -3)).isEmpty());
        try (var files = Files.list(store.file(SURFACE, pos).getParent())) {
            assertEquals(List.of(store.file(SURFACE, pos)), files.toList(), "No temporary file stays");
        }
    }

    @Test
    void anotherVersionOfTheFormatRemovesTheTiles() throws IOException {
        TileStore store = new TileStore(root);
        assertFalse(store.open(), "An empty folder has no tile to remove");
        TilePos pos = new TilePos(0, 0, 0);
        store.write(SURFACE, pos, tile(0xFF000000, TileMeta.EMPTY));
        assertFalse(store.open(), "The same version keeps the tiles");
        assertTrue(store.read(SURFACE, pos).isPresent());

        Files.writeString(root.resolve(TileStore.FORMAT_FILE), Integer.toString(TilePng.FORMAT - 1),
                StandardCharsets.UTF_8);

        assertTrue(store.open());
        assertTrue(store.read(SURFACE, pos).isEmpty());
        assertFalse(Files.exists(root.resolve("minecraft")));
        assertEquals(Integer.toString(TilePng.FORMAT),
                Files.readString(root.resolve(TileStore.FORMAT_FILE), StandardCharsets.UTF_8));
    }

    @Test
    void tilesWithNoVersionFileAreRemoved() throws IOException {
        TileStore store = new TileStore(root);
        TilePos pos = new TilePos(1, 0, 0);
        store.write(SURFACE, pos, tile(0xFF000000, TileMeta.EMPTY));

        assertTrue(store.open());
        assertTrue(store.read(SURFACE, pos).isEmpty());
    }

    @Test
    void aTileThatIsNotValidGoesOut() throws IOException {
        TileStore store = new TileStore(root);
        store.open();
        TilePos pos = new TilePos(0, 5, 5);
        Path file = store.file(SURFACE, pos);
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[] {1, 2, 3});

        assertTrue(store.read(SURFACE, pos).isEmpty());
        assertFalse(Files.exists(file));
    }

    @Test
    void invalidationRemovesTheRegionTileAndGivesTheHigherTiles() throws IOException {
        TileStore store = new TileStore(root);
        store.open();
        RegionPos region = new RegionPos(-3, 1);
        TilePos levelZero = TilePos.ofRegion(region);
        TilePos parent = levelZero.parent();
        TilePos other = new TilePos(0, -4, 1);
        store.write(SURFACE, levelZero, tile(0xFF111111, new TileMeta(1, 1)));
        store.write(SURFACE, parent, tile(0xFF222222, new TileMeta(1, 1)));
        store.write(SURFACE, other, tile(0xFF333333, new TileMeta(1, 1)));

        List<TilePos> stale = store.invalidate(SURFACE, region);

        assertEquals(levelZero.ancestors(), stale);
        assertTrue(store.read(SURFACE, levelZero).isEmpty());
        assertTrue(store.read(SURFACE, parent).isPresent(), "A far view still shows the higher tile");
        assertTrue(store.read(SURFACE, other).isPresent());
    }

    @Test
    void theMetaOfATileReadsAlone() throws IOException {
        TileStore store = new TileStore(root);
        store.open();
        TilePos pos = new TilePos(0, 1, 1);

        assertTrue(store.readMeta(SURFACE, pos).isEmpty());
        store.write(SURFACE, pos, tile(0xFF000000, new TileMeta(12, 4)));
        assertEquals(Optional.of(new TileMeta(12, 4)), store.readMeta(SURFACE, pos));
        Files.write(store.file(SURFACE, pos), new byte[] {9});
        assertTrue(store.readMeta(SURFACE, pos).isEmpty());
    }

    @Test
    void aDimensionCannotLeaveTheRoot() {
        TileStore store = new TileStore(root);
        ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
                ResourceLocation.fromNamespaceAndPath("evil", "../../../outside"));

        assertThrows(IllegalArgumentException.class,
                () -> store.file(ExplorationKey.surface(dimension), new TilePos(0, 0, 0)));
    }

    @Test
    void onlyTilesOfTheFullSizeAreWritten() {
        TileStore store = new TileStore(root);

        assertThrows(IllegalArgumentException.class, () -> store.write(SURFACE, new TilePos(0, 0, 0),
                new TilePng.Tile(4, new int[16], TileMeta.EMPTY)));
    }
}
