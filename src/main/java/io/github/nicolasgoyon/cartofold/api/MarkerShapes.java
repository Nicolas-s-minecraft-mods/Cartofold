package io.github.nicolasgoyon.cartofold.api;

import io.github.nicolasgoyon.cartofold.Cartofold;
import net.minecraft.resources.Identifier;

/**
 * The icons of Cartofold for the markers: white shapes with a dark outline. Give one of them to
 * {@link MapMarker#tinted}: the views draw the white pixels in the color of the marker.
 */
public final class MarkerShapes {
    /** A full square. */
    public static final Identifier SQUARE = texture("square");
    /** A ring. */
    public static final Identifier RING = texture("ring");
    /** A cross. */
    public static final Identifier CROSS = texture("cross");
    /** A diamond. */
    public static final Identifier DIAMOND = texture("diamond");
    /** A small disc. */
    public static final Identifier DOT = texture("dot");

    private MarkerShapes() {
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(Cartofold.MOD_ID, "textures/marker/" + name + ".png");
    }
}
