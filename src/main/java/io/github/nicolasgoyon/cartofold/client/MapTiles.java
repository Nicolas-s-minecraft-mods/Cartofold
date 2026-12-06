package io.github.nicolasgoyon.cartofold.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.nicolasgoyon.cartofold.Cartofold;
import io.github.nicolasgoyon.cartofold.data.ExplorationKey;
import io.github.nicolasgoyon.cartofold.data.MapRegion;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import io.github.nicolasgoyon.cartofold.tile.TileBudget;
import io.github.nicolasgoyon.cartofold.tile.TileImage;
import io.github.nicolasgoyon.cartofold.tile.TilePos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/**
 * The textures of the regions, for the map views. A view asks for the texture of a region at a level of detail (see
 * {@link TileImage}) in each frame.
 *
 * <ul>
 *   <li>A texture is made again when its region, or the region to the north, changes (see the versions of
 *       {@link ClientExploration}). {@link #UPDATES_PER_FRAME} textures at most are made each frame: a view shows the
 *       old texture until its update.</li>
 *   <li>When the client has no data for a region, the texture comes from the tile file on the disk (see
 *       {@link DiskTiles}). The data of the region replaces it when it comes.</li>
 *   <li>A texture with no use for {@link #IDLE_MILLIS} milliseconds is freed. A texture of a region that the client
 *       no longer has is freed, but not a texture from the disk. When the textures use more than {@link #BUDGET} bytes, the textures with the oldest
 *       use are freed, but not a texture with a use in the last {@link #IN_USE_MILLIS} milliseconds (see
 *       {@link TileBudget}).</li>
 * </ul>
 *
 * <p>Use this class on the render thread only.
 */
@EventBusSubscriber(modid = Cartofold.MOD_ID, value = Dist.CLIENT)
public final class MapTiles {
    /** The largest number of textures that are made each frame. */
    public static final int UPDATES_PER_FRAME = 4;
    /** A texture with no use for this number of milliseconds is freed. */
    public static final long IDLE_MILLIS = 30_000L;
    /** The largest memory of the textures, in bytes. A texture at the level of detail 0 uses 1 MiB. */
    public static final long BUDGET = 64L * 1024 * 1024;
    /** A texture with a use in this number of milliseconds stays, also over the budget. */
    public static final long IN_USE_MILLIS = 1_000L;
    /** The bytes of a pixel of a texture. */
    private static final int PIXEL_BYTES = 4;

    private static final MapTiles INSTANCE = new MapTiles();

    private final Map<Key, Tile> tiles = new HashMap<>();
    /** The pixels of the texture to make: one array for all the textures. */
    private final int[] pixels = new int[MapRegion.SIZE * MapRegion.SIZE];
    private int updates;
    private int nextId;

    /**
     * A texture: a region at a level of detail, or a tile of the tile pyramid (then {@code pos} is the X and the Z of
     * the tile, and {@code lod} is its level).
     */
    private record Key(ExplorationKey slice, RegionPos pos, int lod, boolean pyramid) {
        int size() {
            return pyramid ? TilePos.PIXELS : TileImage.size(lod);
        }
    }

    /** A texture with the versions of the data that it shows. */
    private static final class Tile {
        final ResourceLocation location;
        final DynamicTexture texture;
        final long bytes;
        long version = -1;
        long northVersion = -1;
        /** True if the texture shows the tile file of the disk, not the data of the region. */
        boolean fromDisk;
        long lastUse;

        Tile(ResourceLocation location, DynamicTexture texture, long bytes) {
            this.location = location;
            this.texture = texture;
            this.bytes = bytes;
        }
    }

    private MapTiles() {
    }

    /** The textures of the client. */
    public static MapTiles get() {
        return INSTANCE;
    }

    /**
     * The texture of a region at a level of detail.
     *
     * @param dimension the dimension
     * @param pos       the region
     * @param lod       the level of detail, from 0 to {@link TileImage#LODS} - 1
     * @return the location of the texture, or empty if the client has no data for the region
     */
    public Optional<ResourceLocation> tile(ResourceKey<Level> dimension, RegionPos pos, int lod) {
        return tile(ExplorationKey.surface(dimension), pos, lod);
    }

    /**
     * The texture of a region of a slice at a level of detail.
     *
     * @param dimension the dimension and the slice
     * @param pos       the region
     * @param lod       the level of detail, from 0 to {@link TileImage#LODS} - 1
     * @return the location of the texture, or empty if the client has no data for the region
     */
    public Optional<ResourceLocation> tile(ExplorationKey dimension, RegionPos pos, int lod) {
        return tile(dimension, pos, lod, true);
    }

    /**
     * The texture of a region of a slice at a level of detail, only from the data that the client has: never from the
     * disk.
     *
     * @param dimension the dimension and the slice
     * @param pos       the region
     * @param lod       the level of detail, from 0 to {@link TileImage#LODS} - 1
     * @return the location of the texture, or empty if the client has no data for the region
     */
    public Optional<ResourceLocation> live(ExplorationKey dimension, RegionPos pos, int lod) {
        return tile(dimension, pos, lod, false);
    }

