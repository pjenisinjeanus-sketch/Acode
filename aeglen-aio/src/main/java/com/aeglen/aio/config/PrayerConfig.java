package com.aeglen.aio.config;

import com.aeglen.aio.data.Prayer;

import java.util.List;

/** Prayer usage for combat tasks. */
public record PrayerConfig(boolean enabled, List<Prayer> prayers, int restoreAtPoints, List<Integer> restoreItemIds, int withdrawQuantity, boolean disableOutOfCombat) {

    public PrayerConfig {
        prayers = Checks.list(prayers, "prayer.prayers");
        restoreItemIds = Checks.list(restoreItemIds, "prayer.restoreItemIds");
        Checks.range(restoreAtPoints, 0, 99, "prayer.restoreAtPoints");
        Checks.range(withdrawQuantity, 0, 28, "prayer.withdrawQuantity");
        Checks.require(!enabled || !prayers.isEmpty(), "prayer.prayers required when prayer is enabled");
        Checks.unique(prayers, p -> p, "prayer.prayers");
        Checks.require(prayers.stream().filter(Prayer::protection).count() <= 1, "only one protection prayer can be active");
    }
}
