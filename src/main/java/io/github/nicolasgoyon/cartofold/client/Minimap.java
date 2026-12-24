package io.github.nicolasgoyon.cartofold.client;

import io.github.nicolasgoyon.cartofold.api.MapViewKind;
import io.github.nicolasgoyon.cartofold.data.ExplorationKey;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import io.github.nicolasgoyon.cartofold.view.MapProjection;
import io.github.nicolasgoyon.cartofold.view.MinimapLayout;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2f;

/**
 * The minimap: a layer of the screen of the game. It shows the map around the player, the north, the arrow of the
 * player and the coordinates (see {@link CartofoldClientConfig} for the settings). The waypoints, the arrow and the
 * north are in front of the markers of the entities. The round minimap cuts the map, the layers and the markers at its
 * circle (see {@link GuiMesh#clip}).
 */
public final class Minimap {
    private static final int BACKGROUND = 0xFF101010;
    private static final int BORDER = 0xFF404040;
    private static final int NORTH = 0xFFFF5555;
    private static final int SEGMENTS = 64;

    private Minimap() {
    }

    /** Draws the minimap, if the settings show it. */
    public static void render(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || minecraft.options.hideGui
                || !CartofoldClientConfig.MINIMAP.get()) {
            return;
        }
        Font font = minecraft.font;
        boolean round = CartofoldClientConfig.MINIMAP_SHAPE.get() == CartofoldClientConfig.Shape.ROUND;
        boolean rotate = CartofoldClientConfig.MINIMAP_ROTATE.get();
        boolean coordinates = CartofoldClientConfig.MINIMAP_COORDINATES.get();
        MinimapLayout.Corner corner = CartofoldClientConfig.MINIMAP_CORNER.get();
        int size = CartofoldClientConfig.MINIMAP_SIZE.get();
        int textHeight = coordinates ? font.lineHeight + 2 : 0;
        int[] position = MinimapLayout.position(corner, size, graphics.guiWidth(), graphics.guiHeight(), textHeight);
        int x = position[0];
        int y = position[1];
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        float yaw = player.getViewYRot(partialTick);
        // The position of this frame: the map, the layers and the waypoints move together between two ticks.
        Vec3 eye = player.getPosition(partialTick);
        MapProjection projection = new MapProjection(x, y, size, size, eye.x, eye.z,
                MinimapSpeed.scale(),
                MinimapLayout.mapRotation(rotate, yaw));
        float centerX = x + size / 2f;
        float centerY = y + size / 2f;
        float radius = size / 2f;

        if (round) {
            fillDisc(graphics, centerX, centerY, radius + 1, BORDER);
            fillDisc(graphics, centerX, centerY, radius, BACKGROUND);
            GuiMesh.clip(circle(centerX, centerY, radius));
        } else {
            graphics.fill(x - 1, y - 1, x + size + 1, y + size + 1, BORDER);
            graphics.fill(x, y, x + size, y + size, BACKGROUND);
        }
        try {
            ExplorationKey slice = MapSlices.key(player);
            // The minimap requests the regions that it shows: a minimap zoomed out by the speed shows more than the
            // regions near the player. A band of caves also needs the regions near the player.
            List<RegionPos> regions = new ArrayList<>(projection.regions());
            if (!slice.slice().surface()) {
                for (RegionPos pos : ExplorationRequests.regionsNear(player.getBlockX(), player.getBlockZ())) {
                    if (!regions.contains(pos)) {
                        regions.add(pos);
                    }
                }
            }
            ExplorationRequests.view(Minimap.class, slice, regions);
            MapView.render(graphics, slice, projection, MapViewKind.MINIMAP, layer -> true, null);
            EntityMarkers.render(graphics, minecraft.level.dimension(), projection, MapViewKind.MINIMAP, partialTick,
                    null);
            // The waypoints, the arrow and the north are in front of the heads and of the item icons.
            if (CartofoldClientConfig.MINIMAP_WAYPOINTS.get()) {
                WaypointMarkers.renderMinimap(graphics, minecraft.level.dimension(), projection, round);
            }
        } finally {
            GuiMesh.clip(null);
        }

        MapShapes.drawArrow(graphics, centerX, centerY, (float) MinimapLayout.arrowRotation(rotate, yaw));
        drawNorth(graphics, font, projection, centerX, centerY, radius, round);
        if (coordinates) {
            ExplorationKey slice = MapSlices.key(player);
            Component text = slice.slice().surface() ? Component.literal(player.getBlockX() + ", "
                    + player.getBlockY() + ", " + player.getBlockZ()) : Component.translatable(
                            "cartofold.minimap.caves", player.getBlockX() + ", " + player.getBlockY() + ", "
                    + player.getBlockZ());
            graphics.centeredText(font, text, (int) centerX, y + size + 3, 0xFFFFFFFF);
        }
    }

    /** The position on the side of the minimap in a direction from the center. */
    private static float[] edge(float centerX, float centerY, float radius, double angle, boolean round) {
        double dx = Math.sin(angle);
        double dy = -Math.cos(angle);
        double reach = round ? radius : radius / Math.max(Math.abs(dx), Math.abs(dy));
        return new float[] {(float) (centerX + dx * reach), (float) (centerY + dy * reach)};
    }

    private static void drawNorth(
            GuiGraphicsExtractor graphics, Font font, MapProjection projection, float centerX, float centerY, float radius,
            boolean round) {
        float[] point = edge(centerX, centerY, radius - 5, projection.rotation(), round);
        graphics.centeredText(font, "N", Math.round(point[0]), Math.round(point[1] - font.lineHeight / 2f),
                NORTH);
    }

    private static void fillDisc(GuiGraphicsExtractor graphics, float centerX, float centerY, float radius,
            int color) {
        GuiMesh mesh = GuiMesh.colored(graphics);
        float[] circle = circle(centerX, centerY, radius);
        float[] points = new float[circle.length * 2];
        for (int i = 0; i < SEGMENTS; i++) {
            points[i * 4] = circle[i * 2];
            points[i * 4 + 1] = circle[i * 2 + 1];
        }
        mesh.polygon(new Matrix3x2f(graphics.pose()), points, color);
        mesh.submit();
    }

    /** The points of the circle of the round minimap, as X and Y pairs in units of the screen. */
    private static float[] circle(float centerX, float centerY, float radius) {
        float[] points = new float[SEGMENTS * 2];
        for (int i = 0; i < SEGMENTS; i++) {
            float[] point = edge(centerX, centerY, radius, 2 * Math.PI * i / SEGMENTS, true);
            points[i * 2] = point[0];
            points[i * 2 + 1] = point[1];
        }
        return points;
    }
}
