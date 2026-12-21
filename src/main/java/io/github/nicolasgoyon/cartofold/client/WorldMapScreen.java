package io.github.nicolasgoyon.cartofold.client;

import io.github.nicolasgoyon.cartofold.Cartofold;
import io.github.nicolasgoyon.cartofold.api.MapViewKind;
import io.github.nicolasgoyon.cartofold.data.ExplorationKey;
import io.github.nicolasgoyon.cartofold.data.MapRegion;
import io.github.nicolasgoyon.cartofold.data.MapSlice;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import io.github.nicolasgoyon.cartofold.network.ExplorationRequestPayload;
import io.github.nicolasgoyon.cartofold.network.MarkerClickPayload;
import io.github.nicolasgoyon.cartofold.view.FooterLayout;
import io.github.nicolasgoyon.cartofold.view.MapProjection;
import io.github.nicolasgoyon.cartofold.view.MinimapLayout;
import io.github.nicolasgoyon.cartofold.view.WorldMapState;
import io.github.nicolasgoyon.cartofold.waypoint.Waypoint;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The map of the explored world. The mouse moves the map, the wheel changes the zoom, the arrow keys move the map and
 * the space key puts the player at the center. The right button of the mouse adds a waypoint, or changes the waypoint
 * under the mouse. The left button on a marker of a layer sends the click to the server, and the "Layers" button shows
 * and hides the layers. The button at the top left and the keys Page Up, Page Down and Home select the surface or a
 * band of caves. A mod can open the map at a position (see
 * {@link io.github.nicolasgoyon.cartofold.api.client.CartofoldWorldMap}).
 */
public final class WorldMapScreen extends Screen {
    private static final int BACKGROUND = 0xFF101010;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int HINT = 0xFFA0A0A0;
    /** An arrow key moves the map by this part of the screen. */
    private static final double KEY_MOVE = 1.0 / 8;
    private static final int SETTINGS_WIDTH = 80;
    private static final int SLICE_WIDTH = 130;
    private static final int SHARE_WIDTH = 60;
    /** The coordinate with the widest text: the limit of the world. */
    private static final int WIDEST_COORDINATE = -30_000_000;
    /** The state of the last map: the next map opens at the same scale. */
    @Nullable
    private static WorldMapState last;

    private final WorldMapState state;
    private final ResourceKey<Level> dimension;
    /** The screen to show when the player closes the map, or null. */
    @Nullable
    private final Screen parent;
    /** The marker that shows as selected, or null. */
    @Nullable
    private final MapLabels.Key selected;
    private boolean dragging;
    /** The slice of the map: the surface or a band of caves. */
    private MapSlice slice;
    @Nullable
    private Button sliceButton;

    public WorldMapScreen(LocalPlayer player) {
        super(Component.translatable("cartofold.worldmap.title"));
        double scale = last == null ? 1 : last.scale();
        this.state = new WorldMapState(player.getX(), player.getZ(), scale);
        this.dimension = player.level().dimension();
        this.parent = null;
        this.selected = null;
        this.slice = MapSlices.of(player);
    }

    /**
     * Makes a map of the surface of a dimension, at a position.
     *
     * @param player    the player
     * @param dimension the dimension of the map
     * @param blockX    the X of the block at the center
     * @param blockZ    the Z of the block at the center
     * @param scale     the scale, or null for the scale of the last map
     * @param parent    the screen to show when the player closes the map, or null
     * @param selected  the marker that shows as selected, or null
     */
    public WorldMapScreen(LocalPlayer player, ResourceKey<Level> dimension, double blockX, double blockZ,
            @Nullable Double scale, @Nullable Screen parent, @Nullable MapLabels.Key selected) {
        super(Component.translatable("cartofold.worldmap.title"));
        this.state = new WorldMapState(player.getX(), player.getZ(), 1);
        this.state.set(blockX, blockZ, scale != null ? scale : last != null ? last.scale() : 1);
        this.dimension = dimension;
        this.parent = parent;
        this.selected = selected;
        this.slice = MapSlice.SURFACE;
    }

    /** Shows another slice: the surface, or a band of caves. */
    private void showSlice(MapSlice next) {
        slice = next;
        if (sliceButton != null) {
            sliceButton.setMessage(MapSlices.label(slice));
        }
    }

