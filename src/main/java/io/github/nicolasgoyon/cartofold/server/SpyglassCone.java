package io.github.nicolasgoyon.cartofold.server;

/**
 * The cone of chunks that a player discovers while it looks through a spyglass (see
 * {@link ExplorationService#explore}). The cone starts at the chunk of the player and goes in the horizontal direction
 * of the view. Its length is the normal radius of the exploration times a range factor. Its angle is the full angle
 * between its two sides.
 *
 * <p>A chunk is in the cone when its center is not farther than the length, and one of these conditions is true:
 * the angle between the view and the center is half the angle of the cone or less, or the axis of the view goes
 * through the chunk. The second condition keeps the cone continuous near the player, where the cone is narrow.
 */
public final class SpyglassCone {
    /** The default range factor: the cone is 2 times longer than the normal radius. */
    public static final double DEFAULT_RANGE = 2.0;
    /** The smallest range factor: the cone is as long as the normal radius. */
    public static final double MIN_RANGE = 1.0;
    /** The largest range factor. */
    public static final double MAX_RANGE = 4.0;
    /** The default full angle of the cone, in degrees. */
    public static final double DEFAULT_ANGLE = 30.0;
    /** The smallest full angle of the cone, in degrees. */
    public static final double MIN_ANGLE = 5.0;
    /** The largest full angle of the cone, in degrees. */
    public static final double MAX_ANGLE = 90.0;
    /** Half of the diagonal of a chunk, in chunks: the axis goes through a chunk nearer than this to its center. */
    private static final double HALF_DIAGONAL = Math.sqrt(2) / 2;

    private final double directionX;
    private final double directionZ;
    private final int length;
    private final double cosHalfAngle;

    /**
     * Makes a cone.
     *
     * @param yaw    the yaw of the view, in degrees, as {@link net.minecraft.world.entity.Entity#getYRot()}: 0 looks
     *               to the south (+Z), 90 looks to the west (-X)
     * @param length the length of the cone, in chunks
     * @param angle  the full angle of the cone, in degrees: a value out of the range goes to the nearest limit
     */
    public SpyglassCone(double yaw, int length, double angle) {
        double radians = Math.toRadians(yaw);
        this.directionX = -Math.sin(radians);
        this.directionZ = Math.cos(radians);
        this.length = Math.max(0, length);
        this.cosHalfAngle = Math.cos(Math.toRadians(clamp(angle, MIN_ANGLE, MAX_ANGLE) / 2));
    }

    /**
     * The length of the cone.
     *
     * @param radius the normal radius of the exploration, in chunks
     * @param range  the range factor: a value out of the range goes to the nearest limit
     * @return the radius times the factor, rounded to the nearest chunk
     */
    public static int length(int radius, double range) {
        return (int) Math.round(radius * clamp(range, MIN_RANGE, MAX_RANGE));
    }

    /** The length of this cone, in chunks. */
    public int length() {
        return length;
    }

    /**
     * True if a chunk is in the cone.
     *
     * @param dx the X distance from the chunk of the player to the chunk, in chunks
     * @param dz the Z distance from the chunk of the player to the chunk, in chunks
     */
    public boolean contains(int dx, int dz) {
        double distanceSquared = (double) dx * dx + (double) dz * dz;
        if (distanceSquared > (double) length * length) {
            return false;
        }
        if (distanceSquared == 0) {
            return true;
        }
        double along = dx * directionX + dz * directionZ;
        if (along <= 0) {
            return false;
        }
        double across = Math.abs(dx * directionZ - dz * directionX);
        return across <= HALF_DIAGONAL || along >= cosHalfAngle * Math.sqrt(distanceSquared);
    }

    private static double clamp(double value, double min, double max) {
        return Double.isNaN(value) ? min : Math.max(min, Math.min(max, value));
    }
}
