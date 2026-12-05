package io.github.nicolasgoyon.cartofold.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.cartofold.data.ExplorationKey;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

class CacheFilesTest {
    private static final ExplorationKey SURFACE = ExplorationKey.surface(Level.OVERWORLD);
    private static final RegionPos POS = new RegionPos(2, -1);

    @Test
    void aRegionStaysInTheListAfterARead() {
        CacheFiles files = new CacheFiles(key -> Set.of(POS));

        files.read(SURFACE, POS, true);

        // The store can free the region with no write: the next view must read it from the disk again.
        assertTrue(files.contains(SURFACE, POS));
    }

    @Test
    void aRegionThatTheCacheCannotReadGoesOut() {
        CacheFiles files = new CacheFiles(key -> Set.of(POS));

        files.read(SURFACE, POS, false);

        assertFalse(files.contains(SURFACE, POS));
    }

    @Test
    void theFolderIsListedOnceAndAWriteAddsItsRegion() {
        List<ExplorationKey> listed = new ArrayList<>();
        CacheFiles files = new CacheFiles(key -> {
            listed.add(key);
            return Set.of();
        });

        assertFalse(files.contains(SURFACE, POS));
        files.written(SURFACE, POS);

        assertTrue(files.contains(SURFACE, POS));
        assertEquals(List.of(SURFACE), listed);
        files.clear();
        assertFalse(files.contains(SURFACE, POS));
        assertEquals(2, listed.size());
    }
}
