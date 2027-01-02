package io.github.nicolasgoyon.cartofold.waypoint;

import com.mojang.serialization.Codec;
import io.github.nicolasgoyon.cartofold.Cartofold;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/**
 * The icon of a waypoint: a drawing of one color on a gray square. The views multiply the white pixels of the texture by
 * the color of the waypoint. The script {@code tools/textures/waypoint_icons.py} makes the textures.
 */
public enum WaypointIcon {
    /** No icon: the waypoint shows as a diamond, or as a square for a death. */
    NONE("none"),
    CREEPER("creeper"),
    SKULL("skull"),
    HOUSE("house"),
    BED("bed"),
    CHEST("chest"),
    PICKAXE("pickaxe"),
    SWORD("sword"),
    AXE("axe"),
    WHEAT("wheat"),
    TREE("tree"),
    PORTAL("portal"),
    TOWER("tower"),
    ANCHOR("anchor"),
    BOAT("boat"),
    MOUNTAIN("mountain"),
    CAVE("cave"),
    GEM("gem"),
    FIRE("fire"),
    POTION("potion"),
    BOOK("book"),
    STAR("star"),
    HEART("heart"),
    FLAG("flag"),
    CROWN("crown"),
    EYE("eye"),
    FISH("fish"),
    BELL("bell"),
    CROSS("cross"),
    EXCLAMATION("exclamation"),
    QUESTION("question"),
    ANVIL("anvil"),
    PIG("pig");

    /** The side of the texture of an icon, in pixels. */
    public static final int TEXTURE_SIDE = 16;
    /** The texture under each icon: a gray square with the edges of a button. */
    public static final Identifier BACKGROUND =
            Identifier.fromNamespaceAndPath(Cartofold.MOD_ID, "textures/waypoint/background.png");

    /** An unknown name gives {@link #NONE}. */
    public static final Codec<WaypointIcon> CODEC = Codec.STRING.xmap(WaypointIcon::byName, WaypointIcon::id);

    /** An unknown number gives {@link #NONE}. */
    public static final StreamCodec<ByteBuf, WaypointIcon> STREAM_CODEC =
            ByteBufCodecs.VAR_INT.map(WaypointIcon::byNumber, WaypointIcon::ordinal);

    private final String id;

    WaypointIcon(String id) {
        this.id = id;
    }

    /** The name of the icon in the files of the worlds. */
    public String id() {
        return id;
    }

    /** The texture of the icon. {@link #NONE} has no texture file. */
    public Identifier texture() {
        return Identifier.fromNamespaceAndPath(Cartofold.MOD_ID, "textures/waypoint/" + id + ".png");
    }

    /** The key of the translated name of the icon. */
    public String translationKey() {
        return "cartofold.waypoint.icon." + id;
    }

    private static WaypointIcon byName(String name) {
        for (WaypointIcon icon : values()) {
            if (icon.id.equals(name)) {
                return icon;
            }
        }
        return NONE;
    }

    private static WaypointIcon byNumber(int number) {
        WaypointIcon[] icons = values();
        return number >= 0 && number < icons.length ? icons[number] : NONE;
    }
}