    private Optional<ResourceLocation> tile(ExplorationKey dimension, RegionPos pos, int lod, boolean disk) {
        ClientExploration exploration = ClientExploration.get();
        Optional<MapRegion> region = exploration.region(dimension, pos);
        Key key = new Key(dimension, pos, lod, false);
        Tile tile = tiles.get(key);
        if (region.isEmpty()) {
            return disk ? fromDisk(key, tile) : Optional.empty();
        }
        long version = exploration.version(dimension, pos);
        RegionPos northPos = new RegionPos(pos.x(), pos.z() - 1);
        long northVersion = exploration.version(dimension, northPos);
        if ((tile == null || tile.version != version || tile.northVersion != northVersion)
                && updates < UPDATES_PER_FRAME) {
            updates++;
            if (tile == null) {
                tile = create(key);
            }
            draw(tile, TileImage.render(region.get(), exploration.region(dimension, northPos).orElse(null), lod,
                    pixels));
            tile.version = version;
            tile.northVersion = northVersion;
            tile.fromDisk = false;
        }
        if (tile == null) {
            return Optional.empty();
        }
        tile.lastUse = Util.getMillis();
        return Optional.of(tile.location);
    }

    /** The texture of a region with no data: the tile file of the disk, when an IO thread read it. */
    private Optional<ResourceLocation> fromDisk(Key key, @Nullable Tile tile) {
        if (tile == null && updates < UPDATES_PER_FRAME) {
            Optional<int[]> disk = DiskTiles.pixels(key.slice(), key.pos(), key.lod());
            if (disk.isPresent()) {
                updates++;
                tile = create(key);
                draw(tile, disk.get());
                tile.fromDisk = true;
            }
        }
        if (tile == null || !tile.fromDisk) {
            return Optional.empty();
        }
        tile.lastUse = Util.getMillis();
        return Optional.of(tile.location);
    }

    private Tile create(Key key) {
        int size = key.size();
        Tile tile = new Tile(ResourceLocation.fromNamespaceAndPath(Cartofold.MOD_ID, "tile/" + nextId++),
                new DynamicTexture(size, size, true), (long) size * size * PIXEL_BYTES);
        Minecraft.getInstance().getTextureManager().register(tile.location, tile.texture);
        tiles.put(key, tile);
        return tile;
    }

    /**
     * The texture of a tile of the tile pyramid, from the disk (see {@link DiskTiles}). The texture changes when the
     * file changes: the view shows the old texture until the read of the new file.
     *
     * @param slice the dimension and the slice
     * @param pos   the tile
     * @return the location of the texture, or empty if the disk has no tile
     */
    public Optional<ResourceLocation> pyramid(ExplorationKey slice, TilePos pos) {
        Key key = new Key(slice, new RegionPos(pos.x(), pos.z()), pos.level(), true);
        Tile tile = tiles.get(key);
        long written = DiskTiles.written(slice, pos);
        if ((tile == null || tile.version != written) && updates < UPDATES_PER_FRAME) {
            Optional<int[]> disk = DiskTiles.pixels(slice, pos);
            if (disk.isPresent()) {
                updates++;
                if (tile == null) {
                    tile = create(key);
                    tile.fromDisk = true;
                }
                draw(tile, disk.get());
                tile.version = written;
            }
        }
        if (tile == null) {
            return Optional.empty();
        }
        tile.lastUse = Util.getMillis();
        return Optional.of(tile.location);
    }

    private static void draw(Tile tile, int[] pixels) {
        NativeImage image = tile.texture.getPixels();
        if (image == null) {
            return;
        }
        int size = image.getWidth();
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                image.setPixelRGBA(x, z, pixels[x + z * size]);
            }
        }
        // The texture clamps its coordinates to the edge. With a repeat, a pixel at the edge of a tile can take the
        // color of the opposite edge when a unit of the screen is not a whole number of pixels (GUI scale 3).
        tile.texture.bind();
        image.upload(0, 0, 0, 0, 0, size, size, false, true, false, false);
    }

    /**
     * Frees the textures with no recent use, the textures of the regions that the client no longer has, and the oldest
     * textures over {@link #BUDGET}.
     */
    private void evict(long now) {
        ClientExploration exploration = ClientExploration.get();
        tiles.entrySet().removeIf(entry -> {
            Tile tile = entry.getValue();
            boolean free = now - tile.lastUse >= IDLE_MILLIS || (!tile.fromDisk
                    && exploration.version(entry.getKey().slice(), entry.getKey().pos()) == 0);
            if (free) {
                release(tile);
            }
            return free;
        });
        List<Map.Entry<Key, Tile>> over = TileBudget.over(new ArrayList<>(tiles.entrySet()),
                entry -> entry.getValue().bytes, entry -> entry.getValue().lastUse, BUDGET, now, IN_USE_MILLIS);
        for (Map.Entry<Key, Tile> entry : over) {
            release(entry.getValue());
            tiles.remove(entry.getKey());
        }
    }

    /** The memory of the textures, in bytes. */
    public long bytes() {
        return tiles.values().stream().mapToLong(tile -> tile.bytes).sum();
    }

    private static void release(Tile tile) {
        Minecraft.getInstance().getTextureManager().release(tile.location);
    }

    /** The number of textures in memory. */
    public int count() {
        return tiles.size();
    }

    /** Frees all the textures. */
    public void clear() {
        tiles.values().forEach(MapTiles::release);
        tiles.clear();
    }

    @SubscribeEvent
    public static void onRenderFrame(RenderFrameEvent.Pre event) {
        INSTANCE.updates = 0;
        INSTANCE.evict(Util.getMillis());
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        INSTANCE.clear();
    }
}
