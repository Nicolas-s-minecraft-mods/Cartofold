package io.github.nicolasgoyon.cartofold.client;

import io.github.nicolasgoyon.cartofold.view.MarkerIcons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;

/**
 * The icons of the items on the ground on the maps: the same icon as in the inventory, with no frame, at a smaller
 * size. A flat item has a thin outline that follows the shape of the icon, as for the heads (see {@link MobHeads}). The
 * outline is the texture of the item in one color, drawn at each offset, under the icon. A block item has no outline.
 */
final class ItemIcons {
    /** The side of an icon of an item in the screens, in units of the screen. */
    private static final float ITEM_SIDE = 16;

    private ItemIcons() {
    }

    /**
     * Draws the icon of an item with its outline, centered on a point of the screen. With a clip (see
     * {@link GuiMesh#clip}), an icon that is not all in the clip does not show.
     *
     * @param side    the side of the square of the icon, in units of the screen
     * @param offsets the offsets of the copies of the outline (see {@link MarkerIcons#outlineOffsets})
     * @param outline the color of the outline, as ARGB
     */
    static void draw(GuiGraphicsExtractor graphics, ItemStack stack, float x, float y, float side, float[][] offsets,
            int outline) {
        if (stack.isEmpty() || !GuiMesh.inClip(x, y, side / 2)) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ItemStackRenderState state = new ItemStackRenderState();
        minecraft.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.GUI, minecraft.level, null,
                0);
        if (state.isEmpty()) {
            return;
        }
        float half = side / 2;
        Material.Baked particle = state.usesBlockLight() ? null : state.pickParticleMaterial(RandomSource.create(0));
        if (particle != null) {
            TextureAtlasSprite sprite = particle.sprite();
            GuiMesh mesh = GuiMesh.textured(graphics, sprite.atlasLocation());
            Matrix3x2f matrix = new Matrix3x2f(graphics.pose());
            for (float[] offset : offsets) {
                float cx = x + offset[0];
                float cy = y + offset[1];
                mesh.texturedRectangle(matrix, cx - half, cy - half, cx + half, cy + half, sprite.getU0(),
                        sprite.getV0(), sprite.getU1(), sprite.getV1(), outline);
            }
            mesh.submit();
        }
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x - half, y - half);
        pose.scale(side / ITEM_SIDE, side / ITEM_SIDE);
        graphics.item(stack, 0, 0);
        pose.popMatrix();
    }
}
