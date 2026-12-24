package io.github.nicolasgoyon.cartofold.client;

import io.github.nicolasgoyon.cartofold.api.MapViewKind;
import io.github.nicolasgoyon.cartofold.data.ExplorationKey;
import io.github.nicolasgoyon.cartofold.data.MapRegion;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import io.github.nicolasgoyon.cartofold.network.ExplorationRequestPayload;
import io.github.nicolasgoyon.cartofold.tile.TileImage;
import io.github.nicolasgoyon.cartofold.tile.TilePos;
import io.github.nicolasgoyon.cartofold.view.MapProjection;
import java.util.Optional;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;

/**
 * Draws the map of a dimension in the rectangle of a projection. The minimap, the map of the world and the map frames
 * use this view. The view draws only the explored chunks: the other pixels keep what is under the view. The layers
 * draw above the chunks (see {@link LayerRenderer}).
 */
public final class MapView {
    private MapView() {
    }

    /**
     * From this level of the tile pyramid (8 blocks for each pixel), the view draws the tiles of the pyramid from the
     * disk, and not the textures of the regions: a far view then draws few textures.
     */
    public static final int PYRAMID_LEVEL = TileImage.LODS - 1;

    /**
     * Draws the tiles of a dimension in the rectangle of a projection, then the visible layers.
     *
     * @param graphics   the graphics of the screen
     * @param dimension  the dimension
     * @param projection the projection of the view
     * @param kind       the kind of the view, for the visibility of the layers
     */
    public static void render(GuiGraphicsExtractor graphics, ResourceKey<Level> dimension, MapProjection projection,
            MapViewKind kind) {
        render(graphics, dimension, projection, kind, layer -> true);
    }

    /**
     * Draws the tiles of a dimension in the rectangle of a projection, then a selection of the visible layers.
     *
     * @param graphics   the graphics of the screen
     * @param dimension  the dimension
     * @param projection the projection of the view
     * @param kind       the kind of the view, for the visibility of the layers
     * @param layers     the layers to draw, among the visible layers
     */
    public static void render(GuiGraphicsExtractor graphics, ResourceKey<Level> dimension, MapProjection projection,
            MapViewKind kind, Predicate<Identifier> layers) {
        render(graphics, ExplorationKey.surface(dimension), projection, kind, layers, null);
    }

    /**
     * Draws the tiles of a slice of a dimension (the surface or a band of caves) in the rectangle of a projection,
     * then a selection of the visible layers.
     *
     * @param graphics   the graphics of the screen
     * @param slice      the dimension and the slice
     * @param projection the projection of the view
     * @param kind       the kind of the view, for the visibility of the layers
     * @param layers     the layers to draw, among the visible layers
     * @param labels     the names of the markers, or null for a view with no names. The view adds the names to it, and
     *                   the caller draws them above its own draws.
     */
    public static void render(GuiGraphicsExtractor graphics, ExplorationKey slice, MapProjection projection,
            MapViewKind kind, Predicate<Identifier> layers, @Nullable MapLabels labels) {
        ResourceKey<Level> dimension = slice.dimension();
        int base = projection.level(Minecraft.getInstance().getWindow().getGuiScale());
        int offset = CartofoldClientConfig.RESOLUTION.get().lodOffset();
        graphics.enableScissor((int) Math.floor(projection.x()), (int) Math.floor(projection.y()),
                (int) Math.ceil(projection.x() + projection.width()),
                (int) Math.ceil(projection.y() + projection.height()));
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate((float) projection.screenCenterX(), (float) projection.screenCenterY());
        pose.rotate((float) projection.rotation());
        pose.scale((float) projection.scale(), (float) projection.scale());
        Matrix3x2f matrix = new Matrix3x2f(pose);
        pose.popMatrix();
        if (base >= PYRAMID_LEVEL) {
            int level = Math.min(base + offset, TilePos.LEVELS - 1);
            double[] bounds = projection.blockBounds();
            for (TilePos pos : TilePos.covering(level, (int) Math.floor(bounds[0]), (int) Math.floor(bounds[1]),
                    (int) Math.floor(bounds[2]), (int) Math.floor(bounds[3]))) {
                Optional<Identifier> tile = MapTiles.get().pyramid(slice, pos);
                tile.ifPresent(location -> quad(graphics, matrix, projection, location, pos.minBlockX(),
                        pos.minBlockZ(), pos.span()));
            }
            // The regions that the client has now go above: the tiles of the disk can be older.
            for (RegionPos pos : projection.regionsNearCenter(ExplorationRequestPayload.MAX_REGIONS)) {
                Optional<Identifier> tile = MapTiles.get().live(slice, pos, TileImage.LODS - 1);
                tile.ifPresent(location -> quad(graphics, matrix, projection, location, pos.minBlockX(),
                        pos.minBlockZ(), MapRegion.SIZE));
            }
        } else {
            int lod = Math.min(base + offset, TileImage.LODS - 1);
            for (RegionPos pos : projection.regions()) {
                Optional<Identifier> tile = MapTiles.get().tile(slice, pos, lod);
                tile.ifPresent(location -> quad(graphics, matrix, projection, location, pos.minBlockX(),
                        pos.minBlockZ(), MapRegion.SIZE));
            }
        }
        LayerRenderer.render(graphics, dimension, projection, kind, layers, labels);
        graphics.disableScissor();
    }

    /** Draws a texture on a square of blocks. */
    private static void quad(GuiGraphicsExtractor graphics, Matrix3x2f matrix, MapProjection projection,
            Identifier texture, int blockX, int blockZ, int span) {
        // Each corner comes from its block in doubles, then goes to floats: two tiles next to each other get the same
        // floats on their common side, so no line of pixels stays between them. The offsets are small: the floats keep
        // the precision far from the origin of the world.
        float minX = (float) (blockX - projection.centerX());
        float maxX = (float) ((double) blockX + span - projection.centerX());
        float minZ = (float) (blockZ - projection.centerZ());
        float maxZ = (float) ((double) blockZ + span - projection.centerZ());
        GuiMesh mesh = GuiMesh.clamped(graphics, texture);
        mesh.texturedRectangle(matrix, minX, minZ, maxX, maxZ, -1);
        mesh.submit();
    }
}
