package io.github.nicolasgoyon.cartofold.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.nicolasgoyon.cartofold.Cartofold;
import io.github.nicolasgoyon.cartofold.api.LayerContent;
import io.github.nicolasgoyon.cartofold.api.MapMarker;
import io.github.nicolasgoyon.cartofold.api.MapViewKind;
import io.github.nicolasgoyon.cartofold.network.SurveyMapPayload;
import io.github.nicolasgoyon.cartofold.paper.PaperMapGeometry;
import io.github.nicolasgoyon.cartofold.paper.PaperOverlay;
import io.github.nicolasgoyon.cartofold.paper.SurveyMapLookup;
import io.github.nicolasgoyon.cartofold.paper.SurveyMarker;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.AtlasIds;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fStack;

/**
 * Draws a survey map: its pixels and its layers in one texture, then its markers and the player. A map draws in the
 * world (in the hands and in the item frames) and in the screens.
 *
 * <ul>
 *   <li>The map is 128 x 128 units from the origin of the pose, as a vanilla map.</li>
 *   <li>The texture of a map changes when the server sends new data of the map, or when the layers change. A texture
 *       with no use for {@link #IDLE_MILLIS} milliseconds is freed.</li>
 *   <li>The layers show only on the explored pixels (see {@link PaperOverlay}).</li>
 * </ul>
 *
 * <p>Use this class on the render thread only.
 */
@EventBusSubscriber(modid = Cartofold.MOD_ID, value = Dist.CLIENT)
public final class SurveyMapRenderer {
    /** A texture with no use for this number of milliseconds is freed. */
    public static final long IDLE_MILLIS = 30_000L;
    private static final int SIZE = PaperMapGeometry.SIZE;
    /** The size of the icon of a marker of a layer: the size of an icon of a vanilla map. */
    private static final int ICON_SIZE = 8;
    /** The depth of the icons of the layers in the world: above the map, and under the decorations. */
    private static final float ICON_DEPTH = -0.015f;
    private static final Map<Integer, Texture> TEXTURES = new HashMap<>();

    private SurveyMapRenderer() {
    }

    /** The texture of a map, with the data that it shows. */
    private static final class Texture {
        final Identifier location;
        final DynamicTexture texture;
        int key;
        long lastUse;

        Texture(int id) {
            this.location = Identifier.fromNamespaceAndPath(Cartofold.MOD_ID, "survey_map/" + id);
            this.texture = new DynamicTexture(location::toString, SIZE, SIZE, true);
            Minecraft.getInstance().getTextureManager().register(location, texture);
        }
    }

    /**
     * Draws a map in the world, with the vanilla draw of the decorations.
     *
     * @param pose        the pose of the map: the map is 128 x 128 units from the origin
     * @param collector   the collector of the draws of the frame
     * @param map         the data of the map
     * @param packedLight the light of the map
     * @param showPlayer  true to show the player that holds the map
     */
    public static void render(PoseStack pose, SubmitNodeCollector collector, SurveyMapPayload map, int packedLight,
            boolean showPlayer) {
        List<LayerContent> layers = visibleLayers();
        Texture texture = prepare(map, layers);
        for (Icon icon : icons(map, layers)) {
            float half = ICON_SIZE / 2f;
            collector.submitCustomGeometry(pose, RenderTypes.text(icon.texture()), (matrix, consumer) -> {
                consumer.addVertex(matrix, icon.x() - half, icon.z() + half, ICON_DEPTH).setColor(icon.color())
                        .setUv(0, 1).setLight(packedLight);
                consumer.addVertex(matrix, icon.x() + half, icon.z() + half, ICON_DEPTH).setColor(icon.color())
                        .setUv(1, 1).setLight(packedLight);
                consumer.addVertex(matrix, icon.x() + half, icon.z() - half, ICON_DEPTH).setColor(icon.color())
                        .setUv(1, 0).setLight(packedLight);
                consumer.addVertex(matrix, icon.x() - half, icon.z() - half, ICON_DEPTH).setColor(icon.color())
                        .setUv(0, 0).setLight(packedLight);
            });
        }
        MapRenderState state = new MapRenderState();
        state.texture = texture.location;
        for (MapDecoration decoration : decorations(map, showPlayer)) {
            MapRenderState.MapDecorationRenderState entry = new MapRenderState.MapDecorationRenderState();
            entry.type = decoration.type();
            entry.atlasSprite = sprite(decoration);
            entry.x = decoration.x();
            entry.y = decoration.y();
            entry.rot = decoration.rot();
            entry.name = decoration.name().orElse(null);
            entry.renderOnFrame = true;
            state.decorations.add(entry);
        }
        Minecraft.getInstance().getMapRenderer().render(state, pose, collector, false, packedLight);
    }

