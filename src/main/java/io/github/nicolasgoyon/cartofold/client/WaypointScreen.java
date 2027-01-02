package io.github.nicolasgoyon.cartofold.client;

import io.github.nicolasgoyon.cartofold.network.WaypointActionPayload;
import io.github.nicolasgoyon.cartofold.waypoint.Waypoint;
import io.github.nicolasgoyon.cartofold.waypoint.WaypointIcon;
import io.github.nicolasgoyon.cartofold.waypoint.Waypoints;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.joml.Matrix3x2f;

/**
 * Adds or changes a waypoint: its name, its position, its color, its icon and its distances in the world. An empty distance
 * follows the settings of the client. A waypoint that exists can also be removed.
 */
public final class WaypointScreen extends Screen {
    private static final int FIELD_WIDTH = 200;
    private static final int COORDINATE_WIDTH = 64;
    private static final int ROW = 24;
    /** The space above the fields of the distances, for their names. */
    private static final int LABEL = 11;
    /** The side of a button of a color, in units of the screen. */
    private static final int COLOR_SIZE = 12;
    /** The side of a button of an icon, in units of the screen. */
    private static final int ICON_SIZE = 18;
    private static final int ICON_COLUMNS = 11;
    private static final int COLORS_TOP = ROW * 2;
    private static final int ICONS_TOP = COLORS_TOP + COLOR_SIZE + 4;
    private static final int DISTANCES_TOP = ICONS_TOP
            + ICON_SIZE * Math.ceilDiv(WaypointIcon.values().length, ICON_COLUMNS) + 4;
    private static final int BUTTONS_TOP = DISTANCES_TOP + LABEL + ROW;
    /** The space above the first field, for the title. */
    private static final int TITLE = 16;

    @Nullable
    private final Screen parent;
    private final Waypoint original;
    private final boolean exists;
    private int color;
    private WaypointIcon icon;
    @Nullable
    private EditBox name;
    @Nullable
    private EditBox x;
    @Nullable
    private EditBox y;
    @Nullable
    private EditBox z;
    @Nullable
    private EditBox minDistance;
    @Nullable
    private EditBox maxDistance;

    private WaypointScreen(@Nullable Screen parent, Waypoint original, boolean exists) {
        super(Component.translatable(exists ? "cartofold.waypoint.edit" : "cartofold.waypoint.add"));
        this.parent = parent;
        this.original = original;
        this.exists = exists;
        this.color = original.color();
        this.icon = original.icon();
    }

    /** A screen to add a waypoint at a position, in gray with no icon. */
    public static WaypointScreen add(@Nullable Screen parent, ResourceKey<Level> dimension, BlockPos pos) {
        Waypoint waypoint = new Waypoint(UUID.randomUUID(),
                Component.translatable("cartofold.waypoint").getString(), Waypoint.DEFAULT_COLOR, dimension, pos, false);
        return new WaypointScreen(parent, waypoint, false);
    }

    /** A screen to change or to remove a waypoint. */
    public static WaypointScreen edit(@Nullable Screen parent, Waypoint waypoint) {
        return new WaypointScreen(parent, waypoint, true);
    }

