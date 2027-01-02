package io.github.nicolasgoyon.cartofold.client;

import io.github.nicolasgoyon.cartofold.api.LayerContent;
import io.github.nicolasgoyon.cartofold.api.LayerInfo;
import io.github.nicolasgoyon.cartofold.api.MapMarker;
import io.github.nicolasgoyon.cartofold.api.MapViewKind;
import io.github.nicolasgoyon.cartofold.view.HudLayout;
import io.github.nicolasgoyon.cartofold.waypoint.Waypoint;
import io.github.nicolasgoyon.cartofold.waypoint.WaypointIcon;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;
import org.joml.Matrix4f;

/**
 * The markers in the world (the HUD): a layer of the screen of the game. It shows the waypoints of the player and the
 * markers of the layers with the kind {@link MapViewKind#HUD} at their positions, with their icon, their name and their
 * distance (see {@link CartofoldClientConfig} for the settings).
 *
 * <p>The draw of the world gives the matrices of the camera. The layer of the screen then projects each marker on the
 * screen with these matrices. The layer draws the markers from the farthest to the nearest: a near marker is above a
 * far marker.
 */
public final class WorldHud {
    private static final int TEXT = 0xFFFFFF;
    /** The opacity of the background of a text, for an opacity of 1 of the markers. */
    private static final float BACKGROUND_OPACITY = 0.4f;
    /** The space around the screen where a marker still draws: a part of a marker on the side stays visible. */
    private static final double MARGIN = 32;
    /** The space between the text lines, in units of the screen. */
    private static final int LINE_SPACE = 2;

    private static final Matrix4f VIEW_PROJECTION = new Matrix4f();
    private static Vec3 camera = Vec3.ZERO;
    /** True when the draw of the world of this frame gave the matrices. */
    private static boolean captured;

    private WorldHud() {
    }

    /**
     * A marker to draw: a waypoint or a marker of a layer, with its distance limits.
     *
     * @param drawing     the icon of a waypoint, or {@link WaypointIcon#NONE}
     * @param minDistance the marker hides when it is nearer than this distance, in blocks
     * @param maxDistance the marker hides when it is farther than this distance, in blocks, or 0 for no limit
     */
    private record Marker(Component name, int color, @Nullable Identifier icon, boolean tinted,
            boolean death, WaypointIcon drawing, int minDistance, int maxDistance) {
        /** The distance from the center of the marker to its sides, in units of the screen. */
        int half() {
            return drawing == WaypointIcon.NONE ? LayerRenderer.ICON_SIZE / 2 : WaypointIcon.TEXTURE_SIDE / 2;
        }
    }

    /** A marker on the screen, with its matrix and its text lines. */
    private record Placed(Marker marker, Matrix3x2f matrix, List<Component> lines) {
    }

    /** Keeps the matrices and the position of the camera, at the end of the draw of the world. */
    public static void capture(RenderLevelStageEvent.AfterLevel event) {
        CameraRenderState state = event.getLevelRenderState().cameraRenderState;
        VIEW_PROJECTION.set(state.projectionMatrix).mul(event.getModelViewMatrix());
        camera = state.pos;
        captured = true;
    }

    /** Draws the markers, if the settings show them. */
    public static void render(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        boolean ready = captured;
        captured = false;
        Minecraft minecraft = Minecraft.getInstance();
        if (!ready || minecraft.player == null || minecraft.level == null || minecraft.options.hideGui
                || !CartofoldClientConfig.HUD.get()) {
            return;
        }
        List<HudLayout.Point<Marker>> points = HudLayout.select(points(minecraft.level.dimension()),
                Marker::minDistance, Marker::maxDistance);
        List<Placed> placed = place(graphics, points);
        if (placed.isEmpty()) {
            return;
        }
        float opacity = CartofoldClientConfig.HUD_OPACITY.get() / 100f;
        for (Placed entry : placed) {
            draw(graphics, minecraft.font, entry, opacity);
        }
    }