    /**
     * Draws a map in a screen, at the origin of the pose of the screen: the map is 128 x 128 units.
     *
     * @param graphics the graphics of the screen
     * @param map      the data of the map
     */
    public static void render(GuiGraphicsExtractor graphics, SurveyMapPayload map) {
        List<LayerContent> layers = visibleLayers();
        Texture texture = prepare(map, layers);
        Matrix3x2f origin = new Matrix3x2f(graphics.pose());
        GuiMesh base = GuiMesh.textured(graphics, texture.location);
        base.texturedRectangle(origin, 0, 0, SIZE, SIZE, -1);
        base.submit();
        float half = ICON_SIZE / 2f;
        for (Icon icon : icons(map, layers)) {
            GuiMesh mesh = GuiMesh.textured(graphics, icon.texture());
            mesh.texturedRectangle(origin, icon.x() - half, icon.z() - half, icon.x() + half, icon.z() + half,
                    icon.color());
            mesh.submit();
        }
        Font font = Minecraft.getInstance().font;
        Matrix3x2fStack pose = graphics.pose();
        for (MapDecoration decoration : decorations(map, false)) {
            TextureAtlasSprite sprite = sprite(decoration);
            Matrix3x2f matrix = new Matrix3x2f(origin).translate(decoration.x() / 2.0f + 64.0f,
                    decoration.y() / 2.0f + 64.0f).rotate((float) Math.toRadians(decoration.rot() * 360 / 16.0f))
                    .scale(4.0f, 4.0f).translate(-0.125f, 0.125f);
            GuiMesh mesh = GuiMesh.textured(graphics, sprite.atlasLocation());
            mesh.texturedRectangle(matrix, -1, -1, 1, 1, sprite.getU0(), sprite.getV1(), sprite.getU1(),
                    sprite.getV0(), -1);
            mesh.submit();
            if (decoration.name().isPresent()) {
                Component name = decoration.name().get();
                float width = font.width(name);
                float scale = Mth.clamp(25.0f / width, 0.0f, 6.0f / 9.0f);
                pose.pushMatrix();
                pose.translate(decoration.x() / 2.0f + 64.0f - width * scale / 2.0f, decoration.y() / 2.0f + 64.0f
                        + 4.0f);
                pose.scale(scale, scale);
                graphics.text(font, name, 0, 0, -1, false);
                pose.popMatrix();
            }
        }
    }

    /** The layers that the paper maps show. */
    private static List<LayerContent> visibleLayers() {
        return ClientLayers.get().contents().stream()
                .filter(content -> LayerRenderer.visible(content.info(), MapViewKind.PAPER)).toList();
    }

    /** The texture of a map, with its pixels and its layers of now. */
    private static Texture prepare(SurveyMapPayload map, List<LayerContent> layers) {
        Texture texture = TEXTURES.computeIfAbsent(map.id(), Texture::new);
        texture.lastUse = Util.getMillis();
        int key = Objects.hash(System.identityHashCode(map), ClientLayers.get().version(),
                CartofoldClientConfig.HIDDEN_LAYERS.get());
        if (key != texture.key) {
            texture.key = key;
            draw(texture, map, layers);
        }
        return texture;
    }

    /**
     * An icon of a marker of a layer on a map.
     *
     * @param x     the X of the center, in pixels of the map
     * @param z     the Z of the center, in pixels of the map
     * @param color the color, in ARGB
     */
    private record Icon(Identifier texture, int x, int z, int color) {
    }

    /** The icons of the markers of the layers, on the explored pixels of the map. */
    private static List<Icon> icons(SurveyMapPayload map, List<LayerContent> layers) {
        PaperMapGeometry geometry = new PaperMapGeometry(map.centerX(), map.centerZ(), map.scale());
        List<Icon> icons = new ArrayList<>();
        for (LayerContent layer : layers) {
            for (MapMarker marker : layer.markers()) {
                int x = geometry.pixelX(marker.pos().getX());
                int z = geometry.pixelZ(marker.pos().getZ());
                if (marker.icon().isEmpty() || !marker.dimension().equals(map.dimension()) || x < 0 || z < 0
                        || x >= SIZE || z >= SIZE || map.colors()[x + z * SIZE] == 0) {
                    continue;
                }
                int color = marker.tinted() ? 0xFF000000 | marker.color() : -1;
                icons.add(new Icon(marker.icon().get(), x, z, color));
            }
        }
        return icons;
    }

