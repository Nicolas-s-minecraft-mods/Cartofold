package io.github.nicolasgoyon.cartofold.paper;

import io.github.nicolasgoyon.cartofold.network.SurveyMapPayload;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * The survey map: a paper map of Cartofold. Its data is on the server (see {@link SurveyMapData}). In the hand of a
 * player, the map explores (see {@link SurveyMapExploration}).
 */
public final class SurveyMapItem extends Item {
    public SurveyMapItem(Properties properties) {
        super(properties);
    }

    /** A new survey map item with new data. */
    public static ItemStack create(MinecraftServer server, SurveyMapData data) {
        ItemStack stack = new ItemStack(CartofoldItems.SURVEY_MAP.get());
        stack.set(CartofoldItems.SURVEY_MAP_ID.get(), SurveyMapData.create(server, data));
        return stack;
    }

    /** The id of the map of an item, or null for an item with no map. */
    @Nullable
    public static SurveyMapId id(ItemStack stack) {
        return stack.get(CartofoldItems.SURVEY_MAP_ID.get());
    }

    /** The data of the map of an item, on the server, or null. */
    @Nullable
    public static SurveyMapData data(MinecraftServer server, ItemStack stack) {
        SurveyMapId id = id(stack);
        return id == null ? null : SurveyMapData.get(server, id);
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot) {
        if (entity instanceof ServerPlayer player && entity.tickCount % SurveyMapExploration.UPDATE_TICKS == 0
                && slot != null && slot.getType() == EquipmentSlot.Type.HAND) {
            SurveyMapData data = data(player.level().getServer(), stack);
            if (data != null) {
                SurveyMapExploration.update(player, data);
            }
        }
    }

    @Override
    public void onCraftedPostProcess(ItemStack stack, Level level) {
        if (level instanceof ServerLevel server) {
            SurveyMapTable.apply(stack, server);
        }
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel() instanceof ServerLevel level && context.getPlayer() instanceof ServerPlayer player) {
            SurveyMapData data = data(level.getServer(), context.getItemInHand());
            return data != null && PaperWaypoints.use(player, level, context.getClickedPos(), data)
                    ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        return PaperWaypoints.sourceBlock(context.getLevel().getBlockState(context.getClickedPos()))
                ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    @Override
    public Component getName(ItemStack stack) {
        // A map of a target has the name of its target (see PaperTargets).
        Component itemName = stack.get(DataComponents.ITEM_NAME);
        if (itemName != null) {
            return itemName;
        }
        SurveyMapId id = id(stack);
        return id == null ? super.getName(stack)
                : Component.translatable("item.cartofold.survey_map.numbered", id.id());
    }

    // The game calls this method for the tooltip of each item. The data of a map is on the client only, not in a
    // data component.
    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        SurveyMapId id = id(stack);
        if (id == null) {
            return;
        }
        SurveyMapPayload map = SurveyMapLookup.client(id);
        if (map != null) {
            tooltip.accept(Component.translatable("filled_map.scale", 1 << map.scale())
                    .withStyle(ChatFormatting.GRAY));
            tooltip.accept(Component.translatable("filled_map.level", map.scale(), SurveyMapData.MAX_SCALE)
                    .withStyle(ChatFormatting.GRAY));
            if (map.locked()) {
                tooltip.accept(Component.translatable("filled_map.locked", id.id()).withStyle(ChatFormatting.GRAY));
            }
        }
    }
}
