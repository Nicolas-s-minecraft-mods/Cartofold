package io.github.nicolasgoyon.cartofold.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.nicolasgoyon.cartofold.view.MarkerIcons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * The icons of the items on the ground on the maps: the same icon as in the inventory, with no frame. A thin outline
 * follows the shape of the icon, as for the heads (see {@link MobHeads}). The outline is the icon in one color, drawn
 * at each offset, under the icon. The draw is the draw of an item of a screen, at a smaller size and at the depth of
 * the markers.
 */
final class ItemIcons {
    /** The depth of the center of an icon on the screen. The mask of the round minimap is in front of it. */
    private static final float DEPTH = 20;

    private ItemIcons() {
    }

    /**
     * Draws the icon of an item with its outline, centered on a point of the screen. The icon needs the light of the
     * screens: call this method after {@link MobHeads#end}. The draw stops the depth test.
     *
     * @param side    the side of the square of the icon, in units of the screen
     * @param offsets the offsets of the copies of the outline (see {@link MarkerIcons#outlineOffsets})
     * @param outline the color of the outline, as ARGB
     */
    static void draw(GuiGraphics graphics, ItemStack stack, float x, float y, float side, float[][] offsets,
            int outline) {
        if (stack.isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ItemRenderer renderer = minecraft.getItemRenderer();
        BakedModel model = renderer.getModel(stack, minecraft.level, null, 0);
        // A flat item has the light of the flat items of the screens, as in the inventory.
        boolean flat = !model.usesBlockLight();
        if (flat) {
            Lighting.setupForFlatItems();
        }
        try {
            // The outline is behind all the icon: its depth is lower by more than the depth of the icon.
            float outlineDepth = Math.max(1, DEPTH - 2 * side - 1);
            MultiBufferSource source = graphics.bufferSource();
            MultiBufferSource outlineSource = type -> new OneColor(source.getBuffer(type), outline);
            for (float[] offset : offsets) {
                render(graphics, renderer, stack, model, outlineSource, x + offset[0], y + offset[1], outlineDepth,
                        side);
            }
            render(graphics, renderer, stack, model, source, x, y, DEPTH, side);
            graphics.flush();
        } finally {
            if (flat) {
                Lighting.setupFor3DItems();
            }
        }
    }

    private static void render(GuiGraphics graphics, ItemRenderer renderer, ItemStack stack, BakedModel model,
            MultiBufferSource source, float x, float y, float depth, float side) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, depth);
        pose.scale(side, -side, side);
        renderer.render(stack, ItemDisplayContext.GUI, false, pose, source, LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, model);
        pose.popPose();
    }

    /**
     * A buffer that gives each vertex one color and keeps the alpha of the vertex. The texture of the item gives the
     * shape: the transparent pixels stay transparent.
     */
    private record OneColor(VertexConsumer buffer, int color) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            buffer.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            int tinted = MarkerIcons.outlineColor(color, alpha);
            buffer.setColor(tinted >> 16 & 0xFF, tinted >> 8 & 0xFF, tinted & 0xFF, tinted >>> 24);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            buffer.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            buffer.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            buffer.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            buffer.setNormal(x, y, z);
            return this;
        }
    }
}
