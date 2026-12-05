package io.github.nicolasgoyon.cartofold.client;

import io.github.nicolasgoyon.cartofold.data.ExplorationKey;
import io.github.nicolasgoyon.cartofold.data.MapSlice;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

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

    /**
     * The slice and the region of a file of the cache, from its path in the folder of the world: {@code
     * <namespace>/<path>/surface/r.X.Z.dat} or {@code <namespace>/<path>/caves/<band>/r.X.Z.dat}. The path of a
     * dimension can have more than one part.
     *
     * @param relative the path of the file in the folder of the world
     * @return the slice and the region, or empty for another file
     */
    static Optional<Map.Entry<ExplorationKey, RegionPos>> parse(Path relative) {
        int count = relative.getNameCount();
        Optional<RegionPos> pos = RegionPos.fromFileName(relative.getFileName().toString());
        if (pos.isEmpty() || count < 4) {
            return Optional.empty();
        }
        String parent = relative.getName(count - 2).toString();
        MapSlice slice;
        int end;
        if (parent.equals("surface")) {
            slice = MapSlice.SURFACE;
            end = count - 2;
        } else if (count >= 5 && relative.getName(count - 3).toString().equals("caves")) {
            try {
                slice = new MapSlice(Integer.parseInt(parent));
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
            end = count - 3;
        } else {
            return Optional.empty();
        }
        String namespace = relative.getName(0).toString();
        String path = relative.subpath(1, end).toString().replace(relative.getFileSystem().getSeparator(), "/");
        ResourceLocation id = ResourceLocation.tryBuild(namespace, path);
        if (id == null) {
            return Optional.empty();
        }
        return Optional.of(Map.entry(new ExplorationKey(ResourceKey.create(Registries.DIMENSION, id), slice),
                pos.get()));
    }

    /** Forgets all the lists: the player leaves the world. */
    void clear() {
        files.clear();
    }
}
