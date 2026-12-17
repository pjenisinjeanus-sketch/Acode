package com.aeglen.aio.config;

import com.aeglen.aio.core.BotAPI;

import java.util.List;

/** Gear and inventory a task needs; validated to fit in 28 slots with one slot per equip slot. */
public record LoadoutConfig(String id, String name, boolean depositAllFirst, List<EquipmentEntry> equipment, List<LoadoutItem> inventory) {

    public LoadoutConfig {
        Checks.nonBlank(id, "loadout.id");
        Checks.nonBlank(name, "loadout.name");
        equipment = Checks.list(equipment, id + ".equipment");
        inventory = Checks.list(inventory, id + ".inventory");
        Checks.unique(equipment, EquipmentEntry::slot, id + ".equipment slots");
        Checks.unique(inventory, i -> i.itemId() + (i.noted() ? ":noted" : ""), id + ".inventory");
        long slots = inventory.stream().mapToLong(LoadoutItem::slotsUsed).sum();
        Checks.require(slots <= BotAPI.INVENTORY_SIZE, id + " inventory needs " + slots + " slots (max " + BotAPI.INVENTORY_SIZE + ")");
    }
}
