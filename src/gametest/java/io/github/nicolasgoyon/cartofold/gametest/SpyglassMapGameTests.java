package io.github.nicolasgoyon.cartofold.gametest;

import com.mojang.authlib.GameProfile;
import io.github.nicolasgoyon.cartofold.Cartofold;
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
import net.minecraft.server.players.PlayerList;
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
    /**
     * The view distance of the server during a check of the cone. The GameTest server has a view distance of 0, so the
     * normal radius and the cone have no length.
     */
    private static final int VIEW_DISTANCE = 8;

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
     * Runs a check with the view distance {@link #VIEW_DISTANCE}, then sets the view distance of the server again. The
     * check runs in one tick: the other tests do not see the change.
     */
    private static void withViewDistance(GameTestHelper helper, Runnable check) {
        PlayerList players = helper.getLevel().getServer().getPlayerList();
        int old = players.getViewDistance();
        players.setViewDistance(VIEW_DISTANCE);
        try {
            check.run();
        } finally {
            players.setViewDistance(old);
        }
    }

    /** Explores the cone of a player with the default range and angle: the test does not use the settings file. */
    private static void exploreCone(ExplorationService service, ServerPlayer player) {
        service.exploreSpyglass(player, SpyglassCone.DEFAULT_RANGE, SpyglassCone.DEFAULT_ANGLE);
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
        int distance = VIEW_DISTANCE + 2;
        ChunkPos front = new ChunkPos(center.x, center.z + distance);
        ChunkPos back = new ChunkPos(center.x, center.z - distance);
        level.setChunkForced(front.x, front.z, true);
        level.setChunkForced(back.x, back.z, true);
        helper.succeedWhen(() -> {
            helper.assertTrue(level.getChunkSource().getChunkNow(front.x, front.z) != null
                    && level.getChunkSource().getChunkNow(back.x, back.z) != null, "The forced chunks must load");
            try {
                withViewDistance(helper, () -> checkLoadedChunks(helper, service, player, front, back));
            } finally {
                level.setChunkForced(front.x, front.z, false);
                level.setChunkForced(back.x, back.z, false);
            }
        });
    }

    private static void checkLoadedChunks(GameTestHelper helper, ExplorationService service, ServerPlayer player,
            ChunkPos front, ChunkPos back) {
                ServerLevel level = helper.getLevel();
                long now = level.getGameTime();
                ExploredMask frontMask = service.mask(level.dimension(), player.getUUID(),
                        RegionPos.ofChunk(front.x, front.z), now);
                ExploredMask backMask = service.mask(level.dimension(), player.getUUID(),
                        RegionPos.ofChunk(back.x, back.z), now);
                player.getInventory().setItem(SLOT, new ItemStack(Items.SPYGLASS));
                exploreCone(service, player);
                helper.assertFalse(frontMask.isChunkExplored(front.x, front.z),
                        "A spyglass in the inventory does not explore the cone");
                scope(player);
                helper.assertTrue(player.isScoping(), "The player looks through the spyglass");
                helper.assertFalse(ExplorationService.underground(player), "The player is not in a cave");
                exploreCone(service, player);
                helper.assertTrue(frontMask.isChunkExplored(front.x, front.z), "The chunk in front is explored,"
                        + " normal radius " + service.normalRadius());
                helper.assertFalse(backMask.isChunkExplored(back.x, back.z), "The chunk behind is not explored");
    }

    /**
     * Past the normal radius, a player that looks through a spyglass explores a chunk that is not loaded when
     * Cartofold has map data for it. A chunk with no map data stays unexplored. The exploration loads no chunk. The
     * test selects a direction of the view with chunks that are not loaded: the other tests load chunks near it.
     */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void spyglassConeUsesTheMapDataAndLoadsNoChunk(GameTestHelper helper) {
        withViewDistance(helper, () -> checkMapData(helper));
        helper.succeed();
    }

    private static void checkMapData(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ExplorationService service = ExplorationService.get().orElseThrow();
        ServerPlayer player = player(helper, "cartofold_cone_data");
        ChunkPos center = player.chunkPosition();
        int radius = service.normalRadius();
        int length = SpyglassCone.length(radius, SpyglassCone.DEFAULT_RANGE);
        long now = level.getGameTime();
        ChunkPos sampled = null;
        ChunkPos empty = null;
        for (int yaw = 0; yaw < 360 && (sampled == null || empty == null); yaw += 90) {
            SpyglassCone cone = new SpyglassCone(yaw, length, SpyglassCone.DEFAULT_ANGLE);
            sampled = null;
            empty = null;
            for (int dz = -length; dz <= length && (sampled == null || empty == null); dz++) {
                for (int dx = -length; dx <= length && (sampled == null || empty == null); dx++) {
                    ChunkPos chunk = new ChunkPos(center.x + dx, center.z + dz);
                    if (!cone.contains(dx, dz) || Math.max(Math.abs(dx), Math.abs(dz)) <= radius
                            || level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null) {
                        continue;
                    }
                    MapRegion region = service.region(level.dimension(), RegionPos.ofChunk(chunk.x, chunk.z), now);
                    if (region.sampled(chunk.x, chunk.z) != MapRegion.NEVER) {
                        continue;
                    }
                    if (sampled == null) {
                        sampled = chunk;
                    } else {
                        empty = chunk;
                    }
                }
            }
            player.setYRot(yaw);
        }
        helper.assertTrue(sampled != null && empty != null, "Two chunks in the cone that are not loaded");
        service.region(level.dimension(), RegionPos.ofChunk(sampled.x, sampled.z), now).put(sampled.x, sampled.z,
                ChunkColumns.empty(), now);
        ExploredMask sampledMask = service.mask(level.dimension(), player.getUUID(),
                RegionPos.ofChunk(sampled.x, sampled.z), now);
        ExploredMask emptyMask = service.mask(level.dimension(), player.getUUID(),
                RegionPos.ofChunk(empty.x, empty.z), now);

        service.explore(player);
        helper.assertFalse(sampledMask.isChunkExplored(sampled.x, sampled.z), "With no spyglass, no far chunk");
        scope(player);
        exploreCone(service, player);

        helper.assertTrue(sampledMask.isChunkExplored(sampled.x, sampled.z), "The chunk with map data is explored");
        helper.assertFalse(emptyMask.isChunkExplored(empty.x, empty.z), "The chunk with no map data is not explored");
        helper.assertTrue(level.getChunkSource().getChunkNow(sampled.x, sampled.z) == null, "No load of the chunk");
        helper.assertTrue(level.getChunkSource().getChunkNow(empty.x, empty.z) == null, "No load of the chunk");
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
        withViewDistance(helper, () -> measure(service, player, report, helper));
        Cartofold.LOGGER.info("Cost of the cone of the spyglass:{}", report);
        helper.succeed();
    }

    private static void measure(ExplorationService service, ServerPlayer player, StringBuilder report,
            GameTestHelper helper) {
        for (double range : new double[] {1.0, 2.0, 4.0}) {
            long start = System.nanoTime();
            service.exploreSpyglass(player, range, SpyglassCone.DEFAULT_ANGLE);
            long first = System.nanoTime() - start;
            start = System.nanoTime();
            for (int i = 0; i < COST_RUNS; i++) {
                service.exploreSpyglass(player, range, SpyglassCone.DEFAULT_ANGLE);
            }
            long average = (System.nanoTime() - start) / COST_RUNS;
            report.append(String.format(Locale.ROOT, " range %.0f: first %d us, next %d us.", range, first / 1000,
                    average / 1000));
            helper.assertTrue(average < COST_LIMIT_NANOS, "One exploration of the cone must cost less than 10 ms,"
                    + " range " + range + ": " + average / 1000 + " us");
        }
    }
}
