package io.github.nicolasgoyon.cartofold.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.nicolasgoyon.cartofold.api.MapViewKind;
import io.github.nicolasgoyon.cartofold.api.client.EntityMarkerKinds;
import io.github.nicolasgoyon.cartofold.view.EntityKind;
import io.github.nicolasgoyon.cartofold.view.MapProjection;
import io.github.nicolasgoyon.cartofold.view.MarkerIcons;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.joml.Matrix4f;

/**
 * Draws the loaded entities on the minimap and on the map of the world: a dot with the color of the kind of the entity
 * (see {@link EntityKind}), or with the color of a kind of another mod (see {@link EntityMarkerKinds}). With the setting
 * {@code entities.heads}, a mob or a player shows its head with a thin outline and no frame (see {@link MobHeads}). The
 * settings {@code entities.headSize} and {@code entities.worldMap.headSize} give the size of a head in pixels of the
 * window. The outline is black, or has the color of the kind with the setting {@code entities.headKindOutline}. A mob
 * with no head in its model shows a small front view of its model. With the setting {@code entities.itemIcons}, an
 * item on the ground shows the icon of its item (see {@link ItemIcons}). At most {@link MarkerIcons#MAX_ICONS} entities
 * show as icons: the nearest. The settings of the client select the kinds for each view, and the server can stop each
 * kind and show only the players of the same team (see {@link ClientRules}). The client knows only the entities near
 * the player, so the dots show only near the
 * player.
 */
public final class EntityMarkers {
    /** The half side of a dot, in units of the screen, before the scale of the markers. */
    private static final float HALF = 1.5f;
    /** A dot of a player is larger by this factor. */
    private static final float PLAYER = 1.4f;
    private static final int OUTLINE = 0xFF000000;
    /** The width of the frame in the color of the kind around the icon of an item, in units of the screen. */
    private static final float FRAME = 1;
    /** The color in the frame of the icon of an item. */
    private static final int ITEM_BACKGROUND = 0xFF303030;

    private EntityMarkers() {
    }

    /**
     * The kinds of entities that a view shows now: the kinds of the settings of the view that the server lets show.
     *
     * @param kind the view: {@link MapViewKind#WORLD_MAP} for the map of the world, another kind for the minimap
     */
    public static int shown(MapViewKind kind) {
        Map<EntityKind, ModConfigSpec.BooleanValue> settings = kind == MapViewKind.WORLD_MAP
                ? CartofoldClientConfig.WORLD_MAP_ENTITIES : CartofoldClientConfig.ENTITIES;
        int mask = 0;
        for (Map.Entry<EntityKind, ModConfigSpec.BooleanValue> entry : settings.entrySet()) {
            if (entry.getValue().get()) {
                mask |= entry.getKey().bit();
            }
        }
        return mask & ClientRules.entities();
    }



