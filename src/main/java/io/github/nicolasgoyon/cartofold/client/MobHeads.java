package io.github.nicolasgoyon.cartofold.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.nicolasgoyon.cartofold.Cartofold;
import io.github.nicolasgoyon.cartofold.view.MarkerIcons;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import org.joml.Matrix3x2f;
import org.joml.Vector3f;

/**
 * The heads of the mobs on the maps. The head comes from the model of the entity and from its texture, so the mobs of
 * the other mods also show their heads. The search for the head uses these steps, in this order:
 *
 * <ol>
 *   <li>The interface {@link HeadedModel}.
 *   <li>A part with the name {@code head} in the part tree of the model, or a field {@code head} of the model.
 *   <li>A part with a name that contains {@code head}, for example {@code center_head}. Of two such parts, the part
 *       with the largest skull.
 *   <li>A part or a field with the name {@code body}: the mobs that are only a head, for example the ghast, the squid,
 *       the strider and the bee.
 *   <li>The whole model, seen from the front, for example the slime and the silverfish.
 * </ol>
 *
 * <p>A fish ({@link AbstractFish}) shows its whole model from the side, with its face to the left. A tropical fish also
 * has the colors of its body and of its pattern.
 *
 * <p>When the head is a field of the model, the fields next to the head with the same pivot and with the name of a
 * piece of a head (see {@link MarkerIcons#isHeadPiece}) go with the head, for example the ears of the rabbit. The size of a head is the
 * size of its skull (see {@link MarkerIcons#skull}). The size of a whole model is the size of all its boxes. The head
 * has no frame: a thin outline follows the shape of the head, with its ears, horns and hats. A cache keeps the head
 * and its box for each model. A model with no parts gives no head: the entity then shows as a dot.
 *
 * <p>The draw is a front view of the head (a side view for a fish) with no perspective. The faces of the boxes that look at the screen become
 * textured quads, from the farthest to the nearest (see {@link GuiMesh}). The round minimap can thus cut a head at its
 * circle.
 */
final class MobHeads {
    /** The color that keeps the colors of the texture. */
    private static final int WHITE = 0xFFFFFFFF;
    private static final String BODY = "body";

    /**
     * A head of a model, with the center and the size of its box in units of blocks.
     *
     * @param parts the parts to draw
     * @param all   the parts to draw and all their children: the draw puts them in their pose of rest
     * @param side  true for a view from the side, false for a view from the front
     */
    private record Head(List<ModelPart> parts, List<ModelPart> all, float centerX, float centerY, float centerZ,
            float size, boolean side) {
    }

    private static final Map<EntityModel<?>, Optional<Head>> CACHE = new WeakHashMap<>();
    /** The heads of the two shapes of the tropical fish: the model of its renderer is the shape of the last draw. */
    private static final Map<TropicalFish.Base, Optional<Head>> TROPICAL_FISH = new EnumMap<>(TropicalFish.Base.class);

    private MobHeads() {
    }

    /** True if the model of an entity has a head to draw. */
    static boolean has(Entity entity) {
        return head(entity).isPresent();
    }

