package com.aeglen.aio.data;

/**
 * Immutable tile coordinate. Plane is 0..3.
 */
public record WorldPoint(int x, int y, int plane) {

    public WorldPoint {
        if (x < 0 || y < 0) {
            throw new IllegalArgumentException("coordinates must be non-negative: " + x + "," + y);
        }
        if (plane < 0 || plane > 3) {
            throw new IllegalArgumentException("plane must be 0..3: " + plane);
        }
    }

    public static WorldPoint of(int x, int y) {
        return new WorldPoint(x, y, 0);
    }

    /**
     * Chebyshev (king-move) distance, which equals the number of walking steps on open
     * ground. Different planes are reported as {@link Integer#MAX_VALUE}.
     */
    public int distanceTo(WorldPoint other) {
        if (other.plane != plane) {
            return Integer.MAX_VALUE;
        }
        return Math.max(Math.abs(other.x - x), Math.abs(other.y - y));
    }

    /** True when the other tile is on the same plane and within one step (not the same tile). */
    public boolean adjacentTo(WorldPoint other) {
        return distanceTo(other) == 1;
    }

    public WorldPoint translate(int dx, int dy) {
        return new WorldPoint(x + dx, y + dy, plane);
    }

    /**
     * Returns the tile reached by moving at most {@code maxSteps} king-moves toward
     * {@code target}. Movement across planes is not possible by walking.
     */
    public WorldPoint stepToward(WorldPoint target, int maxSteps) {
        if (target.plane != plane) {
            throw new IllegalArgumentException("cannot walk across planes: " + this + " -> " + target);
        }
        if (maxSteps < 0) {
            throw new IllegalArgumentException("maxSteps must be >= 0");
        }
        int nx = x;
        int ny = y;
        for (int i = 0; i < maxSteps && (nx != target.x || ny != target.y); i++) {
            nx += Integer.signum(target.x - nx);
            ny += Integer.signum(target.y - ny);
        }
        return new WorldPoint(nx, ny, plane);
    }
}
