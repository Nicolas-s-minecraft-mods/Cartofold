package io.github.nicolasgoyon.cartofold.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.nicolasgoyon.cartofold.paper.CartofoldItems;
import io.github.nicolasgoyon.cartofold.paper.MapMoves;
import io.github.nicolasgoyon.cartofold.paper.SurveyMapItem;
import io.github.nicolasgoyon.cartofold.paper.SurveyMapTable;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The cartography table with a survey map (see {@link SurveyMapTable}). The buttons of the screen select a move or the
 * update. The vanilla maps keep the vanilla table.
 */
@Mixin(CartographyTableMenu.class)
// Mixin calls the injected methods, and gives them the parameters of the target method.
@SuppressWarnings({"UnusedMethod", "UnusedVariable"})
abstract class CartographyTableMenuMixin extends AbstractContainerMenu {
    @Unique
    private static final int RESULT_SLOT = 2;

    @Shadow
    @Final
    private ContainerLevelAccess access;

    @Shadow
    @Final
    private ResultContainer resultContainer;

    /** The selected button ({@link MapMoves#NONE} for the zoom of the game). */
    @Unique
    private int cartofold$button = MapMoves.NONE;

    private CartographyTableMenuMixin() {
        super(null, 0);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id < MapMoves.NORTH || id > MapMoves.UPDATE) {
            return false;
        }
        cartofold$button = id == cartofold$button ? MapMoves.NONE : id;
        slotsChanged(slots.get(0).container);
        return true;
    }

    /** The result of a survey map. */
    @Inject(method = "setupResultSlot", at = @At("HEAD"), cancellable = true)
    private void cartofold$surveyResult(ItemStack map, ItemStack firstSlotStack, ItemStack resultOutput,
            CallbackInfo info) {
        if (!(map.getItem() instanceof SurveyMapItem)) {
            return;
        }
        info.cancel();
        access.execute((level, pos) -> {
            ItemStack result = level instanceof ServerLevel server
                    ? SurveyMapTable.result(server, map, firstSlotStack, cartofold$button) : ItemStack.EMPTY;
            if (result.isEmpty()) {
                resultContainer.removeItemNoUpdate(2);
            } else if (!ItemStack.matches(result, resultOutput)) {
                resultContainer.setItem(2, result);
            }
            broadcastChanges();
        });
    }

    /** A shift click puts a survey map in the first slot. */
    @WrapOperation(method = "quickMoveStack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;has(Lnet/minecraft/core/component/DataComponentType;)Z"))
    private boolean cartofold$surveyMapSlot(ItemStack stack, DataComponentType<?> type, Operation<Boolean> original) {
        if (type == DataComponents.MAP_ID && stack.getItem() instanceof SurveyMapItem) {
            return true;
        }
        return original.call(stack, type);
    }

    /** A shift click puts an empty survey map in the second slot. */
    @WrapOperation(method = "quickMoveStack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;is(Ljava/lang/Object;)Z"))
    private boolean cartofold$emptySurveyMapSlot(ItemStack stack, Object item, Operation<Boolean> original) {
        if (item == Items.MAP && stack.is(CartofoldItems.EMPTY_SURVEY_MAP.get())) {
            return true;
        }
        return original.call(stack, item);
    }

    /**
     * A shift click on a survey map in the result slot with a full inventory does nothing. Vanilla applies the action
     * before it moves the result, so the action would run with no use of the map and of the paper.
     */
    @Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
    private void cartofold$noRoomNoAction(Player player, int index, CallbackInfoReturnable<ItemStack> result) {
        if (index == RESULT_SLOT) {
            ItemStack stack = slots.get(RESULT_SLOT).getItem();
            if (stack.getItem() instanceof SurveyMapItem && !SurveyMapTable.fits(this, stack, RESULT_SLOT + 1,
                    slots.size())) {
                result.setReturnValue(ItemStack.EMPTY);
            }
        }
    }
}
