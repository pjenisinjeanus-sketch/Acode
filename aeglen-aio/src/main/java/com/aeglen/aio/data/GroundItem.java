package com.aeglen.aio.data;

/**
 * Snapshot of an item lying on a tile. {@code uid} identifies the ground stack instance.
 */
public record GroundItem(long uid, GameItem item, WorldPoint location, long unitValue, boolean tradeable, long despawnTick) {

    public GroundItem {
        if (item == null || location == null) {
            throw new IllegalArgumentException("item and location required");
        }
        if (unitValue < 0) {
            throw new IllegalArgumentException("unitValue must be >= 0");
        }
    }

    public long totalValue() {
        return unitValue * item.quantity();
    }
}
