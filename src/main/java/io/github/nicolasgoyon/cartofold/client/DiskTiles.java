package io.github.nicolasgoyon.cartofold.client;

import io.github.nicolasgoyon.cartofold.Cartofold;
import io.github.nicolasgoyon.cartofold.data.ExplorationKey;
import io.github.nicolasgoyon.cartofold.data.MapRegion;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import io.github.nicolasgoyon.cartofold.tile.TileImage;
import io.github.nicolasgoyon.cartofold.tile.TileLimit;
import io.github.nicolasgoyon.cartofold.tile.TileMeta;
import io.github.nicolasgoyon.cartofold.tile.TilePng;
import io.github.nicolasgoyon.cartofold.tile.TilePos;
import io.github.nicolasgoyon.cartofold.tile.TilePyramid;
import io.github.nicolasgoyon.cartofold.tile.TileStore;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;

/**
 * The tile files of the map on the disk of the client (see {@link TileStore}): the views show them before the data of
 * the regions comes, and the far views show only them.
 *
 * <ul>
 *   <li>The folder is {@code cartofold/tiles/<world>} in the folder of the game. The cache of the regions (see
 *       {@link ClientMapCache}) opens and closes it.</li>
 *   <li>A view asks for a tile ({@link #pixels}). An IO thread reads the file and makes the pixels. The view gets them
 *       at a later frame.</li>
 *   <li>The cache of the regions gives each region that it writes or reads. An IO thread makes the tile of the level 0
 *       again when the file is missing or older than the region. It then makes the tiles of the higher levels again,
 *       from the level 1 to the highest level (see {@link TilePyramid}).</li>
 *   <li>When the folder of the tiles is new, an IO thread makes the tiles of all the regions of the cache.</li>
 *   <li>The setting {@code maps.tileCache} turns the tiles on or off at the entry in a world. The setting
 *       {@code maps.tileCacheSize} gives the size limit of the tiles of all the worlds (see {@link TileLimit}). The
 *       check of the limit runs at the entry and every {@link #TRIM_MILLIS} milliseconds at most.</li>
 *   <li>The reads and the writes run on the IO threads, never on the render thread.</li>
 * </ul>
 *
 * <p>Use the methods on the render thread, except where the documentation of a method says another thread.
 */
public final class DiskTiles {
    @Nullable
    private static volatile TileStore store;
    /** The open of the store: the reads and the writes wait for it. */
    private static volatile CompletableFuture<Void> opened = CompletableFuture.completedFuture(null);
    /** The pixels that an IO thread read, for each request. */
    private static final Map<Key, int[]> READY = new HashMap<>();
    /** The requests that an IO thread reads now. */
    private static final Set<Key> LOADING = new HashSet<>();
    /** The tiles with no file on the disk. A write removes its tile from this set. */
    private static final Set<Tile> MISSING = new HashSet<>();
    /** The tiles of the higher levels to make again. */
    private static final Set<Tile> DIRTY = ConcurrentHashMap.newKeySet();
    private static final AtomicBoolean BUILDING = new AtomicBoolean();
    /** The number of the last write of each tile: a view reads a tile again when this number changes. */
    private static final Map<Tile, Long> WRITTEN = new ConcurrentHashMap<>();
    private static final AtomicLong WRITES = new AtomicLong();
    /** The time between two checks of the size limit, in milliseconds. */
    public static final long TRIM_MILLIS = 60_000L;
    private static final AtomicLong LAST_TRIM = new AtomicLong();
    /** The size limit of the tiles of all the worlds, in bytes (see {@link TileLimit}). */
    private static volatile long limit;

    /** A tile of a slice. */
    private record Tile(ExplorationKey slice, TilePos pos) {
    }

    /** A request: a tile and the level of detail of its pixels (see {@link TileImage}). */
    private record Key(Tile tile, int lod) {
    }

    private DiskTiles() {
    }