    /** The decorations of a map: its markers, then the player that holds the map. */
    private static List<MapDecoration> decorations(SurveyMapPayload map, boolean showPlayer) {
        List<MapDecoration> decorations = new ArrayList<>();
        PaperMapGeometry geometry = new PaperMapGeometry(map.centerX(), map.centerZ(), map.scale());
        for (SurveyMarker marker : map.markers()) {
            Optional<Holder.Reference<MapDecorationType>> type = decorationType(marker.type());
            if (type.isPresent()) {
                byte x = decorationCoordinate(marker.pos().getX() + 0.5, map.centerX(), geometry.factor());
                byte z = decorationCoordinate(marker.pos().getZ() + 0.5, map.centerZ(), geometry.factor());
                Optional<Component> name = marker.name().isEmpty() ? Optional.empty()
                        : Optional.of(Component.literal(marker.name()));
                decorations.add(new MapDecoration(type.get(), x, z, (byte) 8, name));
            }
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (showPlayer && player != null && player.level().dimension().equals(map.dimension())) {
            double dx = (player.getX() - map.centerX()) / geometry.factor() * 2;
            double dz = (player.getZ() - map.centerZ()) / geometry.factor() * 2;
            boolean inside = Math.abs(dx) < 128 && Math.abs(dz) < 128;
            byte x = (byte) Mth.clamp(Math.round(dx), -128, 127);
            byte z = (byte) Mth.clamp(Math.round(dz), -128, 127);
            byte rot = (byte) (inside ? Math.round(player.getYRot() * 16 / 360.0) & 15 : 0);
            decorations.add(new MapDecoration(inside ? MapDecorationTypes.PLAYER : MapDecorationTypes.PLAYER_OFF_MAP,
                    x, z, rot, Optional.empty()));
        }
        return decorations;
    }

    private static TextureAtlasSprite sprite(MapDecoration decoration) {
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.MAP_DECORATIONS)
                .getSprite(decoration.getSpriteLocation());
    }

    private static byte decorationCoordinate(double block, int center, int factor) {
        return (byte) Mth.clamp(Math.round((block - center) / factor * 2), -128, 127);
    }

    private static Optional<Holder.Reference<MapDecorationType>> decorationType(Identifier id) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return Optional.empty();
        }
        return minecraft.level.registryAccess().lookupOrThrow(Registries.MAP_DECORATION_TYPE)
                .get(ResourceKey.create(Registries.MAP_DECORATION_TYPE, id));
    }

    private static void draw(Texture texture, SurveyMapPayload map, List<LayerContent> layers) {
        NativeImage image = texture.texture.getPixels();
        if (image == null) {
            return;
        }
        int[] overlay = layers.isEmpty() ? null : PaperOverlay.render(new PaperMapGeometry(map.centerX(),
                map.centerZ(), map.scale()), map.dimension(), map.colors(), layers);
        for (int z = 0; z < SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                int index = x + z * SIZE;
                int packed = map.colors()[index] & 0xFF;
                int base = packed == 0 ? 0 : ARGB.toABGR(MapColor.getColorFromPackedId(packed));
                image.setPixelABGR(x, z, overlay == null ? base : over(base, overlay[index]));
            }
        }
        texture.texture.upload();
    }

    /** A color in ABGR above an opaque or transparent color in ABGR. */
    private static int over(int below, int above) {
        int alpha = above >>> 24;
        if (alpha == 0) {
            return below;
        }
        if (alpha == 0xFF || below == 0) {
            return above;
        }
        int mixed = 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int channel = (((above >> shift) & 0xFF) * alpha + ((below >> shift) & 0xFF) * (255 - alpha)) / 255;
            mixed |= channel << shift;
        }
        return mixed;
    }

    @SubscribeEvent
    public static void onRenderFrame(RenderFrameEvent.Post event) {
        long now = Util.getMillis();
        TEXTURES.values().removeIf(texture -> {
            boolean idle = now - texture.lastUse >= IDLE_MILLIS;
            if (idle) {
                Minecraft.getInstance().getTextureManager().release(texture.location);
            }
            return idle;
        });
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        TEXTURES.values().forEach(texture -> Minecraft.getInstance().getTextureManager().release(texture.location));
        TEXTURES.clear();
        SurveyMapLookup.clear();
    }
}