    /**
     * Draws the head of an entity with its outline, centered on a point of the screen. The outline is the head in one
     * color at each offset, under the head.
     *
     * @param side    the side of the skull of the head, in units of the screen
     * @param offsets the offsets of the copies of the outline (see {@link MarkerIcons#outlineOffsets})
     * @param outline the color of the outline, as ARGB
     * @return false if the entity has no head
     */
    static boolean draw(GuiGraphicsExtractor graphics, Entity entity, float x, float y, float side, float[][] offsets,
            int outline) {
        Optional<Head> found = head(entity);
        if (found.isEmpty()) {
            return false;
        }
        Head head = found.get();
        Identifier texture = texture(entity);
        if (texture == null) {
            return false;
        }
        float scale = MarkerIcons.fitScale(head.size(), head.size(), side);
        List<Face> faces = faces(head, scale);
        TropicalFish tropical = entity instanceof TropicalFish fish ? fish : null;
        int color = tropical != null ? tropical.getBaseColor().getTextureDiffuseColor() : WHITE;
        GuiMesh mesh = GuiMesh.textured(graphics, texture);
        Matrix3x2f matrix = new Matrix3x2f(graphics.pose());
        for (float[] offset : offsets) {
            for (Face face : faces) {
                face.add(mesh, matrix, x + offset[0], y + offset[1], outline);
            }
        }
        GuiMesh pattern = tropical == null ? null
                : GuiMesh.textured(graphics, patternTexture(tropical.getPattern()));
        if (pattern != null) {
            // The pattern can have fins where the texture of the body is empty: the two textures make the outline.
            GuiMesh border = GuiMesh.textured(graphics, patternTexture(tropical.getPattern()));
            for (float[] offset : offsets) {
                for (Face face : faces) {
                    face.add(border, matrix, x + offset[0], y + offset[1], outline);
                }
            }
            border.submit();
        }
        for (Face face : faces) {
            face.add(mesh, matrix, x, y, color);
        }
        mesh.submit();
        if (pattern != null) {
            for (Face face : faces) {
                face.add(pattern, matrix, x, y, tropical.getPatternColor().getTextureDiffuseColor());
            }
            pattern.submit();
        }
        return true;
    }

    /** The texture of a pattern of the tropical fish: the patterns of each shape have the numbers 1 to 6. */
    private static Identifier patternTexture(TropicalFish.Pattern pattern) {
        String shape = pattern.base() == TropicalFish.Base.SMALL ? "a" : "b";
        int number = (pattern.getPackedId() >> 8) + 1;
        return Identifier.withDefaultNamespace(
                "textures/entity/fish/tropical_" + shape + "_pattern_" + number + ".png");
    }

    /**
     * The faces of a head that look at the screen, from the farthest to the nearest. The points are in units of the
     * screen, from the center of the head.
     */
    private static List<Face> faces(Head head, float scale) {
        List<PartPose> saved = new ArrayList<>(head.all().size());
        for (ModelPart part : head.all()) {
            saved.add(part.storePose());
            part.resetPose();
        }
        FaceCollector collector = new FaceCollector(head.side());
        try {
            PoseStack pose = new PoseStack();
            // The same transformation as an entity in the inventory: the face of the model looks at the screen.
            pose.scale(scale, scale, -scale);
            if (head.side()) {
                // The face of the model looks at the left of the screen.
                pose.mulPose(Axis.YP.rotationDegrees(90));
            }
            pose.translate(-head.centerX(), -head.centerY(), -head.centerZ());
            for (ModelPart part : head.parts()) {
                part.render(pose, collector, 0, 0, WHITE);
            }
        } finally {
            for (int i = 0; i < saved.size(); i++) {
                head.all().get(i).loadPose(saved.get(i));
            }
        }
        List<Face> faces = new ArrayList<>(collector.faces);
        faces.sort(Comparator.comparingDouble(Face::depth));
        return faces;
    }

    /** A face of a box that looks at the screen. */
    private static final class Face {
        /** The four points: X, Y, U and V for each point, in units of the screen. */
        private final float[] points;
        /** The mean depth of the points: a larger depth is nearer to the screen. */
        private final float depth;

        Face(float[] points, float depth) {
            this.points = points;
            this.depth = depth;
        }

        float depth() {
            return depth;
        }

        void add(GuiMesh mesh, Matrix3x2f matrix, float x, float y, int color) {
            float[] moved = points.clone();
            for (int i = 0; i < moved.length; i += 4) {
                moved[i] += x;
                moved[i + 1] += y;
            }
            mesh.polygon(matrix, moved, color);
        }
    }

    /** A buffer that keeps the faces of the boxes that look at the screen. */
    private static final class FaceCollector implements VertexConsumer {
        final List<Face> faces = new ArrayList<>();
        private final float[] points = new float[16];
        private float depth;
        private float normalZ;
        private int count;
        /**
         * True to keep also the faces that look away from the screen. A flat box, for example the tail of a fish, can
         * have a texture on only one of its two faces.
         */
        private final boolean bothSides;

