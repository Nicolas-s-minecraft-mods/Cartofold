package io.github.nicolasgoyon.cartofold.tile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * The file format of a tile: a PNG image, 8 bits RGBA, with no interlace. Each image tool can open it.
 *
 * <ul>
 *   <li>The ancillary chunk {@code cfMd} holds the version of the format ({@link #FORMAT}) and the {@link TileMeta}.
 *       A file with no {@code cfMd} chunk, or with another version, is not valid: the client makes the tile again.</li>
 *   <li>The encoder selects the PNG filter of each row with the smallest sum of the absolute values.</li>
 *   <li>The decoder reads only this format: a square image of {@link #MAX_SIZE} pixels at most, with one or more
 *       {@code IDAT} chunks. It checks the CRC of each chunk.</li>
 * </ul>
 *
 * <p>The pixels are in the ABGR format of {@code NativeImage}, at the index {@code x + z * size}, as in
 * {@link TileImage}. This class uses no class of the game: the IO threads can use it.
 */
public final class TilePng {
    /** The version of the format. A change of the format or of the colors of the tiles increases it. */
    public static final int FORMAT = 1;
    /** The largest side of an image, in pixels. */
    public static final int MAX_SIZE = 4096;

    private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final String META = "cfMd";
    private static final int META_LENGTH = 16;
    private static final int BYTES_PER_PIXEL = 4;
    private static final int COLOR_RGBA = 6;
    private static final int FILTERS = 5;

    private TilePng() {
    }

    /**
     * The content of a tile file. The pixels are in ABGR, at the index {@code x + z * size}. The array is not a copy:
     * the owner of the tile does not change it.
     */
    public static final class Tile {
        private final int size;
        private final int[] pixels;
        private final TileMeta meta;

        /**
         * Makes a tile.
         *
         * @param size   the side of the image, in pixels
         * @param pixels the pixels in ABGR, at the index {@code x + z * size}
         * @param meta   the data that the tile shows
         */
        public Tile(int size, int[] pixels, TileMeta meta) {
            if (size < 1 || size > MAX_SIZE || pixels.length != size * size) {
                throw new IllegalArgumentException("A tile of " + size + " pixels has " + pixels.length + " pixels");
            }
            this.size = size;
            this.pixels = pixels;
            this.meta = meta;
        }

        /** The side of the image, in pixels. */
        public int size() {
            return size;
        }

        /** The pixels in ABGR, at the index {@code x + z * size}. */
        public int[] pixels() {
            return pixels;
        }

        /** The data that the tile shows. */
        public TileMeta meta() {
            return meta;
        }
    }

    /**
     * Encodes a tile.
     *
     * @param tile the tile
     * @return the bytes of the PNG file
     */
    public static byte[] encode(Tile tile) {
        int size = tile.size();
        int stride = size * BYTES_PER_PIXEL;
        byte[] raw = new byte[(stride + 1) * size];
        byte[] previous = new byte[stride];
        byte[] row = new byte[stride];
        byte[] candidate = new byte[stride];
        byte[] best = new byte[stride];
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int abgr = tile.pixels()[x + z * size];
                int i = x * BYTES_PER_PIXEL;
                row[i] = (byte) abgr;
                row[i + 1] = (byte) (abgr >> 8);
                row[i + 2] = (byte) (abgr >> 16);
                row[i + 3] = (byte) (abgr >> 24);
            }
            long bestScore = Long.MAX_VALUE;
            int bestFilter = 0;
            for (int filter = 0; filter < FILTERS; filter++) {
                filter(filter, row, previous, candidate);
                long score = 0;
                for (byte value : candidate) {
                    score += Math.abs((int) value);
                }
                if (score < bestScore) {
                    bestScore = score;
                    bestFilter = filter;
                    System.arraycopy(candidate, 0, best, 0, stride);
                }
            }
            int offset = z * (stride + 1);
            raw[offset] = (byte) bestFilter;
            System.arraycopy(best, 0, raw, offset + 1, stride);
            byte[] swap = previous;
            previous = row;
            row = swap;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(SIGNATURE);
        ByteBuffer header = ByteBuffer.allocate(13).putInt(size).putInt(size).put((byte) 8).put((byte) COLOR_RGBA)
                .put((byte) 0).put((byte) 0).put((byte) 0);
        chunk(out, "IHDR", header.array());
        chunk(out, META, ByteBuffer.allocate(META_LENGTH).putInt(FORMAT).putLong(tile.meta().sampled())
                .putInt(tile.meta().chunks()).array());
        chunk(out, "IDAT", deflate(raw));
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    /**
     * Decodes a tile.
     *
     * @param bytes the bytes of the PNG file
     * @return the tile
     * @throws IOException if the file is not a tile of the format {@link #FORMAT}
     */
    public static Tile decode(byte[] bytes) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
        byte[] signature = new byte[SIGNATURE.length];
        in.readFully(signature);
        if (!Arrays.equals(signature, SIGNATURE)) {
            throw new IOException("The file is not a PNG image");
        }
        int size = -1;
        TileMeta meta = null;
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        while (true) {
            int length = in.readInt();
            if (length < 0 || length > bytes.length) {
                throw new IOException("A chunk has the length " + length);
            }
            byte[] type = new byte[4];
            in.readFully(type);
            byte[] content = new byte[length];
            in.readFully(content);
            CRC32 crc = new CRC32();
            crc.update(type);
            crc.update(content);
            if ((int) crc.getValue() != in.readInt()) {
                throw new IOException("A chunk has an incorrect CRC");
            }
            String name = new String(type, StandardCharsets.US_ASCII);
            ByteBuffer buffer = ByteBuffer.wrap(content);
            switch (name) {
                case "IHDR" -> size = header(buffer, length);
                case META -> {
                    if (length != META_LENGTH || buffer.getInt() != FORMAT) {
                        throw new IOException("The tile has another version of the format");
                    }
                    meta = new TileMeta(buffer.getLong(), Math.max(0, buffer.getInt()));
                }
                case "IDAT" -> data.writeBytes(content);
                case "IEND" -> {
                    if (size < 0 || meta == null) {
                        throw new IOException("The tile has no header or no data of Cartofold");
                    }
                    return new Tile(size, unfilter(inflate(data.toByteArray(), size), size), meta);
                }
                default -> {
                    // An ancillary chunk of another tool: the decoder ignores it.
                }
            }
        }
    }

    /**
     * Reads only the {@link TileMeta} of a tile, with no decode of the pixels.
     *
     * @param bytes the bytes of the PNG file
     * @return the data that the tile shows
     * @throws IOException if the file is not a tile of the format {@link #FORMAT}
     */
    public static TileMeta readMeta(byte[] bytes) throws IOException {
        if (bytes.length < SIGNATURE.length || !Arrays.equals(Arrays.copyOf(bytes, SIGNATURE.length), SIGNATURE)) {
            throw new IOException("The file is not a PNG image");
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        buffer.position(SIGNATURE.length);
        while (buffer.remaining() >= 12) {
            int length = buffer.getInt();
            byte[] type = new byte[4];
            buffer.get(type);
            if (length < 0 || length > buffer.remaining() - 4) {
                throw new IOException("A chunk has the length " + length);
            }
            if (META.equals(new String(type, StandardCharsets.US_ASCII))) {
                if (length != META_LENGTH || buffer.getInt() != FORMAT) {
                    throw new IOException("The tile has another version of the format");
                }
                return new TileMeta(buffer.getLong(), Math.max(0, buffer.getInt()));
            }
            buffer.position(buffer.position() + length + 4);
        }
        throw new IOException("The tile has no data of Cartofold");
    }

    private static int header(ByteBuffer buffer, int length) throws IOException {
        if (length != 13) {
            throw new IOException("The header has the length " + length);
        }
        int width = buffer.getInt();
        int height = buffer.getInt();
        int depth = buffer.get();
        int color = buffer.get();
        int compression = buffer.get();
        int filterMethod = buffer.get();
        int interlace = buffer.get();
        if (width != height || width < 1 || width > MAX_SIZE || depth != 8 || color != COLOR_RGBA
                || compression != 0 || filterMethod != 0 || interlace != 0) {
            throw new IOException("The image is not a square RGBA image of 8 bits with no interlace");
        }
        return width;
    }

    /** Applies a PNG filter to a row. */
    private static void filter(int filter, byte[] row, byte[] previous, byte[] out) {
        for (int i = 0; i < row.length; i++) {
            int left = i >= BYTES_PER_PIXEL ? row[i - BYTES_PER_PIXEL] & 0xFF : 0;
            int up = previous[i] & 0xFF;
            int upLeft = i >= BYTES_PER_PIXEL ? previous[i - BYTES_PER_PIXEL] & 0xFF : 0;
            out[i] = (byte) ((row[i] & 0xFF) - predict(filter, left, up, upLeft));
        }
    }

    private static int predict(int filter, int left, int up, int upLeft) {
        return switch (filter) {
            case 0 -> 0;
            case 1 -> left;
            case 2 -> up;
            case 3 -> (left + up) >>> 1;
            default -> paeth(left, up, upLeft);
        };
    }

    private static int paeth(int left, int up, int upLeft) {
        int estimate = left + up - upLeft;
        int toLeft = Math.abs(estimate - left);
        int toUp = Math.abs(estimate - up);
        int toUpLeft = Math.abs(estimate - upLeft);
        if (toLeft <= toUp && toLeft <= toUpLeft) {
            return left;
        }
        return toUp <= toUpLeft ? up : upLeft;
    }

    /** Removes the filters of the rows and gives the pixels in ABGR. */
    private static int[] unfilter(byte[] raw, int size) throws IOException {
        int stride = size * BYTES_PER_PIXEL;
        byte[] previous = new byte[stride];
        byte[] row = new byte[stride];
        int[] pixels = new int[size * size];
        for (int z = 0; z < size; z++) {
            int offset = z * (stride + 1);
            int filter = raw[offset];
            if (filter < 0 || filter >= FILTERS) {
                throw new IOException("A row has the filter " + filter);
            }
            for (int i = 0; i < stride; i++) {
                int left = i >= BYTES_PER_PIXEL ? row[i - BYTES_PER_PIXEL] & 0xFF : 0;
                int up = previous[i] & 0xFF;
                int upLeft = i >= BYTES_PER_PIXEL ? previous[i - BYTES_PER_PIXEL] & 0xFF : 0;
                row[i] = (byte) ((raw[offset + 1 + i] & 0xFF) + predict(filter, left, up, upLeft));
            }
            for (int x = 0; x < size; x++) {
                int i = x * BYTES_PER_PIXEL;
                pixels[x + z * size] = (row[i] & 0xFF) | (row[i + 1] & 0xFF) << 8 | (row[i + 2] & 0xFF) << 16
                        | (row[i + 3] & 0xFF) << 24;
            }
            byte[] swap = previous;
            previous = row;
            row = swap;
        }
        return pixels;
    }

    private static byte[] deflate(byte[] raw) {
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION);
        try {
            deflater.setInput(raw);
            deflater.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream(raw.length / 4);
            byte[] buffer = new byte[64 * 1024];
            while (!deflater.finished()) {
                out.write(buffer, 0, deflater.deflate(buffer));
            }
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private static byte[] inflate(byte[] data, int size) throws IOException {
        byte[] raw = new byte[(size * BYTES_PER_PIXEL + 1) * size];
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(data);
            int length = 0;
            while (length < raw.length && !inflater.finished()) {
                int count = inflater.inflate(raw, length, raw.length - length);
                if (count == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                    break;
                }
                length += count;
            }
            if (length != raw.length) {
                throw new IOException("The image data has " + length + " bytes, not " + raw.length);
            }
            return raw;
        } catch (DataFormatException e) {
            throw new IOException("The image data is not valid", e);
        } finally {
            inflater.end();
        }
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] content) {
        byte[] name = type.getBytes(StandardCharsets.US_ASCII);
        CRC32 crc = new CRC32();
        crc.update(name);
        crc.update(content);
        try {
            DataOutputStream data = new DataOutputStream(out);
            data.writeInt(content.length);
            data.write(name);
            data.write(content);
            data.writeInt((int) crc.getValue());
        } catch (IOException e) {
            // A ByteArrayOutputStream does not fail.
            throw new IllegalStateException(e);
        }
    }
}
