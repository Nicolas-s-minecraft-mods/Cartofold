package io.github.nicolasgoyon.cartofold.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2f;

/** Shapes that the map views draw on the screen: the arrow of the player and the markers of the waypoints. */
public final class MapShapes {
    private static final int ARROW = 0xFFFFFFFF;
    private static final int ARROW_OUTLINE = 0xFF000000;

    private MapShapes() {
    }

    /** Draws the arrow of the player at a point, turned clockwise by an angle. With an angle of 0, it points to the top. */
    public static void drawArrow(GuiGraphicsExtractor graphics, float x, float y, float angle) {
        float scale = (float) CartofoldClientConfig.markerSizes().arrow();
        Matrix3x2f matrix = new Matrix3x2f(graphics.pose()).translate(x, y)
                .rotate(angle).scale(scale, scale);
        GuiMesh mesh = GuiMesh.colored(graphics);
        arrow(mesh, matrix, 1.6f, ARROW_OUTLINE);
        arrow(mesh, matrix, 1f, ARROW);
        mesh.submit();
    }

    private static void arrow(GuiMesh mesh, Matrix3x2f matrix, float grow, int color) {
        float tip = -5f * grow;
        float side = 3.5f * grow;
        float back = 4f * grow;
        float notch = 1.5f * grow;
        mesh.triangle(matrix, 0, tip, -side, back, 0, notch, color);
        mesh.triangle(matrix, 0, tip, 0, notch, side, back, color);
    }

    /**
     * Draws the marker of a waypoint at a point: a diamond, or a square for the waypoint of a death.
     *
     * @param color the color, in RGB
     */
    public static void drawMarker(GuiGraphicsExtractor graphics, float x, float y, int color, boolean death) {
        float scale = (float) CartofoldClientConfig.markerSizes().diamond();
        GuiMesh mesh = GuiMesh.colored(graphics);
        marker(mesh, new Matrix3x2f(graphics.pose()).translate(x, y).scale(scale, scale), color,
                death, 1);
        mesh.submit();
    }

    /**
     * Adds the marker of a waypoint at the origin of a matrix to a mesh.
     *
     * @param color   the color, in RGB
     * @param opacity the opacity, from 0 (invisible) to 1
     */
    static void marker(GuiMesh mesh, Matrix3x2f matrix, int color, boolean death, float opacity) {
        int alpha = Math.round(Math.clamp(opacity, 0, 1) * 255) << 24;
        Matrix3x2f turned = death ? matrix : new Matrix3x2f(matrix).rotate((float) (Math.PI / 4));
        // The outline is black: only its opacity changes.
        square(mesh, turned, 4f, alpha);
        square(mesh, turned, 2.8f, alpha | (color & 0xFFFFFF));
    }

    /** Draws the mark of a selected marker at a point: a white frame around the marker. */
    public static void drawSelection(GuiGraphicsExtractor graphics, float x, float y) {
        Matrix3x2f matrix = new Matrix3x2f(graphics.pose()).translate(x, y);
        GuiMesh mesh = GuiMesh.colored(graphics);
        float selection = (float) CartofoldClientConfig.markerSizes().selection();
        frame(mesh, matrix, selection, selection + 1.4f, ARROW_OUTLINE);
        frame(mesh, matrix, selection + 0.5f, selection + 0.9f, ARROW);
        mesh.submit();
    }

    /** Adds a square frame around the origin, between two half sizes. */
    private static void frame(GuiMesh mesh, Matrix3x2f matrix, float inner, float outer, int color) {
        rectangle(mesh, matrix, -outer, -outer, outer, -inner, color);
        rectangle(mesh, matrix, -outer, inner, outer, outer, color);
        rectangle(mesh, matrix, -outer, -inner, -inner, inner, color);
        rectangle(mesh, matrix, inner, -inner, outer, inner, color);
    }

    /** Adds a rectangle to a mesh. */
    static void rectangle(GuiMesh mesh, Matrix3x2f matrix, float minX, float minY, float maxX, float maxY,
            int color) {
        quad(mesh, matrix, new double[] {minX, minY}, new double[] {minX, maxY}, new double[] {maxX, maxY},
                new double[] {maxX, minY}, color);
    }

    private static void square(GuiMesh mesh, Matrix3x2f matrix, float half, int color) {
        mesh.quad(matrix, -half, -half, -half, half, half, half, half, -half, color);
    }

    /** Adds a quad of four points (in order around the quad) to a mesh. */
    static void quad(GuiMesh mesh, Matrix3x2f matrix, double[] a, double[] b, double[] c, double[] d,
            int color) {
        mesh.quad(matrix, (float) a[0], (float) a[1], (float) b[0], (float) b[1], (float) c[0], (float) c[1],
                (float) d[0], (float) d[1], color);
    }

    /** Adds a line with a width between two points to a mesh. */
    static void line(GuiMesh mesh, Matrix3x2f matrix, double[] from, double[] to, float width, int color) {
        double dx = to[0] - from[0];
        double dy = to[1] - from[1];
        double length = Math.hypot(dx, dy);
        if (length == 0) {
            return;
        }
        double nx = -dy / length * width / 2;
        double ny = dx / length * width / 2;
        quad(mesh, matrix, new double[] {from[0] + nx, from[1] + ny}, new double[] {to[0] + nx, to[1] + ny},
                new double[] {to[0] - nx, to[1] - ny}, new double[] {from[0] - nx, from[1] - ny}, color);
    }
}