    /** The markers in front of the camera, with their matrix, from the farthest to the nearest. */
    private static List<Placed> place(GuiGraphicsExtractor graphics, List<HudLayout.Point<Marker>> points) {
        double height = CartofoldClientConfig.HUD_HEIGHT.get();
        float scale = CartofoldClientConfig.HUD_SCALE.get().floatValue();
        boolean names = CartofoldClientConfig.HUD_NAMES.get();
        boolean distances = CartofoldClientConfig.HUD_DISTANCES.get();
        int width = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();
        List<Placed> placed = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            HudLayout.Point<Marker> point = points.get(i);
            double[] screen = HudLayout.toScreen(VIEW_PROJECTION, camera.x, camera.y, camera.z, point.x(),
                    point.y() + height, point.z(), width, screenHeight);
            if (screen == null || !HudLayout.onScreen(screen, width, screenHeight, MARGIN * scale)) {
                continue;
            }
            Matrix3x2f matrix = new Matrix3x2f(graphics.pose()).translate((float) screen[0], (float) screen[1])
                    .scale(scale, scale);
            List<Component> lines = new ArrayList<>(2);
            if (names) {
                lines.add(point.value().name());
            }
            if (distances) {
                lines.add(Component.translatable("cartofold.hud.distance", HudLayout.distanceText(point.distance())));
            }
            placed.add(new Placed(point.value(), matrix, lines));
        }
        return placed;
    }

    /** Draws a marker: its shape or its icon, then the backgrounds of its texts and its texts. */
    private static void draw(GuiGraphicsExtractor graphics, Font font, Placed entry, float opacity) {
        int background = Math.round(BACKGROUND_OPACITY * opacity * 255) << 24;
        int alpha = Math.round(opacity * 255) << 24;
        Identifier icon = entry.marker().icon();
        if (icon != null) {
            int color = alpha | (entry.marker().tinted() ? entry.marker().color() & 0xFFFFFF : TEXT);
            float half = LayerRenderer.ICON_SIZE / 2f;
            GuiMesh mesh = GuiMesh.textured(graphics, icon);
            mesh.texturedRectangle(entry.matrix(), -half, -half, half, half, color);
            mesh.submit();
        }
        WaypointIcon drawing = entry.marker().drawing();
        if (drawing != WaypointIcon.NONE) {
            WaypointMarkers.drawIcon(graphics, entry.matrix(), drawing, entry.marker().color(), entry.marker().half(),
                    opacity);
        }
        GuiMesh shapes = GuiMesh.colored(graphics);
        if (icon == null && drawing == WaypointIcon.NONE) {
            MapShapes.marker(shapes, entry.matrix(), entry.marker().color(), entry.marker().death(), opacity);
        }
        int y = entry.marker().half() + LINE_SPACE;
        for (Component line : entry.lines()) {
            int width = font.width(line);
            int left = -width / 2;
            MapShapes.rectangle(shapes, entry.matrix(), left - 2, y - 1, left + width + 1, y + font.lineHeight,
                    background);
            y += font.lineHeight + LINE_SPACE;
        }
        shapes.submit();
        int color = (Math.max(Math.round(opacity * 255), 0x10) << 24) | TEXT;
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.set(entry.matrix());
        y = entry.marker().half() + LINE_SPACE;
        for (Component line : entry.lines()) {
            graphics.text(font, line, -font.width(line) / 2, y, color, false);
            y += font.lineHeight + LINE_SPACE;
        }
        pose.popMatrix();
    }

    /** The points of the waypoints and of the markers of a dimension, with their distance to the camera. */
    private static List<HudLayout.Point<Marker>> points(ResourceKey<Level> dimension) {
        List<HudLayout.Point<Marker>> points = new ArrayList<>();
        int min = CartofoldClientConfig.HUD_MIN_DISTANCE.get();
        int max = CartofoldClientConfig.HUD_MAX_DISTANCE.get();
        if (CartofoldClientConfig.HUD_WAYPOINTS.get()) {
            for (Waypoint waypoint : ClientWaypoints.get().in(dimension)) {
                points.add(point(new Marker(WaypointMarkers.name(waypoint), waypoint.color(), null, false,
                        waypoint.death(), waypoint.icon(), waypoint.minDistance(min), waypoint.maxDistance(max)), waypoint.pos()));
            }
        }
        List<? extends String> hidden = CartofoldClientConfig.HUD_HIDDEN_LAYERS.get();
        for (LayerContent content : ClientLayers.get().contents()) {
            LayerInfo info = content.info();
            if (!LayerRenderer.visible(info, MapViewKind.HUD) || hidden.contains(info.id().toString())) {
                continue;
            }
            Predicate<BlockPos> explored = info.onlyExplored() ? LayerRenderer.exploredBlocks(dimension) : pos -> true;
            for (MapMarker marker : content.markers()) {
                if (marker.dimension().equals(dimension) && explored.test(marker.pos())) {
                    points.add(point(new Marker(marker.name(), marker.color(), marker.icon().orElse(null),
                            marker.tinted(), false, WaypointIcon.NONE, min, max), marker.pos()));
                }
            }
        }
        return points;
    }

    private static HudLayout.Point<Marker> point(Marker marker, BlockPos pos) {
        return HudLayout.Point.of(marker, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, camera.x, camera.y,
                camera.z);
    }
}
