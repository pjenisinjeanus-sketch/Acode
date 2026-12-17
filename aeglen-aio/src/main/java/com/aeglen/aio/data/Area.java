package com.aeglen.aio.data;

import java.util.random.RandomGenerator;

/**
 * Immutable inclusive rectangular area on a single plane.
 */
public record Area(int minX, int minY, int maxX, int maxY, int plane) {

    public Area {
        if (minX > maxX || minY > maxY) {
            throw new IllegalArgumentException("min must be <= max: " + minX + "," + minY + " / " + maxX + "," + maxY);
        }
        if (minX < 0 || minY < 0) {
            throw new IllegalArgumentException("coordinates must be non-negative");
        }
        if (plane < 0 || plane > 3) {
            throw new IllegalArgumentException("plane must be 0..3: " + plane);
        }
    }

    /** Builds an area from two opposite corners in any order. */
    public static Area of(WorldPoint a, WorldPoint b) {
        if (a.plane() != b.plane()) {
            throw new IllegalArgumentException("corners must share a plane");
        }
        return new Area(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()),
                Math.max(a.x(), b.x()), Math.max(a.y(), b.y()), a.plane());
    }

    /** Square area of the given radius around a centre tile. */
    public static Area around(WorldPoint centre, int radius) {
        if (radius < 0) {
            throw new IllegalArgumentException("radius must be >= 0");
        }
        return new Area(Math.max(0, centre.x() - radius), Math.max(0, centre.y() - radius),
                centre.x() + radius, centre.y() + radius, centre.plane());
    }

    public boolean contains(WorldPoint p) {
        return p.plane() == plane && p.x() >= minX && p.x() <= maxX && p.y() >= minY && p.y() <= maxY;
    }

    public WorldPoint centre() {
        return new WorldPoint((minX + maxX) / 2, (minY + maxY) / 2, plane);
    }

    public int width() {
        return maxX - minX + 1;
    }

    public int height() {
        return maxY - minY + 1;
    }

    public int tileCount() {
        return width() * height();
    }

    /** Uniformly random tile inside the area using the caller's (seedable) generator. */
    public WorldPoint randomTile(RandomGenerator rng) {
        return new WorldPoint(minX + rng.nextInt(width()), minY + rng.nextInt(height()), plane);
    }

    /** Distance from a tile to the nearest tile of this area (0 when inside). */
    public int distanceTo(WorldPoint p) {
        if (p.plane() != plane) {
            return Integer.MAX_VALUE;
        }
        int dx = Math.max(0, Math.max(minX - p.x(), p.x() - maxX));
        int dy = Math.max(0, Math.max(minY - p.y(), p.y() - maxY));
        return Math.max(dx, dy);
    }
}
