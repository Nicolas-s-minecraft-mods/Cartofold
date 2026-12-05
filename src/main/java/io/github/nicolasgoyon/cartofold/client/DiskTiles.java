package io.github.nicolasgoyon.cartofold.client;

import io.github.nicolasgoyon.cartofold.Cartofold;
import io.github.nicolasgoyon.cartofold.data.ExplorationKey;
import io.github.nicolasgoyon.cartofold.data.MapRegion;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import io.github.nicolasgoyon.cartofold.tile.TileImage;
import io.github.nicolasgoyon.cartofold.tile.TileMeta;
import io.github.nicolasgoyon.cartofold.tile.TilePng;
import io.github.nicolasgoyon.cartofold.tile.TilePos;
import io.github.nicolasgoyon.cartofold.tile.TileStore;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;

/**
 * The tile files of the map on the disk of the client (see {@link TileStore}): the views show them before the data of
 * the regions comes.
 *
 * <ul>
 *   <li>The folder is {@code cartofold/tiles/<world>} in the folder of the game. The cache of the regions (see
 *       {@link ClientMapCache}) opens and closes it.</li>
 *   <li>A view that has no data for a region asks for its tile ({@link #pixels}). An IO thread reads the file and
 *       makes the pixels of the level of detail. The view gets them at a later frame.</li>
 *   <li>The cache of the regions gives each region that it writes or reads. An IO thread makes the tile of the level 0
 *       again when the file is missing or older than the region.</li>
 *   <li>The reads and the writes run on the IO threads, never on the render thread.</li>
 * </ul>
 *
 * <p>Use the methods on the render thread.
 */
public final class DiskTiles {
    @Nullable
    private static volatile TileStore store;
    /** The pixels that an IO thread read, for each tile and level of detail. */
    private static final Map<Key, int[]> READY = new HashMap<>();
    /** The tiles that an IO thread reads now. */
    private static final Set<Key> LOADING = new HashSet<>();
    /** The regions with no tile on the disk. A write removes its region from this set. */
    private static final Set<Region> MISSING = new HashSet<>();
    /** The open of the store: the reads and the writes wait for it. */
    private static volatile CompletableFuture<Void> opened = CompletableFuture.completedFuture(null);

    private record Key(ExplorationKey slice, RegionPos pos, int lod) {
    }

    private record Region(ExplorationKey slice, RegionPos pos) {
    }

    private DiskTiles() {
    }

    /** Opens the tiles of a world. */
    static void open(UUID world) {
        clear();
        Path root = Minecraft.getInstance().gameDirectory.toPath().resolve(Cartofold.MOD_ID).resolve("tiles")
                .resolve(world.toString());
        TileStore next = new TileStore(root);
        store = next;
        opened = CompletableFuture.runAsync(() -> {
            try {
                if (next.open()) {
                    Cartofold.LOGGER.info("The map tiles {} have another format: the client makes them again", root);
                }
            } catch (IOException e) {
                Cartofold.LOGGER.warn("The map tiles {} cannot be opened", root, e);
            }
        }, Util.ioPool());
    }

    /** Closes the tiles: the player leaves the world. The writes that run now continue. */
    static void close() {
        store = null;
        clear();
    }

    private static void clear() {
        READY.clear();
        LOADING.clear();
        MISSING.clear();
    }

    /**
     * The pixels of the tile of a region at a level of detail, from the disk. The first call starts the read: a later
     * call gets the pixels. The pixels go out of this class when a call gets them.
     *
     * @param slice the dimension and the slice
     * @param pos   the region
     * @param lod   the level of detail (see {@link TileImage})
     * @return the pixels in ABGR, or empty while the read runs or if the disk has no tile
     */
    public static Optional<int[]> pixels(ExplorationKey slice, RegionPos pos, int lod) {
        TileStore current = store;
        Key key = new Key(slice, pos, lod);
        int[] ready = READY.remove(key);
        if (ready != null || current == null) {
            return Optional.ofNullable(ready);
        }
        if (MISSING.contains(new Region(slice, pos)) || !LOADING.add(key)) {
            return Optional.empty();
        }
        var unused = opened.thenApplyAsync(ignored -> read(current, slice, pos, lod), Util.ioPool())
                .whenComplete((pixels, error) -> Minecraft.getInstance().execute(() -> {
                    if (store != current || !LOADING.remove(key)) {
                        return;
                    }
                    if (pixels != null && pixels.isPresent()) {
                        READY.put(key, pixels.get());
                    } else {
                        MISSING.add(new Region(slice, pos));
                    }
                }));
        return Optional.empty();
    }

    private static Optional<int[]> read(TileStore current, ExplorationKey slice, RegionPos pos, int lod) {
        try {
            return current.read(slice, TilePos.ofRegion(pos)).map(tile -> TileImage.sample(tile.pixels(), lod));
        } catch (IOException e) {
            Cartofold.LOGGER.warn("The map tile {} {} cannot be read", slice, pos, e);
            return Optional.empty();
        }
    }

    /**
     * True if the disk has no tile of a region, or a tile that does not show all the data of the region. Call this
     * method on an IO thread.
     *
     * @param slice  the dimension and the slice
     * @param region the region
     * @return true if the tile must be written
     */
    static boolean stale(ExplorationKey slice, MapRegion region) {
        TileStore current = store;
        if (current == null) {
            return false;
        }
        TileMeta meta = TileMeta.of(region);
        try {
            opened.join();
            return meta.chunks() > 0
                    && current.readMeta(slice, TilePos.ofRegion(region.pos())).filter(saved -> saved.covers(meta))
                            .isEmpty();
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Writes the tile of a region on an IO thread, if the file is missing or older than the region.
     *
     * @param slice  the dimension and the slice
     * @param region the region: a copy, or a region that no thread changes
     * @param north  a copy of the region to the north, for the shade of the first row, or null
     * @param after  the task to wait for before the write, for example the read of the region
     */
    static void save(ExplorationKey slice, MapRegion region, @Nullable MapRegion north, CompletableFuture<?> after) {
        TileStore current = store;
        if (current == null) {
            return;
        }
        Region id = new Region(slice, region.pos());
        var unused = CompletableFuture.allOf(opened, after).thenRunAsync(() -> {
            TilePos tile = TilePos.ofRegion(region.pos());
            TileMeta meta = TileMeta.of(region);
            try {
                if (meta.chunks() == 0 || current.readMeta(slice, tile).filter(saved -> saved.covers(meta))
                        .isPresent()) {
                    return;
                }
                current.write(slice, tile, new TilePng.Tile(TilePos.PIXELS, TileImage.render(region, north, 0),
                        meta));
            } catch (IOException e) {
                Cartofold.LOGGER.warn("The map tile {} {} cannot be written", slice, region.pos(), e);
            }
        }, Util.ioPool()).whenComplete((ignored, error) -> Minecraft.getInstance().execute(() -> {
            if (store == current) {
                MISSING.remove(id);
            }
        }));
    }
}
