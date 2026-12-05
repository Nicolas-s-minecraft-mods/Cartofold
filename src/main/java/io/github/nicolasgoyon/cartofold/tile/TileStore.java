package io.github.nicolasgoyon.cartofold.tile;

import io.github.nicolasgoyon.cartofold.data.ExplorationKey;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;

/**
 * The tiles of one world on the disk of the client (see {@link TilePng} and {@link TilePos}).
 *
 * <ul>
 *   <li>The path of a tile is {@code <root>/<namespace>/<path>/<slice>/<level>/t.X.Z.png}. The slice is
 *       {@code surface} or {@code caves/<band>}.</li>
 *   <li>The file {@code format.txt} in the root holds the version of the format. {@link #open()} removes all the
 *       tiles when this version is not {@link TilePng#FORMAT}: the client then makes the tiles again.</li>
 *   <li>A write goes to a temporary file first, then replaces the tile in one move: a read never gets a part of a
 *       file.</li>
 *   <li>A tile that the store cannot read goes out of the disk.</li>
 * </ul>
 *
 * <p>The methods read and write the disk: call them on an IO thread, not on the render thread.
 */
public final class TileStore {
    /** The name of the file with the version of the format. */
    public static final String FORMAT_FILE = "format.txt";

    private final Path root;

    /**
     * Makes the store of a world.
     *
     * @param root the folder of the tiles of the world
     */
    public TileStore(Path root) {
        this.root = root;
    }

    /** The folder of the tiles of the world. */
    public Path root() {
        return root;
    }

    /**
     * Checks the version of the format. If the version is not {@link TilePng#FORMAT}, removes all the tiles and writes
     * the version.
     *
     * @return true if the store removed the tiles
     * @throws IOException if the disk fails
     */
    public boolean open() throws IOException {
        Path file = root.resolve(FORMAT_FILE);
        String current = Integer.toString(TilePng.FORMAT);
        if (Files.isRegularFile(file) && Files.readString(file, StandardCharsets.UTF_8).strip().equals(current)) {
            return false;
        }
        boolean removed = false;
        if (Files.isDirectory(root)) {
            try (Stream<Path> children = Files.list(root)) {
                for (Path child : children.toList()) {
                    removeTree(child);
                    removed = true;
                }
            }
        }
        Files.createDirectories(root);
        Files.writeString(file, current, StandardCharsets.UTF_8);
        return removed;
    }

    /**
     * The file of a tile. A dimension with ".." in its identifier cannot reach a folder out of the root.
     *
     * @param key  the dimension and the slice
     * @param tile the tile
     * @return the path of the file
     */
    public Path file(ExplorationKey key, TilePos tile) {
        ResourceLocation id = key.dimension().location();
        Path slice = root.resolve(id.getNamespace()).resolve(id.getPath())
                .resolve(key.slice().surface() ? "surface" : key.slice().folder());
        Path file = slice.resolve(Integer.toString(tile.level())).resolve(tile.fileName());
        if (!file.normalize().startsWith(root.normalize())) {
            throw new IllegalArgumentException("The exploration key " + key + " is not a valid folder");
        }
        return file;
    }

    /**
     * Reads a tile.
     *
     * @param key  the dimension and the slice
     * @param tile the tile
     * @return the tile, or empty if the disk has no valid file for it
     * @throws IOException if the disk fails
     */
    public Optional<TilePng.Tile> read(ExplorationKey key, TilePos tile) throws IOException {
        Path file = file(key, tile);
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (NoSuchFileException e) {
            return Optional.empty();
        }
        try {
            TilePng.Tile decoded = TilePng.decode(bytes);
            if (decoded.size() != TilePos.PIXELS) {
                throw new IOException("The tile has " + decoded.size() + " pixels on each side");
            }
            return Optional.of(decoded);
        } catch (IOException e) {
            // A tile that is not valid goes out: the client makes it again.
            Files.deleteIfExists(file);
            return Optional.empty();
        }
    }

    /**
     * Reads only the data that a tile shows, with no decode of the pixels.
     *
     * @param key  the dimension and the slice
     * @param tile the tile
     * @return the data of the tile, or empty if the disk has no valid file for it
     * @throws IOException if the disk fails
     */
    public Optional<TileMeta> readMeta(ExplorationKey key, TilePos tile) throws IOException {
        try {
            return Optional.of(TilePng.readMeta(Files.readAllBytes(file(key, tile))));
        } catch (NoSuchFileException e) {
            return Optional.empty();
        } catch (IOException e) {
            if (e instanceof FileSystemException) {
                throw e;
            }
            return Optional.empty();
        }
    }

    /**
     * Writes a tile.
     *
     * @param key  the dimension and the slice
     * @param tile the address of the tile
     * @param data the tile, with {@link TilePos#PIXELS} pixels on each side
     * @throws IOException if the disk fails
     */
    public void write(ExplorationKey key, TilePos tile, TilePng.Tile data) throws IOException {
        if (data.size() != TilePos.PIXELS) {
            throw new IllegalArgumentException("A tile has " + TilePos.PIXELS + " pixels on each side");
        }
        Path file = file(key, tile);
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try {
            Files.write(temporary, TilePng.encode(data));
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /**
     * Removes the tile of the level 0 of a region: the server sent newer data for a chunk of the region. The tiles of
     * the higher levels stay on the disk, because a far view can still show them. The caller makes them again.
     *
     * @param key    the dimension and the slice
     * @param region the region
     * @return the tiles of the higher levels that contain the region, from the level 1 to the highest level
     * @throws IOException if the disk fails
     */
    public List<TilePos> invalidate(ExplorationKey key, RegionPos region) throws IOException {
        TilePos tile = TilePos.ofRegion(region);
        Files.deleteIfExists(file(key, tile));
        return tile.ancestors();
    }

    private static void removeTree(Path path) throws IOException {
        try (Stream<Path> paths = Files.walk(path)) {
            for (Path each : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(each);
            }
        }
    }
}
