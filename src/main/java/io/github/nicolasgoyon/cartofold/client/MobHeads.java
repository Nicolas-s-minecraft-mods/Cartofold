package io.github.nicolasgoyon.cartofold.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.nicolasgoyon.cartofold.Cartofold;
import io.github.nicolasgoyon.cartofold.view.MarkerIcons;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.ListModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/**
 * The heads of the mobs on the maps. The head comes from the model of the entity and from its texture, so the mobs of
 * the other mods also show their heads. The search for the head uses these steps, in this order:
 *
 * <ol>
 *   <li>The interface {@link HeadedModel}.
 *   <li>A part with the name {@code head} in the part trees, or a field {@code head} of the model. The part trees are
 *       the root of a {@link HierarchicalModel}, or the top parts of the other models.
 *   <li>The first head part of an {@link AgeableListModel}.
 *   <li>A part with a name that contains {@code head}, for example {@code center_head}. Of two such parts, the part
 *       with the largest skull.
 *   <li>A part or a field with the name {@code body}: the mobs that are only a head, for example the ghast, the squid,
 *       the strider, the fish and the bee.
 *   <li>The whole model, seen from the front, for example the slime and the silverfish.
 * </ol>
 *
 * <p>When the head is a field of the model, the fields next to the head with the same pivot and with the name of a
 * piece of a head (see {@link MarkerIcons#isHeadPiece}) go with the head, for example the ears of the rabbit. The size of a head is the
 * size of its skull (see {@link MarkerIcons#skull}). The size of a whole model is the size of all its boxes. The head
 * has no frame: a thin outline follows the shape of the head, with its ears, horns and hats. A cache keeps the head
 * and its box for each model. A model with no parts gives no head: the entity then shows as a dot.
 */
final class MobHeads {
    /** The depth of the center of a head on the screen. The mask of the round minimap is in front of it. */
    private static final float DEPTH = 30;
    /** The color that keeps the colors of the texture. */
    private static final int WHITE = 0xFFFFFFFF;
    private static final String BODY = "body";

    /**
     * A head of a model, with the center and the size of its box in units of blocks.
     *
     * @param parts the parts to draw
     * @param all   the parts to draw and all their children: the draw puts them in their pose of rest
     */
    private record Head(List<ModelPart> parts, List<ModelPart> all, float centerX, float centerY, float centerZ,
            float size) {
    }

    private static final Map<EntityModel<?>, Optional<Head>> CACHE = new WeakHashMap<>();
    /** The methods that give lists of parts, by class and name. */
    private static final Map<String, Method> METHODS = new HashMap<>();
    private static final Set<String> FAILED_METHODS = new HashSet<>();

    private MobHeads() {
    }

    /** True if the model of an entity has a head to draw. */
    static boolean has(Entity entity) {
        return head(entity).isPresent();
    }

