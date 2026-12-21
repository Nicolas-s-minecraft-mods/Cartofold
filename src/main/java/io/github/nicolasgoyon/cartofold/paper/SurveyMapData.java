package io.github.nicolasgoyon.cartofold.paper;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The data of a survey map, on the server: its place, its scale, its pixels and its markers. The storage of the
 * Overworld keeps it (key {@link SurveyMapId#key()}).
 *
 * <ul>
 *   <li>The map has 128 x 128 pixels around its center, with {@code 2^scale} blocks for each pixel, as a vanilla
 *       map (see {@link PaperMapGeometry}).</li>
 *   <li>A pixel is a packed map color ({@code id << 2 | brightness}), or 0 for a pixel that is not explored.</li>
 *   <li>Each change increases the version of the map: the server sends a map to a client when its version
 *       changes.</li>
 * </ul>
 */
public final class SurveyMapData extends SavedData {
    /** The largest number of markers of a map: the payload of a map sends this number of markers at most. */
    public static final int MAX_MARKERS = 1024;

    /** The largest scale. */
    public static final int MAX_SCALE = 4;
    private static final int SIZE = PaperMapGeometry.SIZE;

    private final ResourceKey<Level> dimension;
    private final int centerX;
    private final int centerZ;
    private final int scale;
    private boolean locked;
    private final byte[] colors;
    private final List<SurveyMarker> markers = new ArrayList<>();
    private int version = 1;

    /**
     * Makes the data of a map.
     *
     * @param dimension the dimension
     * @param centerX   the X of the center
     * @param centerZ   the Z of the center
     * @param scale     the scale, from 0 to {@link #MAX_SCALE}
     * @param locked    true for a map that does not change any more
     * @param colors    the pixels, at the index {@code x + z * 128}
     */
    public SurveyMapData(ResourceKey<Level> dimension, int centerX, int centerZ, int scale, boolean locked,
            byte[] colors) {
        if (colors.length != SIZE * SIZE) {
            throw new IllegalArgumentException("A map has " + SIZE * SIZE + " pixels");
        }
        this.dimension = dimension;
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.scale = Mth.clamp(scale, 0, MAX_SCALE);
        this.locked = locked;
        this.colors = colors;
    }

    /**
     * The data of a new map around a position, with the center on the grid of the game.
     *
     * @param dimension the dimension
     * @param x         the X of the position
     * @param z         the Z of the position
     * @param scale     the scale
     */
    public static SurveyMapData around(ResourceKey<Level> dimension, int x, int z, int scale) {
        int side = SIZE * (1 << scale);
        int centerX = Mth.floor((x + 64.0) / side) * side + side / 2 - 64;
        int centerZ = Mth.floor((z + 64.0) / side) * side + side / 2 - 64;
        return new SurveyMapData(dimension, centerX, centerZ, scale, false, new byte[SIZE * SIZE]);
    }

    /** The data of a map, or null if the map does not exist. */
    @Nullable
    public static SurveyMapData get(MinecraftServer server, SurveyMapId id) {
        return server.overworld().getDataStorage().get(type(id));
    }

    /** Saves the data of a new map, and gives its id. */
    public static SurveyMapId create(MinecraftServer server, SurveyMapData data) {
        SurveyMapId id = SurveyMapCounter.get(server).next();
        server.overworld().getDataStorage().set(type(id), data);
        data.setDirty();
        return id;
    }

    /** The type of the data of a map in the storage of the Overworld. */
    static SavedDataType<SurveyMapData> type(SurveyMapId id) {
        return new SavedDataType<>(id.key(), () -> around(Level.OVERWORLD, 0, 0, 0),
                CompoundTag.CODEC.xmap(SurveyMapData::load, SurveyMapData::save));
    }

    public ResourceKey<Level> dimension() {
        return dimension;
    }

    public int centerX() {
        return centerX;
    }

    public int centerZ() {
        return centerZ;
    }

    public int scale() {
        return scale;
    }

    public boolean locked() {
        return locked;
    }

    /** The geometry of the map. */
    public PaperMapGeometry geometry() {
        return new PaperMapGeometry(centerX, centerZ, scale);
    }

    /** The pixels of the map. Do not change the array: use {@link #setColor}. */
    public byte[] colors() {
        return colors;
    }

    /** The markers of the map. */
    public List<SurveyMarker> markers() {
        return List.copyOf(markers);
    }

    /** The version of the map: it changes with each change. */
    public int version() {
        return version;
    }

    /**
     * Sets a pixel.
     *
     * @return true if the pixel changed
     */
    public boolean setColor(int px, int pz, byte color) {
        int index = px + pz * SIZE;
        if (colors[index] == color) {
            return false;
        }
        colors[index] = color;
        changed();
        return true;
    }

    /** Locks the map: its pixels do not change any more. */
    public void lock() {
        locked = true;
        changed();
    }

    /** Adds a marker, or replaces the marker with the same key. */
    public void putMarker(SurveyMarker marker) {
        markers.removeIf(old -> old.key().equals(marker.key()));
        markers.add(marker);
        changed();
    }

    /**
     * Removes the marker with a key.
     *
     * @return true if the map had the marker
     */
    public boolean removeMarker(String key) {
        boolean removed = markers.removeIf(marker -> marker.key().equals(key));
        if (removed) {
            changed();
        }
        return removed;
    }

    /**
     * A copy of the data at another place, with no pixel, for a zoom or a move. The copy keeps only the target of the
     * map (see {@link PaperTargets}), when the target is in its area.
     */
    public SurveyMapData moved(int newCenterX, int newCenterZ, int newScale) {
        SurveyMapData copy = new SurveyMapData(dimension, newCenterX, newCenterZ, newScale, false,
                new byte[SIZE * SIZE]);
        for (SurveyMarker marker : markers) {
            if (PaperTargets.isTarget(marker) && PaperWaypoints.inside(copy, marker.pos())) {
                copy.markers.add(marker);
            }
        }
        return copy;
    }

    /** A locked copy of the data. */
    public SurveyMapData lockedCopy() {
        SurveyMapData copy = new SurveyMapData(dimension, centerX, centerZ, scale, true, colors.clone());
        copy.markers.addAll(markers);
        return copy;
    }

    private void changed() {
        version++;
        setDirty();
    }

    private CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Dimension", dimension.identifier().toString());
        tag.putInt("CenterX", centerX);
        tag.putInt("CenterZ", centerZ);
        tag.putInt("Scale", scale);
        tag.putBoolean("Locked", locked);
        tag.putByteArray("Colors", colors);
        ListTag list = new ListTag();
        for (SurveyMarker marker : markers) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Key", marker.key());
            entry.putLong("Pos", marker.pos().asLong());
            entry.putString("Type", marker.type().toString());
            entry.putString("Name", marker.name());
            entry.putString("Source", marker.source().toString());
            list.add(entry);
        }
        tag.put("Markers", list);
        return tag;
    }

    private static SurveyMapData load(CompoundTag tag) {
        Identifier dimension = Identifier.tryParse(tag.getStringOr("Dimension", ""));
        byte[] colors = tag.getByteArray("Colors").orElse(new byte[0]);
        SurveyMapData data = new SurveyMapData(
                ResourceKey.create(Registries.DIMENSION, dimension == null ? Level.OVERWORLD.identifier() : dimension),
                tag.getIntOr("CenterX", 0), tag.getIntOr("CenterZ", 0), tag.getIntOr("Scale", 0),
                tag.getBooleanOr("Locked", false),
                colors.length == SIZE * SIZE ? colors : new byte[SIZE * SIZE]);
        ListTag list = tag.getListOrEmpty("Markers");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompoundOrEmpty(i);
            Identifier type = Identifier.tryParse(entry.getStringOr("Type", ""));
            Identifier source = Identifier.tryParse(entry.getStringOr("Source", ""));
            if (type != null && source != null) {
                data.markers.add(new SurveyMarker(entry.getStringOr("Key", ""),
                        BlockPos.of(entry.getLongOr("Pos", 0L)), type, entry.getStringOr("Name", ""), source));
            }
        }
        return data;
    }
}
