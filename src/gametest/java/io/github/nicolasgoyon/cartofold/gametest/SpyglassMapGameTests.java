package io.github.nicolasgoyon.cartofold.gametest;

import com.mojang.authlib.GameProfile;
import io.github.nicolasgoyon.cartofold.Cartofold;
import io.github.nicolasgoyon.cartofold.CartofoldServerConfig;
import io.github.nicolasgoyon.cartofold.data.ChunkColumns;
import io.github.nicolasgoyon.cartofold.data.ExploredMask;
import io.github.nicolasgoyon.cartofold.data.MapRegion;
import io.github.nicolasgoyon.cartofold.data.RegionPos;
import io.github.nicolasgoyon.cartofold.paper.SpyglassMaps;
import io.github.nicolasgoyon.cartofold.server.ExplorationService;
import io.github.nicolasgoyon.cartofold.server.SpyglassCone;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests for the spyglass: the exploration of the paper maps (see {@link SpyglassMaps}) and the cone of
 * discovery (see {@link SpyglassCone}).
 */
@GameTestHolder(Cartofold.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpyglassMapGameTests {
    private static final int SLOT = 20;
    /** The number of explorations of the measure of the cost. */
    private static final int COST_RUNS = 50;
    /** The largest time of one exploration of the cone: a fifth of a tick. */
    private static final long COST_LIMIT_NANOS = 10_000_000L;

    private SpyglassMapGameTests() {
    }

    /** A player with a spyglass in the inventory updates a map in a larger radius. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void spyglassMakesTheRadiusLarger(GameTestHelper helper) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "cartofold_spyglass"));
        int without = SpyglassMaps.radius(128, player);
        player.getInventory().setItem(SLOT, new ItemStack(Items.SPYGLASS));
        int with = SpyglassMaps.radius(128, player);

        helper.assertTrue(without == 128, "With no spyglass, the radius of the game: " + without);
        helper.assertTrue(with == 128 * SpyglassMaps.FACTOR, "With a spyglass, a larger radius: " + with);
        helper.succeed();
    }

    /** A fake player at the start of the test, that looks to the south (+Z). */
    private static ServerPlayer player(GameTestHelper helper, String name) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        BlockPos site = helper.absolutePos(BlockPos.ZERO.above());
        player.setPos(site.getX() + 0.5, site.getY(), site.getZ() + 0.5);
        player.setYRot(0);
        return player;
    }

    /** The player starts to look through a spyglass. */
    private static void scope(ServerPlayer player) {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SPYGLASS));
        player.startUsingItem(InteractionHand.MAIN_HAND);
    }

    /**
     * Past the normal radius, a player that looks through a spyglass explores a loaded chunk in front of it. A player
     * that only has a spyglass, or a chunk behind the player, stays unexplored.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void spyglassConeExploresALoadedChunkInFront(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ExplorationService service = ExplorationService.get().orElseThrow();
        ServerPlayer player = player(helper, "cartofold_cone_loaded");
        ChunkPos center = player.chunkPosition();
        int distance = service.normalRadius() + 2;
        ChunkPos front = new ChunkPos(center.x, center.z + distance);
        ChunkPos back = new ChunkPos(center.x, center.z - distance);
        level.setChunkForced(front.x, front.z, true);
        level.setChunkForced(back.x, back.z, true);
        helper.succeedWhen(() -> {
            helper.assertTrue(level.getChunkSource().getChunkNow(front.x, front.z) != null
                    && level.getChunkSource().getChunkNow(back.x, back.z) != null, "The forced chunks must load");
            try {
                long now = level.getGameTime();
                ExploredMask frontMask = service.mask(level.dimension(), player.getUUID(),
                        RegionPos.ofChunk(front.x, front.z), now);
                ExploredMask backMask = service.mask(level.dimension(), player.getUUID(),
                        RegionPos.ofChunk(back.x, back.z), now);
                player.getInventory().setItem(SLOT, new ItemStack(Items.SPYGLASS));
                service.explore(player);
                helper.assertFalse(frontMask.isChunkExplored(front.x, front.z),
                        "A spyglass in the inventory does not explore the cone");
                scope(player);
                helper.assertTrue(player.isScoping(), "The player looks through the spyglass");
                service.exploreSpyglass(player);
                helper.assertTrue(frontMask.isChunkExplored(front.x, front.z), "The chunk in front is explored");
                helper.assertFalse(backMask.isChunkExplored(back.x, back.z), "The chunk behind is not explored");
            } finally {
                level.setChunkForced(front.x, front.z, false);
                level.setChunkForced(back.x, back.z, false);
            }
        });
    }

    /**
     * Past the normal radius, a player that looks through a spyglass explores a chunk that is not loaded when
     * Cartofold has map data for it. A chunk with no map data stays unexplored. The exploration loads no chunk.
     */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void spyglassConeUsesTheMapDataAndLoadsNoChunk(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ExplorationService service = ExplorationService.get().orElseThrow();
        ServerPlayer player = player(helper, "cartofold_cone_data");
        ChunkPos center = player.chunkPosition();
        int length = SpyglassCone.length(service.normalRadius(), SpyglassCone.DEFAULT_RANGE);
        long now = level.getGameTime();
        ChunkPos sampled = null;
        ChunkPos empty = null;
        for (int dz = service.normalRadius() + 1; dz <= length && (sampled == null || empty == null); dz++) {
            ChunkPos chunk = new ChunkPos(center.x, center.z + dz);
            if (level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null) {
                continue;
            }
            MapRegion region = service.region(level.dimension(), RegionPos.ofChunk(chunk.x, chunk.z), now);
            if (sampled == null) {
                sampled = chunk;
                region.put(chunk.x, chunk.z, ChunkColumns.empty(), now);
            } else if (region.sampled(chunk.x, chunk.z) == MapRegion.NEVER) {
                empty = chunk;
            }
        }
        helper.assertTrue(sampled != null && empty != null, "Two chunks in front that are not loaded");
        ExploredMask sampledMask = service.mask(level.dimension(), player.getUUID(),
                RegionPos.ofChunk(sampled.x, sampled.z), now);
        ExploredMask emptyMask = service.mask(level.dimension(), player.getUUID(),
                RegionPos.ofChunk(empty.x, empty.z), now);

        service.explore(player);
        helper.assertFalse(sampledMask.isChunkExplored(sampled.x, sampled.z), "With no spyglass, no far chunk");
        scope(player);
        service.exploreSpyglass(player);

        helper.assertTrue(sampledMask.isChunkExplored(sampled.x, sampled.z), "The chunk with map data is explored");
        helper.assertFalse(emptyMask.isChunkExplored(empty.x, empty.z), "The chunk with no map data is not explored");
        helper.assertTrue(level.getChunkSource().getChunkNow(sampled.x, sampled.z) == null, "No load of the chunk");
        helper.assertTrue(level.getChunkSource().getChunkNow(empty.x, empty.z) == null, "No load of the chunk");
        helper.succeed();
    }

    /**
     * Measures the time of one exploration of the cone, for the range factors 1, 2 and 4. The log gives the times.
     */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void spyglassConeCost(GameTestHelper helper) {
        ExplorationService service = ExplorationService.get().orElseThrow();
        ServerPlayer player = player(helper, "cartofold_cone_cost");
        scope(player);
        StringBuilder report = new StringBuilder();
        try {
            for (double range : new double[] {1.0, 2.0, 4.0}) {
                CartofoldServerConfig.SPYGLASS_RANGE.set(range);
                long start = System.nanoTime();
                service.exploreSpyglass(player);
                long first = System.nanoTime() - start;
                start = System.nanoTime();
                for (int i = 0; i < COST_RUNS; i++) {
                    service.exploreSpyglass(player);
                }
                long average = (System.nanoTime() - start) / COST_RUNS;
                report.append(String.format(Locale.ROOT, " range %.0f: first %d us, next %d us.", range,
                        first / 1000, average / 1000));
                helper.assertTrue(average < COST_LIMIT_NANOS, "One exploration of the cone must cost less than 10 ms,"
                        + " range " + range + ": " + average / 1000 + " us");
            }
        } finally {
            CartofoldServerConfig.SPYGLASS_RANGE.set(SpyglassCone.DEFAULT_RANGE);
        }
        Cartofold.LOGGER.info("Cost of the cone of the spyglass:{}", report);
        helper.succeed();
    }
}
