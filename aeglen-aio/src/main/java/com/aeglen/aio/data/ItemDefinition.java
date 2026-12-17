package com.aeglen.aio.data;

/**
 * Static item metadata. {@code healAmount}/{@code prayerRestore} are zero for non-consumables;
 * {@code equipSlot} is {@link EquipmentSlot#NONE} for non-equipables.
 */
public record ItemDefinition(
        int id,
        String name,
        boolean stackable,
        boolean noteable,
        boolean tradeable,
        long gePrice,
        EquipmentSlot equipSlot,
        int attackBonus,
        int strengthBonus,
        int defenceBonus,
        int healAmount,
        int prayerRestore) {

    public ItemDefinition {
        if (id < 0) {
            throw new IllegalArgumentException("id must be >= 0");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name required");
        }
        if (equipSlot == null) {
            throw new IllegalArgumentException("equipSlot required (use NONE)");
        }
        if (gePrice < 0 || healAmount < 0 || prayerRestore < 0) {
            throw new IllegalArgumentException("price/heal/restore must be >= 0 for " + name);
        }
        if (stackable && noteable) {
            throw new IllegalArgumentException("stackable items cannot be noted: " + name);
        }
    }

    /** Plain non-equipable, non-consumable item. */
    public static ItemDefinition basic(int id, String name, boolean stackable, boolean noteable, boolean tradeable, long price) {
        return new ItemDefinition(id, name, stackable, noteable, tradeable, price, EquipmentSlot.NONE, 0, 0, 0, 0, 0);
    }

    public static ItemDefinition food(int id, String name, long price, int heal) {
        return new ItemDefinition(id, name, false, true, true, price, EquipmentSlot.NONE, 0, 0, 0, heal, 0);
    }

    public static ItemDefinition equipment(int id, String name, long price, EquipmentSlot slot, int att, int str, int def) {
        return new ItemDefinition(id, name, false, true, true, price, slot, att, str, def, 0, 0);
    }

    public boolean equipable() {
        return equipSlot != EquipmentSlot.NONE;
    }

    public boolean consumable() {
        return healAmount > 0 || prayerRestore > 0;
    }

    /** Builds a stack of this item. */
    public GameItem stack(long quantity, boolean noted) {
        if (noted && !noteable) {
            throw new IllegalArgumentException(name + " cannot be noted");
        }
        return new GameItem(id, name, quantity, noted, stackable);
    }
}