    /** The band of caves next to the slice of the map (up or down), or the band of the player from the surface. */
    private MapSlice nextBand(int step) {
        if (slice.surface()) {
            return minecraft == null || minecraft.player == null ? MapSlice.caveAt(0)
                    : MapSlice.caveAt(minecraft.player.getBlockY());
        }
        return new MapSlice(slice.band() + step);
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("cartofold.worldmap.settings"), button -> {
            if (minecraft != null) {
                ModList.get().getModContainerById(Cartofold.MOD_ID).ifPresent(container ->
                        minecraft.setScreen(SettingsScreens.create(container, this)));
            }
        }).bounds(width - SETTINGS_WIDTH - 6, 4, SETTINGS_WIDTH, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("cartofold.worldmap.layers"),
                button -> minecraft.setScreen(new LayersScreen(this)))
                .bounds(width - SETTINGS_WIDTH * 2 - 10, 4, SETTINGS_WIDTH, 20).build());
        // The title is in the middle of the top: the button goes at the left, after the button of the slices.
        addRenderableWidget(Button.builder(Component.translatable("cartofold.worldmap.share"),
                button -> minecraft.setScreen(new ShareScreen(this)))
                .bounds(6 + SLICE_WIDTH + 4, 4, SHARE_WIDTH, 20).build());
        sliceButton = addRenderableWidget(Button.builder(MapSlices.label(slice), button -> showSlice(
                slice.surface() ? nextBand(0) : MapSlice.SURFACE))
                .bounds(6, 4, SLICE_WIDTH, 20).build());
    }

    private MapProjection projection() {
        return state.projection(0, 0, width, height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        LocalPlayer player = minecraft == null ? null : minecraft.player;
        if (player == null) {
            onClose();
            return;
        }
        Vec3 position = player.getPosition(partialTick);
        state.track(position.x, position.z);
        MapProjection projection = projection();
        ExplorationKey key = new ExplorationKey(dimension, slice);
        // A far view asks only for the regions near its center: the tiles of the disk show the other regions.
        ExplorationRequests.view(this, key, projection.regionsNearCenter(ExplorationRequestPayload.MAX_REGIONS));
        graphics.fill(0, 0, width, height, BACKGROUND);
        MapLabels labels = new MapLabels(LayerRenderer.markerAt(dimension, projection, MapViewKind.WORLD_MAP,
                layer -> true, mouseX, mouseY).map(LayerRenderer.Hit::key).orElse(null),
                selected == null ? Set.of() : Set.of(selected));
        MapView.render(graphics, key, projection, MapViewKind.WORLD_MAP, layer -> true, labels);
        if (state.showsEntities()) {
            // The waypoints, the names and the arrow draw after the heads and the item icons: they are in front.
            EntityMarkers.render(graphics, dimension, projection, MapViewKind.WORLD_MAP, partialTick, labels);
        }
        if (CartofoldClientConfig.WORLD_MAP_WAYPOINTS.get()) {
            WaypointMarkers.renderWorldMap(graphics, dimension, projection,
                    CartofoldClientConfig.WORLD_MAP_WAYPOINT_NAMES.get() ? labels : null, mouseX, mouseY);
        }
        labels.draw(graphics, font);
        if (player.level().dimension().equals(dimension)) {
            double[] playerPoint = projection.toScreen(position.x, position.z);
            MapShapes.drawArrow(graphics, (float) playerPoint[0], (float) playerPoint[1],
                    (float) MinimapLayout.arrowRotation(false, player.getViewYRot(partialTick)));
        }

        // The layout keeps space for the widest coordinates, so the help does not move with the mouse.
        FooterLayout.Result footer = FooterLayout.layout(width, height,
                font.width(Component.translatable("cartofold.worldmap.coordinates", WIDEST_COORDINATE,
                        WIDEST_COORDINATE)),
                Component.translatable("cartofold.worldmap.hint").getString(), font.lineHeight, font::width);
        double[] block = projection.toBlock(mouseX, mouseY);
        graphics.text(font, Component.translatable("cartofold.worldmap.coordinates",
                (int) Math.floor(block[0]), (int) Math.floor(block[1])), footer.coordinatesX(),
                footer.coordinatesY(), TEXT);
        // On a narrow screen, the buttons take the top: the title shows only between them.
        int free = width - SETTINGS_WIDTH * 2 - 10 - (6 + SLICE_WIDTH + 4 + SHARE_WIDTH) - 8;
        if (font.width(title) <= free) {
            graphics.centeredText(font, title, (6 + SLICE_WIDTH + 4 + SHARE_WIDTH + width - SETTINGS_WIDTH * 2
                    - 10) / 2, 6, TEXT);
        }
        for (FooterLayout.Line line : footer.hint()) {
            graphics.text(font, line.text(), line.x(), line.y(), HINT);
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (getChildAt(mouseX, mouseY).isEmpty()) {
            graphics.setComponentTooltipForNextFrame(font, LayerRenderer.tooltipAt(dimension, projection,
                    MapViewKind.WORLD_MAP, layer -> true, mouseX, mouseY), mouseX, mouseY);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // The map covers the whole screen.
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            Optional<LayerRenderer.Hit> hit = LayerRenderer.clickableMarkerAt(dimension, projection(),
                    MapViewKind.WORLD_MAP, layer -> true, mouseX, mouseY);
            if (hit.isPresent()) {
                ClientPacketDistributor.sendToServer(new MarkerClickPayload(hit.get().layer(), hit.get().marker().id()));
                return true;
            }
            dragging = true;
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && minecraft != null && minecraft.player != null) {
            MapProjection projection = projection();
            Optional<Waypoint> waypoint = CartofoldClientConfig.WORLD_MAP_WAYPOINTS.get()
                    ? WaypointMarkers.at(dimension, projection, mouseX, mouseY) : Optional.empty();
            if (waypoint.isPresent()) {
                minecraft.setScreen(WaypointScreen.edit(this, waypoint.get()));
            } else {
                double[] block = projection.toBlock(mouseX, mouseY);
                int blockX = (int) Math.floor(block[0]);
                int blockZ = (int) Math.floor(block[1]);
                minecraft.setScreen(WaypointScreen.add(this, dimension,
                        new BlockPos(blockX, surface(blockX, blockZ), blockZ)));
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            dragging = false;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging) {
            state.drag(dragX, dragY);
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        state.zoom(projection(), mouseX, mouseY, scrollY);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int keyCode = event.key();
        double step = Math.min(width, height) * KEY_MOVE;
        switch (keyCode) {
            case GLFW.GLFW_KEY_LEFT -> state.drag(step, 0);
            case GLFW.GLFW_KEY_RIGHT -> state.drag(-step, 0);
            case GLFW.GLFW_KEY_UP -> state.drag(0, step);
            case GLFW.GLFW_KEY_DOWN -> state.drag(0, -step);
            case GLFW.GLFW_KEY_PAGE_UP -> showSlice(nextBand(1));
            case GLFW.GLFW_KEY_PAGE_DOWN -> showSlice(nextBand(-1));
            case GLFW.GLFW_KEY_HOME -> showSlice(MapSlice.SURFACE);
            case GLFW.GLFW_KEY_SPACE -> {
                if (minecraft != null && minecraft.player != null
                        && minecraft.player.level().dimension().equals(dimension)) {
                    state.center(minecraft.player.getX(), minecraft.player.getZ());
                }
            }
            default -> {
                if (CartofoldClient.OPEN_MAP.matches(event)) {
                    onClose();
                    return true;
                }
                return super.keyPressed(event);
            }
        }
        return true;
    }

    /** The Y of the top block of a column in the slice of the map, from the exploration data, or the Y of the player. */
    private int surface(int blockX, int blockZ) {
        int fallback = minecraft == null || minecraft.player == null ? 64 : minecraft.player.getBlockY();
        return ClientExploration.get().region(new ExplorationKey(dimension, slice), RegionPos.ofBlock(blockX, blockZ))
                .filter(region -> region.sampled(blockX >> 4, blockZ >> 4) != MapRegion.NEVER)
                .map(region -> region.height(blockX, blockZ) + 1).orElse(fallback);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    @Override
    public void removed() {
        last = state;
        ExplorationRequests.close(this);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
