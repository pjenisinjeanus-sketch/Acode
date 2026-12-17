package com.aeglen.aio.data;

/**
 * An immutable stack of an item as it exists in an inventory, bank, equipment slot or on
 * the ground. {@code noted} items always stack. Quantity is always positive: an empty slot
 * is represented by absence, never by a zero-quantity item. In the bank every item stacks, so
 * an unstackable unnoted item may have quantity &gt; 1 there; in the inventory and equipment
 * adapters guarantee such items occupy one slot each with quantity 1.
 */
public record GameItem(int id, String name, long quantity, boolean noted, boolean stackable) {

    public GameItem {
        if (id < 0) {
            throw new IllegalArgumentException("item id must be >= 0: " + id);
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("item name required for id " + id);
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be > 0 for " + name + ": " + quantity);
        }
    }

    /** True when this stack occupies one slot regardless of quantity. */
    public boolean stacks() {
        return stackable || noted;
    }

    /** True when two stacks may be merged into one slot. */
    public boolean canMergeWith(GameItem other) {
        return stacks() && other.id == id && other.noted == noted;
    }

    public GameItem withQuantity(long newQuantity) {
        return new GameItem(id, name, newQuantity, noted, stackable);
    }

    public GameItem asNoted(boolean asNoted) {
        return new GameItem(id, name, quantity, asNoted, stackable);
    }
}
