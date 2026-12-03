package io.github.nicolasgoyon.cartofold;

import io.github.nicolasgoyon.cartofold.server.SpyglassCone;
import io.github.nicolasgoyon.cartofold.view.EntityKind;
import java.util.EnumMap;
import java.util.Map;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The settings of the server, in the folder {@code serverconfig} of the world. The server sends its rules to each
 * player (see {@link io.github.nicolasgoyon.cartofold.server.ServerRules}).
 */
public final class CartofoldServerConfig {
    public static final ModConfigSpec SPEC;
    /** For each kind of entity: true if the maps of the players can show it. */
    public static final Map<EntityKind, ModConfigSpec.BooleanValue> ENTITIES = new EnumMap<>(EntityKind.class);
    /** True if the maps show only the players of the team of the player. */
    public static final ModConfigSpec.BooleanValue SAME_TEAM_ONLY;
    /** The length of the cone of a spyglass, as a multiple of the normal radius (see {@link SpyglassCone}). */
    public static final ModConfigSpec.DoubleValue SPYGLASS_RANGE;
    /** The full angle of the cone of a spyglass, in degrees (see {@link SpyglassCone}). */
    public static final ModConfigSpec.DoubleValue SPYGLASS_ANGLE;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("The entities that the minimaps and the maps of the world of the players can show. A server"
                + " can stop them for a fair game.").translation("cartofold.configuration.server.entities")
                .push("entities");
        for (EntityKind kind : EntityKind.values()) {
            ENTITIES.put(kind, builder.comment("Let the maps of the players show the " + kind.key() + ".")
                    .translation("cartofold.configuration.server.entities." + kind.key()).define(kind.key(), true));
        }
        SAME_TEAM_ONLY = builder.comment("The maps of a player show only the other players of its team. A player with no"
                + " team sees no other player.").translation("cartofold.configuration.server.entities.same_team_only")
                .define("sameTeamOnly", false);
        builder.pop();
        builder.comment("The exploration of the maps.").translation("cartofold.configuration.server.exploration")
                .push("exploration");
        SPYGLASS_RANGE = builder.comment("A player that looks through a spyglass discovers a cone in the direction of"
                + " the view. The length of the cone is the normal radius times this factor. Only the chunks that the"
                + " server has in memory and the chunks with map data count.")
                .translation("cartofold.configuration.server.exploration.spyglass_range")
                .defineInRange("spyglassRange", SpyglassCone.DEFAULT_RANGE, SpyglassCone.MIN_RANGE,
                        SpyglassCone.MAX_RANGE);
        SPYGLASS_ANGLE = builder.comment("The full angle of the cone of the spyglass, in degrees.")
                .translation("cartofold.configuration.server.exploration.spyglass_angle")
                .defineInRange("spyglassAngle", SpyglassCone.DEFAULT_ANGLE, SpyglassCone.MIN_ANGLE,
                        SpyglassCone.MAX_ANGLE);
        builder.pop();
        SPEC = builder.build();
    }

    private CartofoldServerConfig() {
    }

    /** The range factor of the cone of a spyglass, or its default value before the load of the settings. */
    public static double spyglassRange() {
        return SPEC.isLoaded() ? SPYGLASS_RANGE.get() : SpyglassCone.DEFAULT_RANGE;
    }

    /** The full angle of the cone of a spyglass, or its default value before the load of the settings. */
    public static double spyglassAngle() {
        return SPEC.isLoaded() ? SPYGLASS_ANGLE.get() : SpyglassCone.DEFAULT_ANGLE;
    }

    /** The kinds of entities that the maps of the players can show, as a set of bits (see {@link EntityKind#bit}). */
    public static int entities() {
        int mask = 0;
        for (Map.Entry<EntityKind, ModConfigSpec.BooleanValue> entry : ENTITIES.entrySet()) {
            if (entry.getValue().get()) {
                mask |= entry.getKey().bit();
            }
        }
        return mask;
    }
}
