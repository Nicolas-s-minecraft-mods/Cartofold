package io.github.nicolasgoyon.cartofold.gametest;

import com.mojang.authlib.GameProfile;
import io.github.nicolasgoyon.cartofold.Cartofold;
import io.github.nicolasgoyon.cartofold.paper.CartofoldItems;
import io.github.nicolasgoyon.cartofold.paper.SurveyMapData;
import io.github.nicolasgoyon.cartofold.paper.SurveyMapId;
import io.github.nicolasgoyon.cartofold.paper.SurveyMapItem;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** In-game tests for the survey map items (see {@link SurveyMapItem}). */
public final class SurveyMapGameTests {
    private SurveyMapGameTests() {
    }

    /** The game has the recipe of the empty survey map. */
    @GameTest(timeoutTicks = 20)
    public static void recipeGivesTheEmptySurveyMap(GameTestHelper helper) {
        helper.assertTrue(helper.getLevel().recipeAccess().byKey(ResourceKey.create(Registries.RECIPE,
                Identifier.fromNamespaceAndPath(Cartofold.MOD_ID, "empty_survey_map"))).isPresent(),
                "The recipe of the empty survey map must exist");
        helper.succeed();
    }

    /** A use of an empty survey map gives a survey map around the player, with new data. */
    @GameTest(timeoutTicks = 20)
    public static void emptySurveyMapGivesAMapAroundThePlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "cartofold_maps"));
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(helper.absoluteVec(helper.getBounds().getCenter().subtract(helper.getBounds().minX,
                helper.getBounds().minY, helper.getBounds().minZ)));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CartofoldItems.EMPTY_SURVEY_MAP.get()));

        InteractionResult result = player.getItemInHand(InteractionHand.MAIN_HAND).use(level, player,
                InteractionHand.MAIN_HAND);
        ItemStack map = result instanceof InteractionResult.Success success
                && success.heldItemTransformedTo() != null ? success.heldItemTransformedTo() : ItemStack.EMPTY;

        SurveyMapId id = SurveyMapItem.id(map);
        helper.assertTrue(map.is(CartofoldItems.SURVEY_MAP.get()) && id != null, "The use gives a survey map: " + map);
        SurveyMapData data = SurveyMapData.get(level.getServer(), id);
        helper.assertTrue(data != null && data.dimension().equals(level.dimension()), "The map has data");
        int px = data.geometry().pixelX(player.getBlockX());
        int pz = data.geometry().pixelZ(player.getBlockZ());
        helper.assertTrue(px >= 0 && px < 128 && pz >= 0 && pz < 128, "The player is on the map");
        helper.succeed();
    }

    /**
     * A map of a target has the target at its center with a marker, and the name of the target. The check of the markers
     * keeps the marker, a move keeps it in the area, and the mod can remove it.
     */
    @GameTest(timeoutTicks = 20)
    public static void targetMapPointsToItsTarget(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        net.minecraft.core.BlockPos target = helper.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1));
        net.minecraft.network.chat.Component name = net.minecraft.network.chat.Component.literal("Old ruins");

        ItemStack stack = io.github.nicolasgoyon.cartofold.api.PaperMapMarkers.targetMap(level, target,
                io.github.nicolasgoyon.cartofold.paper.CartofoldMapDecorations.WAYPOINT, name, 1);

        SurveyMapData data = SurveyMapItem.data(level.getServer(), stack);
        helper.assertTrue(data != null, "The item has a map");
        helper.assertTrue(data.centerX() == target.getX() && data.centerZ() == target.getZ(),
                "The target is at the center");
        helper.assertTrue(io.github.nicolasgoyon.cartofold.api.PaperMapMarkers.target(level.getServer(), stack)
                .equals(java.util.Optional.of(target)), "The map has the target");
        helper.assertTrue(data.markers().getFirst().name().equals("Old ruins"), "The marker has the name");
        helper.assertTrue(stack.getHoverName().getString().contains("Old ruins"), "The item has the name");
        io.github.nicolasgoyon.cartofold.paper.PaperWaypoints.check(level, data);
        helper.assertTrue(data.markers().size() == 1, "The check of the markers keeps the target");
        helper.assertTrue(data.moved(data.centerX() + 64, data.centerZ(), data.scale()).markers().size() == 1,
                "A move keeps the target in the area");
        helper.assertTrue(data.moved(data.centerX() + 100_000, data.centerZ(), data.scale()).markers().isEmpty(),
                "A move far away loses the target");
        helper.assertTrue(io.github.nicolasgoyon.cartofold.api.PaperMapMarkers.clearTarget(level.getServer(), stack),
                "The mod removes the target");
        helper.assertTrue(io.github.nicolasgoyon.cartofold.api.PaperMapMarkers.target(level.getServer(), stack)
                .isEmpty(), "The map has no target");
        helper.succeed();
    }
}
