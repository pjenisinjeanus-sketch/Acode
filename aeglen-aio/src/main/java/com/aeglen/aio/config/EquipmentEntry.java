package com.aeglen.aio.config;

import com.aeglen.aio.data.EquipmentSlot;

/** One worn item in a loadout. */
public record EquipmentEntry(EquipmentSlot slot, int itemId, String name) {

    public EquipmentEntry {
        Checks.nonNull(slot, "equipment.slot");
        Checks.require(slot != EquipmentSlot.NONE, "equipment.slot must not be NONE");
        Checks.require(itemId >= 0, "equipment.itemId must be >= 0");
        Checks.nonBlank(name, "equipment.name");
    }
}
