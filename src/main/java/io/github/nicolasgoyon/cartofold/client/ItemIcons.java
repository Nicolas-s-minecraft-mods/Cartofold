package io.github.nicolasgoyon.cartofold.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * The icons of the items on the ground on the maps: the same icon as in the inventory. The draw is the draw of an item
 * of a screen, at a smaller size and at the depth of the markers.
 */
final class ItemIcons {
    /** The depth of the center of an icon on the screen. The mask of the round minimap is in front of it. */
    private static final float DEPTH = 20;

    private ItemIcons() {
    }

    /**
     * Draws the icon of an item, centered on a point of the screen. The icon needs the light of the screens: call
     * this method after {@link MobHeads#end}. The draw stops the depth test.
     *
     * @param side the side of the square of the icon, in units of the screen
     */
    static void draw(GuiGraphics graphics, ItemStack stack, float x, float y, float side) {
        if (stack.isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ItemRenderer renderer = minecraft.getItemRenderer();
        BakedModel model = renderer.getModel(stack, minecraft.level, null, 0);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, DEPTH);
        pose.scale(side, -side, side);
        // A flat item has the light of the flat items of the screens, as in the inventory.
        boolean flat = !model.usesBlockLight();
        if (flat) {
            Lighting.setupForFlatItems();
        }
        try {
            renderer.render(stack, ItemDisplayContext.GUI, false, pose, graphics.bufferSource(),
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, model);
            graphics.flush();
        } finally {
            if (flat) {
                Lighting.setupFor3DItems();
            }
            pose.popPose();
        }
    }
}