    /**
     * Draws the head of an entity with its outline, centered on a point of the screen. The outline is the head in one
     * color at each offset, under the head. Call {@link #begin} before the first head and {@link #end} after the last
     * head.
     *
     * @param side    the side of the skull of the head, in units of the screen
     * @param offsets the offsets of the copies of the outline (see {@link MarkerIcons#outlineOffsets})
     * @param outline the color of the outline, as ARGB
     * @return false if the entity has no head
     */
    static boolean draw(GuiGraphics graphics, Entity entity, float x, float y, float side, float[][] offsets,
            int outline) {
        Optional<Head> found = head(entity);
        if (found.isEmpty()) {
            return false;
        }
        Head head = found.get();
        ResourceLocation texture = texture(entity);
        if (texture == null) {
            return false;
        }
        float scale = MarkerIcons.fitScale(head.size(), head.size(), side);
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.entityCutoutNoCull(texture));
        List<PartPose> saved = new ArrayList<>(head.all().size());
        for (ModelPart part : head.all()) {
            saved.add(part.storePose());
            part.resetPose();
        }
        try {
            // The outline is behind all the head: its depth is lower by more than the depth of the head.
            float outlineDepth = Math.max(1, DEPTH - 2 * side - 1);
            for (float[] offset : offsets) {
                render(graphics.pose(), buffer, head, x + offset[0], y + offset[1], outlineDepth, scale, outline);
            }
            render(graphics.pose(), buffer, head, x, y, DEPTH, scale, WHITE);
        } finally {
            for (int i = 0; i < saved.size(); i++) {
                head.all().get(i).loadPose(saved.get(i));
            }
        }
        return true;
    }

    private static void render(PoseStack pose, VertexConsumer buffer, Head head, float x, float y, float depth,
            float scale, int color) {
        pose.pushPose();
        pose.translate(x, y, depth);
        // The same transformation as an entity in the inventory: the face of the model looks at the screen.
        pose.scale(scale, scale, -scale);
        pose.translate(-head.centerX(), -head.centerY(), -head.centerZ());
        for (ModelPart part : head.parts()) {
            part.render(pose, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
        }
        pose.popPose();
    }

    /**
     * Sets the light of the heads.
     *
     * @return true if the depth test is on. Give this value to {@link #end}.
     */
    static boolean begin(GuiGraphics graphics) {
        graphics.flush();
        boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        Lighting.setupForEntityInInventory();
        return depthTest;
    }

    /**
     * Draws the heads, then sets the light of the screens and the depth test again. The type of render of the heads
     * stops the depth test, and the mask of the round minimap needs it.
     */
    static void end(GuiGraphics graphics, boolean depthTest) {
        graphics.flush();
        Lighting.setupFor3DItems();
        if (depthTest) {
            RenderSystem.enableDepthTest();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ResourceLocation texture(Entity entity) {
        try {
            EntityRenderer renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
            return renderer.getTextureLocation(entity);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Optional<Head> head(Entity entity) {
        EntityRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
        if (!(renderer instanceof LivingEntityRenderer<?, ?> living)) {
            return Optional.empty();
        }
        EntityModel<?> model = living.getModel();
        return CACHE.computeIfAbsent(model, MobHeads::find);
    }

    private static Optional<Head> find(EntityModel<?> model) {
        try {
            ModelPart root = model instanceof HierarchicalModel<?> hierarchical ? hierarchical.root() : null;
            Map<String, ModelPart> fields = fields(model);
            // The part trees of the model: the root, or the top parts of a model with no root.
            List<ModelPart> trees = root != null ? List.of(root) : whole(model, null, fields);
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
            if (head == null && model instanceof AgeableListModel<?>) {
                head = first(parts(model, AgeableListModel.class, "headParts"));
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
                return box(inner != null ? inner : parts, true);
            }
            return box(trees, false);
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
        Set<ModelPart> inHead = head.getAllParts().collect(Collectors.toSet());
        PartPose pivot = head.getInitialPose();
        for (Map.Entry<String, ModelPart> entry : fields.entrySet()) {
            ModelPart part = entry.getValue();
            PartPose pose = part.getInitialPose();
            if (!inHead.contains(part) && !parts.contains(part) && MarkerIcons.isHeadPiece(entry.getKey())
                    && pose.x == pivot.x && pose.y == pivot.y && pose.z == pivot.z) {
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

    /** All the parts of a model, with no part twice. */
    private static List<ModelPart> whole(EntityModel<?> model, @Nullable ModelPart root,
            Map<String, ModelPart> fields) {
        List<ModelPart> parts = new ArrayList<>();
        if (root != null) {
            parts.add(root);
        } else if (model instanceof AgeableListModel<?>) {
            parts.addAll(parts(model, AgeableListModel.class, "headParts"));
            parts.addAll(parts(model, AgeableListModel.class, "bodyParts"));
        } else if (model instanceof ListModel<?> list) {
            list.parts().forEach(parts::add);
        } else {
            parts.addAll(fields.values());
        }
        // A part that is a child of another part draws with its parent.
        List<ModelPart> top = new ArrayList<>();
        for (ModelPart part : parts) {
            boolean child = false;
            for (ModelPart other : parts) {
                if (other != part && other.getAllParts().anyMatch(descendant -> descendant == part)) {
                    child = true;
                    break;
                }
            }
            if (!child && !top.contains(part)) {
                top.add(part);
            }
        }
        return top;
    }

    /** The part with a name that contains {@code head} and with the largest skull in the part trees, or null. */
    @Nullable
    private static ModelPart largestHeadLike(List<ModelPart> trees) {
        ModelPart best = null;
        float bestSize = 0;
        for (ModelPart tree : trees) {
            for (List<String> path : MarkerIcons.headLikePaths(paths(tree))) {
                ModelPart part = child(tree, path);
                Optional<Head> head = part == null ? Optional.empty() : box(List.of(part), true);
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

    /** The parts that a method with no parameters of a class of models gives, for example {@code headParts}. */
    private static List<ModelPart> parts(EntityModel<?> model, Class<?> owner, String name) {
        List<ModelPart> parts = new ArrayList<>();
        String key = owner.getName() + "." + name;
        if (FAILED_METHODS.contains(key)) {
            return parts;
        }
        try {
            Method method = METHODS.get(key);
            if (method == null) {
                method = ObfuscationReflectionHelper.findMethod(owner, name);
                METHODS.put(key, method);
            }
            Object result = method.invoke(model);
            if (result instanceof Iterable<?> iterable) {
                for (Object part : iterable) {
                    if (part instanceof ModelPart modelPart) {
                        parts.add(modelPart);
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            FAILED_METHODS.add(key);
            Cartofold.LOGGER.debug("No access to the method {}", key, e);
        }
        return parts;
    }

    @Nullable
    private static ModelPart first(List<ModelPart> parts) {
        return parts.isEmpty() ? null : parts.get(0);
    }

    /**
     * The box of parts in their pose of rest, in units of blocks.
     *
     * @param skull true for the box of the skull (see {@link MarkerIcons#skull}): the ears, the hats and the snouts can
     *              go a little out of this box. False for the box of all the boxes of the parts.
     */
    private static Optional<Head> box(List<ModelPart> parts, boolean skull) {
        List<float[]> bounds = new ArrayList<>();
        List<Float> volumes = new ArrayList<>();
        List<ModelPart> all = parts.stream().flatMap(ModelPart::getAllParts).distinct().toList();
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
        if (skull) {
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
                    box[i] = Math.min(box[i], each[i]);
                    box[i + 3] = Math.max(box[i + 3], each[i + 3]);
                }
            }
        }
        float size = Math.max(box[3] - box[0], box[4] - box[1]);
        if (size <= 0) {
            return Optional.empty();
        }
        return Optional.of(new Head(List.copyOf(parts), all, (box[0] + box[3]) / 2, (box[1] + box[4]) / 2,
                (box[2] + box[5]) / 2, size));
    }
}