    /**
     * Draws the entities of a dimension in the rectangle of a projection.
     *
     * @param labels the names of the markers: the players add their names to it, or null to show no name
     */
    public static void render(GuiGraphics graphics, ResourceKey<Level> dimension, MapProjection projection,
            MapViewKind view, float partialTick, @Nullable MapLabels labels) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        LocalPlayer player = minecraft.player;
        int shown = shown(view);
        if (level == null || player == null || shown == 0 || !level.dimension().equals(dimension)) {
            return;
        }
        float scale = CartofoldClientConfig.MARKER_SCALE.get().floatValue();
        float half = HALF * scale;
        float iconHalf = MarkerIcons.HALF * scale;
        double guiScale = minecraft.getWindow().getGuiScale();
        float headSide = MarkerIcons.headSide(view == MapViewKind.WORLD_MAP
                ? CartofoldClientConfig.WORLD_MAP_HEAD_SIZE.get() : CartofoldClientConfig.HEAD_SIZE.get(), guiScale);
        boolean heads = CartofoldClientConfig.ENTITY_HEADS.get();
        boolean items = CartofoldClientConfig.ITEM_ICONS.get();
        int height = CartofoldClientConfig.ENTITIES_HEIGHT.get();
        double playerY = player.getY();
        boolean sameTeamOnly = ClientRules.sameTeamOnly();
        List<? extends String> hidden = CartofoldClientConfig.HIDDEN_ENTITY_KINDS.get();
        List<Shown> entities = new ArrayList<>();
        for (Entity entity : level.entitiesForRendering()) {
            EntityKind kind = EntityKind.of(entity);
            // The player has its arrow, and the vehicle of the player is under the arrow.
            if (kind == null || !kind.in(shown) || entity == player || entity.hasIndirectPassenger(player)
                    || entity.isInvisibleTo(player)
                    || (entity instanceof Player other && !EntityKind.showsPlayer(player, other, sameTeamOnly))) {
                continue;
            }
            Optional<EntityMarkerKinds.Kind> modKind = EntityMarkerKinds.of(entity);
            if (modKind.isPresent() && hidden.contains(modKind.get().id().toString())) {
                continue;
            }
            int color = modKind.map(EntityMarkerKinds.Kind::color).orElse(kind.color());
            Vec3 position = entity.getPosition(partialTick);
            // A mob in a cave under the player is not on the surface map, and the reverse.
            if (height > 0 && Math.abs(position.y - playerY) > height) {
                continue;
            }
            double[] point = projection.toScreen(position.x, position.z);
            if (!projection.contains(point[0], point[1])) {
                continue;
            }
            entities.add(new Shown(entity, kind, color, (float) point[0], (float) point[1],
                    entity.distanceToSqr(player)));
        }
        MarkerIcons.Icon[] icons = iconsOf(entities, heads, items);
        Matrix4f matrix = graphics.pose().last().pose();
        BufferBuilder buffer = MapShapes.begin(VertexFormat.Mode.TRIANGLES);
        for (int i = 0; i < entities.size(); i++) {
            Shown entry = entities.get(i);
            float factor = entry.kind() == EntityKind.PLAYERS ? PLAYER : 1;
            float x = entry.x();
            float y = entry.y();
            float size;
            if (icons[i] == MarkerIcons.Icon.HEAD) {
                // A head has no frame: its outline follows its shape (see MobHeads).
                size = headSide / 2 * factor;
            } else {
                size = (icons[i] == MarkerIcons.Icon.ITEM ? iconHalf : half) * factor;
                // The icon of an item has a frame in the color of its kind, a dot is filled with this color.
                MapShapes.rectangle(buffer, matrix, x - size - 1, y - size - 1, x + size + 1, y + size + 1, OUTLINE);
                MapShapes.rectangle(buffer, matrix, x - size, y - size, x + size, y + size,
                        0xFF000000 | entry.color());
            }
            if (icons[i] == MarkerIcons.Icon.ITEM) {
                MapShapes.rectangle(buffer, matrix, x - size + FRAME, y - size + FRAME, x + size - FRAME,
                        y + size - FRAME, ITEM_BACKGROUND);
            }
            // A player that sneaks keeps its name hidden, as in the world.
            if (labels != null && entry.entity() instanceof Player other && !other.isDiscrete()) {
                labels.add(other.getDisplayName(), x, y + size + CartofoldClientConfig.markerSizes().nameOffset(),
                        false);
            }
        }
        MapShapes.draw(buffer);
        if (heads || items) {
            drawIcons(graphics, entities, icons, iconHalf, headSide, MarkerIcons.outlineOffsets(guiScale));
        }
    }

    /** Draws the heads with their outlines, then the icons of the items. */
    private static void drawIcons(GuiGraphics graphics, List<Shown> entities, MarkerIcons.Icon[] icons,
            float iconHalf, float headSide, float[][] offsets) {
        boolean kindOutline = CartofoldClientConfig.HEAD_KIND_OUTLINE.get();
        boolean depthTest = MobHeads.begin(graphics);
        for (int i = 0; i < entities.size(); i++) {
            Shown entry = entities.get(i);
            if (icons[i] == MarkerIcons.Icon.HEAD) {
                float factor = entry.kind() == EntityKind.PLAYERS ? PLAYER : 1;
                int outline = kindOutline ? 0xFF000000 | entry.color() : OUTLINE;
                MobHeads.draw(graphics, entry.entity(), entry.x(), entry.y(), headSide * factor, offsets, outline);
            }
        }
        MobHeads.end(graphics, depthTest);
        boolean drawn = false;
        for (int i = 0; i < entities.size(); i++) {
            Shown entry = entities.get(i);
            if (icons[i] == MarkerIcons.Icon.ITEM && entry.entity() instanceof ItemEntity item) {
                ItemIcons.draw(graphics, item.getItem(), entry.x(), entry.y(), 2 * (iconHalf - FRAME));
                drawn = true;
            }
        }
        // The draw of the items stops the depth test, and the mask of the round minimap needs it.
        if (drawn && depthTest) {
            RenderSystem.enableDepthTest();
        }
    }

    /** An entity that the view shows, with its point on the screen and its square distance to the player. */
    private record Shown(Entity entity, EntityKind kind, int color, float x, float y, double distance) {
    }

    /**
     * The icon of each entity (see {@link MarkerIcons#icon}). Only the nearest entities get an icon (see
     * {@link MarkerIcons#nearest}).
     */
    private static MarkerIcons.Icon[] iconsOf(List<Shown> entities, boolean heads, boolean items) {
        MarkerIcons.Icon[] icons = new MarkerIcons.Icon[entities.size()];
        double[] distances = new double[entities.size()];
        for (int i = 0; i < icons.length; i++) {
            Entity entity = entities.get(i).entity();
            boolean head = heads && (entity instanceof Mob || entity instanceof Player) && MobHeads.has(entity);
            icons[i] = MarkerIcons.icon(head, entity instanceof ItemEntity, heads, items);
            distances[i] = icons[i] != MarkerIcons.Icon.NONE ? entities.get(i).distance() : Double.POSITIVE_INFINITY;
        }
        boolean[] nearest = MarkerIcons.nearest(distances, MarkerIcons.MAX_ICONS);
        for (int i = 0; i < icons.length; i++) {
            if (!nearest[i]) {
                icons[i] = MarkerIcons.Icon.NONE;
            }
        }
        return icons;
    }
}
