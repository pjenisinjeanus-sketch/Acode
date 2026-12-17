package com.aeglen.aio.config;

/**
 * One inventory line of a loadout. {@code required} items block the task when missing;
 * optional items are withdrawn if available.
 */
public record LoadoutItem(int itemId, String name, long quantity, boolean noted, boolean stackable, boolean required) {

    public LoadoutItem {
        Checks.require(itemId >= 0, "loadoutItem.itemId must be >= 0");
        Checks.nonBlank(name, "loadoutItem.name");
        Checks.require(quantity > 0, "loadoutItem.quantity must be > 0 for " + name);
        Checks.require(!(noted && stackable), "loadoutItem " + name + " cannot be both noted and stackable");
    }

    /** Inventory slots this line occupies. */
    public long slotsUsed() {
        return noted || stackable ? 1 : quantity;
    }
}