    @Override
    protected void init() {
        int left = width / 2 - FIELD_WIDTH / 2;
        int top = top();
        name = addRenderableWidget(new EditBox(font, left, top, FIELD_WIDTH, 20,
                Component.translatable("cartofold.waypoint.name")));
        name.setMaxLength(Waypoints.MAX_NAME);
        name.setValue(original.name().isEmpty() ? WaypointMarkers.name(original).getString() : original.name());
        int gap = (FIELD_WIDTH - COORDINATE_WIDTH * 3) / 2;
        x = coordinate(left, top + ROW, original.pos().getX(), "X");
        y = coordinate(left + COORDINATE_WIDTH + gap, top + ROW, original.pos().getY(), "Y");
        z = coordinate(left + (COORDINATE_WIDTH + gap) * 2, top + ROW, original.pos().getZ(), "Z");
        DyeColor[] colors = DyeColor.values();
        for (int i = 0; i < colors.length; i++) {
            addRenderableWidget(new ColorButton(left + (FIELD_WIDTH - COLOR_SIZE) * i / (colors.length - 1),
                    top + COLORS_TOP, colors[i]));
        }
        WaypointIcon[] icons = WaypointIcon.values();
        for (int i = 0; i < icons.length; i++) {
            addRenderableWidget(new IconButton(left + (FIELD_WIDTH - ICON_SIZE) * (i % ICON_COLUMNS) / (ICON_COLUMNS - 1),
                    top + ICONS_TOP + ICON_SIZE * (i / ICON_COLUMNS), icons[i]));
        }
        int half = (FIELD_WIDTH - 4) / 2;
        minDistance = distance(left, top + DISTANCES_TOP + LABEL, half, original.minDistance(),
                CartofoldClientConfig.HUD_MIN_DISTANCE.get(), "cartofold.waypoint.min_distance");
        maxDistance = distance(left + half + 4, top + DISTANCES_TOP + LABEL, half, original.maxDistance(),
                CartofoldClientConfig.HUD_MAX_DISTANCE.get(), "cartofold.waypoint.max_distance");
        int buttonWidth = exists ? (FIELD_WIDTH - 8) / 3 : (FIELD_WIDTH - 4) / 2;
        int buttonY = top + BUTTONS_TOP;
        addRenderableWidget(Button.builder(Component.translatable("cartofold.waypoint.save"), button -> save())
                .bounds(left, buttonY, buttonWidth, 20).build());
        int next = left + buttonWidth + 4;
        if (exists) {
            addRenderableWidget(Button.builder(Component.translatable("cartofold.waypoint.remove"),
                    button -> send(original, true)).bounds(next, buttonY, buttonWidth, 20).build());
            next += buttonWidth + 4;
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), button -> onClose())
                .bounds(next, buttonY, buttonWidth, 20).build());
        setInitialFocus(name);
    }

    private EditBox coordinate(int left, int top, int value, String label) {
        EditBox box = addRenderableWidget(new EditBox(font, left, top, COORDINATE_WIDTH, 20, Component.literal(label)));
        box.setMaxLength(9);
        box.setFilter(text -> text.matches("-?\\d*"));
        box.setValue(Integer.toString(value));
        return box;
    }

    /** The top of the first field. */
    private int top() {
        return Math.max(TITLE, (height - BUTTONS_TOP - 20 + TITLE) / 2);
    }

    /**
     * A field of a distance. An empty field follows the settings: its hint gives the distance of the settings.
     *
     * @param value    the distance of the waypoint, or {@link Waypoint#DEFAULT}
     * @param settings the distance of the settings
     */
    private EditBox distance(int left, int top, int width, int value, int settings, String key) {
        EditBox box = addRenderableWidget(new EditBox(font, left, top, width, 20, Component.translatable(key)));
        box.setMaxLength(6);
        box.setFilter(text -> text.matches("\\d*"));
        box.setValue(value == Waypoint.DEFAULT ? "" : Integer.toString(value));
        box.setHint(Component.translatable("cartofold.waypoint.default_distance", settings)
                .withStyle(ChatFormatting.DARK_GRAY));
        box.setTooltip(Tooltip.create(Component.translatable(key + ".tooltip")));
        return box;
    }

    /** The distance of a field, or {@link Waypoint#DEFAULT} for an empty field. */
    private static int distance(@Nullable EditBox box) {
        return box == null || box.getValue().isEmpty() ? Waypoint.DEFAULT : parse(box, Waypoint.DEFAULT);
    }

    private static int parse(@Nullable EditBox box, int fallback) {
        try {
            return box == null ? fallback : Integer.parseInt(box.getValue());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void save() {
        BlockPos pos = new BlockPos(parse(x, original.pos().getX()), parse(y, original.pos().getY()),
                parse(z, original.pos().getZ()));
        String text = name == null ? original.name() : name.getValue();
        boolean death = original.death() && text.equals(WaypointMarkers.name(original).getString());
        send(new Waypoint(original.id(), death ? "" : text, color, original.dimension(), pos, death,
                distance(minDistance), distance(maxDistance), icon), false);
    }

    private void send(Waypoint waypoint, boolean remove) {
        ClientPacketDistributor.sendToServer(new WaypointActionPayload(waypoint, remove));
        onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int left = width / 2 - FIELD_WIDTH / 2;
        int top = top();
        graphics.centeredText(font, title, width / 2, top - 13, 0xFFFFFFFF);
        int half = (FIELD_WIDTH - 4) / 2;
        graphics.text(font, Component.translatable("cartofold.waypoint.min_distance"), left, top + DISTANCES_TOP,
                0xFFA0A0A0);
        graphics.text(font, Component.translatable("cartofold.waypoint.max_distance"), left + half + 4,
                top + DISTANCES_TOP, 0xFFA0A0A0);
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** A button with a frame: white when it is the selection or when the mouse or the keyboard is on it. */
    private abstract static class ChoiceButton extends Button {
        private static final int FRAME = 0xFF101010;
        private static final int SELECTED = 0xFFFFFFFF;
        private static final int HOVERED = 0xFFA0A0A0;

        ChoiceButton(int x, int y, int size, Component name, OnPress onPress) {
            super(x, y, size, size, name, onPress, DEFAULT_NARRATION);
            setTooltip(Tooltip.create(name));
        }

        abstract boolean selected();

        /** Draws a square with the frame of the button. */
        void drawSquare(GuiGraphicsExtractor graphics, int fill) {
            int frame = selected() ? SELECTED : isHoveredOrFocused() ? HOVERED : FRAME;
            graphics.fill(getX(), getY(), getX() + width, getY() + height, frame);
            graphics.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, fill);
        }
    }

    /** The color of a button of the palette, in RGB. The light gray is the color of a new waypoint. */
    private static int rgb(DyeColor dye) {
        return dye == DyeColor.LIGHT_GRAY ? Waypoint.DEFAULT_COLOR : dye.getTextColor();
    }

    /** Selects a color. */
    private final class ColorButton extends ChoiceButton {
        private final int value;

        ColorButton(int x, int y, DyeColor dye) {
            super(x, y, COLOR_SIZE, Component.translatable("color.minecraft." + dye.getName()),
                    button -> color = rgb(dye));
            this.value = rgb(dye);
        }

        @Override
        boolean selected() {
            return color == value;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            drawSquare(graphics, 0xFF000000 | value);
        }
    }

    /** Selects an icon. The button shows the icon in the color of the waypoint. */
    private final class IconButton extends ChoiceButton {
        private static final int BACKGROUND = 0xFF4C4C4C;

        private final WaypointIcon value;

        IconButton(int x, int y, WaypointIcon value) {
            super(x, y, ICON_SIZE, Component.translatable(value.translationKey()), button -> icon = value);
            this.value = value;
        }

        @Override
        boolean selected() {
            return icon == value;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            drawSquare(graphics, BACKGROUND);
            Matrix3x2f matrix = new Matrix3x2f(graphics.pose()).translate(getX() + width / 2f, getY() + height / 2f);
            if (value == WaypointIcon.NONE) {
                GuiMesh mesh = GuiMesh.colored(graphics);
                MapShapes.marker(mesh, matrix, color, original.death(), 1);
                mesh.submit();
            } else {
                WaypointMarkers.drawIcon(graphics, matrix, value, color, WaypointIcon.TEXTURE_SIDE / 2f, 1);
            }
        }
    }
}