    /**
     * Opens the tiles of a world.
     *
     * @param world the identifier of the world
     * @param cache the folder of the cache of the regions of the world
     */
    static void open(UUID world, Path cache) {
        clear();
        store = null;
        if (!CartofoldClientConfig.TILE_CACHE.get()) {
            return;
        }
        limit = CartofoldClientConfig.TILE_CACHE_SIZE.get() * 1024L * 1024L;
        Path root = Minecraft.getInstance().gameDirectory.toPath().resolve(Cartofold.MOD_ID).resolve("tiles")
                .resolve(world.toString());
        TileStore next = new TileStore(root);
        store = next;
        opened = CompletableFuture.runAsync(() -> {
            try {
                boolean fresh = !Files.isRegularFile(root.resolve(TileStore.FORMAT_FILE));
                if (next.open() || fresh) {
                    Cartofold.LOGGER.info("The client makes the map tiles {} from the cache {}", root, cache);
                    var unused = CompletableFuture.runAsync(() -> convert(next, cache), Util.ioPool());
                }
                trim(next);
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
        DIRTY.clear();
        WRITTEN.clear();
    }

    /**
     * The pixels of the tile of a region at a level of detail. The first call starts the read: a later call gets the
     * pixels. The pixels go out of this class when a call gets them.
     *
     * @param slice the dimension and the slice
     * @param pos   the region
     * @param lod   the level of detail (see {@link TileImage})
     * @return the pixels in ABGR, or empty while the read runs or if the disk has no tile
     */
    public static Optional<int[]> pixels(ExplorationKey slice, RegionPos pos, int lod) {
        return pixels(new Key(new Tile(slice, TilePos.ofRegion(pos)), lod));
    }

    /**
     * The pixels of a tile of the tile pyramid, {@link TilePos#PIXELS} on each side (see {@link #pixels(ExplorationKey,
     * RegionPos, int)}).
     *
     * @param slice the dimension and the slice
     * @param tile  the tile
     * @return the pixels in ABGR, or empty while the read runs or if the disk has no tile
     */
    public static Optional<int[]> pixels(ExplorationKey slice, TilePos tile) {
        return pixels(new Key(new Tile(slice, tile), 0));
    }

    /** The number of the last write of a tile, or 0. A view reads the tile again when this number changes. */
    public static long written(ExplorationKey slice, TilePos tile) {
        return WRITTEN.getOrDefault(new Tile(slice, tile), 0L);
    }

    private static Optional<int[]> pixels(Key key) {
        TileStore current = store;
        int[] ready = READY.remove(key);
        if (ready != null || current == null) {
            return Optional.ofNullable(ready);
        }
        if (MISSING.contains(key.tile()) || !LOADING.add(key)) {
            return Optional.empty();
        }
        var unused = opened.thenApplyAsync(ignored -> read(current, key), Util.ioPool())
                .whenComplete((pixels, error) -> Minecraft.getInstance().execute(() -> {
                    if (store != current || !LOADING.remove(key)) {
                        return;
                    }
                    if (pixels != null && pixels.isPresent()) {
                        READY.put(key, pixels.get());
                    } else {
                        MISSING.add(key.tile());
                    }
                }));
        return Optional.empty();
    }

    private static Optional<int[]> read(TileStore current, Key key) {
        try {
            Optional<TilePng.Tile> tile = current.read(key.tile().slice(), key.tile().pos());
            if (tile.isPresent()) {
                TileLimit.touch(current.file(key.tile().slice(), key.tile().pos()), System.currentTimeMillis());
            }
            return tile.map(read -> key.lod() == 0 ? read.pixels() : TileImage.sample(read.pixels(), key.lod()));
        } catch (IOException e) {
            Cartofold.LOGGER.warn("The map tile {} cannot be read", key.tile(), e);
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
        return current != null && stale(current, slice, region);
    }

    private static boolean stale(TileStore current, ExplorationKey slice, MapRegion region) {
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
     * Writes the tile of a region on an IO thread, if the file is missing or older than the region. The tiles of the
     * higher levels then change too.
     *
     * @param slice  the dimension and the slice
     * @param region the region: a copy, or a region that no thread changes
     * @param north  a copy of the region to the north, for the shade of the first row, or null
     */
    static void save(ExplorationKey slice, MapRegion region, @Nullable MapRegion north) {
        TileStore current = store;
        if (current == null) {
            return;
        }
        var unused = opened.thenRunAsync(() -> write(current, slice, region, north), Util.ioPool());
    }

    /** Writes the tile of a region, if it is missing or older. Runs on an IO thread. */
    private static void write(TileStore current, ExplorationKey slice, MapRegion region, @Nullable MapRegion north) {
        TilePos tile = TilePos.ofRegion(region.pos());
        TileMeta meta = TileMeta.of(region);
        try {
            if (meta.chunks() == 0 || current.readMeta(slice, tile).filter(saved -> saved.covers(meta)).isPresent()) {
                return;
            }
            current.write(slice, tile, new TilePng.Tile(TilePos.PIXELS, TileImage.render(region, north, 0), meta));
        } catch (IOException e) {
            Cartofold.LOGGER.warn("The map tile {} {} cannot be written", slice, region.pos(), e);
            return;
        }
        written(current, new Tile(slice, tile));
        DIRTY.add(new Tile(slice, tile.parent()));
        build(current);
    }

    /** Records the write of a tile: the views read it again. Runs on any thread. */
    private static void written(TileStore current, Tile tile) {
        if (store != current) {
            return;
        }
        WRITTEN.put(tile, WRITES.incrementAndGet());
        Minecraft.getInstance().execute(() -> {
            if (store == current) {
                MISSING.remove(tile);
            }
        });
    }

    /** Starts the build of the tiles of the higher levels, if no build runs now. */
    private static void build(TileStore current) {
        if (BUILDING.compareAndSet(false, true)) {
            var unused = CompletableFuture.runAsync(() -> {
                try {
                    buildDirty(current);
                    if (System.currentTimeMillis() - LAST_TRIM.get() >= TRIM_MILLIS) {
                        trim(current);
                    }
                } finally {
                    BUILDING.set(false);
                }
                if (!DIRTY.isEmpty() && store == current) {
                    build(current);
                }
            }, Util.ioPool());
        }
    }

    /** Makes the dirty tiles again, the lowest level first: a parent waits for its children. Runs on an IO thread. */
    private static void buildDirty(TileStore current) {
        while (!DIRTY.isEmpty() && store == current) {
            int level = DIRTY.stream().mapToInt(tile -> tile.pos().level()).min().orElseThrow();
            List<Tile> tiles = DIRTY.stream().filter(tile -> tile.pos().level() == level)
                    .sorted(Comparator.comparingInt((Tile tile) -> tile.pos().z()).thenComparingInt(t -> t.pos().x()))
                    .toList();
            for (Tile tile : tiles) {
                DIRTY.remove(tile);
                try {
                    List<TilePng.Tile> children = new ArrayList<>();
                    for (TilePos child : tile.pos().children()) {
                        children.add(current.read(tile.slice(), child).orElse(null));
                    }
                    TilePng.Tile parent = TilePyramid.parent(children);
                    if (parent == null) {
                        Files.deleteIfExists(current.file(tile.slice(), tile.pos()));
                    } else {
                        current.write(tile.slice(), tile.pos(), parent);
                    }
                    written(current, tile);
                    if (!tile.pos().top()) {
                        DIRTY.add(new Tile(tile.slice(), tile.pos().parent()));
                    }
                } catch (IOException e) {
                    Cartofold.LOGGER.warn("The map tile {} cannot be made", tile, e);
                }
            }
        }
    }

    /** Removes the tiles with the oldest use over the size limit, in the folder of all the worlds. Runs on an IO thread. */
    private static void trim(TileStore current) {
        LAST_TRIM.set(System.currentTimeMillis());
        Path all = current.root().getParent();
        try {
            int removed = TileLimit.trim(all, limit);
            if (removed > 0) {
                Cartofold.LOGGER.info("The client removed {} map tiles over the size limit of {} MiB", removed,
                        limit / 1024 / 1024);
            }
        } catch (IOException e) {
            Cartofold.LOGGER.warn("The map tiles {} cannot be checked", all, e);
        }
    }

    /** Makes the tiles of all the regions of the cache of the regions. Runs on an IO thread. */
    private static void convert(TileStore current, Path cache) {
        if (!Files.isDirectory(cache)) {
            return;
        }
        List<Path> files;
        try (Stream<Path> paths = Files.walk(cache)) {
            files = paths.filter(Files::isRegularFile).toList();
        } catch (IOException e) {
            Cartofold.LOGGER.warn("The map cache {} cannot be listed", cache, e);
            return;
        }
        int count = 0;
        for (Path file : files) {
            if (store != current) {
                return;
            }
            Optional<Map.Entry<ExplorationKey, RegionPos>> entry = CacheFiles.parse(cache.relativize(file));
            if (entry.isEmpty()) {
                continue;
            }
            try (InputStream in = Files.newInputStream(file)) {
                MapRegion region = MapRegion.read(entry.get().getValue(), in);
                if (stale(current, entry.get().getKey(), region)) {
                    write(current, entry.get().getKey(), region, null);
                    count++;
                }
            } catch (IOException e) {
                Cartofold.LOGGER.warn("The map cache {} cannot be read", file, e);
            }
        }
        Cartofold.LOGGER.info("The client made {} map tiles from the cache {}", count, cache);
    }
}