        FaceCollector(boolean bothSides) {
            this.bothSides = bothSides;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlayCoords,
                int lightCoords, float nx, float ny, float nz) {
            int offset = count * 4;
            points[offset] = x;
            points[offset + 1] = y;
            points[offset + 2] = u;
            points[offset + 3] = v;
            depth += z;
            normalZ = nz;
            count++;
            if (count == 4) {
                // A face seen from its side does not show.
                if (normalZ > 1e-4f || (bothSides && normalZ < -1e-4f)) {
                    faces.add(new Face(normalZ > 0 ? points.clone() : reversed(points), depth / 4));
                }
                count = 0;
                depth = 0;
            }
        }

        /** The points in the opposite order: the game draws only the faces that turn to the screen. */
        private static float[] reversed(float[] points) {
            float[] reversed = new float[points.length];
            for (int i = 0; i < points.length; i += 4) {
                System.arraycopy(points, i, reversed, points.length - 4 - i, 4);
            }
            return reversed;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int color) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Nullable
    private static Identifier texture(Entity entity) {
        try {
            EntityRenderer renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
            if (!(renderer instanceof LivingEntityRenderer living)) {
                return null;
            }
            EntityRenderState state = renderer.createRenderState(entity, 1.0f);
            return living.getTextureLocation((LivingEntityRenderState) state);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Optional<Head> head(Entity entity) {
        if (entity instanceof TropicalFish fish) {
            return TROPICAL_FISH.computeIfAbsent(fish.getPattern().base(), MobHeads::tropicalFish);
        }
        EntityRenderer<?, ?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
        if (!(renderer instanceof LivingEntityRenderer<?, ?, ?> living)) {
            return Optional.empty();
        }
        EntityModel<?> model = living.getModel();
        return CACHE.computeIfAbsent(model,
                entity instanceof AbstractFish ? found -> box(List.of(found.root()), View.SIDE) : MobHeads::find);
    }

    private static Optional<Head> tropicalFish(TropicalFish.Base base) {
        ModelPart root = Minecraft.getInstance().getEntityModels().bakeLayer(
                base == TropicalFish.Base.SMALL ? ModelLayers.TROPICAL_FISH_SMALL : ModelLayers.TROPICAL_FISH_LARGE);
        return box(List.of(root), View.SIDE);
    }

    private static Optional<Head> find(EntityModel<?> model) {
        try {
            Map<String, ModelPart> fields = fields(model);
            List<ModelPart> trees = List.of(model.root());
            ModelPart head = null;
            if (model instanceof HeadedModel headed) {
                head = headed.getHead();
            }
            if (head == null) {
                head = search(trees, MarkerIcons::headPath);
            }
            boolean field = false;
            if (head == null) {
                head = fields.get("head");
                field = head != null;
            }
            if (head == null) {
                head = largestHeadLike(trees);
            }
            if (head == null) {
                head = search(trees, paths -> MarkerIcons.partPath(paths, BODY));
            }
            if (head == null) {
                head = fields.get(BODY);
            }
            if (head != null) {
                List<ModelPart> inner = innerHead(head);
                // Only a model that keeps its head in a field keeps the pieces of the head in fields too. The other
                // models can have fields that draw only in some cases, for example the ears of a player model.
                List<ModelPart> parts = field ? withPieces(head, fields) : List.of(head);
                return box(inner != null ? inner : parts, View.SKULL);
            }
            return box(trees, View.FRONT);
        } catch (RuntimeException e) {
            Cartofold.LOGGER.debug("No head for the model {}", model.getClass().getName(), e);
            return Optional.empty();
        }
    }

    /** The first part that a search finds in the part trees, or null. */
    @Nullable
    private static ModelPart search(List<ModelPart> trees,
            Function<List<String>, Optional<List<String>>> finder) {
        for (ModelPart tree : trees) {
            ModelPart part = child(tree, finder.apply(paths(tree)).orElse(null));
            if (part != null) {
                return part;
            }
        }
        return null;
    }

    /** The head and the fields with the same pivot and with the name of a piece of a head (ears, nose, hat). */
    private static List<ModelPart> withPieces(ModelPart head, Map<String, ModelPart> fields) {
        List<ModelPart> parts = new ArrayList<>();
        parts.add(head);
        Set<ModelPart> inHead = new HashSet<>(head.getAllParts());
        PartPose pivot = head.getInitialPose();
        for (Map.Entry<String, ModelPart> entry : fields.entrySet()) {
            ModelPart part = entry.getValue();
            PartPose pose = part.getInitialPose();
            if (!inHead.contains(part) && !parts.contains(part) && MarkerIcons.isHeadPiece(entry.getKey())
                    && pose.x() == pivot.x() && pose.y() == pivot.y() && pose.z() == pivot.z()) {
                parts.add(part);
            }
        }
        return parts;
    }

    /**
     * The part with the name {@code head} in a larger head part, with the pieces of the head next to it, or null. For
     * example the head parts of the horse have the neck, the mane, the head and the mouth: the maps draw only the head
     * and the mouth.
     */
    @Nullable
    private static List<ModelPart> innerHead(ModelPart head) {
        List<String> paths = paths(head);
        Optional<List<String>> path = MarkerIcons.headPath(paths);
        if (path.isEmpty()) {
            return null;
        }
        List<String> names = path.get();
        List<String> parentNames = names.subList(0, names.size() - 1);
        ModelPart parent = child(head, parentNames);
        String prefix = parentNames.isEmpty() ? "/" : "/" + String.join("/", parentNames) + "/";
        Map<String, ModelPart> siblings = new LinkedHashMap<>();
        for (String each : paths) {
            if (each.startsWith(prefix) && parent != null) {
                String name = each.substring(prefix.length()).split("/", 2)[0];
                if (!name.isEmpty() && parent.hasChild(name)) {
                    siblings.putIfAbsent(name, parent.getChild(name));
                }
            }
        }
        return withPieces(siblings.get(names.get(names.size() - 1)), siblings);
    }

    /** The part with a name that contains {@code head} and with the largest skull in the part trees, or null. */
    @Nullable
    private static ModelPart largestHeadLike(List<ModelPart> trees) {
        ModelPart best = null;
        float bestSize = 0;
        for (ModelPart tree : trees) {
            for (List<String> path : MarkerIcons.headLikePaths(paths(tree))) {
                ModelPart part = child(tree, path);
                Optional<Head> head = part == null ? Optional.empty() : box(List.of(part), View.SKULL);
                if (head.isPresent() && head.get().size() > bestSize) {
                    best = part;
                    bestSize = head.get().size();
                }
            }
        }
        return best;
    }

    private static List<String> paths(ModelPart root) {
        List<String> paths = new ArrayList<>();
        root.visit(new PoseStack(), (pose, path, index, cube) -> paths.add(path));
        return paths;
    }

    @Nullable
    private static ModelPart child(ModelPart root, @Nullable List<String> names) {
        if (names == null) {
            return null;
        }
        ModelPart part = root;
        for (String name : names) {
            part = part.getChild(name);
        }
        return part;
    }

    /** The fields of the model with the type {@link ModelPart}, by name, from the class of the model to its parents. */
    private static Map<String, ModelPart> fields(EntityModel<?> model) {
        Map<String, ModelPart> fields = new LinkedHashMap<>();
        for (Class<?> type = model.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getType() != ModelPart.class || Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    if (field.get(model) instanceof ModelPart part) {
                        fields.putIfAbsent(field.getName(), part);
                    }
                } catch (ReflectiveOperationException | RuntimeException e) {
                    Cartofold.LOGGER.debug("No access to the field {} of {}", field.getName(), type.getName(), e);
                }
            }
        }
        return fields;
    }

