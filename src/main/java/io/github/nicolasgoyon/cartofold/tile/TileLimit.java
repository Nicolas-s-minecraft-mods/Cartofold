package io.github.nicolasgoyon.cartofold.tile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * The size limit of the tile files of all the worlds on the disk of the client.
 *
 * <ul>
 *   <li>The time of the last change of a file is the time of its last use: a read of a tile sets this time (see
 *       {@link #touch}).</li>
 *   <li>Over the limit, the tiles with the oldest use go out first, until the tiles are under the limit.</li>
 *   <li>The other files (for example {@code format.txt}) stay.</li>
 * </ul>
 *
 * <p>The methods read and write the disk: call them on an IO thread.
 */
public final class TileLimit {
    private TileLimit() {
    }

    /**
     * A tile file.
     *
     * @param path    the path of the file
     * @param bytes   the size of the file
     * @param lastUse the time of the last use, in milliseconds
     */
    public record Entry(Path path, long bytes, long lastUse) {
    }

    /**
     * The files to remove so that the total size is the limit or less.
     *
     * @param files the tile files
     * @param limit the largest total size, in bytes
     * @return the files to remove, the oldest use first
     */
    public static List<Entry> over(List<Entry> files, long limit) {
        long total = files.stream().mapToLong(Entry::bytes).sum();
        List<Entry> sorted = new ArrayList<>(files);
        sorted.sort(Comparator.comparingLong(Entry::lastUse).thenComparing(entry -> entry.path().toString()));
        List<Entry> result = new ArrayList<>();
        for (Entry entry : sorted) {
            if (total <= limit) {
                break;
            }
            result.add(entry);
            total -= entry.bytes();
        }
        return result;
    }

    /**
     * Removes the tiles with the oldest use when the tiles in a folder use more than a limit.
     *
     * @param root  the folder of the tiles of all the worlds
     * @param limit the largest total size, in bytes
     * @return the number of removed files
     * @throws IOException if the disk fails
     */
    public static int trim(Path root, long limit) throws IOException {
        if (!Files.isDirectory(root)) {
            return 0;
        }
        List<Entry> files = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path path : paths.filter(path -> path.getFileName().toString().endsWith(".png")).toList()) {
                try {
                    BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class);
                    if (attributes.isRegularFile()) {
                        files.add(new Entry(path, attributes.size(), attributes.lastModifiedTime().toMillis()));
                    }
                } catch (IOException e) {
                    // A file that a write replaces now: the next trim sees it.
                }
            }
        }
        List<Entry> removed = over(files, limit);
        for (Entry entry : removed) {
            Files.deleteIfExists(entry.path());
        }
        return removed.size();
    }

    /**
     * Records the use of a tile file: its time of change becomes the time now.
     *
     * @param file the tile file
     * @param now  the time now, in milliseconds
     */
    public static void touch(Path file, long now) {
        try {
            Files.setLastModifiedTime(file, FileTime.fromMillis(now));
        } catch (IOException e) {
            // A file that goes out now has no use to record.
        }
    }
}
