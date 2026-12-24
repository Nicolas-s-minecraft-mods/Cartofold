package io.github.nicolasgoyon.cartofold.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fc;
import org.joml.Vector2f;

/**
 * The polygons of one draw on the screen: colored polygons, or textured polygons with one texture. Each polygon is
 * convex. The points are in units of the screen, through a 2D pose.
 *
 * <ul>
 *   <li>Add the polygons, then call {@link #submit}. The screen draws the mesh in the order of the submits, with the
 *       scissor of the time of the submit.</li>
 *   <li>A clip (see {@link #clip}) cuts all the polygons of all the meshes at a convex polygon. The round minimap uses
 *       a clip.</li>
 * </ul>
 *
 * <p>Use this class on the render thread only.
 */
public final class GuiMesh {
    /** The values of a vertex: X, Y, U and V. */
    private static final int STRIDE = 4;
    /** The convex polygon that cuts the polygons, as X and Y pairs in units of the screen, or null. */
    @Nullable
    private static float[] clip;

    private final GuiGraphicsExtractor graphics;
    private final RenderPipeline pipeline;
    private final TextureSetup textures;
    private final boolean textured;
    private final FloatArrayList vertices = new FloatArrayList();
    private final IntArrayList colors = new IntArrayList();
    private final Vector2f point = new Vector2f();
    private float minX = Float.MAX_VALUE;
    private float minY = Float.MAX_VALUE;
    private float maxX = -Float.MAX_VALUE;
    private float maxY = -Float.MAX_VALUE;

    private GuiMesh(GuiGraphicsExtractor graphics, RenderPipeline pipeline, TextureSetup textures, boolean textured) {
        this.graphics = graphics;
        this.pipeline = pipeline;
        this.textures = textures;
        this.textured = textured;
    }

    /** A mesh of colored polygons. */
    public static GuiMesh colored(GuiGraphicsExtractor graphics) {
        return new GuiMesh(graphics, RenderPipelines.GUI, TextureSetup.noTexture(), false);
    }

    /** A mesh of polygons with a texture, with the sampler of the texture. */
    public static GuiMesh textured(GuiGraphicsExtractor graphics, Identifier texture) {
        AbstractTexture found = Minecraft.getInstance().getTextureManager().getTexture(texture);
        return textured(graphics, found, found.getSampler());
    }

