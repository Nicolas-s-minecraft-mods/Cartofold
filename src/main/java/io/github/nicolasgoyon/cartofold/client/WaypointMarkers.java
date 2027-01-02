package io.github.nicolasgoyon.cartofold.client;

import io.github.nicolasgoyon.cartofold.view.MapProjection;
import io.github.nicolasgoyon.cartofold.view.MarkerSizes;
import io.github.nicolasgoyon.cartofold.view.MinimapLayout;
import io.github.nicolasgoyon.cartofold.waypoint.Waypoint;
import io.github.nicolasgoyon.cartofold.waypoint.WaypointIcon;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.joml.Matrix3x2f;

/** Draws the waypoints of the player on the map views. */
public final class WaypointMarkers {
    private WaypointMarkers() {
    }

    /** The name that the views show for a waypoint. */
    public static Component name(Waypoint waypoint) {
        if (waypoint.name().isEmpty()) {
            return Component.translatable(waypoint.death() ? "cartofold.waypoint.death" : "cartofold.waypoint");
        }
        return Component.literal(waypoint.name());
    }

    /**
     * Draws the waypoints of a dimension on a minimap. A waypoint out of the minimap stays on its side.
     *
     * @param round true for a round minimap
     */
    public static void renderMinimap(GuiGraphicsExtractor graphics, ResourceKey<Level> dimension, MapProjection projection,
            boolean round) {
        for (Waypoint waypoint : ClientWaypoints.get().in(dimension)) {
            double[] point = projection.toScreen(waypoint.pos().getX() + 0.5, waypoint.pos().getZ() + 0.5);
            double limit = projection.width() / 2 - half(waypoint, true) - 1;
            double[] inside = MinimapLayout.keepInside(point[0] - projection.screenCenterX(),
                    point[1] - projection.screenCenterY(), limit, round);
            draw(graphics, waypoint, (float) (projection.screenCenterX() + inside[0]),
                    (float) (projection.screenCenterY() + inside[1]), true);
        }
    }

    /**
     * Draws the waypoints of a dimension on the map of the world.
     *
     * @param labels the names of the markers: the waypoints add their names to it, or null to show no name
     * @param mouseX the X of the mouse: the waypoint under the mouse always shows its name
     * @param mouseY the Y of the mouse
     */
    public static void renderWorldMap(GuiGraphicsExtractor graphics, ResourceKey<Level> dimension, MapProjection projection,
            @Nullable MapLabels labels, double mouseX, double mouseY) {
        for (Waypoint waypoint : ClientWaypoints.get().in(dimension)) {
            double[] point = projection.toScreen(waypoint.pos().getX() + 0.5, waypoint.pos().getZ() + 0.5);
            double half = half(waypoint, false);
            if (!projection.contains(point[0], point[1], half)) {
                continue;
            }
            draw(graphics, waypoint, (float) point[0], (float) point[1], false);
            if (labels != null && projection.contains(point[0], point[1])) {
                labels.add(name(waypoint), point[0], point[1] + half + 1,
                        Math.hypot(point[0] - mouseX, point[1] - mouseY) <= hit(waypoint));
            }
        }
    }

    /** Draws a waypoint at a point: its icon in its color, or its shape. */
    private static void draw(GuiGraphicsExtractor graphics, Waypoint waypoint, float x, float y, boolean minimap) {
        if (waypoint.icon() == WaypointIcon.NONE) {
            MapShapes.drawMarker(graphics, x, y, waypoint.color(), waypoint.death());
            return;
        }
        float half = (float) CartofoldClientConfig.markerSizes().waypointIcon(minimap, guiScale()) / 2;
        drawIcon(graphics, new Matrix3x2f(graphics.pose()).translate(x, y), waypoint.icon(), waypoint.color(), half, 1);
    }

    /**
     * Draws an icon at the origin of a matrix: the gray square, then the drawing in the color of the waypoint.
     *
     * @param color   the color of the waypoint, in RGB
     * @param half    the half of the side of the square
     * @param opacity the opacity, from 0 (invisible) to 1
     */
    static void drawIcon(GuiGraphicsExtractor graphics, Matrix3x2f matrix, WaypointIcon icon, int color, float half,
            float opacity) {
        int alpha = Math.round(opacity * 255) << 24;
        GuiMesh square = GuiMesh.clamped(graphics, WaypointIcon.BACKGROUND);
        square.texturedRectangle(matrix, -half, -half, half, half, alpha | 0xFFFFFF);
        square.submit();
        GuiMesh mesh = GuiMesh.clamped(graphics, icon.texture());
        mesh.texturedRectangle(matrix, -half, -half, half, half, alpha | (color & 0xFFFFFF));
        mesh.submit();
    }

    /** The distance from the center of a waypoint to its sides. */
    private static double half(Waypoint waypoint, boolean minimap) {
        MarkerSizes sizes = CartofoldClientConfig.markerSizes();
        return waypoint.icon() == WaypointIcon.NONE ? sizes.icon() / 2
                : sizes.waypointIcon(minimap, guiScale()) / 2;
    }

    /** The largest distance between the mouse and a waypoint of the map of the world for a click. */
    private static double hit(Waypoint waypoint) {
        return Math.max(CartofoldClientConfig.markerSizes().hit(), half(waypoint, false));
    }

    private static double guiScale() {
        return Minecraft.getInstance().getWindow().getGuiScale();
    }

    /** The waypoint of a dimension at a point of the map of the world, or empty. */
    public static Optional<Waypoint> at(ResourceKey<Level> dimension, MapProjection projection, double screenX,
            double screenY) {
        @Nullable
        Waypoint nearest = null;
        double best = Double.MAX_VALUE;
        for (Waypoint waypoint : ClientWaypoints.get().in(dimension)) {
            double[] point = projection.toScreen(waypoint.pos().getX() + 0.5, waypoint.pos().getZ() + 0.5);
            double distance = Math.hypot(point[0] - screenX, point[1] - screenY);
            if (distance <= best && distance <= hit(waypoint)) {
                best = distance;
                nearest = waypoint;
            }
        }
        return Optional.ofNullable(nearest);
    }
}
