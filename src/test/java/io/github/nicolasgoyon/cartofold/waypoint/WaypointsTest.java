package io.github.nicolasgoyon.cartofold.waypoint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

class WaypointsTest {
    private static final ResourceKey<Level> OVERWORLD =
            ResourceKey.create(Registries.DIMENSION, Identifier.withDefaultNamespace("overworld"));

    private static Waypoint waypoint(String name, boolean death) {
        return new Waypoint(UUID.randomUUID(), name, 0x123456, OVERWORLD, new BlockPos(1, 64, -3), death);
    }

    @Test
    void waypointCutsItsNameAndItsColor() {
        Waypoint waypoint = new Waypoint(UUID.randomUUID(), "  " + "a".repeat(40) + " ", 0xFF00FF00, OVERWORLD,
                BlockPos.ZERO, false);

        assertEquals(Waypoints.MAX_NAME, waypoint.name().length());
        assertEquals(0x00FF00, waypoint.color());
    }

    @Test
    void codecsKeepTheWaypoint() {
        Waypoint waypoint = waypoint("Home", true);

        JsonElement json = Waypoints.LIST_CODEC.encodeStart(JsonOps.INSTANCE, List.of(waypoint)).getOrThrow();
        assertEquals(List.of(waypoint), Waypoints.LIST_CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());

        ByteBuf buf = Unpooled.buffer();
        Waypoint.STREAM_CODEC.encode(buf, waypoint);
        assertEquals(waypoint, Waypoint.STREAM_CODEC.decode(buf));
    }

    @Test
    void setAddsOrChangesTheWaypoint() {
        Waypoint home = waypoint("Home", false);
        List<Waypoint> list = Waypoints.set(List.of(), home);
        Waypoint renamed = new Waypoint(home.id(), "Base", home.color(), OVERWORLD, home.pos(), false);

        list = Waypoints.set(list, renamed);

        assertEquals(List.of(renamed), list);
        assertEquals(List.of(), Waypoints.remove(list, home.id()));
    }

    @Test
    void fullListRefusesANewWaypoint() {
        List<Waypoint> list = new ArrayList<>();
        for (int i = 0; i < Waypoints.MAX_WAYPOINTS; i++) {
            list.add(waypoint("W" + i, false));
        }
        List<Waypoint> full = List.copyOf(list);

        assertSame(full, Waypoints.set(full, waypoint("More", false)));
        assertSame(full, Waypoints.addDeath(full, waypoint("", true)));
    }

    @Test
    void newDeathRemovesTheOldestDeath() {
        Waypoint home = waypoint("Home", false);
        List<Waypoint> list = List.of(home);
        List<Waypoint> deaths = new ArrayList<>();
        for (int i = 0; i < Waypoints.MAX_DEATHS + 1; i++) {
            Waypoint death = waypoint("", true);
            deaths.add(death);
            list = Waypoints.addDeath(list, death);
        }

        assertEquals(Waypoints.MAX_DEATHS + 1, list.size());
        assertTrue(list.contains(home));
        assertTrue(!list.contains(deaths.get(0)));
        assertTrue(list.contains(deaths.get(Waypoints.MAX_DEATHS)));
    }

    /** A distance under 0 follows the settings, and a distance over the limit goes to the limit. */
    @Test
    void distancesStayInTheirRange() {
        Waypoint waypoint = waypoint("Home", false).withDistances(-7, 1_000_000);

        assertEquals(Waypoint.DEFAULT, waypoint.minDistance());
        assertEquals(Waypoint.MAX_DISTANCE, waypoint.maxDistance());
    }

    @Test
    void defaultDistanceIsTheDistanceOfTheSettings() {
        Waypoint waypoint = waypoint("Home", false).withDistances(Waypoint.DEFAULT, 300);

        assertEquals(50, waypoint.minDistance(50));
        assertEquals(300, waypoint.maxDistance(1000));
    }

    /** A waypoint saved before the distances follows the settings. */
    @Test
    void oldWaypointHasTheDefaultDistances() {
        JsonElement json = Waypoint.CODEC.encodeStart(JsonOps.INSTANCE, waypoint("Home", false)).getOrThrow();
        json.getAsJsonObject().remove("minDistance");
        json.getAsJsonObject().remove("maxDistance");

        Waypoint read = Waypoint.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();

        assertEquals(Waypoint.DEFAULT, read.minDistance());
        assertEquals(Waypoint.DEFAULT, read.maxDistance());
    }

    @Test
    void distancesGoThroughTheNetwork() {
        Waypoint waypoint = waypoint("Home", true).withDistances(0, 250);
        ByteBuf buffer = Unpooled.buffer();

        Waypoint.STREAM_CODEC.encode(buffer, waypoint);

        assertEquals(waypoint, Waypoint.STREAM_CODEC.decode(buffer));
    }

    @Test
    void codecsKeepEachIcon() {
        for (WaypointIcon icon : WaypointIcon.values()) {
            Waypoint waypoint = waypoint("Home", false).withIcon(icon);
            JsonElement json = Waypoint.CODEC.encodeStart(JsonOps.INSTANCE, waypoint).getOrThrow();
            ByteBuf buffer = Unpooled.buffer();
            Waypoint.STREAM_CODEC.encode(buffer, waypoint);

            assertEquals(waypoint, Waypoint.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
            assertEquals(waypoint, Waypoint.STREAM_CODEC.decode(buffer));
        }
    }

    /** A missing, unknown or invalid icon gives no icon, and the waypoint stays. */
    @Test
    void unknownIconGivesNoIcon() {
        Waypoint waypoint = waypoint("Home", false).withIcon(WaypointIcon.CREEPER);
        JsonElement json = Waypoint.CODEC.encodeStart(JsonOps.INSTANCE, waypoint).getOrThrow();
        Waypoint plain = waypoint.withIcon(WaypointIcon.NONE);

        json.getAsJsonObject().addProperty("icon", "unknown");
        assertEquals(plain, Waypoint.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        json.getAsJsonObject().addProperty("icon", 3);
        assertEquals(plain, Waypoint.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        json.getAsJsonObject().remove("icon");
        assertEquals(plain, Waypoint.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());

        ByteBuf buffer = Unpooled.buffer();
        ByteBufCodecs.VAR_INT.encode(buffer, 10_000);
        assertEquals(WaypointIcon.NONE, WaypointIcon.STREAM_CODEC.decode(buffer));
    }

    @Test
    void eachIconHasItsTexture() {
        for (WaypointIcon icon : WaypointIcon.values()) {
            if (icon != WaypointIcon.NONE) {
                assertNotNull(WaypointIcon.class.getResource("/assets/cartofold/" + icon.texture().getPath()),
                        icon.id());
            }
        }
    }

    @Test
    void tintKeepsTheDrawingVisible() {
        assertEquals(0x5FC720, WaypointIcon.tint(0x5FC720));
        assertEquals(0x505050, WaypointIcon.tint(0x000000));
        assertEquals(0x505040, WaypointIcon.tint(0x101000));
    }
}