    /**
     * A mesh of polygons with a texture that clamps its coordinates to the edge, with no blur. With a repeat, a pixel
     * at the edge of a tile can take the color of the opposite edge when a unit of the screen is not a whole number of
     * pixels (GUI scale 3).
     */
    public static GuiMesh clamped(GuiGraphicsExtractor graphics, Identifier texture) {
        AbstractTexture found = Minecraft.getInstance().getTextureManager().getTexture(texture);
        return textured(graphics, found, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
    }

    private static GuiMesh textured(GuiGraphicsExtractor graphics, AbstractTexture texture, GpuSampler sampler) {
        return new GuiMesh(graphics, RenderPipelines.GUI_TEXTURED,
                TextureSetup.singleTexture(texture.getTextureView(), sampler), true);
    }

    /**
     * Sets the clip of all the meshes: a convex polygon, as X and Y pairs in units of the screen. Call this method
     * again with null after the draws.
     */
    public static void clip(@Nullable float[] polygon) {
        clip = polygon == null ? null : polygon.clone();
    }

    /**
     * True if a square around a point is all in the clip, or if no clip is set. A draw that the clip cannot cut (for
     * example an item) uses this test.
     *
     * @param half the half side of the square, in units of the screen
     */
    public static boolean inClip(float x, float y, float half) {
        if (clip == null) {
            return true;
        }
        float[] square = {x - half, y - half, 0, 0, x - half, y + half, 0, 0, x + half, y + half, 0, 0, x + half,
                y - half, 0, 0};
        float[] inside = cut(square, clip);
        if (inside.length != square.length) {
            return false;
        }
        for (int i = 0; i < square.length; i++) {
            if (Math.abs(inside[i] - square[i]) > 1e-3f) {
                return false;
            }
        }
        return true;
    }

    /** True if the mesh has no polygon. */
    public boolean isEmpty() {
        return colors.isEmpty();
    }

    /** Adds a colored triangle. */
    public void triangle(Matrix3x2fc pose, float x0, float y0, float x1, float y1, float x2, float y2, int color) {
        polygon(pose, new float[] {x0, y0, 0, 0, x1, y1, 0, 0, x2, y2, 0, 0}, color);
    }

    /** Adds a colored quad of four points, in order around the quad. */
    public void quad(Matrix3x2fc pose, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
            int color) {
        polygon(pose, new float[] {x0, y0, 0, 0, x1, y1, 0, 0, x2, y2, 0, 0, x3, y3, 0, 0}, color);
    }

    /** Adds a rectangle with the whole texture. */
    public void texturedRectangle(Matrix3x2fc pose, float minX, float minY, float maxX, float maxY, int color) {
        texturedRectangle(pose, minX, minY, maxX, maxY, 0, 0, 1, 1, color);
    }

    /** Adds a rectangle with a part of the texture. */
    public void texturedRectangle(Matrix3x2fc pose, float minX, float minY, float maxX, float maxY, float u0,
            float v0, float u1, float v1, int color) {
        polygon(pose, new float[] {minX, minY, u0, v0, minX, maxY, u0, v1, maxX, maxY, u1, v1, maxX, minY, u1, v0},
                color);
    }

    /**
     * Adds a convex polygon.
     *
     * @param points the points in order around the polygon: X, Y, U and V for each point. U and V are for a textured
     *               mesh only.
     * @param color  the color, in ARGB. A textured mesh multiplies the texture by the color.
     */
    public void polygon(Matrix3x2fc pose, float[] points, int color) {
        float[] screen = new float[points.length];
        for (int i = 0; i < points.length; i += STRIDE) {
            pose.transformPosition(points[i], points[i + 1], point);
            screen[i] = point.x;
            screen[i + 1] = point.y;
            screen[i + 2] = points[i + 2];
            screen[i + 3] = points[i + 3];
        }
        if (clip != null) {
            screen = cut(screen, clip);
        }
        int count = screen.length / STRIDE;
        if (count < 3) {
            return;
        }
        // The screen draws quads. A fan of quads covers a convex polygon. The last quad of an odd number of points is a
        // triangle: its last point is twice in the quad.
        for (int first = 1; first + 1 < count; first += 2) {
            add(screen, 0, color);
            add(screen, first, color);
            add(screen, first + 1, color);
            add(screen, Math.min(first + 2, count - 1), color);
        }
    }

    private void add(float[] screen, int index, int color) {
        int offset = index * STRIDE;
        float x = screen[offset];
        float y = screen[offset + 1];
        vertices.add(x);
        vertices.add(y);
        vertices.add(screen[offset + 2]);
        vertices.add(screen[offset + 3]);
        colors.add(color);
        minX = Math.min(minX, x);
        minY = Math.min(minY, y);
        maxX = Math.max(maxX, x);
        maxY = Math.max(maxY, y);
    }

    /**
     * Cuts a convex polygon at a convex clip polygon (the Sutherland-Hodgman algorithm). The values of the new points
     * come from a linear interpolation.
     *
     * @param polygon the polygon: X, Y, U and V for each point
     * @param clip    the clip polygon: X and Y for each point
     * @return the part of the polygon in the clip polygon, with the same values for each point
     */
    static float[] cut(float[] polygon, float[] clip) {
        int clipCount = clip.length / 2;
        double area = 0;
        for (int i = 0; i < clipCount; i++) {
            int next = (i + 1) % clipCount;
            area += (double) clip[i * 2] * clip[next * 2 + 1] - (double) clip[next * 2] * clip[i * 2 + 1];
        }
        double orientation = Math.signum(area);
        float[] result = polygon;
        for (int i = 0; i < clipCount && result.length > 0; i++) {
            int next = (i + 1) % clipCount;
            float ax = clip[i * 2];
            float ay = clip[i * 2 + 1];
            float bx = clip[next * 2];
            float by = clip[next * 2 + 1];
            result = cutAtEdge(result, ax, ay, bx, by, orientation);
        }
        return result;
    }

    private static float[] cutAtEdge(float[] polygon, float ax, float ay, float bx, float by, double orientation) {
        int count = polygon.length / STRIDE;
        FloatArrayList out = new FloatArrayList(polygon.length + STRIDE * 2);
        for (int i = 0; i < count; i++) {
            int current = i * STRIDE;
            int previous = ((i + count - 1) % count) * STRIDE;
            double currentSide = side(polygon, current, ax, ay, bx, by) * orientation;
            double previousSide = side(polygon, previous, ax, ay, bx, by) * orientation;
            if (currentSide >= 0) {
                if (previousSide < 0) {
                    interpolate(out, polygon, previous, current, previousSide / (previousSide - currentSide));
                }
                out.addElements(out.size(), polygon, current, STRIDE);
            } else if (previousSide >= 0) {
                interpolate(out, polygon, previous, current, previousSide / (previousSide - currentSide));
            }
        }
        return out.toFloatArray();
    }

    /** The side of a point of a polygon from an edge: positive on the left, negative on the right. */
    private static double side(float[] polygon, int offset, float ax, float ay, float bx, float by) {
        return (double) (bx - ax) * (polygon[offset + 1] - ay) - (double) (by - ay) * (polygon[offset] - ax);
    }

    private static void interpolate(FloatArrayList out, float[] polygon, int from, int to, double fraction) {
        for (int k = 0; k < STRIDE; k++) {
            out.add((float) (polygon[from + k] + (polygon[to + k] - polygon[from + k]) * fraction));
        }
    }

    /** Sends the mesh to the screen, if it has polygons. */
    public void submit() {
        if (isEmpty()) {
            return;
        }
        int left = (int) Math.floor(minX);
        int top = (int) Math.floor(minY);
        ScreenRectangle area = new ScreenRectangle(left, top, Math.max(1, (int) Math.ceil(maxX) - left),
                Math.max(1, (int) Math.ceil(maxY) - top));
        ScreenRectangle scissor = graphics.peekScissorStack();
        ScreenRectangle bounds = scissor == null ? area : scissor.intersection(area);
        if (bounds == null) {
            return;
        }
        graphics.submitGuiElementRenderState(new State(pipeline, textures, textured, vertices.toFloatArray(),
                colors.toIntArray(), scissor, bounds));
    }

    /** The state of a mesh for the screen. */
    private static final class State implements GuiElementRenderState {
        private final RenderPipeline pipeline;
        private final TextureSetup textures;
        private final boolean textured;
        private final float[] vertices;
        private final int[] colors;
        @Nullable
        private final ScreenRectangle scissor;
        private final ScreenRectangle bounds;

        State(RenderPipeline pipeline, TextureSetup textures, boolean textured, float[] vertices, int[] colors,
                @Nullable ScreenRectangle scissor, ScreenRectangle bounds) {
            this.pipeline = pipeline;
            this.textures = textures;
            this.textured = textured;
            this.vertices = vertices;
            this.colors = colors;
            this.scissor = scissor;
            this.bounds = bounds;
        }

        @Override
        public void buildVertices(VertexConsumer consumer) {
            for (int i = 0; i < colors.length; i++) {
                int offset = i * STRIDE;
                consumer.addVertex(vertices[offset], vertices[offset + 1], 0);
                if (textured) {
                    consumer.setUv(vertices[offset + 2], vertices[offset + 3]);
                }
                consumer.setColor(colors[i]);
            }
        }

        @Override
        public RenderPipeline pipeline() {
            return pipeline;
        }

        @Override
        public TextureSetup textureSetup() {
            return textures;
        }

        @Override
        @Nullable
        public ScreenRectangle scissorArea() {
            return scissor;
        }

        @Override
        public ScreenRectangle bounds() {
            return bounds;
        }
    }
}
