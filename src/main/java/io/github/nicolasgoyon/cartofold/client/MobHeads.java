package io.github.nicolasgoyon.cartofold.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.nicolasgoyon.cartofold.Cartofold;
import io.github.nicolasgoyon.cartofold.view.MarkerIcons;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.HierarchicalModel;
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
 * the other mods also show their heads. The model gives its head in one of these ways: the interface
 * {@link HeadedModel}, a part with the name {@code head} in a {@link HierarchicalModel}, or the first head part of an
 * {@link AgeableListModel}. The size of the head is the size of its skull (see {@link MarkerIcons#skull}). The head
 * has no frame: a thin outline follows the shape of the head, with its ears, horns and hats. A cache keeps the head
 * and its box for each model. A model with no head gives no head: the entity then shows as a dot.
 */
final class MobHeads {
    /** The depth of the center of a head on the screen. The mask of the round minimap is in front of it. */
    private static final float DEPTH = 30;
    /** The color that keeps the colors of the texture. */
    private static final int WHITE = 0xFFFFFFFF;

    /** A head of a model, with the center and the size of its box in units of blocks. */
    private record Head(ModelPart part, float centerX, float centerY, float centerZ, float size) {
    }

    private static final Map<EntityModel<?>, Optional<Head>> CACHE = new WeakHashMap<>();
    private static Method headParts;
    private static boolean headPartsFailed;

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
        PartPose saved = head.part().storePose();
        head.part().resetPose();
        try {
            // The outline is behind all the head: its depth is lower by more than the depth of the head.
            float outlineDepth = Math.max(1, DEPTH - 2 * side - 1);
            for (float[] offset : offsets) {
                render(graphics.pose(), buffer, head, x + offset[0], y + offset[1], outlineDepth, scale, outline);
            }
            render(graphics.pose(), buffer, head, x, y, DEPTH, scale, WHITE);
        } finally {
            head.part().loadPose(saved);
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
        head.part().render(pose, buffer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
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
            ModelPart part = null;
            if (model instanceof HeadedModel headed) {
                part = headed.getHead();
            } else if (model instanceof HierarchicalModel<?> hierarchical) {
                part = child(hierarchical.root());
            } else if (model instanceof AgeableListModel<?> ageable) {
                part = firstHeadPart(ageable);
            }
            return part == null ? Optional.empty() : box(part);
        } catch (RuntimeException e) {
            Cartofold.LOGGER.debug("No head for the model {}", model.getClass().getName(), e);
            return Optional.empty();
        }
    }

    private static ModelPart child(ModelPart root) {
        List<String> paths = new ArrayList<>();
        root.visit(new PoseStack(), (pose, path, index, cube) -> paths.add(path));
        Optional<List<String>> names = MarkerIcons.headPath(paths);
        if (names.isEmpty()) {
            return null;
        }
        ModelPart part = root;
        for (String name : names.get()) {
            part = part.getChild(name);
        }
        return part;
    }

    private static ModelPart firstHeadPart(AgeableListModel<?> model) {
        if (headPartsFailed) {
            return null;
        }
        try {
            if (headParts == null) {
                headParts = ObfuscationReflectionHelper.findMethod(AgeableListModel.class, "headParts");
            }
            Object parts = headParts.invoke(model);
            if (parts instanceof Iterable<?> iterable) {
                for (Object part : iterable) {
                    if (part instanceof ModelPart modelPart) {
                        return modelPart;
                    }
                }
            }
            return null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            headPartsFailed = true;
            Cartofold.LOGGER.debug("No access to the head parts of the models", e);
            return null;
        }
    }

    /**
     * The box of a head in its pose of rest, in units of blocks. The box is the box of the skull (see
     * {@link MarkerIcons#skull}): the ears, the hats and the snouts can go a little out of this box.
     */
    private static Optional<Head> box(ModelPart part) {
        List<float[]> bounds = new ArrayList<>();
        List<Float> volumes = new ArrayList<>();
        PartPose saved = part.storePose();
        part.resetPose();
        try {
            Vector3f corner = new Vector3f();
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
        } finally {
            part.loadPose(saved);
        }
        float[] values = new float[volumes.size()];
        for (int i = 0; i < values.length; i++) {
            values[i] = volumes.get(i);
        }
        int skull = MarkerIcons.skull(values);
        if (skull < 0) {
            return Optional.empty();
        }
        float[] box = bounds.get(skull);
        float size = Math.max(box[3] - box[0], box[4] - box[1]);
        if (size <= 0) {
            return Optional.empty();
        }
        return Optional.of(new Head(part, (box[0] + box[3]) / 2, (box[1] + box[4]) / 2, (box[2] + box[5]) / 2,
                size));
    }
}