    /** The view of a model, and the box that gives its size. */
    private enum View {
        /**
         * The front, with the box of the skull (see {@link MarkerIcons#skull}): the ears, the hats and the snouts can go
         * a little out of this box.
         */
        SKULL,
        /** The front, with the box of all the boxes of the parts. */
        FRONT,
        /**
         * The side. The size is the mean of the length of the model and of the height of its solid boxes: a long fish
         * then has about the same area as a head. The fins are flat boxes, and they can go a little out of this height.
         */
        SIDE
    }

    /** True if a box has a volume: a fin is a flat box. */
    private static boolean solid(float[] box) {
        return box[3] - box[0] > 1e-4f && box[4] - box[1] > 1e-4f && box[5] - box[2] > 1e-4f;
    }

    /** The box of parts in their pose of rest, in units of blocks. */
    private static Optional<Head> box(List<ModelPart> parts, View view) {
        List<float[]> bounds = new ArrayList<>();
        List<Float> volumes = new ArrayList<>();
        List<ModelPart> all = parts.stream().flatMap(part -> part.getAllParts().stream()).distinct().toList();
        List<PartPose> saved = new ArrayList<>(all.size());
        for (ModelPart part : all) {
            saved.add(part.storePose());
            part.resetPose();
        }
        try {
            Vector3f corner = new Vector3f();
            for (ModelPart part : parts) {
                part.visit(new PoseStack(), (pose, path, index, cube) -> {
                    float[] box = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE,
                            -Float.MAX_VALUE, -Float.MAX_VALUE};
                    for (int i = 0; i < 8; i++) {
                        float cx = ((i & 1) == 0 ? cube.minX : cube.maxX) / 16f;
                        float cy = ((i & 2) == 0 ? cube.minY : cube.maxY) / 16f;
                        float cz = ((i & 4) == 0 ? cube.minZ : cube.maxZ) / 16f;
                        pose.pose().transformPosition(cx, cy, cz, corner);
                        box[0] = Math.min(box[0], corner.x());
                        box[1] = Math.min(box[1], corner.y());
                        box[2] = Math.min(box[2], corner.z());
                        box[3] = Math.max(box[3], corner.x());
                        box[4] = Math.max(box[4], corner.y());
                        box[5] = Math.max(box[5], corner.z());
                    }
                    bounds.add(box);
                    volumes.add((cube.maxX - cube.minX) * (cube.maxY - cube.minY) * (cube.maxZ - cube.minZ));
                });
            }
        } finally {
            for (int i = 0; i < saved.size(); i++) {
                all.get(i).loadPose(saved.get(i));
            }
        }
        float[] box;
        if (view == View.SKULL) {
            float[] values = new float[volumes.size()];
            for (int i = 0; i < values.length; i++) {
                values[i] = volumes.get(i);
            }
            int index = MarkerIcons.skull(values);
            if (index < 0) {
                return Optional.empty();
            }
            box = bounds.get(index);
        } else {
            if (bounds.isEmpty()) {
                return Optional.empty();
            }
            box = new float[] {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE,
                    -Float.MAX_VALUE};
            for (float[] each : bounds) {
                for (int i = 0; i < 3; i++) {
                    if (view == View.SIDE && i == 1 && !solid(each)) {
                        continue;
                    }
                    box[i] = Math.min(box[i], each[i]);
                    box[i + 3] = Math.max(box[i + 3], each[i + 3]);
                }
            }
        }
        boolean side = view == View.SIDE;
        float size = side ? (box[5] - box[2] + box[4] - box[1]) / 2 : Math.max(box[3] - box[0], box[4] - box[1]);
        if (size <= 0) {
            return Optional.empty();
        }
        return Optional.of(new Head(List.copyOf(parts), all, (box[0] + box[3]) / 2, (box[1] + box[4]) / 2,
                (box[2] + box[5]) / 2, size, side));
    }
}
