package io.github.nicolasgoyon.cartofold.client;

import io.github.nicolasgoyon.cartofold.data.ExplorationKey;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * The regions of each slice in the cache on the disk of the client (see {@link ClientMapCache}).
 *
 * <ul>
 *   <li>The first use of a slice lists its folder once.</li>
 *   <li>A write adds its region.</li>
 *   <li>A read that succeeds keeps its region: when the store frees the region, the next view reads it from the disk
 *       again.</li>
 *   <li>A read that fails removes its region: the server then sends the region.</li>
 * </ul>
 *
 * <p>This class uses no class of the client: the unit tests use it.
 */
final class CacheFiles {
    private final Map<ExplorationKey, Set<RegionPos>> files = new HashMap<>();
    private final Function<ExplorationKey, Set<RegionPos>> lister;

    /**
     * Makes an empty list.
     *
     * @param lister gives the regions in the folder of a slice
     */
    CacheFiles(Function<ExplorationKey, Set<RegionPos>> lister) {
        this.lister = lister;
    }

    private Set<RegionPos> regions(ExplorationKey key) {
        return files.computeIfAbsent(key, ignored -> new HashSet<>(lister.apply(key)));
    }

    /** True if the cache has a file for a region. */
    boolean contains(ExplorationKey key, RegionPos pos) {
        return regions(key).contains(pos);
    }

    /** Records the write of a region. */
    void written(ExplorationKey key, RegionPos pos) {
        regions(key).add(pos);
    }

    /**
     * Records the end of the read of a region.
     *
     * @param success true if the read gave a region
     */
    void read(ExplorationKey key, RegionPos pos, boolean success) {
        if (!success) {
            regions(key).remove(pos);
        }
    }

    /** Forgets all the lists: the player leaves the world. */
    void clear() {
        files.clear();
    }
}
